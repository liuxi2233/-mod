package com.xiaojing.wheelcha.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import com.xiaojing.wheelcha.WheelchairConfig;
import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.item.WheelchairTier;

import java.util.UUID;

/**
 * 轮椅实体：继承 Horse（和矿车/马一样的骑乘体系），骑乘者控制移动，
 * 外观由 client/WheelChairRenderer 用代码画。
 */
public class WheelChairEntity extends Horse implements IEntityAdditionalSpawnData {

    // 开启飞行时最小的向上分量（水平初速在配置里：flight.launch_speed）
    private static final double GLIDE_LAUNCH_LIFT = 0.25;

    // ---------- 骑乘座位高度 ----------
    // 1.20.1 里乘客位置 = 实体 y + getPassengersRidingOffset() + 乘客自己的 getMyRidingOffset()
    // （玩家是 -0.35）。默认 getPassengersRidingOffset() = 身高×0.75，本实体高 1.0，
    // 玩家原点会落在 y=0.40。但玩家骑乘姿势是「腿前伸坐着」，屁股（髋部）在玩家原点上方 0.704 格
    // （玩家模型 12px × 0.9375 / 16），默认就会悬在座垫（模型顶面 y≈0.586）上方半格。
    // 所以这里把偏移改小，让髋部正好坐进座垫：0.23 - 0.35 + 0.704 ≈ 0.584。
    // 注意：以后若改了实体模型 JSON 里的座垫高度，这个常量要跟着改。
    private static final double SEAT_RIDING_OFFSET = 0.23;

    private UUID ownerUUID;
    /** 阶段 id。数值不存在实体上，每次用时现查，这样配置/数据包改了立刻生效 */
    private ResourceLocation tierId = WheelchairTiers.DIAMOND;
    private boolean gliding = false;

    // ---------- 阶段 ----------

    /** 当前阶段。id 认不出来时退回钻石阶段，永远不为 null */
    public WheelchairTier getTier() {
        return WheelchairTiers.getOrDefault(this.tierId.toString());
    }

    public ResourceLocation getTierId() {
        return this.tierId;
    }

    public void setTierId(ResourceLocation id) {
        this.tierId = id == null ? WheelchairTiers.DIAMOND : id;
    }

