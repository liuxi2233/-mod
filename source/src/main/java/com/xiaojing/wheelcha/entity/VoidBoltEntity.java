package com.xiaojing.wheelcha.entity;

import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.damage.WheelchaDamageTypes;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.Holder;

/**
 * 虚空晶弹（void_bolt）：坠月龙嗣发射的紫色晶弹，造成无视护甲的真伤。
 * 不注册物品，纯实体；渲染见 client/VoidBoltRenderer（图元系统画个小发光晶球）。
 * <p>
 * 特效（虚空紫主题）：飞行时每刻拖一颗紫色微尘、隔刻一颗传送门粒子；命中实体或方块时
 * 紫色火花/微尘 + 传送门粒子 + 龙息爆发，伴随玻璃碎裂声。
 */
public class VoidBoltEntity extends ThrowableItemProjectile {

    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(VoidBoltEntity.class, EntityDataSerializers.INT);

    /** 轨迹/命中用的主题色粉尘（与坠月龙嗣的虚空紫 0x9E4DD9 一致） */
    private static final ParticleOptions BOLT_DUST = BossFx.dust(0.62F, 0.30F, 0.85F, 1.2F);
    private static final ParticleOptions BOLT_SPARK = BossFx.dust(0.80F, 0.47F, 1.0F, 1.0F);

    public VoidBoltEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public VoidBoltEntity(Level level, LivingEntity owner) {
        super(WheelchaMod.VOID_BOLT.get(), level);
        this.setOwner(owner);
        this.entityData.set(DATA_OWNER_ID, owner.getId());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_OWNER_ID, -1);
    }

    @Override
    protected Item getDefaultItem() {
        return null;   // 不需要物品渲染，纯实体
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            // 轨迹：每刻拖一颗紫色微尘，隔刻一颗传送门粒子
            this.level().addParticle(BOLT_DUST, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(ParticleTypes.PORTAL, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            }
            // 超时消失
            if (this.tickCount > 60) {
                this.discard();
            }
        }
    }

    /** 命中特效：紫色火花/微尘 + 传送门粒子 + 龙息爆发 + 玻璃碎裂声（服务端发，范围内玩家都能看到） */
    private void impactFx() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        BossFx.burst(server, BOLT_SPARK, x, y, z, 20, 0.4, 0.6);
        BossFx.burst(server, BOLT_DUST, x, y, z, 14, 0.5, 0.3);
        BossFx.burst(server, ParticleTypes.PORTAL, x, y, z, 10, 0.4, 0.1);
        BossFx.burst(server, ParticleTypes.DRAGON_BREATH, x, y, z, 6, 0.3, 0.03);
        this.level().playSound(null, x, y, z, SoundEvents.GLASS_BREAK, this.getSoundSource(), 0.6F, 1.4F);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!this.level().isClientSide) {
            var target = result.getEntity();
            if (target instanceof LivingEntity living) {
                // 无视护甲真伤：用 TRUE_DAMAGE 伤害类型（data/wheelcha/damage_type/true_damage.json）
                float damage = 4.0F;
                Holder<DamageType> type = this.level().registryAccess()
                        .registryOrThrow(Registries.DAMAGE_TYPE)
                        .getHolderOrThrow(WheelchaDamageTypes.TRUE_DAMAGE);
                DamageSource source = new DamageSource(type, this);
                living.hurt(source, damage);
            }
            // 命中粒子 + 音效
            this.impactFx();
            this.discard();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide) {
            // 砸到方块上：同样爆一下（实体命中已经在 onHitEntity 里处理过）
            if (!(result instanceof EntityHitResult)) {
                this.impactFx();
            }
            this.discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("OwnerID", this.entityData.get(DATA_OWNER_ID));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_OWNER_ID, tag.getInt("OwnerID"));
    }
}