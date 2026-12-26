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

    // ==================== 攻速加成（按阶段；骑着或戴在饰品栏时生效） ====================
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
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
