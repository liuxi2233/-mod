package com.xiaojing.wheelcha.entity;

import com.xiaojing.wheelcha.WheelchaMod;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 铸魂铁匠（soulforge_overseer）：下界的悬浮黑金锻造 Construct，熔岩橙发光，敌对小BOSS
 * （见 设计-BOSS与生物.md ②「铸魂铁匠 · 灰烬监工」）。
 * <p>
 * 不落地、不走路：{@link HoverGoal} 让它悬在目标上方/身前，朝最近玩家漂移，近身接触伤害（~10）。
 * 必掉铸魂金核（掉落表 data/wheelcha/loot_tables/entities/soulforge_overseer.json），
 * 铸魂金核是下界合金轮椅锻造的核心材料；下界生成见 data/wheelcha/forge/biome_modifier/。
 * <p>
 * 技能（方案 B：保持悬浮）：
 * <ol>
 *   <li>铸锤下砸：水平 4 格内起手举锤（{@link #SLAM_WINDUP_TICK} 刻）→ 落锤命中（{@link #SLAM_HIT_TICK} 刻）：
 *       半径 3 格 AOE 8 点伤害 + 点燃 3 秒，砸点留下 3 秒火焰区域（每 20 刻 2 点火焰伤害）；冷却 4 秒；</li>
 *   <li>熔火灼烧：砸锤命中时目标着火 3 秒（见 {@link #doSlamImpact()}）；</li>
 *   <li>半血召唤：血量首次跌破 50% 时在身边召唤 2 只烈焰人帮工（只触发一次）。</li>
 * </ol>
 * 砸锤动画：{@link #getSlamTime()} 通过实体数据同步给客户端，渲染器按 {@link #getSlamAngleDeg(float)}
 * 把模型里的 {@code anvil_maul} 组绕握柄枢轴旋转。
 */
public class SoulforgeOverseerEntity extends Monster {

    /** 悬浮在目标头顶上方多少格 */
    private static final double HOVER_HEIGHT = 1.4;
    /** 水平方向离目标多近就不再逼近（格），免得一直顶在脸上 */
    private static final double CLOSE_ENOUGH = 1.8;
    /** 接触伤害半径（格）与冷却（刻）：~1 秒一锤 */
    private static final double ATTACK_RANGE = 2.9;
    private static final int ATTACK_COOLDOWN = 20;

    // ---------- 技能 1：铸锤下砸 AOE ----------
    /** 水平距离小于这个值就起手砸锤（格） */
    private static final double SLAM_TRIGGER_RANGE = 4.0;
    /** AOE 半径（格） */
    private static final double SLAM_RADIUS = 3.0;
    /** AOE 伤害（点） */
    private static final float SLAM_DAMAGE = 8.0F;
    /** 砸锤冷却（刻）：4 秒 */
    private static final int SLAM_COOLDOWN = 80;
    /** 熔火灼烧：命中后点燃秒数 */
    private static final int SLAM_BURN_SECONDS = 3;

    /** 砸锤动画时间轴（刻）：0~WINDUP 举锤，WINDUP~HIT 落锤，HIT 刻命中，HIT~TOTAL 收招 */
    public static final int SLAM_WINDUP_TICK = 8;
    public static final int SLAM_HIT_TICK = 10;
    public static final int SLAM_TOTAL_TICKS = 24;
    /** 举锤到位角度（度，绕 X 轴，正 = 锤顶往后倒） */
    private static final float SLAM_RAISE_DEG = 55.0F;
    /** 落锤角度（度，负 = 锤顶往身前砸下） */
    private static final float SLAM_STRIKE_DEG = -70.0F;
    /** 砸地后的回弹角度（度） */
    private static final float SLAM_REBOUND_DEG = -62.0F;

    // ---------- 近战（锤柄推击）：前摇 → 命中 → 收招 ----------
    /** 起手后第 ATTACK_HIT_TICK 刻结算伤害，ATTACK_TOTAL_TICKS 刻收招结束 */
    public static final int ATTACK_HIT_TICK = 6;
    public static final int ATTACK_TOTAL_TICKS = 14;
    /** 命中时目标可以多退这么远（格）仍然吃到伤害：给玩家一点容错 */
    private static final double ATTACK_HIT_SLACK = 0.6;

    // ---------- 特效：熔岩橙主题（与渲染器 ACCENT_COLOR 0xFF7A1A 一致） ----------
    /** 余烬：身体周围常驻往上飘的橙色火星 */
    private static final ParticleOptions EMBER = BossFx.dust(1.0F, 0.48F, 0.10F, 1.4F);
    /** 亮橙火花：蓄力、命中、召唤时用 */
    private static final ParticleOptions SPARK = BossFx.dust(1.0F, 0.82F, 0.35F, 1.0F);

    // ---------- 火焰区域 ----------
    /** 火焰区域半径（格） */
    private static final double FIRE_ZONE_RADIUS = 2.0;
    /** 火焰区域持续（刻）：3 秒 */
    private static final int FIRE_ZONE_TICKS = 60;
    /** 火焰区域每秒伤害（点） */
    private static final float FIRE_ZONE_DAMAGE = 2.0F;

    /** 砸锤动画时间（同步给客户端渲染器）：-1 = 空闲，0..SLAM_TOTAL_TICKS = 当前刻 */
    private static final EntityDataAccessor<Integer> DATA_SLAM_TIME =
            SynchedEntityData.defineId(SoulforgeOverseerEntity.class, EntityDataSerializers.INT);
    /** 近战动画时间（同步给客户端渲染器）：-1 = 空闲，0..ATTACK_TOTAL_TICKS = 当前刻 */
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TIME =
            SynchedEntityData.defineId(SoulforgeOverseerEntity.class, EntityDataSerializers.INT);

    private int attackCooldown;
    private int slamCooldown;
    /** 起手近战时锁定的目标（只在服务端用），命中刻结算时校验距离 */
    private Player attackTarget;
    /** 半血召唤只触发一次（写入 NBT，区块重载后不会重复召唤） */
    private boolean summoned;
    /** 砸点留下的火焰区域（只在服务端用） */
    private final List<FireZone> fireZones = new ArrayList<>();

    public SoulforgeOverseerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // 悬浮 Construct：不吃重力，高度完全交给 HoverGoal
        this.setNoGravity(true);
        // BOSS 不被正常机制 despawn（找到了就该一直在）
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_SLAM_TIME, -1);
        this.entityData.define(DATA_ATTACK_TIME, -1);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("BlazeSummoned", this.summoned);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.summoned = tag.getBoolean("BlazeSummoned");
    }

    /** 掉落表：必掉铸魂金核 ×1 + 下界合金碎片 ×1~2 + 火焰弹 ×2~4（Mob.getLootTable 没自定义表时回退到这里） */
    @Override
    protected ResourceLocation getDefaultLootTable() {
        return new ResourceLocation(WheelchaMod.MODID, "entities/soulforge_overseer");
    }

    @Override
    protected void registerGoals() {
        // 只保留悬浮追击 + 仇恨/索敌，不要原版怪物的游荡等 AI
        this.goalSelector.addGoal(0, new HoverGoal(this));
        this.targetSelector.addGoal(0, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ==================== 砸锤动画状态 ====================

    /** 砸锤动画当前刻；-1 表示没在砸锤 */
    public int getSlamTime() {
        return this.entityData.get(DATA_SLAM_TIME);
    }

    public boolean isSlamming() {
        return this.getSlamTime() >= 0;
    }

    /** 起手举锤（HoverGoal 在目标进入 4 格且冷却好了时调用，只在服务端调用） */
    public void startSlam() {
        this.entityData.set(DATA_SLAM_TIME, 0);
        this.slamCooldown = SLAM_COOLDOWN;
        // 前摇提示音：低沉号角，给玩家 0.5 秒反应时间躲开
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.EVOKER_PREPARE_ATTACK, this.getSoundSource(), 1.0F, 0.7F);
    }

    /** 近战动画当前刻；-1 表示没在出手 */
    public int getAttackTime() {
        return this.entityData.get(DATA_ATTACK_TIME);
    }

    public boolean isAttacking() {
        return this.getAttackTime() >= 0;
    }

    /** 起手近战（HoverGoal 在目标进入接触距离且冷却好了时调用，只在服务端调用）；伤害在命中刻才结算 */
    public void startAttack(Player target) {
        this.attackTarget = target;
        this.entityData.set(DATA_ATTACK_TIME, 0);
        this.attackCooldown = ATTACK_COOLDOWN;
        // 前摇提示音：金属挥击声
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.IRON_GOLEM_ATTACK, this.getSoundSource(), 0.7F, 0.7F);
    }

    /** 近战命中：目标还活着且没退太远才结算（伤害读 ATTACK_DAMAGE 属性） */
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
                BossFx.burst(server, SPARK, t.getX(), t.getY() + 1.0, t.getZ(), 18, 0.5, 0.6);
                BossFx.burst(server, EMBER, t.getX(), t.getY() + 1.0, t.getZ(), 10, 0.6, 0.3);
            }
            this.level().playSound(null, t.getX(), t.getY(), t.getZ(),
                    SoundEvents.ANVIL_HIT, this.getSoundSource(), 1.0F, 0.9F);
        }
    }

    /**
     * 锤头位置换算到世界坐标（模型空间 x≈0.94、y≈2.45、z≈-0.75），给蓄力/出手特效定位用。
     * 模型 +X → 世界 (-cos, 0, -sin)；模型 -Z（车头）→ 世界 (-sin, 0, cos)。
     */
    private Vec3 hammerHeadPos() {
        float yr = this.getYRot() * ((float) Math.PI / 180.0F);
        double mx = -Mth.cos(yr) * 0.94 - Mth.sin(yr) * 0.75;
        double mz = -Mth.sin(yr) * 0.94 + Mth.cos(yr) * 0.75;
        return new Vec3(this.getX() + mx, this.getY() + 2.45, this.getZ() + mz);
    }

    /**
     * 砸锤动画当前角度（度，绕 X 轴，正 = 锤顶往后倒/举锤，负 = 锤顶往前砸下）；没在砸锤返回 0。
     * 客户端渲染器每帧调用，partialTick 用来帧间插值。角度曲线：
     * 0→+55（举锤，先快后慢）→ 8 刻起加速下落 → 10 刻 -70（命中）→ 回弹到 -62（14 刻）→ 24 刻归 0。
     */
    public float getSlamAngleDeg(float partialTick) {
        int t = this.getSlamTime();
        if (t < 0) {
            return 0.0F;
        }
        float ft = Math.min(t + partialTick, (float) SLAM_TOTAL_TICKS);
        if (ft <= SLAM_WINDUP_TICK) {
            float p = ft / SLAM_WINDUP_TICK;
            return SLAM_RAISE_DEG * (1.0F - (1.0F - p) * (1.0F - p));
        }
        if (ft <= SLAM_HIT_TICK) {
            float p = (ft - SLAM_WINDUP_TICK) / (float) (SLAM_HIT_TICK - SLAM_WINDUP_TICK);
            return SLAM_RAISE_DEG + (SLAM_STRIKE_DEG - SLAM_RAISE_DEG) * p * p;
        }
        if (ft <= SLAM_HIT_TICK + 4) {
            float p = (ft - SLAM_HIT_TICK) / 4.0F;
            return SLAM_STRIKE_DEG + (SLAM_REBOUND_DEG - SLAM_STRIKE_DEG) * p;
        }
        float p = (ft - (SLAM_HIT_TICK + 4)) / (float) (SLAM_TOTAL_TICKS - (SLAM_HIT_TICK + 4));
        float ease = 0.5F - 0.5F * (float) Math.cos(Math.PI * p);
        return SLAM_REBOUND_DEG * (1.0F - ease);
    }

    // ==================== tick：推进技能 ====================

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            // 常驻特效：熔炉余烬（橙色火星）不断往上飘，偶尔冒一小簇火苗
            if (this.random.nextInt(3) == 0) {
                BossFx.mote(this.level(), this.random, EMBER,
                        this.getX(), this.getY() + 0.4, this.getZ(), 0.8, 1.9, 0.6, 0.3);
            }
            if (this.random.nextInt(12) == 0) {
                BossFx.mote(this.level(), this.random, ParticleTypes.FLAME,
                        this.getX(), this.getY() + 0.3, this.getZ(), 0.6, 1.2, 0.5, 0.02);
            }
            return;
        }
        ServerLevel server = (ServerLevel) this.level();
        if (this.slamCooldown > 0) {
            this.slamCooldown--;
        }
        // 砸锤时间轴：命中刻结算 AOE，走完就归位；举锤期间锤头聚火花
        int t = this.getSlamTime();
        if (t >= 0) {
            if (t < SLAM_HIT_TICK && t % 2 == 0) {
                Vec3 h = this.hammerHeadPos();
                BossFx.burst(server, SPARK, h.x, h.y, h.z, 4, 0.6, 0.1);
            }
            if (t == SLAM_HIT_TICK) {
                this.doSlamImpact();
            }
            if (t >= SLAM_TOTAL_TICKS) {
                this.entityData.set(DATA_SLAM_TIME, -1);
            } else {
                this.entityData.set(DATA_SLAM_TIME, t + 1);
            }
        }
        // 近战时间轴：命中刻结算伤害，走完就归位；前摇期间锤头聚余烬
        int a = this.getAttackTime();
        if (a >= 0) {
            if (a < ATTACK_HIT_TICK && a % 2 == 0) {
                Vec3 h = this.hammerHeadPos();
                BossFx.burst(server, EMBER, h.x, h.y, h.z, 3, 0.5, 0.1);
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
        this.tickSummon();
        this.tickFireZones();
    }

    /** 落锤命中：半径 3 格 AOE 8 点伤害 + 点燃 3 秒；砸点留火焰区域；粒子 + 音效 */
    private void doSlamImpact() {
        Level level = this.level();
        AABB box = this.getBoundingBox().inflate(SLAM_RADIUS, 3.0, SLAM_RADIUS);
        for (Player p : level.getEntitiesOfClass(Player.class, box, pl -> pl.isAlive() && !pl.isSpectator())) {
            double dx = p.getX() - this.getX();
            double dz = p.getZ() - this.getZ();
            if (dx * dx + dz * dz > SLAM_RADIUS * SLAM_RADIUS || Math.abs(p.getY() - this.getY()) > 3.0) {
                continue;
            }
            if (p.hurt(this.damageSources().mobAttack(this), SLAM_DAMAGE)) {
                // 技能 2 熔火灼烧：命中附带着火 3 秒（身上窜起火苗 + 橙色余烬）
                p.setSecondsOnFire(SLAM_BURN_SECONDS);
                if (level instanceof ServerLevel server) {
                    BossFx.burst(server, ParticleTypes.FLAME, p.getX(), p.getY() + 0.9, p.getZ(), 14, 0.5, 0.04);
                    BossFx.burst(server, EMBER, p.getX(), p.getY() + 0.9, p.getZ(), 10, 0.5, 0.3);
                }
            }
        }
        // 技能 1 附加：砸点留 3 秒火焰区域（每 20 刻回 2 点伤害，见 tickFireZones）
        this.fireZones.add(new FireZone(this.getX(), this.getY(), this.getZ()));

        if (level instanceof ServerLevel server) {
            // 冲击环：半径 3 格一圈火焰 + 一圈橙色余烬
            for (int i = 0; i < 48; i++) {
                double a = i / 48.0 * Math.PI * 2.0;
                server.sendParticles(ParticleTypes.FLAME,
                        this.getX() + Math.cos(a) * SLAM_RADIUS, this.getY() - 0.6, this.getZ() + Math.sin(a) * SLAM_RADIUS,
                        1, 0.0, 0.08, 0.0, 0.02);
            }
            BossFx.ring(server, EMBER, this.getX(), this.getY() - 0.5, this.getZ(), SLAM_RADIUS, 40, 0.2);
            BossFx.burst(server, SPARK, this.getX(), this.getY() - 0.5, this.getZ(), 30, 2.2, 0.6);
            server.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() - 0.8, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            server.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() - 0.6, this.getZ(), 24, 1.8, 0.2, 1.8, 0.6);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() - 0.4, this.getZ(), 16, 1.6, 0.3, 1.6, 0.02);
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 1.4F, 0.6F);
        level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 1.0F, 0.7F);
    }

    /** 技能 3：血量首次跌破 50% 时，在身边召唤 2 只烈焰人帮工（只触发一次，已写入 NBT） */
    private void tickSummon() {
        if (this.summoned || !this.isAlive() || this.getHealth() > this.getMaxHealth() * 0.5F) {
            return;
        }
        this.summoned = true;
        Level level = this.level();
        for (int i = 0; i < 2; i++) {
            Blaze blaze = new Blaze(EntityType.BLAZE, level);
            double angle = Math.PI * i + 0.6;
            double bx = this.getX() + Math.cos(angle) * 2.0;
            double bz = this.getZ() + Math.sin(angle) * 2.0;
            blaze.moveTo(bx, this.getY() - 0.6, bz, this.getYRot(), 0.0F);
            if (this.getTarget() instanceof Player p && p.isAlive()) {
                blaze.setTarget(p);
            }
            blaze.setPersistenceRequired();
            level.addFreshEntity(blaze);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.LARGE_SMOKE, bx, blaze.getY() + 1.0, bz, 20, 0.4, 0.6, 0.4, 0.02);
                server.sendParticles(ParticleTypes.FLAME, bx, blaze.getY() + 1.0, bz, 16, 0.4, 0.6, 0.4, 0.05);
                BossFx.burst(server, EMBER, bx, blaze.getY() + 1.0, bz, 16, 0.6, 0.5);
            }
        }
        // 召唤圈：身边一圈橙色余烬 + 炉心火花四溅
        if (level instanceof ServerLevel server) {
            BossFx.ring(server, EMBER, this.getX(), this.getY() + 0.6, this.getZ(), 2.2, 44, 0.3);
            BossFx.burst(server, SPARK, this.getX(), this.getY() + 1.4, this.getZ(), 30, 1.2, 0.8);
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.0F, 0.6F);
    }

    /** 死亡：熔炉炸开——余烬和火花四溅 + 熔岩飞溅 + 一声爆响 */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel server) {
            double x = this.getX();
            double y = this.getY() + 1.3;
            double z = this.getZ();
            BossFx.burst(server, EMBER, x, y, z, 80, 1.6, 0.8);
            BossFx.burst(server, SPARK, x, y, z, 40, 1.2, 1.2);
            BossFx.burst(server, ParticleTypes.LAVA, x, y, z, 30, 1.0, 0.5);
            server.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            this.level().playSound(null, x, y, z, SoundEvents.BLAZE_DEATH, this.getSoundSource(), 1.2F, 0.7F);
        }
    }

    /** 火焰区域：每 2 刻撒几颗火焰粒子；每秒（20 刻）对圈内玩家造成 2 点火焰伤害，3 秒后消失 */
    private void tickFireZones() {
        if (this.fireZones.isEmpty()) {
            return;
        }
        Level level = this.level();
        Iterator<FireZone> it = this.fireZones.iterator();
        while (it.hasNext()) {
            FireZone z = it.next();
            if (level instanceof ServerLevel server && z.ticksLeft % 2 == 0) {
                for (int i = 0; i < 6; i++) {
                    double a = this.random.nextDouble() * Math.PI * 2.0;
                    double r = Math.sqrt(this.random.nextDouble()) * FIRE_ZONE_RADIUS;
                    server.sendParticles(ParticleTypes.FLAME,
                            z.x + Math.cos(a) * r, z.y - 0.5, z.z + Math.sin(a) * r,
                            1, 0.0, 0.04, 0.0, 0.01);
                }
                // 主题色：火圈里夹着橙色余烬
                for (int i = 0; i < 3; i++) {
                    double a = this.random.nextDouble() * Math.PI * 2.0;
                    double r = Math.sqrt(this.random.nextDouble()) * FIRE_ZONE_RADIUS;
                    server.sendParticles(EMBER,
                            z.x + Math.cos(a) * r, z.y - 0.4, z.z + Math.sin(a) * r,
                            1, 0.0, 0.06, 0.0, 0.2);
                }
            }
            if ((FIRE_ZONE_TICKS - z.ticksLeft) % 20 == 0) {
                AABB box = new AABB(z.x - FIRE_ZONE_RADIUS, z.y - 3.0, z.z - FIRE_ZONE_RADIUS,
                        z.x + FIRE_ZONE_RADIUS, z.y + 3.0, z.z + FIRE_ZONE_RADIUS);
                for (Player p : level.getEntitiesOfClass(Player.class, box, pl -> pl.isAlive() && !pl.isSpectator())) {
                    double dx = p.getX() - z.x;
                    double dz = p.getZ() - z.z;
                    if (dx * dx + dz * dz <= FIRE_ZONE_RADIUS * FIRE_ZONE_RADIUS) {
                        p.hurt(this.damageSources().onFire(), FIRE_ZONE_DAMAGE);
                    }
                }
            }
            if (--z.ticksLeft <= 0) {
                it.remove();
            }
        }
    }

    /** 砸点火焰区域：位置 + 剩余刻数（只在服务端维护） */
    private static final class FireZone {
        final double x, y, z;
        int ticksLeft = FIRE_ZONE_TICKS;

        FireZone(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /**
     * 悬浮 + 追击：飞行生物不寻路，每刻直接把期望速度写进 deltaMovement，
     * 再由 LivingEntity.travel 带着碰撞移动。没有目标时保持当前高度悬着。
     * 目标进入水平 4 格且砸锤冷却好了 → 原地悬停起手砸锤（见 {@link SoulforgeOverseerEntity#startSlam()}）。
     */
    public static class HoverGoal extends Goal {

        /** 索敌半径（格）：主动搜索这个范围内的存活、非旁观玩家 */
        private static final double SEARCH_RANGE = 32.0;
        /** 每隔多少刻重新索敌一次 */
        private static final int RESCAN_INTERVAL = 10;

        private final SoulforgeOverseerEntity boss;
        private double lastX, lastY, lastZ;
        private boolean lastInit;
        private Player target;

        public HoverGoal(SoulforgeOverseerEntity boss) {
            this.boss = boss;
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
                        || this.boss.distanceToSqr(this.target) > SEARCH_RANGE * SEARCH_RANGE)) {
                this.target = null;
            }
            if (this.target == null && this.boss.tickCount % RESCAN_INTERVAL == 0) {
                AABB box = this.boss.getBoundingBox().inflate(SEARCH_RANGE);
                Player best = null;
                double bestDist = Double.MAX_VALUE;
                for (Player p : this.boss.level().getEntitiesOfClass(Player.class, box,
                        pl -> pl.isAlive() && !pl.isSpectator())) {
                    double d = this.boss.distanceToSqr(p);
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
            Vec3 motion = this.boss.getDeltaMovement();
            double wantX = 0.0;
            double wantY = 0.0;
            double wantZ = 0.0;

            if (target != null) {
                double dx = target.getX() - this.boss.getX();
                double dz = target.getZ() - this.boss.getZ();
                double distH = Math.sqrt(dx * dx + dz * dz);
                // 正在举锤/砸锤或出手近战：悬停原地不追，收招完再追
                boolean slamming = this.boss.isSlamming();
                boolean attacking = this.boss.isAttacking();
                if (!slamming && !attacking && distH > CLOSE_ENOUGH) {
                    double speed = this.boss.getSpeed();   // MOVEMENT_SPEED 属性
                    wantX = dx / distH * speed;
                    wantZ = dz / distH * speed;
                    // 防卡：想逼近却没挪窝（被下界合金块挡住）→ 抬头往上爬
                    if (this.lastInit && this.boss.distanceToSqr(this.lastX, this.lastY, this.lastZ) < 0.0016) {
                        wantY = 0.10;
                    }
                    this.lastInit = true;
                    this.lastX = this.boss.getX();
                    this.lastY = this.boss.getY();
                    this.lastZ = this.boss.getZ();
                }
                // 垂直：悬在目标头顶上方，别高别低
                wantY = Mth.clamp((target.getY() + HOVER_HEIGHT - this.boss.getY()) * 0.08, -0.12, 0.12);

                // 面朝目标（yRot 平滑转过去；渲染器按 yRot 插值朝向）
                float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
                float diff = Mth.wrapDegrees(yaw - this.boss.getYRot());
                this.boss.setYRot(this.boss.getYRot() + diff * 0.2F);
                this.boss.yBodyRot = this.boss.getYRot();
                this.boss.yHeadRot = this.boss.getYRot();

                // 技能 1 起手：水平 4 格内、高度差 3 格内、冷却好了 → 举锤
                if (!slamming && !attacking && this.boss.slamCooldown <= 0
                        && distH <= SLAM_TRIGGER_RANGE
                        && Math.abs(target.getY() - this.boss.getY()) <= 3.0) {
                    this.boss.startSlam();
                    slamming = true;
                }

                // 近战起手：离得够近且冷却好了 → 前摇（伤害在命中刻结算，见 doContactHit）
                // 举锤/砸锤期间不撞，免得和 AOE 叠伤害
                if (this.boss.attackCooldown > 0) {
                    this.boss.attackCooldown--;
                }
                if (!slamming && !attacking && this.boss.attackCooldown <= 0
                        && this.boss.distanceToSqr(target) <= ATTACK_RANGE * ATTACK_RANGE) {
                    this.boss.startAttack(target);
                }
            }

            // 平滑逼近期望速度（每刻靠拢 25%），避免瞬移感
            this.boss.setDeltaMovement(
                    Mth.lerp(0.25, motion.x, wantX),
                    Mth.lerp(0.25, motion.y, wantY),
                    Mth.lerp(0.25, motion.z, wantZ));
        }
    }
}