    // ---------- 阶段同步到客户端 ----------
    // 跳跃/飞行的判断和外观配色都在客户端做，而实体是在服务端创建的，
    // 所以「阶段」必须随生成包一起发过去，否则客户端永远当成钻石阶段。
    // 两个都要做：实现 IEntityAdditionalSpawnData，并且改写 getAddEntityPacket 走 Forge 的通道。

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeUtf(this.tierId.toString());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        this.tierId = new ResourceLocation(buffer.readUtf());
    }

    public WheelChairEntity(EntityType<? extends Horse> type, Level level) {
        super(type, level);
        // 放下后不乱走：清掉 Horse 自带的 AI（闲逛、看玩家等），骑乘移动不受影响
        this.goalSelector.getAvailableGoals().clear();
        this.targetSelector.getAvailableGoals().clear();
        this.setTamed(true);
    }

    // ---------- 骑乘控制 ----------
    // 原版「没鞍的马载人时不能动」（AbstractHorse.isImmobile = 有乘客 && !isSaddled），
    // 轮椅没有鞍却必须能骑，所以这里借用马的骑乘控制：对外当作「有鞍、可跳」。

    @Override
    public boolean isSaddled() {
        return true;
    }

    @Override
    public double getPassengersRidingOffset() {
        // 让玩家坐在座垫上而不是悬在椅子上方，见 SEAT_RIDING_OFFSET 的说明
        return SEAT_RIDING_OFFSET;
    }

    @Override
    public boolean canJump() {
        // 跳跃是马的遗留。轮椅里只有能飞的阶段能跳：它是飞行的起点
        return this.getTier().stats().canFly;
    }

    // ---------- 固定高度跳跃 ----------
    // 原版的马是「蓄力跳」：按住空格越久跳得越高。轮椅改成固定高度，高度由配置决定。

    @Override
    public double getCustomJump() {
        // 不用实体自己那个随机出来的属性值，直接读配置，这样每次都一样
        return WheelchairConfig.jumpStrength();
    }

    @Override
    protected void executeRidersJump(float scale, Vec3 travelVector) {
        // 忽略蓄力比例，永远按全力跳
        super.executeRidersJump(1.0F, travelVector);
    }

    @Override
    public void onPlayerJump(int jumpPower) {
        // 客户端在跳跃键「松开」那一刻调用（原版蓄力跳的时机）
        if (!this.getTier().stats().canFly) {
            return;
        }
        Player player = this.getControllingPassenger() instanceof Player p ? p : null;
        if (player == null) return;
        if (!this.onGround()) {
            this.gliding = !this.gliding;
            if (this.gliding) {
                // 鞘翅公式靠已有的水平速度维持滑翔；原地起跳几乎没有速度，不给初速就等于按了没反应。
                // 开启飞行时沿视线方向推一把，相当于自带一次小烟花加速。
                double launchSpeed = WheelchairConfig.flightLaunchSpeed();
                Vec3 motion = this.getDeltaMovement();
                Vec3 look = player.getLookAngle();
                double lookH = Math.sqrt(look.x * look.x + look.z * look.z);
                double dirX = lookH > 1.0E-4 ? look.x / lookH : 0.0;
                double dirZ = lookH > 1.0E-4 ? look.z / lookH : 0.0;
                this.setDeltaMovement(motion.x + dirX * launchSpeed,
                        Math.max(motion.y, GLIDE_LAUNCH_LIFT),
                        motion.z + dirZ * launchSpeed);
            }
            if (this.level().isClientSide) {
                player.displayClientMessage(Component.literal(this.gliding ? "飞行：开" : "飞行：关"), true);
            }
            return;
        }
        super.onPlayerJump(jumpPower);
    }

    @Override
    public void openCustomInventoryScreen(Player player) {
        // 骑乘时按 E：客户端把「开背包」命令发给服务端，这个方法在服务端被调用。
        // 开界面只能在客户端做，所以回发一条消息，让客户端打开玩家自己的背包
        //（而不是马的背包）。之前这里只写了客户端分支，服务端收到后什么都不做，
        // 所以按 E 没反应——这就是「轮椅上打不开背包」的原因。
        if (!this.level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            com.xiaojing.wheelcha.network.WheelchairNetwork.openInventory(sp);
        }
    }

    @Override
    public boolean canEatGrass() {
        // 不吃草：吃草状态同样会让它「不能动」
        return false;
    }

    // ---------- 所有者 ----------

    public void setOwnerUUID(UUID uuid) {
        this.ownerUUID = uuid;
    }

    public UUID getOwnerUUID() {
        return this.ownerUUID;
    }

    public Player getOwner() {
        if (this.ownerUUID == null) return null;
        // level() 返回 Level，需要转成 ServerLevel 才能查玩家
        if (this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            Entity entity = serverLevel.getEntity(this.ownerUUID);
            return entity instanceof Player player ? player : null;
        }
        return null;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        Entity passenger = this.getFirstPassenger();
        return passenger instanceof LivingEntity living ? living : null;
    }

    // ---------- 鞘翅式飞行（仅龙阶段）----------
    // 骑乘时的移动由「控制方」计算（玩家自己就是客户端），所以飞行写在 travel 里。
    // 操作：地面按空格 = 起跳；空中再按一次空格 = 开/关飞行；落地自动关闭。
    // 飞行中：低头俯冲加速、抬头爬升、视线转向，手拿烟花右键 = 加速（见 WheelChairEvents）。
    // 公式照搬原版鞘翅（LivingEntity.travel 的 fall-flying 分支）。

    public boolean isGliding() {
        return this.gliding;
    }

    /** 烟花加速：沿视线方向推进，强度见阶段配置（和原版鞘翅用烟花一样） */
    public void boost(Player player) {
        WheelchairTier.Stats tier = this.getTier().stats();
        if (!tier.canFly) return;
        double power = tier.boostPower;
        Vec3 motion = this.getDeltaMovement();
        Vec3 look = player.getLookAngle();
        this.setDeltaMovement(motion.add(
                look.x * power + (look.x * 1.5 * power - motion.x) * 0.5,
                look.y * power + (look.y * 1.5 * power - motion.y) * 0.5,
                look.z * power + (look.z * 1.5 * power - motion.z) * 0.5
        ));
    }

    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        if (this.onGround()) {
            this.gliding = false;
        }
    }

    @Override
    public void travel(Vec3 travelVector) {
        Player player = this.getControllingPassenger() instanceof Player p ? p : null;
        if (!this.gliding || !this.getTier().stats().canFly || player == null || !this.isControlledByLocalInstance()) {
            super.travel(travelVector);
            return;
        }

        Vec3 motion = this.getDeltaMovement();
        Vec3 look = player.getLookAngle();
        float pitch = player.getXRot() * (float) (Math.PI / 180.0);
        double lookH = Math.sqrt(look.x * look.x + look.z * look.z);
        double speedH = motion.horizontalDistance();
        // 升力：视线越水平越大；低头俯冲时升力小
        double lift = Math.cos(pitch) * Math.cos(pitch) * Math.min(1.0, look.length() / 0.4);

        // 重力：随升力减小。视线水平时只有 0.02，低头时才是完整的 0.08——鞘翅能滑翔靠的就是这一行
        // 再乘一个比例（配置 flight.gravity_scale，默认 0.5），下降更缓、飞得更远
        motion = motion.add(0.0, 0.08 * WheelchairConfig.flightGravityScale() * (-1.0 + lift * 0.75), 0.0);

        if (motion.y < 0.0 && lookH > 0.0) {
            // 下降的一部分转成沿视线方向的前进
            double d = motion.y * -0.1 * lift;
            motion = motion.add(look.x / lookH * d, d, look.z / lookH * d);
        }
        if (pitch < 0.0F && lookH > 0.0) {
            // 抬头：拿水平速度换高度
            double d1 = speedH * (-Mth.sin(pitch)) * 0.04;
            motion = motion.add(-look.x / lookH * d1, d1 * 3.2, -look.z / lookH * d1);
        }
        if (lookH > 0.0) {
            // 朝视线方向转向
            motion = motion.add((look.x / lookH * speedH - motion.x) * 0.1, 0.0,
                    (look.z / lookH * speedH - motion.z) * 0.1);
        }
        // 持续前进推力：原版鞘翅平飞只有约 10 格/秒，太慢。
        // 每刻沿视线水平方向加速，水平速度到上限为止（配置 flight.thrust / flight.max_speed）。
        double maxSpeed = WheelchairConfig.flightMaxSpeed();
        if (lookH > 0.0 && speedH < maxSpeed) {
            double thrust = Math.min(WheelchairConfig.flightThrust(), maxSpeed - speedH);
            motion = motion.add(look.x / lookH * thrust, 0.0, look.z / lookH * thrust);
        }
        motion = motion.multiply(0.99, 0.98, 0.99);

        this.setDeltaMovement(motion);
        this.move(MoverType.SELF, motion);
        // 机头朝向骑乘者的视线
        float yaw = player.getYRot();
        this.setRot(yaw, this.getXRot() * 0.5F);
        this.yRotO = yaw;
        this.xRotO = this.getXRot();
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
        this.fallDistance = 0.0F;
    }

    @Override
    public boolean isPushable() {
        // 轮椅不推人，避免把骑乘者顶开
        return false;
    }

    // ---------- 存档 ----------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.ownerUUID != null) {
            tag.putString("OwnerUUID", this.ownerUUID.toString());
        }
        tag.putBoolean("Gliding", this.gliding);
        tag.putString("Tier", this.tierId.toString());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("OwnerUUID")) {
            this.ownerUUID = UUID.fromString(tag.getString("OwnerUUID"));
        }
        this.gliding = tag.getBoolean("Gliding");
        if (tag.contains("Tier")) {
            this.tierId = new ResourceLocation(tag.getString("Tier"));
        }
    }

    // ---------- 其他 ----------

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        // 右键地上的轮椅 = 坐上去。绕开 Horse 的逻辑（潜行右键会开马的背包界面、喂食等）
        if (!this.isVehicle()) {
            this.doPlayerRide(player);
            return net.minecraft.world.InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        // 轮椅本身无敌：环境伤害、爆炸、摔落等都打不掉它。
        // 例外：像船一样，玩家打一下没人坐的轮椅就收回成物品。
        if (!this.level().isClientSide && !this.isVehicle()
                && source.getEntity() instanceof Player && !this.isInvulnerableTo(source)) {
            this.spawnAtLocation(WheelchairTiers.itemFor(this.getTier()));
            this.discard();
        }
        return false;
    }
}
