package com.xiaojing.wheelcha.compat;

import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.item.WheelChairItem;
import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import java.util.List;
import java.util.Optional;

/**
 * Curios（饰品栏）适配：查玩家饰品栏里戴着的轮椅。
 * 这个类引用了 Curios 的类，只能在本 mod 确实被加载时调用（本 mod 已把它设为必需前置）。
 */
public final class WheelchairCurios {

    private WheelchairCurios() {
    }

    /**
     * 饰品栏里阶段最高的那把轮椅，没戴（或饰品栏不存在）则 null。
     * 注意 LazyOptional.map 不允许结果为 null（内部用 Optional.of，遇到 null 会抛异常），
     * 所以先把结果包成 Optional，取出来之后再拆开。
     */
    public static WheelchairTier wornTier(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .map(handler -> Optional.ofNullable(findBestWorn(handler)))
                .orElse(Optional.<WheelchairTier>empty())
                .orElse(null);
    }

    private static WheelchairTier findBestWorn(ICuriosItemHandler handler) {
        WheelchairTier best = null;
        for (SlotResult result : handler.findCurios(WheelchairCurios::isWheelchair)) {
            if (result.stack().getItem() instanceof WheelChairItem item) {
                best = WheelchairTiers.better(best, item.getTier());
            }
        }
        return best;
    }

    /** 本模组给玩家声明的饰品栏位 */
    public static final String CHARM_SLOT = "charm";

    /** 戴着的一把轮椅：它在哪个栏位的第几格，以及一份拷贝 */
    public record WornWheelchair(ItemStack stack, String slotIdentifier, int slotIndex) {
    }

    /** 找到戴着的第一把轮椅（不移除）。
     *  写法绕是因为 LazyOptional.map 的回调不能返回 null：先包成 Optional，取出来再拆开。 */
    public static Optional<WornWheelchair> findWorn(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .map(handler -> Optional.ofNullable(firstWorn(handler)))
                .orElse(Optional.<WornWheelchair>empty());
    }

    private static WornWheelchair firstWorn(ICuriosItemHandler handler) {
        List<SlotResult> found = handler.findCurios(WheelchairCurios::isWheelchair);
        if (found.isEmpty()) return null;
        SlotResult first = found.get(0);
        return new WornWheelchair(first.stack().copy(),
                first.slotContext().identifier(), first.slotContext().index());
    }

    /** 把戴着的那把轮椅从饰品栏取走（配合 findWorn 的结果使用） */
    public static void removeWorn(Player player, WornWheelchair worn) {
        CuriosApi.getCuriosInventory(player).ifPresent(handler ->
                handler.getStacksHandler(worn.slotIdentifier())
                        .ifPresent(stacks -> stacks.getStacks().setStackInSlot(worn.slotIndex(), ItemStack.EMPTY)));
    }

    /** 把一个轮椅物品放进饰物栏。返回没放进去的部分（全放下了就是空）。
     *  手写循环而不是用 Forge 的 ItemHandlerHelper：轮椅不可堆叠，逻辑很简单 */
    public static ItemStack putInCharmSlot(Player player, ItemStack stack) {
        ItemStack[] leftover = {stack.copy()};
        CuriosApi.getCuriosInventory(player).ifPresent(handler ->
                handler.getStacksHandler(CHARM_SLOT).ifPresent(slotHandler -> {
                    var slots = slotHandler.getStacks();
                    for (int i = 0; i < slots.getSlots(); i++) {
                        if (slots.getStackInSlot(i).isEmpty()) {
                            slots.setStackInSlot(i, leftover[0]);
                            leftover[0] = ItemStack.EMPTY;
                            break;
                        }
                    }
                }));
        return leftover[0];
    }

    private static boolean isWheelchair(ItemStack stack) {
        return stack.getItem() instanceof WheelChairItem;
    }
}
