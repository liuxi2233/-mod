package com.xiaojing.wheelcha;

import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 所有阶段的登记处。附属模组从这里接入：
 * <pre>
 *   WheelchairTier.Stats stats = new WheelchairTier.Stats();
 *   stats.damageMultiplier = 4.0f; stats.canFly = true; stats.level 见构造参数;
 *   WheelchairTiers.register(new WheelchairTier(new ResourceLocation("myaddon", "star"), 3, stats));
 *   // 然后注册一个物品：new WheelChairItem(new ResourceLocation("myaddon", "star"), new Item.Properties())
 *   // 再写一张锻造台/合成台配方把原版轮椅升上去（普通 JSON 配方即可）
 * </pre>
 * 自带的三个阶段由配置文件（wheelcha-server.toml）提供数值；数据包 JSON 也可以覆盖或新增，见 README。
 */
public final class WheelchairTiers {

    public static final ResourceLocation DIAMOND = new ResourceLocation(WheelchaMod.MODID, "diamond");
    public static final ResourceLocation NETHERITE = new ResourceLocation(WheelchaMod.MODID, "netherite");
    public static final ResourceLocation DRAGON = new ResourceLocation(WheelchaMod.MODID, "dragon");

    private static final Map<ResourceLocation, WheelchairTier> TIERS = new ConcurrentHashMap<>();
    /** 阶段 → 对应的轮椅物品（收回时用）。由 WheelChairItem 构造时自动登记 */
    private static final Map<ResourceLocation, Item> ITEMS = new ConcurrentHashMap<>();

    private WheelchairTiers() {
    }

    /** 登记一个阶段。同 id 会覆盖。配置和数据包也走这里 */
    public static void register(WheelchairTier tier) {
        TIERS.put(tier.id(), tier);
    }

    /** 仅供数据包重载时移除上一次加载的条目 */
    public static void unregister(ResourceLocation id) {
        TIERS.remove(id);
    }

    /** 按 id 取阶段；没登记过则 null */
    @Nullable
    public static WheelchairTier get(ResourceLocation id) {
        return id == null ? null : TIERS.get(id);
    }

    /** 按 id 字符串取阶段；认不出来退回钻石阶段（钻石一定存在）。
     *  不带命名空间的旧存档写法（"dragon"）按本模组的命名空间处理 */
    public static WheelchairTier getOrDefault(String id) {
        if (id != null && !id.isEmpty()) {
            ResourceLocation key = ResourceLocation.tryParse(id.contains(":") ? id : WheelchaMod.MODID + ":" + id);
            if (key != null) {
                WheelchairTier tier = TIERS.get(key);
                if (tier != null) return tier;
            }
        }
        return getDiamond();
    }

    public static WheelchairTier getDiamond() {
        WheelchairTier tier = TIERS.get(DIAMOND);
        if (tier == null) {
            // 配置还没加载时的兜底，保证任何代码路径都不会拿到 null
            tier = new WheelchairTier(DIAMOND, 0, new WheelchairTier.Stats());
            register(tier);
        }
        return tier;
    }

    public static void bindItem(ResourceLocation tierId, Item item) {
        ITEMS.put(tierId, item);
    }

    /** 某个阶段的轮椅收回时该掉哪个物品；该阶段没有登记物品则退回钻石轮椅 */
    public static Item itemFor(WheelchairTier tier) {
        Item item = ITEMS.get(tier.id());
        return item != null ? item : ITEMS.get(DIAMOND);
    }

    /** 全部阶段，按从低到高排序 */
    public static List<WheelchairTier> all() {
        List<WheelchairTier> list = new ArrayList<>(TIERS.values());
        list.sort(Comparator.comparingInt(WheelchairTier::level));
        return list;
    }

    /** 两个里挑更高级的 */
    @Nullable
    public static WheelchairTier better(@Nullable WheelchairTier a, @Nullable WheelchairTier b) {
        if (a == null) return b;
        if (b == null) return a;
        return b.level() > a.level() ? b : a;
    }
}
