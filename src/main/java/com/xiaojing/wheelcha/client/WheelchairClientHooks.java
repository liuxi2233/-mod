package com.xiaojing.wheelcha.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Player;

/**
 * 只有客户端才会调到的小工具。WheelChairEntity 里用 level().isClientSide 做了保护，
 * 所以这个类在服务端永远不会被加载。
 */
public final class WheelchairClientHooks {

    private WheelchairClientHooks() {
    }

    /** 骑着轮椅按 E：打开玩家自己的背包，而不是马的背包 */
    public static void openPlayerInventory(Player player) {
        Minecraft.getInstance().setScreen(new InventoryScreen(player));
    }

    /** 收到服务端「开背包」消息：打开本地玩家的背包（玩家不在了就不开） */
    public static void openLocalPlayerInventory() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.setScreen(new InventoryScreen(minecraft.player));
        }
    }
}
