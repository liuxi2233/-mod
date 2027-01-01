package com.xiaojing.wheelcha.entity;

import com.xiaojing.wheelcha.WheelchaMod;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 坠月龙嗣（void_dragonkin）：末地外岛的小BOSS，没能赶上末地龙、坠进外列岛的龙嗣，
 * 虚空能量在鳞片间结晶，半悬浮、龙形但瘦削（见 设计-BOSS与生物.md）。
 * <p>
 * 不落地、不走路：{@link HoverGoal} 让它悬空巡航——28 格内有存活、非旁观的玩家就朝玩家飞
 * （贴住玩家高度、可以俯冲），没有玩家就原地悬浮。
 * 必掉龙髓晶（掉落表 data/wheelcha/loot_tables/entities/void_dragonkin.json），
 * 龙髓晶是龙轮椅锻造的核心材料；末地生成见 data/wheelcha/forge/biome_modifier/。
 * <p>
 * 动作都有前摇（渲染器按下面两个同步时间做动画）：
 * <ul>
 *   <li>撕咬：进入接触距离后前摇 6 刻（后仰蓄力），命中刻前冲结算（目标退远了就打空）；</li>
 *   <li>虚空晶弹：20 格内每 3 秒蓄力 8 刻（抬头、双翼张开、口部聚虚空粒子），蓄满才发射；</li>
 *   <li>蚀月状态：半血触发，移速/攻速提升、扇翅更猛。</li>
 * </ul>
 */
public class VoidDragonkinEntity extends Monster {

    /** 水平方向离目标多近就不再逼近（格），免得一直顶在脸上 */
    private static final double CLOSE_ENOUGH = 1.5;
    /** 接触伤害半径（格）与冷却（刻）：~1 秒一口 */
    private static final double ATTACK_RANGE = 2.6;
    private static final int ATTACK_COOLDOWN = 20;
    /** 命中时目标可以多退这么远（格）仍然吃到伤害 */
    private static final double ATTACK_HIT_SLACK = 0.6;

    /** 撕咬时间轴（刻）：起手后第 ATTACK_HIT_TICK 刻结算，ATTACK_TOTAL_TICKS 刻收招 */
    public static final int ATTACK_HIT_TICK = 6;
    public static final int ATTACK_TOTAL_TICKS = 14;

    /** 虚空晶弹：每隔多少刻发射一次（60 刻 = 3 秒），索敌范围内才射 */
    private static final int BOLT_COOLDOWN = 60;
    private static final double BOLT_RANGE = 20.0;
    /** 晶弹时间轴（刻）：起手后蓄力 BOLT_HIT_TICK 刻发射，BOLT_TOTAL_TICKS 刻收招 */
    public static final int BOLT_HIT_TICK = 8;
    public static final int BOLT_TOTAL_TICKS = 18;

    // ---------- 特效：虚空紫主题（与渲染器 ACCENT_COLOR 0x9E4DD9 一致） ----------
    /** 虚空微尘：常驻在身边的紫色光点 */
    private static final ParticleOptions VOID_DUST = BossFx.dust(0.62F, 0.30F, 0.85F, 1.4F);
    /** 亮紫火花：蓄力、命中、蚀月爆发时用 */
    private static final ParticleOptions VOID_SPARK = BossFx.dust(0.80F, 0.47F, 1.0F, 1.0F);
    /** 扇翅声间隔（刻）：和渲染器的扇翅周期（2π/0.30 ≈ 21 刻）对齐 */
    private static final int FLAP_SOUND_INTERVAL = 21;

    private int boltCooldown;

    /** 蚀月状态：半血触发，移速/攻速提升、发光增强 */
    private boolean eclipsed = false;

    private int attackCooldown;
    /** 起手时锁定的目标（只在服务端用），命中刻结算时校验距离 */
    private Player attackTarget;
    private Player boltTarget;

    /** 撕咬动画时间（同步给客户端渲染器）：-1 = 空闲，0..ATTACK_TOTAL_TICKS = 当前刻 */
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TIME =
            SynchedEntityData.defineId(VoidDragonkinEntity.class, EntityDataSerializers.INT);
    /** 晶弹蓄力动画时间（同步给客户端渲染器）：-1 = 空闲，0..BOLT_TOTAL_TICKS = 当前刻 */
    private static final EntityDataAccessor<Integer> DATA_BOLT_TIME =
            SynchedEntityData.defineId(VoidDragonkinEntity.class, EntityDataSerializers.INT);
    /** 蚀月状态（同步给客户端，渲染器据此加大扇翅幅度） */
    private static final EntityDataAccessor<Boolean> DATA_ECLIPSED =
            SynchedEntityData.defineId(VoidDragonkinEntity.class, EntityDataSerializers.BOOLEAN);

