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
 * 图腾怨灵（totem_wraith）：主世界稀有漂浮灵体，绑定「不死图腾」的怨念凝成，
 * 青灰半透明、胸口浮着一颗图腾芯（见 设计-BOSS与生物.md ③）。敌对小BOSS。
 * <p>
 * 不落地、不走路：{@link HoverGoal} 让它悬着朝最近玩家漂移；
 * 离得远时「瞬移贴近」（设计：漂浮、瞬移贴近）。
 * 必掉凝魂图腾（掉落表 data/wheelcha/loot_tables/entities/totem_wraith.json），
 * 凝魂图腾是钻石轮椅合成核心；主世界生成见 data/wheelcha/forge/biome_modifier/。
 * <p>
 * 动作都有前摇（渲染器按下面两个同步时间做动画）：
 * <ul>
 *   <li>触碰：进入接触距离后前摇 6 刻（面具后仰、袍片外张），命中刻前冲结算（目标退远了就打空）；</li>
 *   <li>瞬移贴近：离得远时先缩身 8 刻（神环急转、越缩越小），缩到底才瞬移到目标身前，并在原地和落点各放一簇青色魂焰。</li>
 * </ul>
 * 技能（设计文档点名）：
 * <ul>
 *   <li>虚化无敌：被玩家打中后虚化 1 秒（免疫玩家攻击，冒青色魂焰），内置冷却 2 秒，逼玩家抓时机；</li>
 *   <li>死亡爆炸：死亡时半径 2 格内玩家受 4 点伤害（不破坏方块）。</li>
 * </ul>
 */
public class TotemWraithEntity extends Monster {

    /** 悬浮在目标头顶上方多少格 */
    private static final double HOVER_HEIGHT = 1.2;
    /** 水平方向离目标多近就不再逼近（格） */
    private static final double CLOSE_ENOUGH = 1.5;
    /** 接触伤害半径（格）与冷却（刻）：~1 秒一口 */
    private static final double ATTACK_RANGE = 2.4;
    private static final int ATTACK_COOLDOWN = 20;
    /** 命中时目标可以多退这么远（格）仍然吃到伤害 */
    private static final double ATTACK_HIT_SLACK = 0.6;

    /** 触碰时间轴（刻）：起手后第 ATTACK_HIT_TICK 刻结算，ATTACK_TOTAL_TICKS 刻收招 */
    public static final int ATTACK_HIT_TICK = 6;
    public static final int ATTACK_TOTAL_TICKS = 14;

    /** 瞬移贴近：目标水平距离超过这个值才可能瞬移（格），且带冷却，免得刷屏 */
    private static final double TELEPORT_TRIGGER = 12.0;
    private static final int TELEPORT_COOLDOWN = 80;
    /** 瞬移时间轴（刻）：起手后缩身 BLINK_HIT_TICK 刻，第 BLINK_HIT_TICK 刻瞬移，BLINK_TOTAL_TICKS 刻现身完毕 */
    public static final int BLINK_HIT_TICK = 8;
    public static final int BLINK_TOTAL_TICKS = 16;

    // ---------- 技能 1：虚化无敌（被玩家打中后短暂虚化） ----------
    /** 虚化持续（刻）：1 秒 */
    public static final int PHASE_TICKS = 20;
    /** 虚化内置冷却（刻）：2 秒（从虚化开始算起：1 秒虚化 + 1 秒后才可能再次虚化） */
    private static final int PHASE_COOLDOWN = 40;

    // ---------- 技能 2：死亡爆炸 ----------
    /** 死亡爆炸半径（格）与伤害（点）：不至于秒满血 */
    private static final double DEATH_BLAST_RADIUS = 2.0;
    private static final float DEATH_BLAST_DAMAGE = 4.0F;

    // ---------- 特效：青灰/青色主题（与渲染器 ACCENT_COLOR 0x8FD9D9 一致） ----------
    /** 魂尘：常驻在身边的青色光点 */
    private static final ParticleOptions SOUL_DUST = BossFx.dust(0.56F, 0.85F, 0.85F, 1.3F);
    /** 亮青火花：蓄力、命中、瞬移时用 */
    private static final ParticleOptions SOUL_SPARK = BossFx.dust(0.78F, 1.0F, 0.98F, 1.0F);

