package com.xiaojing.wheelcha;

import com.xiaojing.wheelcha.altar.AltarBlock;
import com.xiaojing.wheelcha.entity.SoulforgeOverseerEntity;
import com.xiaojing.wheelcha.entity.TotemWraithEntity;
import com.xiaojing.wheelcha.entity.VoidDragonkinEntity;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelChairItem;
import com.xiaojing.wheelcha.network.WheelchairNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.common.ForgeSpawnEggItem;

@Mod(WheelchaMod.MODID)
public class WheelchaMod {
    public static final String MODID = "wheelcha";

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);

    // 三个自带阶段的轮椅。钻石靠合成，下界合金/龙靠锻造台升级（见 data/wheelcha/recipes）。
    // 附属模组的新阶段：自己注册一个 WheelChairItem(阶段id, ...) 即可，见 WheelchairTiers。
    public static final RegistryObject<Item> DIAMOND_WHEELCHAIR = ITEMS.register("wheelchair_diamond",
            () -> new WheelChairItem(WheelchairTiers.DIAMOND, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> NETHERITE_WHEELCHAIR = ITEMS.register("wheelchair_netherite",
            () -> new WheelChairItem(WheelchairTiers.NETHERITE, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> DRAGON_WHEELCHAIR = ITEMS.register("wheelchair_dragon",
            () -> new WheelChairItem(WheelchairTiers.DRAGON, new Item.Properties().stacksTo(1)));

    // 龙轮椅锻造模板：把下界合金轮椅升级成龙轮椅
    public static final RegistryObject<Item> DRAGON_UPGRADE_TEMPLATE = ITEMS.register("dragon_upgrade_template",
            () -> new Item(new Item.Properties().stacksTo(64)));

    // 2026-12-30 三颗「核」：小BOSS/生物掉落，是对应阶段轮椅锻造/合成的必需材料（见 设计-BOSS与生物.md）
    // 龙髓晶 ← 末地外岛「坠月龙嗣」；铸魂金核 ← 下界「铸魂铁匠」；凝魂图腾 ← 主世界「图腾怨灵」
    public static final RegistryObject<Item> DRAGON_MARROW = ITEMS.register("dragon_marrow",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> SOULFORGE_CORE = ITEMS.register("soulforge_core",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> TOTEM_ESSENCE = ITEMS.register("totem_essence",
            () -> new Item(new Item.Properties().stacksTo(16)));

    // 2026-12-30 三个祭坛方块：手持对应祭品右键召唤 BOSS（找不到 BOSS 时的保底召唤方式）
    // 坠月龙嗣祭坛：末影水晶召唤；铸魂铁匠祭坛：下界合金锭（锻造主题）；图腾怨灵祭坛：不死图腾
    public static final RegistryObject<AltarBlock> DRAGONKIN_ALTAR = BLOCKS.register("dragonkin_altar",
            () -> new AltarBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).sound(SoundType.STONE).strength(2.5F, 10.0F).requiresCorrectToolForDrops(),
                    net.minecraft.world.item.Items.END_CRYSTAL,
                    new ResourceLocation(MODID, "void_dragonkin"),
                    SoundEvents.END_PORTAL_SPAWN,
                    0.75F, 0.3F, 0.85F // 紫色粒子（HSB）
            ));
    public static final RegistryObject<Item> DRAGONKIN_ALTAR_ITEM = ITEMS.register("dragonkin_altar",
            () -> new BlockItem(DRAGONKIN_ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<AltarBlock> SOULFORGE_ALTAR = BLOCKS.register("soulforge_altar",
            () -> new AltarBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).sound(SoundType.STONE).strength(2.5F, 10.0F).requiresCorrectToolForDrops(),
                    net.minecraft.world.item.Items.NETHERITE_INGOT,
                    new ResourceLocation(MODID, "soulforge_overseer"),
                    SoundEvents.ANVIL_USE,
                    0.08F, 0.9F, 1.0F // 熔岩橙粒子（HSB）
            ));
    public static final RegistryObject<Item> SOULFORGE_ALTAR_ITEM = ITEMS.register("soulforge_altar",
            () -> new BlockItem(SOULFORGE_ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<AltarBlock> TOTEM_ALTAR = BLOCKS.register("totem_altar",
            () -> new AltarBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).sound(SoundType.WOOD).strength(2.5F, 10.0F).requiresCorrectToolForDrops(),
                    net.minecraft.world.item.Items.TOTEM_OF_UNDYING,
                    new ResourceLocation(MODID, "totem_wraith"),
                    SoundEvents.AMETHYST_BLOCK_CHIME,
                    0.5F, 0.6F, 0.85F // 青灰粒子（HSB）
            ));
    public static final RegistryObject<Item> TOTEM_ALTAR_ITEM = ITEMS.register("totem_altar",
            () -> new BlockItem(TOTEM_ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<EntityType<WheelChairEntity>> WHEELCHAIR_ENTITY =
            ENTITY_TYPES.register("wheelchair",
                    () -> EntityType.Builder.<WheelChairEntity>of(WheelChairEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.9f, 1.0f)
                            .noSummon()
                            .fireImmune()
                            .build("wheelcha_wheelchair"));

    // 小BOSS「坠月龙嗣」：末地外岛悬浮龙，必掉龙髓晶（见 设计-BOSS与生物.md）。
    // 不能 noSummon：/summon 要能召出来。生成规则见 data/wheelcha/forge/biome_modifier/。
    public static final RegistryObject<EntityType<VoidDragonkinEntity>> VOID_DRAGONKIN =
            ENTITY_TYPES.register("void_dragonkin",
                    () -> EntityType.Builder.<VoidDragonkinEntity>of(VoidDragonkinEntity::new, MobCategory.MONSTER)
                            .sized(2.5F, 2.0F)
                            .fireImmune()
                            .build("wheelcha_void_dragonkin"));

    // 小BOSS「铸魂铁匠」：下界悬浮黑金锻造 Construct，必掉铸魂金核（见 设计-BOSS与生物.md ②）。
    // 熔岩橙发光、火免疫；/summon 要能召出来。生成规则见 data/wheelcha/forge/biome_modifier/soulforge_overseer.json。
    public static final RegistryObject<EntityType<SoulforgeOverseerEntity>> SOULFORGE_OVERSEER =
            ENTITY_TYPES.register("soulforge_overseer",
                    () -> EntityType.Builder.<SoulforgeOverseerEntity>of(SoulforgeOverseerEntity::new, MobCategory.MONSTER)
                            .sized(2.2F, 2.8F)
                            .fireImmune()
                            .build("wheelcha_soulforge_overseer"));

    // 小BOSS「图腾怨灵」：主世界稀有漂浮灵体，必掉凝魂图腾（见 设计-BOSS与生物.md ③）。
    // 青灰半透明、会瞬移贴近；/summon 要能召出来。生成规则见 data/wheelcha/forge/biome_modifier/totem_wraith.json。
    public static final RegistryObject<EntityType<TotemWraithEntity>> TOTEM_WRAITH =
            ENTITY_TYPES.register("totem_wraith",
                    () -> EntityType.Builder.<TotemWraithEntity>of(TotemWraithEntity::new, MobCategory.MONSTER)
                            .sized(1.8F, 2.4F)
                            .build("wheelcha_totem_wraith"));

    // 虚空晶弹：坠月龙嗣发射的紫色晶弹，无视护甲真伤。不注册物品，纯实体。
    public static final RegistryObject<EntityType<com.xiaojing.wheelcha.entity.VoidBoltEntity>> VOID_BOLT =
            ENTITY_TYPES.register("void_bolt",
                    () -> EntityType.Builder.<com.xiaojing.wheelcha.entity.VoidBoltEntity>of(
                                    com.xiaojing.wheelcha.entity.VoidBoltEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .fireImmune()
                            .build("wheelcha_void_bolt"));

    // 2027-01-01 三个 BOSS 刷怪蛋：创造模式直接刷出 BOSS（方便测试和建筑）
    public static final RegistryObject<Item> SPAWN_EGG_VOID_DRAGONKIN = ITEMS.register("spawn_egg_void_dragonkin",
            () -> new ForgeSpawnEggItem(VOID_DRAGONKIN, 0x9E4DD9, 0x5B2D8E, new Item.Properties()));
    public static final RegistryObject<Item> SPAWN_EGG_SOULFORGE_OVERSEER = ITEMS.register("spawn_egg_soulforge_overseer",
            () -> new ForgeSpawnEggItem(SOULFORGE_OVERSEER, 0xFF7A1A, 0x2A1A0A, new Item.Properties()));
    public static final RegistryObject<Item> SPAWN_EGG_TOTEM_WRAITH = ITEMS.register("spawn_egg_totem_wraith",
            () -> new ForgeSpawnEggItem(TOTEM_WRAITH, 0x8FD9D9, 0x4A6B6B, new Item.Properties()));

    public WheelchaMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
        BLOCKS.register(modEventBus);
        // 自定义实体必须注册属性表，否则实体一构造就 NPE（放不出来）
        modEventBus.addListener(this::registerAttributes);
        // 物品必须进创造模式物品栏，否则创造模式搜索里搜不到
        // （这个 Forge 版本不支持 mod 新建分页，所以加进已有的分页）
        modEventBus.addListener(WheelchaMod::registerCreativeTab);
        // 数据包里的阶段（wheelcha/tiers/*.json）走 Forge 总线，注册在 TierReloadListener 里
        // 配置文件：三个自带阶段的数值 + 飞行手感 + 功能开关
        modEventBus.addListener(WheelchairConfig::onConfigLoading);
        WheelchairConfig.register(FMLJavaModLoadingContext.get().getActiveContainer());
        // V 键的上下车、收放饰品等消息
        WheelchairNetwork.register();
    }

    private static void registerCreativeTab(BuildCreativeModeTabContentsEvent event) {
        // 用分页的注册 ID 判断（tools_and_utilities = 工具与实用物品，ingredients = 原材料，build_blocks = 建筑方块）
        ResourceLocation tab = event.getTabKey().location();
        if (new ResourceLocation("minecraft", "tools_and_utilities").equals(tab)) {
            event.accept(DIAMOND_WHEELCHAIR);
            event.accept(NETHERITE_WHEELCHAIR);
            event.accept(DRAGON_WHEELCHAIR);
            event.accept(DRAGON_UPGRADE_TEMPLATE);
        } else if (new ResourceLocation("minecraft", "ingredients").equals(tab)) {
            event.accept(DRAGON_UPGRADE_TEMPLATE);
            event.accept(DRAGON_MARROW);
            event.accept(SOULFORGE_CORE);
            event.accept(TOTEM_ESSENCE);
        } else if (new ResourceLocation("minecraft", "build_blocks").equals(tab)) {
            event.accept(DRAGONKIN_ALTAR_ITEM);
            event.accept(SOULFORGE_ALTAR_ITEM);
            event.accept(TOTEM_ALTAR_ITEM);
        } else if (new ResourceLocation("minecraft", "spawn_eggs").equals(tab)) {
            // 2027-01-01 新增：三个 BOSS 刷怪蛋（创造模式直接刷出 BOSS）
            event.accept(SPAWN_EGG_VOID_DRAGONKIN);
            event.accept(SPAWN_EGG_SOULFORGE_OVERSEER);
            event.accept(SPAWN_EGG_TOTEM_WRAITH);
        }
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(WHEELCHAIR_ENTITY.get(), AbstractHorse.createBaseHorseAttributes().build());
        // 坠月龙嗣：悬浮敌对小BOSS。120 血、接触伤害 8（设计文档：俯冲 ~8 伤害）；
        // 速度 0.24：比走路快、比冲刺慢，玩家靠冲刺能拉开距离
        event.put(VOID_DRAGONKIN.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 120.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .build());
        // 铸魂铁匠：悬浮敌对小BOSS。140 血、接触/砸锤伤害 10（设计文档：近战砸锤）；
        // 黑金 Construct 厚重：护甲高、击退抗性强，速度略慢于龙嗣
        event.put(SOULFORGE_OVERSEER.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 140.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .build());
        // 图腾怨灵：漂浮灵体小BOSS。80 血、接触伤害 6（设计文档：瞬移贴近）；
        // 灵体轻灵：速度稍快、护甲低、击退抗性弱
        event.put(TOTEM_WRAITH.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 80.0)
                .add(Attributes.FOLLOW_RANGE, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .build());
    }
}
