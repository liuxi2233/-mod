package com.xiaojing.wheelcha.handler;

import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.damage.WheelchaDamageTypes;
import com.xiaojing.wheelcha.WheelchairConfig;
import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.compat.WheelchairCurios;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelChairItem;
import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = WheelchaMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class WheelChairEvents {

    private static final UUID ATTACK_SPEED_ID = UUID.fromString("a3a4e5f6-1b2c-3d4e-5f6a-7b8c9d0e1f2a");

    private static boolean isOnWheelchair(Player player) {
        return player.getVehicle() instanceof WheelChairEntity;
    }

    private static DamageSource trueDamageSource(LivingEntity target, Player attacker) {
        Holder<DamageType> type = target.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(WheelchaDamageTypes.TRUE_DAMAGE);
        return new DamageSource(type, attacker);
    }

    // ==================== 骑乘减伤（按阶段，不再是完全无敌） ====================
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!(player.getVehicle() instanceof WheelChairEntity chair)) return;
        float reduction = chair.getTier().stats().rideDamageReduction;
        event.setAmount(event.getAmount() * (1.0f - reduction));
    }

    // ==================== 不死庇护：轮椅在背包里时挡下一次致命伤害 ====================
    // 配方里的不死图腾就体现在这里。骑乘时本来就免伤，这个补的是下车后的空档。
    // 和原版图腾一样挡不住 /kill、虚空；冷却随阶段缩短。

    private static final Map<UUID, Long> TOTEM_READY_AT = new HashMap<>();

    /** 背包（含副手）里阶段最高的那把轮椅，没有则 null */
    private static WheelchairTier bestWheelchairInInventory(Player player) {
        WheelchairTier best = null;
        for (ItemStack stack : player.getInventory().offhand) {
            best = better(best, stack);
        }
        for (ItemStack stack : player.getInventory().items) {
            best = better(best, stack);
        }
        return best;
    }

    private static WheelchairTier better(WheelchairTier best, ItemStack stack) {
        if (stack.getItem() instanceof WheelChairItem item) {
            return WheelchairTiers.better(best, item.getTier());
        }
        return best;
    }

    /**
     * 攻击加成按哪个阶段算：骑着轮椅用轮椅的阶段；否则用饰品栏里戴着的（可在配置里关掉）；
     * 都没有则 null。
     */
    private static WheelchairTier bonusTier(Player player) {
        if (player.getVehicle() instanceof WheelChairEntity chair) return chair.getTier();
        return WheelchairConfig.curioGivesAttackBonus() ? WheelchairCurios.wornTier(player) : null;
    }

    /** 背包、副手、饰品栏里阶段最高的那把轮椅，没有则 null */
    private static WheelchairTier bestWheelchair(Player player) {
        return WheelchairTiers.better(bestWheelchairInInventory(player), WheelchairCurios.wornTier(player));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!WheelchairConfig.totemProtectionEnabled()) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        WheelchairTier tier = bestWheelchair(player);
        if (tier == null) return;

        long now = player.serverLevel().getGameTime();
        Long readyAt = TOTEM_READY_AT.get(player.getUUID());
        if (readyAt != null && now < readyAt) return;
        TOTEM_READY_AT.put(player.getUUID(), now + tier.stats().totemCooldownSeconds * 20L);

        // 和原版图腾一致：保住 1 点生命、清掉所有效果、再给生命恢复 II + 伤害吸收 II
        event.setCanceled(true);
        player.setHealth(1.0F);
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
        player.level().broadcastEntityEvent(player, (byte) 35);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.0f);
        // 原版「用了图腾」的进度判定和统计，这样屏幕右上角会有图腾使用的提示
        CriteriaTriggers.USED_TOTEM.trigger(player, new ItemStack(Items.TOTEM_OF_UNDYING));
        player.awardStat(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING));
    }

    // ==================== 伤害按阶段加成，并整体变真实伤害 + 按比例附加真伤 ====================
    // 骑着轮椅、或把它戴在饰品栏里，都生效
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        WheelchairTier tier = bonusTier(player);
        if (tier == null) return;
        // 自己打出的真伤会再次走进这里，必须放行，否则无限递归
        if (event.getSource().is(WheelchaDamageTypes.TRUE_DAMAGE)) return;
        LivingEntity target = event.getEntity();
        if (target.isRemoved() || target.isDeadOrDying()) return;

        WheelchairTier.Stats stats = tier.stats();
        float amount = event.getAmount() * stats.damageMultiplier + target.getMaxHealth() * stats.percentDamage;
        if (WheelchairConfig.damageIsTrueDamage()) {
            // 取消原本这一击（护甲/抗性不再生效），换成一笔真实伤害
            event.setCanceled(true);
            target.hurt(trueDamageSource(target, player), amount);
        } else {
            // 配置关掉真实伤害时：只改数值，照常吃护甲和抗性
            event.setAmount(amount);
        }
    }

    // ==================== 烟花加速（飞行中手拿烟花右键） ====================
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getItemStack().getItem() instanceof FireworkRocketItem)) return;
        if (!(event.getEntity().getVehicle() instanceof WheelChairEntity chair)) return;
        if (!chair.isGliding()) return;

        chair.boost(event.getEntity());
        if (!event.getEntity().isCreative()) {
            event.getItemStack().shrink(1);
        }
        // 取消原版行为（朝天上放一发烟花）
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }

    // ==================== 传送跟随 ====================
    // 小地图等 mod 传送只把玩家本体传走，轮椅会留在原地（看起来就是「丢了」）。
    // 服务端每 tick 检查：骑着轮椅时，如果轮椅离玩家超过 8 格（正常骑乘拉不开这个距离），
    // 就把轮椅拽到玩家身边；跨维度传送则在新维度补一把同阶段的。

    private static final double TELEPORT_FOLLOW_DISTANCE_SQR = 64.0; // 8 格

    private static void followTeleport(Player player) {
        if (player.level().isClientSide) return;
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (!(player.getVehicle() instanceof WheelChairEntity chair)) return;

        if (chair.level() != player.level()) {
            // 跨维度：先生成新的、成功了才删旧的，避免任何一步失败把轮椅弄丢
            net.minecraft.resources.ResourceLocation tierId = chair.getTierId();
            UUID owner = chair.getOwnerUUID();
            WheelChairEntity fresh = WheelchaMod.WHEELCHAIR_ENTITY.get().create(serverPlayer.serverLevel());
            if (fresh == null) return;
            fresh.setTierId(tierId);
            fresh.setOwnerUUID(owner);
            fresh.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
            if (serverPlayer.serverLevel().addFreshEntity(fresh)) {
                player.stopRiding();
                chair.discard();
                player.startRiding(fresh, true);
            }
        } else if (chair.distanceToSqr(player) > TELEPORT_FOLLOW_DISTANCE_SQR) {
            // 同维度传送：直接把轮椅移到玩家脚下
            chair.teleportTo(player.getX(), player.getY(), player.getZ());
            chair.setYRot(player.getYRot());
            chair.setXRot(player.getXRot());
            chair.yHeadRot = player.getYRot();
            chair.setDeltaMovement(0.0, 0.0, 0.0);
        }
    }

    // ==================== 瞬移下座兜底：珍珠等「传送即下座」的场景不丢轮椅 ====================
    // 原版字节码实锤：ThrownEnderpearl 落地时，若投掷者是乘客（isPassenger），
    // 调 ServerPlayer.dismountTo(落点) = removeVehicle() + setPos()：
    // 玩家被强制下座并传走，载具完全不动、留在原地。上面的 followTeleport 只在
    // 「此刻还骑着」时生效，抓不到下座后的轮椅。
    // 这里按玩家跟踪：记录上一 tick 骑的轮椅 + 上一 tick 玩家位置；若此刻玩家没骑它、
    // 但上一 tick 还骑着、且这一 tick 位置瞬移超过 8 格（正常下车走路一 tick 动不了
    // 8 格，不会误伤）→ 把轮椅拽到玩家脚下。任何同维度瞬移（珍珠、紫颂果等）都兜住。

    private static final Map<UUID, RideTrack> RIDE_TRACK = new HashMap<>();

    private record RideTrack(WheelChairEntity chair, double x, double y, double z) {}

    private static void trackTeleportDismount(Player player) {
        if (player.level().isClientSide) return;
        UUID uuid = player.getUUID();
        if (player.getVehicle() instanceof WheelChairEntity chair) {
            // 骑着：每 tick 刷新记录
            RIDE_TRACK.put(uuid, new RideTrack(chair, player.getX(), player.getY(), player.getZ()));
            return;
        }
        // 没骑：取走上一 tick 的记录（只判定一次，随后清掉）
        RideTrack track = RIDE_TRACK.remove(uuid);
        if (track == null) return;
        WheelChairEntity chair = track.chair();
        if (chair.isRemoved() || chair.level() != player.level()) return;
        if (!player.isAlive()) return;
        if (player.distanceToSqr(track.x(), track.y(), track.z()) > TELEPORT_FOLLOW_DISTANCE_SQR) {
            // 瞬移下座：把轮椅传到玩家脚下（与 followTeleport 同维度分支一致，清速度）
            chair.teleportTo(player.getX(), player.getY(), player.getZ());
            chair.setYRot(player.getYRot());
            chair.setXRot(player.getXRot());
            chair.yHeadRot = player.getYRot();
            chair.setDeltaMovement(0.0, 0.0, 0.0);
        }
    }

    // 玩家退出时清理跟踪记录，防止 map 无限涨
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        RIDE_TRACK.remove(event.getEntity().getUUID());
    }

    // ==================== 玩家 tick：攻速加成（按阶段；骑着或戴在饰品栏时生效）＋ 传送跟随 ====================
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        followTeleport(event.player);
        trackTeleportDismount(event.player);
        Player player = event.player;
        AttributeInstance speedAttr = player.getAttributes().getInstance(Attributes.ATTACK_SPEED);
        if (speedAttr == null) return;

        // 玩家基础攻速是 4.0，加成 = 4.0 × 阶段比例
        WheelchairTier tier = bonusTier(player);
        float bonus = tier == null ? -1.0f : 4.0f * tier.stats().attackSpeedBonus;

        AttributeModifier current = speedAttr.getModifier(ATTACK_SPEED_ID);
        if (bonus < 0.0f) {
            // 下车/摘掉就撤掉，别让加成一直挂着
            speedAttr.removeModifier(ATTACK_SPEED_ID);
            return;
        }
        // 没加过、或者换了更高阶段的轮椅，就重挂一次
        if (current == null || current.getAmount() != bonus) {
            speedAttr.removeModifier(ATTACK_SPEED_ID);
            speedAttr.addTransientModifier(new AttributeModifier(
                    ATTACK_SPEED_ID,
                    "wheelcha_attack_speed",
                    bonus,
                    AttributeModifier.Operation.ADDITION
            ));
        }
    }
}
