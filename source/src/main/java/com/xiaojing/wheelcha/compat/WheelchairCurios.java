package com.xiaojing.wheelcha.compat;

import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.item.WheelChairItem;
import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

import java.util.List;

/**
 * Curios（饰品栏）适配：查玩家饰品栏里戴着的轮椅。
 * 这个类引用了 Curios 的类，只能在本 mod 确实被加载时调用（本 mod 已把它设为必需前置）。
 */
public final class WheelchairCurios {

    private WheelchairCurios() {
    }

    /** 饰品栏里阶段最高的那把轮椅，没戴则 null */
    public static WheelchairTier wornTier(Player player) {
        return CuriosApi.getCuriosInventory(player).map(handler -> {
            WheelchairTier best = null;
            List<SlotResult> found = handler.findCurios(WheelchairCurios::isWheelchair);
            for (SlotResult result : found) {
                if (result.stack().getItem() instanceof WheelChairItem item) {
                    WheelchairTier tier = item.getTier();
                    best = WheelchairTiers.better(best, tier);
                }
            }
            return best;
        }).orElse(null);
    }

    private static boolean isWheelchair(ItemStack stack) {
        return stack.getItem() instanceof WheelChairItem;
    }
}
