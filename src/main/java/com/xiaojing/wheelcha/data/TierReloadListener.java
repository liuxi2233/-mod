package com.xiaojing.wheelcha.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.xiaojing.wheelcha.WheelchairConfig;
import com.xiaojing.wheelcha.WheelchairTiers;
import com.xiaojing.wheelcha.item.WheelchairTier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 数据包里的阶段：data/&lt;命名空间&gt;/wheelcha/tiers/&lt;名字&gt;.json。
 * 文件名就是阶段 id（&lt;命名空间&gt;:&lt;名字&gt;）。可以用来新增阶段，也可以覆盖自带阶段的数值。
 * 字段全部可省略，省略的用默认值：
 * <pre>
 * {
 *   "level": 3,                      // 阶段高低，越大越高级；多把轮椅时按它挑最好的
 *   "damage_multiplier": 4.0,
 *   "percent_damage": 0.20,
 *   "attack_speed_bonus": 1.2,
 *   "ride_damage_reduction": 0.95,
 *   "totem_cooldown_seconds": 30,
 *   "can_fly": true,
 *   "boost_power": 2.5,
 *   "accent_color": "A020F0"        // 点缀色，也可以写成整数
 * }
 * </pre>
 * 注意：新阶段还需要一个对应的轮椅物品，这只能由模组代码注册（附属模组用 WheelChairItem）。
 * 自带阶段的数值以配置文件为准，数据包只在本次加载期间临时覆盖。
 */
public final class TierReloadListener extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogManager.getLogger("WheelChair Mod");
    private static final Gson GSON = new GsonBuilder().create();
    /** 目录名。注意结尾不能带斜杠，否则游戏会报 "Trailing slash in path" 拒绝加载 */
    private static final String FOLDER = "wheelcha/tiers";
    /** 上一次从数据包加载进来的阶段，重载时先清掉 */
    private static final Set<ResourceLocation> LOADED_FROM_PACK = new HashSet<>();

    public TierReloadListener() {
        super(GSON, FOLDER);
    }

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new TierReloadListener());
    }

    // 注意：在 Forge 1.20.1 里 AddReloadListenerEvent 走的是 Forge 总线（游戏总线），不是 mod 总线。
    // 挂到 mod 总线上会报 "takes an argument that is not a subtype of IModBusEvent" 然后加载失败。
    @Mod.EventBusSubscriber(modid = "wheelcha", bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Registration {
        @SubscribeEvent
        public static void register(AddReloadListenerEvent event) {
            onAddReloadListeners(event);
        }
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        for (ResourceLocation id : LOADED_FROM_PACK) {
            WheelchairTiers.unregister(id);
        }
        LOADED_FROM_PACK.clear();
        // 自带阶段可能被上一次的数据包覆盖过，先恢复成配置里的值
        WheelchairConfig.apply();

        for (Map.Entry<ResourceLocation, JsonElement> e : files.entrySet()) {
            String path = e.getKey().getPath();
            // 目录下的文件：wheelcha/tiers/<名字>.json，只处理正好在这一层的
            if (!path.startsWith(FOLDER + "/") || path.indexOf('/', FOLDER.length() + 1) >= 0) continue;
            ResourceLocation id = new ResourceLocation(e.getKey().getNamespace(), path.substring(FOLDER.length() + 1));
            try {
                JsonObject json = e.getValue().getAsJsonObject();

                // 覆盖已有阶段时，没写的字段沿用它原本的值；新阶段从默认值开始
                WheelchairTier existing = WheelchairTiers.get(id);
                WheelchairTier.Stats s = existing != null ? existing.stats().copy() : new WheelchairTier.Stats();
                int level = existing != null ? existing.level() : WheelchairTiers.all().size();

                s.damageMultiplier = (float) getDouble(json, "damage_multiplier", s.damageMultiplier);
                s.percentDamage = (float) getDouble(json, "percent_damage", s.percentDamage);
                s.attackSpeedBonus = (float) getDouble(json, "attack_speed_bonus", s.attackSpeedBonus);
                s.rideDamageReduction = (float) getDouble(json, "ride_damage_reduction", s.rideDamageReduction);
                s.boostPower = (float) getDouble(json, "boost_power", s.boostPower);
                if (json.has("totem_cooldown_seconds")) s.totemCooldownSeconds = json.get("totem_cooldown_seconds").getAsInt();
                if (json.has("can_fly")) s.canFly = json.get("can_fly").getAsBoolean();
                if (json.has("accent_color")) s.accentColor = parseColor(json.get("accent_color"));
                if (json.has("level")) level = json.get("level").getAsInt();

                WheelchairTiers.register(new WheelchairTier(id, level, s));
                LOADED_FROM_PACK.add(id);
                LOGGER.info("已加载轮椅阶段 {}（等级 {}）", id, level);
            } catch (RuntimeException ex) {
                LOGGER.error("轮椅阶段 {} 的 JSON 有问题，已跳过: {}", id, ex.toString());
            }
        }
    }

    private static double getDouble(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    /** 接受 "RRGGBB"、"#RRGGBB"、"0xRRGGBB" 或整数 */
    private static int parseColor(JsonElement element) {
        if (element.getAsJsonPrimitive().isNumber()) return element.getAsInt() & 0xFFFFFF;
        String text = element.getAsString().trim();
        if (text.startsWith("0x") || text.startsWith("0X")) text = text.substring(2);
        if (text.startsWith("#")) text = text.substring(1);
        return Integer.parseInt(text, 16) & 0xFFFFFF;
    }
}
