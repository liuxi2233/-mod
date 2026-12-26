package com.xiaojing.wheelcha.client;

import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.compat.WheelchairCurios;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelChairItem;
import com.xiaojing.wheelcha.network.WheelchairNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * V 键：一键骑乘 / 下来。
 * 骑着 → 下来；附近有空轮椅 → 坐上最近的一把；手里拿着轮椅且附近没有 → 先放下。
 */
public final class WheelChairKeys {

    private static final double RIDE_RANGE = 5.0;
    private static KeyMapping rideKey;

    private WheelChairKeys() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        rideKey = new KeyMapping("key.wheelcha.ride", GLFW.GLFW_KEY_V, "key.categories.wheelcha");
        event.register(rideKey);
    }

    @Mod.EventBusSubscriber(modid = WheelchaMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Handler {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (player == null || minecraft.screen != null) return;

            while (rideKey.consumeClick()) {
                toggle(minecraft, player);
            }
        }
    }

    private static void toggle(Minecraft minecraft, LocalPlayer player) {
        // 1) 骑着轮椅：下来并收回（服务端把轮椅放回饰品栏/背包）
        if (player.getVehicle() instanceof WheelChairEntity) {
            WheelchairNetwork.send(WheelchairNetwork.STOW_RIDDEN);
            return;
        }

        // 2) 附近有空轮椅：对最近的一把发「互动」，等价于右键它
        WheelChairEntity nearest = player.level().getEntitiesOfClass(WheelChairEntity.class,
                        player.getBoundingBox().inflate(RIDE_RANGE),
                        chair -> chair.isAlive() && !chair.isVehicle())
                .stream()
                .min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player)))
                .orElse(null);
        if (nearest != null) {
            player.connection.send(ServerboundInteractPacket.createInteractionPacket(nearest, false, InteractionHand.MAIN_HAND));
            return;
        }

        // 3) 戴在饰品栏里：直接骑上它（服务端把它从饰品栏取出来）
        if (WheelchairCurios.wornTier(player) != null) {
            WheelchairNetwork.send(WheelchairNetwork.RIDE_WORN);
            return;
        }

        // 4) 手里拿着轮椅：先放下（再按一次 V 坐上去）
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof WheelChairItem) {
                // 序号随便给，服务端只用它回执
                player.connection.send(new ServerboundUseItemPacket(hand, 0));
                player.displayClientMessage(Component.literal("已放下轮椅，再按一次 V 坐上去"), true);
                return;
            }
        }
        player.displayClientMessage(Component.literal("附近没有轮椅，饰品栏里也没戴"), true);
    }
}
