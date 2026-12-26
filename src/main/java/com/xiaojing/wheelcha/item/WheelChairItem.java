package com.xiaojing.wheelcha.item;

import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.WheelchairConfig;
import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

/**
 * 轮椅物品。附属模组要做自己的阶段，就用自己的阶段 id new 一个：
 * <pre>
 *   new WheelChairItem(new ResourceLocation("myaddon", "star"), new Item.Properties().stacksTo(1))
 * </pre>
 * 构造时会自动把自己登记成该阶段对应的物品（收回时掉落用）。
 */
public class WheelChairItem extends Item implements ICurioItem {

    private final ResourceLocation tierId;

    public WheelChairItem(ResourceLocation tierId, Properties properties) {
        super(properties);
        this.tierId = tierId;
        WheelchairTiers.bindItem(tierId, this);
    }

    public ResourceLocation tierId() {
        return this.tierId;
    }

    /** 阶段的数值是动态的（配置/数据包可改），每次都现取 */
    public WheelchairTier getTier() {
        return WheelchairTiers.getOrDefault(this.tierId.toString());
    }

    // 物品提示里写明这一阶段的数值（所以数值改了，提示也跟着变）
    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        WheelchairTier.Stats t = this.getTier().stats();
        String damageNote = WheelchairConfig.damageIsTrueDamage() ? "§7（真实伤害，无视护甲与抗性）" : "§7";
        tooltip.add(Component.literal("§7伤害 §f×" + trim(t.damageMultiplier)).append(Component.literal(damageNote)));
        if (t.percentDamage > 0.0f) {
            tooltip.add(Component.literal("§7附加 §f" + trim(t.percentDamage * 100.0f) + "%§7 目标最大生命的真实伤害"));
        }
        if (t.attackSpeedBonus != 0.0f) {
            tooltip.add(Component.literal("§7攻击速度 §f+" + trim(t.attackSpeedBonus * 100.0f) + "%"));
        }
        if (t.rideDamageReduction > 0.0f) {
            tooltip.add(Component.literal("§7骑乘减伤 §f" + trim(t.rideDamageReduction * 100.0f) + "%"));
        }
        if (WheelchairConfig.totemProtectionEnabled()) {
            tooltip.add(Component.literal("§7不死庇护 §f冷却 " + t.totemCooldownSeconds + " 秒§7（背包里有即可，挡一次致命伤害）"));
        }
        if (t.canFly) {
            tooltip.add(Component.literal("§7可以鞘翅式飞行§7（烟花加速 ×" + trim(t.boostPower) + "）"));
        } else {
            tooltip.add(Component.literal("§8不能飞行"));
        }
        tooltip.add(Component.literal("§8右键放下，再右键或按 V 坐上去；打一下收回"));
        tooltip.add(Component.literal("§8可放进饰品栏：戴着时攻击加成与不死庇护生效"));
    }

    private static String trim(float value) {
        // 1.5 -> "1.5"，0.3 -> "0.3"，2.0 -> "2"
        if (value == Math.floor(value)) return String.valueOf((int) value);
        return String.valueOf(value);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level.isClientSide) {
            return InteractionResultHolder.pass(stack);
        }

        // 在玩家正前方 1.5 格找放置点
        Vec3 look = player.getLookAngle();
        Vec3 placePos = player.position().add(look.x * 1.5, 0, look.z * 1.5);
        // 落到脚下高度，避免悬空/卡地
        placePos = new Vec3(placePos.x, player.getY(), placePos.z);

        AABB box = new AABB(placePos.x - 0.45, placePos.y, placePos.z - 0.45,
                placePos.x + 0.45, placePos.y + 0.6, placePos.z + 0.45);

        EntityType<WheelChairEntity> type = WheelchaMod.WHEELCHAIR_ENTITY.get();
        if (!level.noCollision(player, box)) {
            return InteractionResultHolder.pass(stack); // 空间不够，不放置
        }

        WheelChairEntity chair = type.create(level);
        if (chair == null) {
            return InteractionResultHolder.pass(stack);
        }

        chair.setTierId(this.tierId);
        chair.setOwnerUUID(player.getUUID());
        chair.moveTo(placePos.x, placePos.y, placePos.z, player.getYRot(), 0.0f);

        // addFreshEntity 在 ServerLevel 上
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.addFreshEntity(chair);
        } else {
            level.addFreshEntity(chair);
        }

        level.playSound(null, chair.getX(), chair.getY(), chair.getZ(),
                SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (!player.isCreative()) {
            stack.shrink(1);
        }

        // 只放下，不自动上座：右键地上的轮椅再坐上去

        return InteractionResultHolder.success(stack);
    }
}
