package com.xiaojing.wheelcha;

import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 配置文件（服务端类型，生成在 saves/&lt;世界&gt;/serverconfig/wheelcha-server.toml，
 * 单人和开局域网的在 defaultconfigs 里有一份默认值）。三个自带阶段的全部数值都在这里，
 * 改完保存即生效，不用重启。附属模组注册的阶段走数据包 JSON 或它们自己的配置。
 */
public final class WheelchairConfig {

    public static final ForgeConfigSpec SPEC;

    /** 自带三个阶段：id → 默认数值。顺序即等级从低到高 */
    private static final Map<ResourceLocation, WheelchairTier.Stats> DEFAULTS = new LinkedHashMap<>();

    static {
        // 2026-12-30 削弱：用户反馈原版数值太高。三阶段整体下调（仍可在 wheelcha-server.toml 里改）。
        WheelchairTier.Stats diamond = new WheelchairTier.Stats();
        diamond.damageMultiplier = 1.25f;
        diamond.percentDamage = 0.02f;
        diamond.attackSpeedBonus = 0.20f;
        diamond.rideDamageReduction = 0.35f;
        diamond.totemCooldownSeconds = 150;
        diamond.accentColor = 0x8DD9F2;

        WheelchairTier.Stats netherite = new WheelchairTier.Stats();
        netherite.damageMultiplier = 1.6f;
        netherite.percentDamage = 0.04f;
        netherite.attackSpeedBonus = 0.45f;
        netherite.rideDamageReduction = 0.55f;
        netherite.totemCooldownSeconds = 120;
        netherite.accentColor = 0xCCA436;

        WheelchairTier.Stats dragon = new WheelchairTier.Stats();
        dragon.damageMultiplier = 2.2f;
        dragon.percentDamage = 0.07f;
        dragon.attackSpeedBonus = 0.65f;
        dragon.rideDamageReduction = 0.75f;
        dragon.totemCooldownSeconds = 90;
        dragon.canFly = true;
        dragon.boostPower = 2.0f;
        dragon.accentColor = 0x9E4DD9;

        DEFAULTS.put(WheelchairTiers.DIAMOND, diamond);
        DEFAULTS.put(WheelchairTiers.NETHERITE, netherite);
        DEFAULTS.put(WheelchairTiers.DRAGON, dragon);
    }

    // 每个阶段一节配置项
    private static final Map<String, ForgeConfigSpec.DoubleValue> DAMAGE = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.DoubleValue> PERCENT = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.DoubleValue> SPEED = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.DoubleValue> REDUCTION = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.IntValue> TOTEM_COOLDOWN = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.BooleanValue> CAN_FLY = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.DoubleValue> BOOST = new LinkedHashMap<>();
    private static final Map<String, ForgeConfigSpec.IntValue> COLOR = new LinkedHashMap<>();

    // 飞行手感（所有能飞的阶段共用）
    private static ForgeConfigSpec.DoubleValue flightLaunchSpeed;
    private static ForgeConfigSpec.DoubleValue flightThrust;
    private static ForgeConfigSpec.DoubleValue flightMaxSpeed;
    private static ForgeConfigSpec.DoubleValue flightGravityScale;
    private static ForgeConfigSpec.DoubleValue jumpStrength;

    // 其它开关
    private static ForgeConfigSpec.BooleanValue damageIsTrueDamage;
    private static ForgeConfigSpec.BooleanValue totemProtectionEnabled;
    private static ForgeConfigSpec.BooleanValue curioGivesAttackBonus;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("铁砧轮椅 - 阶段数值。每个阶段一节；改完保存即生效。").push("tier");
        for (Map.Entry<ResourceLocation, WheelchairTier.Stats> e : DEFAULTS.entrySet()) {
            String key = e.getKey().getPath();
            WheelchairTier.Stats d = e.getValue();
            b.comment("阶段：" + key).push(key);
            DAMAGE.put(key, b.comment("伤害倍率").defineInRange("damage_multiplier", (double) d.damageMultiplier, 0.0, 1000.0));
            PERCENT.put(key, b.comment("附加目标最大生命的比例（真实伤害），0.04 = 4%")
                    .defineInRange("percent_damage", (double) d.percentDamage, 0.0, 100.0));
            SPEED.put(key, b.comment("攻击速度加成，0.30 = +30%").defineInRange("attack_speed_bonus", (double) d.attackSpeedBonus, -1.0, 100.0));
            REDUCTION.put(key, b.comment("骑乘时的伤害减免，0.5 = 减免一半，1.0 = 完全无敌")
                    .defineInRange("ride_damage_reduction", (double) d.rideDamageReduction, 0.0, 1.0));
            TOTEM_COOLDOWN.put(key, b.comment("不死庇护（挡致命伤害）的冷却，秒").defineInRange("totem_cooldown_seconds", d.totemCooldownSeconds, 0, Integer.MAX_VALUE));
            CAN_FLY.put(key, b.comment("能否跳跃和鞘翅式飞行").define("can_fly", d.canFly));
            BOOST.put(key, b.comment("飞行中烟花加速的强度，1.0 = 原版鞘翅").defineInRange("boost_power", (double) d.boostPower, 0.0, 100.0));
            COLOR.put(key, b.comment("外观点缀色（车架/扶手/轮毂），0xRRGGBB").defineInRange("accent_color", d.accentColor, 0, 0xFFFFFF));
            b.pop();
        }
        b.pop();