    private int attackCooldown;
    private int teleportCooldown;
    /** 起手时锁定的目标（只在服务端用），命中刻结算时校验 */
    private Player attackTarget;
    private Player blinkTarget;

    /** 触碰动画时间（同步给客户端渲染器）：-1 = 空闲，0..ATTACK_TOTAL_TICKS = 当前刻 */
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TIME =
            SynchedEntityData.defineId(TotemWraithEntity.class, EntityDataSerializers.INT);
    /** 瞬移动画时间（同步给客户端渲染器）：-1 = 空闲，0..BLINK_TOTAL_TICKS = 当前刻 */
    private static final EntityDataAccessor<Integer> DATA_BLINK_TIME =
            SynchedEntityData.defineId(TotemWraithEntity.class, EntityDataSerializers.INT);
    /** 虚化动画时间（同步给客户端渲染器）：-1 = 没在虚化，0..PHASE_TICKS = 已经虚化了多久 */
    private static final EntityDataAccessor<Integer> DATA_PHASE_TIME =
            SynchedEntityData.defineId(TotemWraithEntity.class, EntityDataSerializers.INT);

    /** 虚化剩余刻数（只在服务端用） */
    private int phaseTicks;
    /** 虚化内置冷却剩余刻数 */
    private int phaseCooldown;
    /** 死亡爆炸只结算一次 */
    private boolean exploded;

