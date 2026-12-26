package com.xiaojing.wheelcha.client;

import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = WheelchaMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class WheelChairClient {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // 客户端初始化（暂无额外逻辑）
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        WheelChairKeys.register(event);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WheelchaMod.WHEELCHAIR_ENTITY.get(), WheelChairRenderer::new);
    }
}