    public VoidDragonkinEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // 悬浮生物：不吃重力，高度完全交给 HoverGoal（isNoGravity 时 LivingEntity.travel 不再叠重力）
        this.setNoGravity(true);
        // BOSS 不被正常机制 despawn（设计：每个世界限 1~2 只，找到了就该一直在）
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_ATTACK_TIME, -1);
        this.entityData.define(DATA_BOLT_TIME, -1);
        this.entityData.define(DATA_ECLIPSED, false);
    }

    /** 是否进入蚀月状态（半血触发，只触发一次，之后保持） */
    public boolean isEclipsed() {
        return this.entityData.get(DATA_ECLIPSED);
    }

    /** 每刻检查血量，跌破 50% 进入蚀月状态 */
    @Override
    public void tick() {
        super.tick();
        if (!this.eclipsed && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.5F) {
            this.eclipsed = true;
            this.entityData.set(DATA_ECLIPSED, true);
            // 蚀月触发特效：紫色粒子爆发 + 音效
            if (this.level() instanceof ServerLevel server) {
                BossFx.ring(server, VOID_SPARK, this.getX(), this.getY() + 1.2, this.getZ(), 2.6, 48, 0.4);
                BossFx.burst(server, ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.2, this.getZ(), 24, 1.2, 0.05);
                BossFx.burst(server, ParticleTypes.PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 20, 1.4, 0.1);
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                        net.minecraft.sounds.SoundEvents.WITHER_SHOOT, this.getSoundSource(), 0.8F, 0.8F);
            }
        }
        if (this.level().isClientSide) {
            // 常驻特效：紫色微尘缓缓下沉，偶尔飘出传送门粒子；蚀月后更密
            if (this.random.nextInt(3) == 0) {
                BossFx.mote(this.level(), this.random, VOID_DUST,
                        this.getX(), this.getY() + 0.5, this.getZ(), 1.0, 1.8, 1.4, -0.12);
            }
            if (this.random.nextInt(this.isEclipsed() ? 5 : 16) == 0) {
                BossFx.mote(this.level(), this.random, ParticleTypes.PORTAL,
                        this.getX(), this.getY() + 0.6, this.getZ(), 1.1, 1.6, 1.6, 0.0);
            }
            // 扇翅下压时翼尖甩出紫色微尘（周期和渲染器扇翅一致）
            if (this.tickCount % FLAP_SOUND_INTERVAL == 10) {
                float yr = this.getYRot() * ((float) Math.PI / 180.0F);
                double rx = -Mth.cos(yr);
                double rz = -Mth.sin(yr);
                this.level().addParticle(VOID_DUST, this.getX() + rx * 1.9, this.getY() + 2.1, this.getZ() + rz * 1.9, 0.0, -0.5, 0.0);
                this.level().addParticle(VOID_DUST, this.getX() - rx * 1.6, this.getY() + 1.9, this.getZ() - rz * 1.6, 0.0, -0.5, 0.0);
            }
            return;
        }
        ServerLevel server = (ServerLevel) this.level();
        // 扇翅声：追击时每扇一次（约 1 秒）响一下
        if (this.tickCount % FLAP_SOUND_INTERVAL == 0 && this.getTarget() != null) {
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 0.45F, 0.8F + this.random.nextFloat() * 0.3F);
        }
        // 撕咬时间轴：前摇口部聚虚空微尘，命中刻结算伤害，走完就归位
        int a = this.getAttackTime();
        if (a >= 0) {
            if (a < ATTACK_HIT_TICK && a % 2 == 0) {
                Vec3 m = this.mouthPos();
                BossFx.burst(server, VOID_DUST, m.x, m.y, m.z, 4, 0.5, 0.1);
            }
            if (a == ATTACK_HIT_TICK) {
                this.doContactHit();
            }
            if (a >= ATTACK_TOTAL_TICKS) {
                this.entityData.set(DATA_ATTACK_TIME, -1);
            } else {
                this.entityData.set(DATA_ATTACK_TIME, a + 1);
            }
        }
        // 晶弹时间轴：蓄力期间口部聚虚空粒子，蓄满发射
        int b = this.getBoltTime();
        if (b >= 0) {
            if (b < BOLT_HIT_TICK) {
                this.tickBoltCharge(b);
            }
            if (b == BOLT_HIT_TICK) {
                this.doFireBolt();
            }
            if (b >= BOLT_TOTAL_TICKS) {
                this.entityData.set(DATA_BOLT_TIME, -1);
            } else {
                this.entityData.set(DATA_BOLT_TIME, b + 1);
            }
        }
    }

    /** 口部位置（模型车头方向 2 格、离地 1.6 格），给蓄力/发射特效定位用 */
    private Vec3 mouthPos() {
        Vec3 fwd = this.getForward();
        return new Vec3(this.getX() + fwd.x * 2.0, this.getY() + 1.6, this.getZ() + fwd.z * 2.0);
    }

    /** 撕咬动画当前刻；-1 表示没在出手 */
    public int getAttackTime() {
        return this.entityData.get(DATA_ATTACK_TIME);
    }

    public boolean isAttacking() {
        return this.getAttackTime() >= 0;
    }

    /** 晶弹蓄力动画当前刻；-1 表示没在蓄力 */
    public int getBoltTime() {
        return this.entityData.get(DATA_BOLT_TIME);
    }

    public boolean isChargingBolt() {
        return this.getBoltTime() >= 0;
    }

    /** 起手撕咬（HoverGoal 在目标进入接触距离且冷却好了时调用，只在服务端调用）；伤害在命中刻才结算 */
    public void startAttack(Player target) {
        this.attackTarget = target;
        this.entityData.set(DATA_ATTACK_TIME, 0);
        this.attackCooldown = this.eclipsed ? 14 : ATTACK_COOLDOWN;
        // 前摇提示音：压低的龙吟
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENDER_DRAGON_GROWL, this.getSoundSource(), 0.5F, 1.6F);
    }

    /** 撕咬命中：目标还活着且没退太远才结算（伤害读 ATTACK_DAMAGE 属性 = 8） */
    private void doContactHit() {
        Player t = this.attackTarget;
        this.attackTarget = null;
        if (t == null || !t.isAlive() || t.isSpectator()) {
            return;
        }
        double reach = ATTACK_RANGE + ATTACK_HIT_SLACK;
        if (this.distanceToSqr(t) > reach * reach) {
            // 打空：只在口部喷一小团紫色微尘
            if (this.level() instanceof ServerLevel server) {
                Vec3 m = this.mouthPos();
                BossFx.burst(server, VOID_DUST, m.x, m.y, m.z, 10, 0.5, 0.3);
            }
            return;
        }
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (t.hurt(this.damageSources().mobAttack(this), damage)) {
            if (this.level() instanceof ServerLevel server) {
                BossFx.burst(server, VOID_SPARK, t.getX(), t.getY() + 1.0, t.getZ(), 20, 0.5, 0.6);
                BossFx.burst(server, ParticleTypes.DRAGON_BREATH, t.getX(), t.getY() + 1.0, t.getZ(), 8, 0.4, 0.03);
            }
        }
    }

    /** 起手蓄力晶弹（HoverGoal 在索敌范围内且冷却好了时调用，只在服务端调用）；蓄满才发射 */
    public void startBolt(Player target) {
        this.boltTarget = target;
        this.entityData.set(DATA_BOLT_TIME, 0);
        this.boltCooldown = this.eclipsed ? BOLT_COOLDOWN * 2 / 3 : BOLT_COOLDOWN;
    }

    /** 蓄力时口部聚虚空粒子（越接近发射越密）：传送门粒子 + 主题色微尘 */
    private void tickBoltCharge(int b) {
        if (!(this.level() instanceof ServerLevel server) || b % 2 != 0) {
            return;
        }
        Vec3 m = this.mouthPos();
        int count = 2 + b / 3;
        server.sendParticles(ParticleTypes.PORTAL, m.x, m.y, m.z, count, 0.5, 0.4, 0.5, 0.3);
        BossFx.burst(server, VOID_DUST, m.x, m.y, m.z, 3, 0.5, 0.1);
    }

    /** 蓄满发射：目标还活着就朝它射一枚虚空晶弹 */
    private void doFireBolt() {
        Player t = this.boltTarget;
        this.boltTarget = null;
        if (t != null && t.isAlive() && !t.isSpectator()) {
            this.shootBolt(t);
        }
    }

    /** 朝目标发射一枚虚空晶弹（服务端调用；服务端生成实体后同步到客户端） */
    private void shootBolt(Player target) {
        com.xiaojing.wheelcha.entity.VoidBoltEntity bolt =
                new com.xiaojing.wheelcha.entity.VoidBoltEntity(this.level(), this);
        bolt.shootFromRotation(this, this.getXRot(), this.getYRot(), 0.0F, 1.2F, 1.0F);
        // 瞄准目标：用目标位置算方向，比纯朝向更准
        double dx = target.getX() - this.getX();
        double dy = (target.getY() + 1.0) - this.getY();
        double dz = target.getZ() - this.getZ();
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len > 0.01) {
            bolt.shoot(dx / len, dy / len, dz / len, 1.2F, 1.0F);
        }
        this.level().addFreshEntity(bolt);
        // 发射特效：口部紫色火花迸发 + 音效
        if (this.level() instanceof ServerLevel server) {
            Vec3 m = this.mouthPos();
            BossFx.burst(server, VOID_SPARK, m.x, m.y, m.z, 18, 0.4, 0.8);
        }
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                net.minecraft.sounds.SoundEvents.SHULKER_SHOOT, this.getSoundSource(), 0.8F, 1.1F);
    }

    /** 死亡：虚空能量散尽——紫色微尘、亮紫火花和传送门粒子四散 + 一声龙吟 */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel server) {
            double x = this.getX();
            double y = this.getY() + 1.2;
            double z = this.getZ();
            BossFx.burst(server, VOID_DUST, x, y, z, 80, 1.8, 0.6);
            BossFx.burst(server, VOID_SPARK, x, y, z, 40, 1.4, 1.2);
            BossFx.burst(server, ParticleTypes.PORTAL, x, y, z, 40, 1.6, 0.1);
            BossFx.burst(server, ParticleTypes.DRAGON_BREATH, x, y, z, 20, 1.2, 0.04);
            this.level().playSound(null, x, y, z, SoundEvents.ENDER_DRAGON_GROWL, this.getSoundSource(), 1.0F, 0.7F);
        }
    }

    /** 掉落表：必掉龙髓晶 ×1 + 龙息 ×1~2 + 末影珍珠 ×1~3（Mob.getLootTable 没自定义表时回退到这里） */
    @Override
    protected ResourceLocation getDefaultLootTable() {
        return new ResourceLocation(WheelchaMod.MODID, "entities/void_dragonkin");
    }

    @Override
    protected void registerGoals() {
        // 只保留悬浮追击 + 仇恨/索敌，不要原版怪物的游荡等 AI
        this.goalSelector.addGoal(0, new HoverGoal(this));
        this.targetSelector.addGoal(0, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /**
     * 悬浮 + 空中追击：飞行生物不寻路，每刻直接把期望速度写进 deltaMovement，
     * 再由 LivingEntity.travel 带着碰撞移动（setNoGravity 保证不下坠）。
     * 28 格内有存活、非旁观玩家 → 朝玩家飞：贴住玩家高度、玩家在下方就俯冲、
     * 被地形卡住就抬头绕；没有玩家 → 期望速度归零，原地悬浮（和原来一样）。
     * 撕咬/蓄力时原地悬停（前摇），收招完再追。
     */
    public static class HoverGoal extends Goal {

        /** 索敌半径（格）：这个范围内的存活、非旁观玩家才会被追 */
        private static final double SEARCH_RANGE = 28.0;
        /** 每隔多少刻重新索敌一次（结果缓存；缓存目标每刻都校验有效性） */
        private static final int RESCAN_INTERVAL = 10;

        private final VoidDragonkinEntity dragon;
        private double lastX, lastY, lastZ;
        private boolean lastInit;
        private Player target;

        public HoverGoal(VoidDragonkinEntity dragon) {
            this.dragon = dragon;
        }

        @Override
        public boolean canUse() {
            return true;   // 永远悬浮
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        /** 最近的存活、非旁观玩家（SEARCH_RANGE 内），没有则 null */
        private Player findTarget() {
            // 缓存的目标死了/变旁观/出了圈 → 立刻丢掉，不等下次扫描
            if (this.target != null
                    && (!this.target.isAlive() || this.target.isSpectator()
                        || this.dragon.distanceToSqr(this.target) > SEARCH_RANGE * SEARCH_RANGE)) {
                this.target = null;
            }
            if (this.target == null && this.dragon.tickCount % RESCAN_INTERVAL == 0) {
                AABB box = this.dragon.getBoundingBox().inflate(SEARCH_RANGE);
                Player best = null;
                double bestDist = Double.MAX_VALUE;
                for (Player p : this.dragon.level().getEntitiesOfClass(Player.class, box,
                        pl -> pl.isAlive() && !pl.isSpectator())) {
                    double d = this.dragon.distanceToSqr(p);
                    if (d < bestDist) {
                        bestDist = d;
                        best = p;
                    }
                }
                this.target = best;
            }
            return this.target;
        }

        @Override
        public void tick() {
            Player target = this.findTarget();
            Vec3 motion = this.dragon.getDeltaMovement();
            double wantX = 0.0;
            double wantY = 0.0;
            double wantZ = 0.0;

            if (target != null) {
                double dx = target.getX() - this.dragon.getX();
                double dz = target.getZ() - this.dragon.getZ();
                double distH = Math.sqrt(dx * dx + dz * dz);
                // 撕咬/蓄力前摇中：原地悬停，收招完再追
                boolean busy = this.dragon.isAttacking() || this.dragon.isChargingBolt();
                // 防卡判定要先于位置刷新：想逼近却没挪窝（被末地石挡住）→ 抬头往上爬
                boolean stuck = this.lastInit
                        && this.dragon.distanceToSqr(this.lastX, this.lastY, this.lastZ) < 0.0016;
                if (!busy && distH > CLOSE_ENOUGH) {
                    // 蚀月状态：移速 +30%
                    double speed = this.dragon.getSpeed() * (this.dragon.eclipsed ? 1.3 : 1.0);
                    wantX = dx / distH * speed;
                    wantZ = dz / distH * speed;
                    this.lastInit = true;
                    this.lastX = this.dragon.getX();
                    this.lastY = this.dragon.getY();
                    this.lastZ = this.dragon.getZ();
                }
                // 垂直：贴住玩家的高度；玩家在下方就俯冲（下降比上升快一点，俯冲更有压迫感）
                wantY = Mth.clamp((target.getY() - this.dragon.getY()) * 0.1, -0.25, 0.15);
                // 防卡往上爬要放在垂直计算之后，否则会被上面的结果覆盖（原版的坑）
                if (stuck && !busy && distH > CLOSE_ENOUGH) {
                    wantY = Math.max(wantY, 0.12);
                }

                // 面朝目标（yRot 平滑转过去；渲染器按 yRot 插值朝向）
                float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
                float diff = Mth.wrapDegrees(yaw - this.dragon.getYRot());
                this.dragon.setYRot(this.dragon.getYRot() + diff * 0.2F);
                this.dragon.yBodyRot = this.dragon.getYRot();
                this.dragon.yHeadRot = this.dragon.getYRot();

                // 冷却递减
                if (this.dragon.attackCooldown > 0) {
                    this.dragon.attackCooldown--;
                }
                if (this.dragon.boltCooldown > 0) {
                    this.dragon.boltCooldown--;
                }
                if (!busy && !this.dragon.level().isClientSide) {
                    // 撕咬起手：离得够近、冷却好了 → 前摇（伤害在命中刻结算）
                    if (this.dragon.attackCooldown <= 0
                            && this.dragon.distanceToSqr(target) <= ATTACK_RANGE * ATTACK_RANGE) {
                        this.dragon.startAttack(target);
                    } else if (this.dragon.boltCooldown <= 0
                            && this.dragon.distanceToSqr(target) <= BOLT_RANGE * BOLT_RANGE) {
                        // 虚空晶弹起手：索敌范围内、冷却好了 → 蓄力（蓄满才射）
                        this.dragon.startBolt(target);
                    }
                }
            }
            // 没有目标：want 全 0 → 速度平滑归零，原地悬浮（noGravity 不会掉下来）

            // 平滑逼近期望速度（每刻靠拢 25%），避免瞬移感
            this.dragon.setDeltaMovement(
                    Mth.lerp(0.25, motion.x, wantX),
                    Mth.lerp(0.25, motion.y, wantY),
                    Mth.lerp(0.25, motion.z, wantZ));
        }
    }
}
