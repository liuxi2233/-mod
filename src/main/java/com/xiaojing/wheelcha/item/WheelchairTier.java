package com.xiaojing.wheelcha.item;

import net.minecraft.resources.ResourceLocation;

/**
 * 轮椅的一个阶段。这是一个普通对象而不是枚举：本模组自带三个（钻石/下界合金/龙），
 * 附属模组可以用 {@link com.xiaojing.wheelcha.WheelchairTiers#register} 注册自己的阶段，
 * 或者用数据包 JSON 覆盖现有阶段的数值（见 README）。
 */
public final class WheelchairTier {

    /** 一个阶段的全部数值。字段是 public 的，方便附属模组和配置直接填。 */
    public static final class Stats {
        /** 伤害倍率 */
        public float damageMultiplier = 1.0f;
        /** 附加目标最大生命的比例（真实伤害），0.04 = 4% */
        public float percentDamage = 0.0f;
        /** 攻击速度加成，0.30 = +30%（玩家基础攻速 4.0） */
        public float attackSpeedBonus = 0.0f;
        /** 骑乘时的伤害减免，0.5 = 减免一半 */
        public float rideDamageReduction = 0.0f;
        /** 不死庇护的冷却，秒 */
        public int totemCooldownSeconds = 120;
        /** 能否跳跃和鞘翅式飞行 */
        public boolean canFly = false;
        /** 飞行中烟花加速的强度，1.0 = 原版鞘翅 */
        public float boostPower = 1.0f;
        /** 外观点缀色，0xRRGGBB（车架/扶手/轮毂） */
        public int accentColor = 0xCCCCCC;

        public Stats copy() {
            Stats s = new Stats();
            s.damageMultiplier = damageMultiplier;
            s.percentDamage = percentDamage;
            s.attackSpeedBonus = attackSpeedBonus;
            s.rideDamageReduction = rideDamageReduction;
            s.totemCooldownSeconds = totemCooldownSeconds;
            s.canFly = canFly;
            s.boostPower = boostPower;
            s.accentColor = accentColor;
            return s;
        }
    }

    private final ResourceLocation id;
    /** 阶段高低，用来在多把轮椅里挑「最好的」那把。数字越大越高级 */
    private final int level;
    private final Stats stats;

    public WheelchairTier(ResourceLocation id, int level, Stats stats) {
        this.id = id;
        this.level = level;
        this.stats = stats.copy();
    }

    public ResourceLocation id() {
        return this.id;
    }

    /** 路径部分，例如 wheelcha:dragon 的 "dragon"
     * 物品/实体 NBT/数据包文件名都直接用完整的 id 字符串，不要依赖这个。*/
    public String path() {
        return this.id.getPath();
    }

    public int level() {
        return this.level;
    }

    public Stats stats() {
        return this.stats;
    }

    @Override
    public String toString() {
        return "WheelchairTier{" + id + ", level=" + level + '}';
    }
}