        b.comment("飞行手感，所有能飞的阶段共用").push("flight");
        flightLaunchSpeed = b.comment("开启飞行时的水平初速（格/刻，1.2 ≈ 24 格/秒）").defineInRange("launch_speed", 1.2, 0.0, 10.0);
        flightThrust = b.comment("平飞时每刻的加速度").defineInRange("thrust", 0.05, 0.0, 10.0);
        flightMaxSpeed = b.comment("水平速度上限（格/刻，1.5 ≈ 30 格/秒）").defineInRange("max_speed", 1.5, 0.0, 100.0);
        flightGravityScale = b.comment("相对原版鞘翅的重力比例，越小下降越缓").defineInRange("gravity_scale", 0.5, 0.0, 10.0);
        b.pop();

        b.comment("跳跃：固定高度，不再随按住空格的时长变化").push("jump");
        jumpStrength = b.comment("跳跃力度。原版马在 0.7~1.0 之间随机，越大跳得越高（0.8 大约 3 格）")
                .defineInRange("strength", 0.8, 0.0, 5.0);
        b.pop();

        b.comment("功能开关").push("feature");
        damageIsTrueDamage = b.comment("骑乘/佩戴时的攻击是否无视护甲与抗性").define("true_damage", true);
        totemProtectionEnabled = b.comment("是否启用不死庇护（背包里有轮椅时挡一次致命伤害）").define("totem_protection", true);
        curioGivesAttackBonus = b.comment("戴在饰品栏里时是否也给攻击加成").define("curio_attack_bonus", true);
        b.pop();

        SPEC = b.build();
    }

    private WheelchairConfig() {
    }

    public static void register(ModContainer container) {
        container.addConfig(new ModConfig(ModConfig.Type.SERVER, SPEC, container, "wheelcha-server.toml"));
    }

    /** 把配置写进阶段登记处。配置刚加载、以及每次改完保存都会调用 */
    public static void apply() {
        int level = 0;
        for (ResourceLocation id : DEFAULTS.keySet()) {
            String key = id.getPath();
            WheelchairTier.Stats s = new WheelchairTier.Stats();
            s.damageMultiplier = DAMAGE.get(key).get().floatValue();
            s.percentDamage = PERCENT.get(key).get().floatValue();
            s.attackSpeedBonus = SPEED.get(key).get().floatValue();
            s.rideDamageReduction = REDUCTION.get(key).get().floatValue();
            s.totemCooldownSeconds = TOTEM_COOLDOWN.get(key).get();
            s.canFly = CAN_FLY.get(key).get();
            s.boostPower = BOOST.get(key).get().floatValue();
            s.accentColor = COLOR.get(key).get();
            WheelchairTiers.register(new WheelchairTier(id, level++, s));
        }
    }

    public static double flightLaunchSpeed() {
        return flightLaunchSpeed.get();
    }

    public static double flightThrust() {
        return flightThrust.get();
    }

    public static double flightMaxSpeed() {
        return flightMaxSpeed.get();
    }

    public static double flightGravityScale() {
        return flightGravityScale.get();
    }

    /** 跳跃力度，决定固定跳多高 */
    public static double jumpStrength() {
        return jumpStrength.get();
    }

    public static boolean damageIsTrueDamage() {
        return damageIsTrueDamage.get();
    }

    public static boolean totemProtectionEnabled() {
        return totemProtectionEnabled.get();
    }

    public static boolean curioGivesAttackBonus() {
        return curioGivesAttackBonus.get();
    }

    /** Forge 配置事件（加载和重载都会来）：是本模组的配置就重新套用一次 */
    public static void onConfigLoading(ModConfigEvent e) {
        if (e.getConfig().getSpec() == SPEC) {
            apply();
        }
    }
}
