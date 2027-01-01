package com.xiaojing.wheelcha.network;

import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.client.WheelchairClientHooks;
import com.xiaojing.wheelcha.compat.WheelchairCurios;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelChairItem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端的自定义消息：玩家按了 V。
 * 这些事只能在服务端做（生成/移除实体、取放饰品、让玩家上下车），所以客户端发一条消息过去。
 */
public final class WheelchairNetwork {

    private static final String VERSION = "1";

    /** 骑上饰品栏里戴着的轮椅 */
    public static final int RIDE_WORN = 0;
    /** 下来，并把骑着的那把收回饰品栏 */
    public static final int STOW_RIDDEN = 1;

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(new ResourceLocation(WheelchaMod.MODID, "main"))
            .networkProtocolVersion(() -> VERSION)
            .clientAcceptedVersions(VERSION::equals)
            .serverAcceptedVersions(VERSION::equals)
            .simpleChannel();

    private WheelchairNetwork() {
    }

    public static void register() {
        CHANNEL.messageBuilder(WheelchairActionPacket.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> buf.writeVarInt(msg.action))
                .decoder(buf -> new WheelchairActionPacket(buf.readVarInt()))
                .consumerMainThread(WheelchairNetwork::handle)
                .add();
        // 服务端 → 客户端：骑乘时按 E，服务端回这条消息让客户端打开玩家自己的背包。
        // 处理体用 DistExecutor 推到客户端执行，服务端（专用服）永远不会加载客户端类。
        CHANNEL.messageBuilder(OpenInventoryPacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> { })
                .decoder(buf -> new OpenInventoryPacket())
                .consumerMainThread(WheelchairNetwork::handleOpenInventory)
                .add();
    }

    /** 让某个玩家打开自己的背包界面（服务端调用） */
    public static void openInventory(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenInventoryPacket());
    }

    private static void handleOpenInventory(OpenInventoryPacket msg, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        net.minecraftforge.fml.DistExecutor.safeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> WheelchairClientHooks.openLocalPlayerInventory());
    }

    public static void send(int action) {
        CHANNEL.send(PacketDistributor.SERVER.noArg(), new WheelchairActionPacket(action));
    }

    private static void handle(WheelchairActionPacket msg, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        ServerPlayer player = context.getSender();
        if (player == null || player.isSpectator()) return;
        switch (msg.action) {
            case RIDE_WORN -> rideWorn(player);
            case STOW_RIDDEN -> stowRidden(player);
            default -> { }
        }
    }

    /** 骑上饰品栏里戴着的轮椅：先只看一眼是哪把，等实体真的放出来了才从饰品栏取走，避免凭空丢失 */
    private static void rideWorn(ServerPlayer player) {
        if (player.getVehicle() != null) return;
        WheelchairCurios.WornWheelchair worn = WheelchairCurios.findWorn(player).orElse(null);
        if (worn == null || !(worn.stack().getItem() instanceof WheelChairItem item)) return;

        WheelChairEntity chair = WheelchaMod.WHEELCHAIR_ENTITY.get().create(player.serverLevel());
        if (chair == null) return;
        chair.setTierId(item.tierId());
        chair.setOwnerUUID(player.getUUID());
        // 放在玩家脚下，然后直接骑上去
        chair.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
        if (player.serverLevel().addFreshEntity(chair)) {
            WheelchairCurios.removeWorn(player, worn);
            player.startRiding(chair, true);
            player.displayClientMessage(Component.literal("已骑上饰品栏里的轮椅"), true);
        }
    }

    /** 下来并收回：移除轮椅实体，物品优先放回饰品栏，放不下进背包，再不行掉在脚下 */
    private static void stowRidden(ServerPlayer player) {
        if (!(player.getVehicle() instanceof WheelChairEntity chair)) return;
        ItemStack stack = new ItemStack(WheelchairTiers.itemFor(chair.getTier()));

        player.stopRiding();
        chair.discard();

        // 优先放回饰品栏，放不下就塞进背包（塞不下它自己会掉在地上）
        ItemStack leftover = WheelchairCurios.putInCharmSlot(player, stack);
        if (!leftover.isEmpty()) {
            player.getInventory().placeItemBackInInventory(leftover, true);
        }
        player.displayClientMessage(Component.literal("轮椅已收回"), true);
    }
}
