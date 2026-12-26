package com.xiaojing.wheelcha.damage;

import com.xiaojing.wheelcha.WheelchaMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;

public class WheelchaDamageTypes {

    // 注意：damage_type 是数据包驱动的动态注册表，不能（也不需要）用 DeferredRegister 注册，
    // 否则 Forge 会抛 "Unable to find registry with key minecraft:damage_type"。
    // 这个类型由 data/wheelcha/damage_type/true_damage.json 提供，
    // 无视护甲/抗性/无敌帧等由 data/minecraft/tags/damage_type/*.json 控制。
    public static final ResourceKey<DamageType> TRUE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE,
                    new ResourceLocation(WheelchaMod.MODID, "true_damage"));
}