    public TotemWraithEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // 灵体：不吃重力，高度完全交给 HoverGoal
        this.setNoGravity(true);
        // BOSS 不被正常机制 despawn
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_ATTACK_TIME, -1);
        this.entityData.define(DATA_BLINK_TIME, -1);
        this.entityData.define(DATA_PHASE_TIME, -1);
    }

    /** 掉落表：必掉凝魂图腾 ×1 + 绿宝石 ×1~3（Mob.getLootTable 没自定义表时回退到这里） */
    @Override
    protected ResourceLocation getDefaultLootTable() {
        return new ResourceLocation(WheelchaMod.MODID, "entities/totem_wraith");
    }

    @Override
    protected void registerGoals() {
        // 只保留悬浮追击 + 仇恨/索敌，不要原版怪物的游荡等 AI
        this.goalSelector.addGoal(0, new HoverGoal(this));
        this.targetSelector.addGoal(0, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ==================== 动画状态 ====================

    /** 触碰动画当前刻；-1 表示没在出手 */
    public int getAttackTime() {
        return this.entityData.get(DATA_ATTACK_TIME);
    }

    public boolean isAttacking() {
        return this.getAttackTime() >= 0;
    }

    /** 瞬移动画当前刻；-1 表示没在瞬移 */
    public int getBlinkTime() {
        return this.entityData.get(DATA_BLINK_TIME);
    }

    public boolean isBlinking() {
        return this.getBlinkTime() >= 0;
    }

    /** 虚化动画当前刻（已经虚化了多久，0..PHASE_TICKS）；-1 表示没在虚化 */
    public int getPhaseTime() {
        return this.entityData.get(DATA_PHASE_TIME);
    }

    /** 技能 1 虚化无敌：虚化期间免疫玩家的攻击；被玩家打中后进入 1 秒虚化（内置冷却 2 秒） */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.phaseTicks > 0 && source.getEntity() instanceof Player) {
            return false;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide && this.phaseCooldown <= 0 && source.getEntity() instanceof Player) {
            this.startPhase();
        }
        return hurt;
    }

    /** 进入虚化：1 秒内免疫玩家攻击；表现是身上冒青色魂焰/魂尘 + 一声玻璃碎裂 */
    private void startPhase() {
        this.phaseTicks = PHASE_TICKS;
        this.phaseCooldown = PHASE_COOLDOWN;
        this.entityData.set(DATA_PHASE_TIME, 0);
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.GLASS_BREAK, this.getSoundSource(), 0.5F, 1.5F);
        if (this.level() instanceof ServerLevel server) {
            BossFx.burst(server, SOUL_DUST, this.getX(), this.getY() + 1.3, this.getZ(), 30, 0.9, 0.4);
            BossFx.ring(server, ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.3, this.getZ(), 1.0, 24, 0.03);
        }
    }

    /** 起手触碰（HoverGoal 在目标进入接触距离且冷却好了时调用，只在服务端调用）；伤害在命中刻才结算 */
    public void startAttack(Player target) {
        this.attackTarget = target;
        this.entityData.set(DATA_ATTACK_TIME, 0);
        this.attackCooldown = ATTACK_COOLDOWN;
        // 前摇提示音：紫水晶般的清响
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 0.8F, 1.3F);
    }

    /** 触碰命中：目标还活着且没退太远才结算（伤害读 ATTACK_DAMAGE 属性 = 6） */
    private void doContactHit() {
        Player t = this.attackTarget;
        this.attackTarget = null;
        if (t == null || !t.isAlive() || t.isSpectator()) {
            return;
        }
        double reach = ATTACK_RANGE + ATTACK_HIT_SLACK;
        if (this.distanceToSqr(t) > reach * reach) {
            return;
        }
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (t.hurt(this.damageSources().mobAttack(this), damage)) {
            if (this.level() instanceof ServerLevel server) {
                BossFx.burst(server, SOUL_SPARK, t.getX(), t.getY() + 1.0, t.getZ(), 22, 0.5, 0.5);
                BossFx.burst(server, ParticleTypes.SOUL_FIRE_FLAME, t.getX(), t.getY() + 1.0, t.getZ(), 10, 0.5, 0.03);
            }
            this.level().playSound(null, t.getX(), t.getY(), t.getZ(),
                    SoundEvents.SOUL_ESCAPE, this.getSoundSource(), 0.8F, 1.2F);
        }
    }

    /** 起手瞬移（HoverGoal 在目标离得远且冷却好了时调用，只在服务端调用）；缩身到位才真正瞬移 */
    public void startBlink(Player target) {
        this.blinkTarget = target;
        this.entityData.set(DATA_BLINK_TIME, 0);
        this.teleportCooldown = TELEPORT_COOLDOWN;
        // 缩身提示音
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 0.9F, 0.8F);
    }

    /** 瞬移到位：挪到目标身前一点（保留 CLOSE_ENOUGH 距离），原地和落点各放一簇青色魂焰 */
    private void doBlink() {
        Player t = this.blinkTarget;
        this.blinkTarget = null;
        if (t == null || !t.isAlive() || t.isSpectator()) {
            return;
        }
        double dx = t.getX() - this.getX();
        double dz = t.getZ() - this.getZ();
        double distH = Math.sqrt(dx * dx + dz * dz);
        if (distH < 0.01) {
            return;
        }
        double nx = t.getX() - dx / distH * CLOSE_ENOUGH;
        double nz = t.getZ() - dz / distH * CLOSE_ENOUGH;
        double ny = t.getY() + HOVER_HEIGHT;
        double ox = this.getX();
        double oy = this.getY();
        double oz = this.getZ();
        // 1.20.1 的 moveTo(x,y,z,yRot,xRot) 返回 void，直接调用即可（每刻 HoverGoal 会重新面朝目标）
        this.moveTo(nx, ny, nz, this.getYRot(), 0.0F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, ox, oy + 1.2, oz, 24, 0.5, 0.9, 0.5, 0.04);
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, nx, ny + 1.2, nz, 24, 0.5, 0.9, 0.5, 0.04);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, ox, oy + 1.2, oz, 12, 0.4, 0.8, 0.4, 0.02);
            BossFx.burst(server, SOUL_DUST, ox, oy + 1.2, oz, 24, 0.6, 0.5);
            BossFx.burst(server, SOUL_SPARK, nx, ny + 1.2, nz, 30, 0.6, 0.8);
        }
        this.level().playSound(null, nx, ny, nz, SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 0.7F, 1.3F);
    }

    /** 技能 2 死亡爆炸：半径 2 格内玩家受 4 点伤害（不破坏方块）；魂焰、魂尘四散 + 爆响 */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel server) {
            double x = this.getX();
            double y = this.getY() + 1.3;
            double z = this.getZ();
            if (!this.exploded) {
                this.exploded = true;
                for (Player p : server.getEntitiesOfClass(Player.class,
                        this.getBoundingBox().inflate(DEATH_BLAST_RADIUS),
                        pl -> pl.isAlive() && !pl.isSpectator())) {
                    if (p.distanceTo(this) <= DEATH_BLAST_RADIUS) {
                        p.hurt(this.damageSources().mobAttack(this), DEATH_BLAST_DAMAGE);
                    }
                }
            }
            // 爆炸圈：半径 2 格一圈魂焰 + 一声爆响
            BossFx.ring(server, ParticleTypes.SOUL_FIRE_FLAME, x, y, z, DEATH_BLAST_RADIUS, 36, 0.04);
            server.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            BossFx.burst(server, SOUL_DUST, x, y, z, 70, 1.2, 0.5);
            BossFx.burst(server, SOUL_SPARK, x, y, z, 30, 1.0, 1.0);
            BossFx.burst(server, ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 40, 1.0, 0.04);
            this.level().playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 0.5F, 1.0F);
            this.level().playSound(null, x, y, z, SoundEvents.SOUL_ESCAPE, this.getSoundSource(), 1.0F, 0.6F);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            // 常驻特效：青色魂尘缓缓下沉，偶尔冒一缕魂焰
            if (this.random.nextInt(3) == 0) {
                BossFx.mote(this.level(), this.random, SOUL_DUST,
                        this.getX(), this.getY() + 0.2, this.getZ(), 0.9, 2.2, 0.6, -0.15);
            }
            if (this.random.nextInt(14) == 0) {
                BossFx.mote(this.level(), this.random, ParticleTypes.SOUL_FIRE_FLAME,
                        this.getX(), this.getY() + 0.8, this.getZ(), 0.7, 1.2, 0.4, 0.01);
            }
            return;
        }
        ServerLevel server = (ServerLevel) this.level();
        // 技能 1 虚化：倒计时 + 身上持续冒青色魂焰/魂尘
        if (this.phaseCooldown > 0) {
            this.phaseCooldown--;
        }
        if (this.phaseTicks > 0) {
            this.phaseTicks--;
            if (this.phaseTicks % 2 == 0) {
                BossFx.burst(server, ParticleTypes.SOUL_FIRE_FLAME,
                        this.getX(), this.getY() + 1.2, this.getZ(), 2, 0.8, 0.02);
                BossFx.burst(server, SOUL_DUST,
                        this.getX(), this.getY() + 1.2, this.getZ(), 3, 0.9, 0.2);
            }
            this.entityData.set(DATA_PHASE_TIME, this.phaseTicks > 0 ? PHASE_TICKS - this.phaseTicks : -1);
        }
        // 触碰时间轴：前摇面具前聚魂尘，命中刻结算伤害，走完就归位
        int a = this.getAttackTime();
        if (a >= 0) {
            if (a < ATTACK_HIT_TICK && a % 2 == 0) {
                Vec3 fwd = this.getForward();
                BossFx.burst(server, SOUL_DUST,
                        this.getX() + fwd.x * 0.4, this.getY() + 2.0, this.getZ() + fwd.z * 0.4, 3, 0.4, 0.1);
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
        // 瞬移时间轴：缩身期间一圈魂尘越收越紧，缩身到位那一刻画瞬移
        int b = this.getBlinkTime();
        if (b >= 0) {
            if (b < BLINK_HIT_TICK && b % 2 == 0) {
                double radius = 1.3 * (1.0 - (double) b / BLINK_HIT_TICK) + 0.2;
                BossFx.ring(server, SOUL_DUST, this.getX(), this.getY() + 1.3, this.getZ(), radius, 12, 0.0);
            }
            if (b == BLINK_HIT_TICK) {
                this.doBlink();
            }
            if (b >= BLINK_TOTAL_TICKS) {
                this.entityData.set(DATA_BLINK_TIME, -1);
            } else {
                this.entityData.set(DATA_BLINK_TIME, b + 1);
            }
        }
    }

    /**
     * 悬浮 + 追击 + 偶尔瞬移：飞行生物不寻路，每刻直接把期望速度写进 deltaMovement，
     * 再由 LivingEntity.travel 带着碰撞移动。离目标太远时短暂瞬移到目标附近（带冷却）。
     * 触碰/瞬移前摇期间原地悬停。
     */
    public static class HoverGoal extends Goal {

        /** 索敌半径（格）：这个范围内的存活、非旁观玩家才会被追 */
        private static final double SEARCH_RANGE = 32.0;
        /** 每隔多少刻重新索敌一次 */
        private static final int RESCAN_INTERVAL = 10;

        private final TotemWraithEntity wraith;
        private double lastX, lastY, lastZ;
        private boolean lastInit;
        private Player target;

        public HoverGoal(TotemWraithEntity wraith) {
            this.wraith = wraith;
        }

        @Override
        public boolean canUse() {
            return true;   // 永远悬浮
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        /** 主动搜索最近的存活、非旁观玩家（不依赖 getTarget()，避免目标选择器不工作导致 BOSS 不动） */
        private Player findTarget() {
            if (this.target != null
                    && (!this.target.isAlive() || this.target.isSpectator()
                        || this.wraith.distanceToSqr(this.target) > SEARCH_RANGE * SEARCH_RANGE)) {
                this.target = null;
            }
            if (this.target == null && this.wraith.tickCount % RESCAN_INTERVAL == 0) {
                AABB box = this.wraith.getBoundingBox().inflate(SEARCH_RANGE);
                Player best = null;
                double bestDist = Double.MAX_VALUE;
                for (Player p : this.wraith.level().getEntitiesOfClass(Player.class, box,
                        pl -> pl.isAlive() && !pl.isSpectator())) {
                    double d = this.wraith.distanceToSqr(p);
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
            Vec3 motion = this.wraith.getDeltaMovement();
            double wantX = 0.0;
            double wantY = 0.0;
            double wantZ = 0.0;

            if (target != null) {
                double dx = target.getX() - this.wraith.getX();
                double dz = target.getZ() - this.wraith.getZ();
                double distH = Math.sqrt(dx * dx + dz * dz);
                // 触碰/瞬移前摇中：原地悬停，收招完再追
                boolean busy = this.wraith.isAttacking() || this.wraith.isBlinking();
                if (!busy && distH > CLOSE_ENOUGH) {
                    double speed = this.wraith.getSpeed();   // MOVEMENT_SPEED 属性
                    wantX = dx / distH * speed;
                    wantZ = dz / distH * speed;
                    // 防卡：想逼近却没挪窝 → 抬头往上爬
                    if (this.lastInit && this.wraith.distanceToSqr(this.lastX, this.lastY, this.lastZ) < 0.0016) {
                        wantY = 0.10;
                    }
                    this.lastInit = true;
                    this.lastX = this.wraith.getX();
                    this.lastY = this.wraith.getY();
                    this.lastZ = this.wraith.getZ();
                }

                // 垂直：悬在目标头顶上方，别高别低
                wantY = Mth.clamp((target.getY() + HOVER_HEIGHT - this.wraith.getY()) * 0.08, -0.12, 0.12);

                // 面朝目标
                float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
                float diff = Mth.wrapDegrees(yaw - this.wraith.getYRot());
                this.wraith.setYRot(this.wraith.getYRot() + diff * 0.2F);
                this.wraith.yBodyRot = this.wraith.getYRot();
                this.wraith.yHeadRot = this.wraith.getYRot();

                // 冷却递减
                if (this.wraith.attackCooldown > 0) {
                    this.wraith.attackCooldown--;
                }
                if (this.wraith.teleportCooldown > 0) {
                    this.wraith.teleportCooldown--;
                }
                if (!busy && !this.wraith.level().isClientSide) {
                    // 触碰起手：离得够近、冷却好了 → 前摇（伤害在命中刻结算）
                    if (this.wraith.attackCooldown <= 0
                            && this.wraith.distanceToSqr(target) <= ATTACK_RANGE * ATTACK_RANGE) {
                        this.wraith.startAttack(target);
                    } else if (this.wraith.teleportCooldown <= 0 && distH > TELEPORT_TRIGGER) {
                        // 瞬移起手：离得远、冷却好了 → 缩身（缩到底才瞬移）
                        this.wraith.startBlink(target);
                    }
                }
            }

            // 平滑逼近期望速度（每刻靠拢 25%），避免瞬移感
            this.wraith.setDeltaMovement(
                    Mth.lerp(0.25, motion.x, wantX),
                    Mth.lerp(0.25, motion.y, wantY),
                    Mth.lerp(0.25, motion.z, wantZ));
        }
    }
}
