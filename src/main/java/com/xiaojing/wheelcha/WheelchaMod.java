package com.xiaojing.wheelcha;

import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelChairItem;
import com.xiaojing.wheelcha.network.WheelchairNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(WheelchaMod.MODID)
public class WheelchaMod {
    public static final String MODID = "wheelcha";

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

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

    public static final RegistryObject<EntityType<WheelChairEntity>> WHEELCHAIR_ENTITY =
            ENTITY_TYPES.register("wheelchair",
                    () -> EntityType.Builder.<WheelChairEntity>of(WheelChairEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.9f, 1.0f)
                            .noSummon()
                            .fireImmune()
                            .build("wheelcha_wheelchair"));

    public WheelchaMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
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
        // 用分页的注册 ID 判断（tools_and_utilities = 工具与实用物品，ingredients = 原材料）
        ResourceLocation tab = event.getTabKey().location();
        if (new ResourceLocation("minecraft", "tools_and_utilities").equals(tab)) {
            event.accept(DIAMOND_WHEELCHAIR);
            event.accept(NETHERITE_WHEELCHAIR);
            event.accept(DRAGON_WHEELCHAIR);
            event.accept(DRAGON_UPGRADE_TEMPLATE);
        } else if (new ResourceLocation("minecraft", "ingredients").equals(tab)) {
            event.accept(DRAGON_UPGRADE_TEMPLATE);
        }
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(WHEELCHAIR_ENTITY.get(), AbstractHorse.createBaseHorseAttributes().build());
    }
}
