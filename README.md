# 铁砧轮椅 · WheelChair Mod

一把可以骑着走、逐级升级的轮椅，面向 **Minecraft 1.20.1 / Forge 47.x**。毕业纪念道具：骑乘减伤、攻击成真伤、不死庇护，满级能飞。

- 模组 ID：`wheelcha`
- 许可证：**MIT**（代码和资源都可以自由使用、修改、再发布，保留版权声明即可）
- 前置：**Curios 5.x（1.20.1 版）**，必需

---

## 功能一览

| 功能 | 说明 |
|---|---|
| 骑乘 | 右键放下，右键或按 V 坐上去，Shift 下车，打一下收回。像船一样 |
| 攻击加成 | 骑着或戴在饰品栏时，伤害倍率 + 附加目标最大生命的真实伤害 + 攻速 |
| 骑乘减伤 | 骑着时受到的伤害按阶段减免 |
| 不死庇护 | 背包或饰品栏里有轮椅时挡下一次致命伤害，效果同不死图腾，有冷却 |
| 鞘翅式飞行 | 飞行阶段可以跳跃并飞行，手感同原版鞘翅，更快更稳，烟花加速 |
| 饰品栏 | 可放进 Curios 的饰物栏 |

三个自带阶段：**钻石轮椅 → 下界合金轮椅 → 龙轮椅**，后两个用锻造台升级。数值全部可配置，见下文。

## 配方

**钻石轮椅**（工作台）：钻石块 ×4、钻石 ×4、不死图腾 ×1

```
钻石块  钻石   钻石块
 钻石   图腾    钻石
钻石块  钻石   钻石块
```

**龙轮椅锻造模板**（工作台，竖着一列）：下界之星 / 龙首 / 鞘翅

**升级**（锻造台）：

| 模板 | 原轮椅 | 追加材料 | 结果 |
|---|---|---|---|
| 下界合金升级模板 | 钻石轮椅 | 下界合金锭 | 下界合金轮椅 |
| 龙轮椅锻造模板 | 下界合金轮椅 | 龙蛋 | 龙轮椅 |

## 操作

| 操作 | 效果 |
|---|---|
| 右键手持轮椅 | 放下 |
| 右键地上的轮椅 | 坐上去 |
| 按 V（骑着时） | 下来并收回，轮椅自动放回饰品栏（放不下进背包） |
| 按 V（附近有放下的轮椅） | 坐上 5 格内最近的一把 |
| 按 V（轮椅戴在饰品栏里） | 把它取出来直接骑上 |
| 按 V（手里拿着轮椅） | 先放下 |
| Shift | 下来（轮椅留在原地） |
| 打一下没人坐的轮椅 | 收回成物品 |
| 空格（地面） | 起跳（仅能飞的阶段），固定高度 |
| 空中再按一下空格 | 开/关飞行 |
| 飞行中拿烟花右键 | 加速 |

## 配置

进一次世界后，在 `saves/<世界>/serverconfig/wheelcha-server.toml`（单人）或 `world/serverconfig/`（服务端）生成配置，改完保存即生效，不用重启。

```toml
[tier.diamond]          # 另有 tier.netherite、tier.dragon 两节
    damage_multiplier = 1.5         # 伤害倍率
    percent_damage = 0.04           # 附加目标最大生命的比例（真实伤害）
    attack_speed_bonus = 0.3        # 攻速加成
    ride_damage_reduction = 0.5     # 骑乘减伤，1.0 = 完全无敌
    totem_cooldown_seconds = 120    # 不死庇护冷却
    can_fly = false                 # 能否跳跃和飞行
    boost_power = 1.0               # 烟花加速强度
    accent_color = 9296370          # 外观点缀色 0xRRGGBB

[flight]                # 所有能飞的阶段共用
    launch_speed = 1.2   # 开启飞行时的初速
    thrust = 0.05        # 平飞持续加速度
    max_speed = 1.5      # 水平速度上限（格/刻）
    gravity_scale = 0.5  # 相对原版鞘翅的重力

[jump]                  # 固定高度，不随按住空格的时长变化
    strength = 0.8       # 跳跃力度，越大跳得越高

[feature]
    true_damage = true           # 攻击是否无视护甲与抗性
    totem_protection = true      # 是否启用不死庇护
    curio_attack_bonus = true    # 戴在饰品栏时是否也给攻击加成
```

## 用数据包覆盖阶段数值

任何阶段都可以用数据包临时覆盖数值（优先级高于配置文件，重新加载资源后以数据包为准）。

文件放在 `data/<阶段 id 的命名空间>/wheelcha/tiers/<阶段 id 的路径>.json`。自带三个阶段的 id 是 `wheelcha:diamond`、`wheelcha:netherite`、`wheelcha:dragon`，所以覆盖龙轮椅要放在：

```
data/wheelcha/wheelcha/tiers/dragon.json
```

```json
{
  "damage_multiplier": 4.0,
  "can_fly": true
}
```

字段和配置文件一一对应（另有一个 `level`，表示阶段高低，用来在多把轮椅里挑最好的），全部可省略。

## 给附属模组开发者：新增一个阶段

三步：

**1. 注册阶段**（在你的模组构造函数里，任何时机都可以）

```java
WheelchairTier.Stats stats = new WheelchairTier.Stats();
stats.damageMultiplier = 4.0f;
stats.percentDamage = 0.20f;
stats.rideDamageReduction = 0.95f;
stats.canFly = true;
WheelchairTiers.register(new WheelchairTier(new ResourceLocation("myaddon", "star"), 3, stats));
```

**2. 注册物品**

```java
public static final RegistryObject<Item> STAR_WHEELCHAIR = ITEMS.register("wheelchair_star",
        () -> new WheelChairItem(new ResourceLocation("myaddon", "star"), new Item.Properties().stacksTo(1)));
```

给你的物品写好模型、贴图、名称，再加进创造模式物品栏和 Curios 的饰物栏标签（`data/curios/tags/items/charm.json`）。

**3. 写一张配方**，把低阶段轮椅升上去。普通的 `minecraft:smithing_transform` 或合成台配方即可。

完成。实体、战斗、不死庇护、饰品、飞行都会自动按新阶段的数值工作，不需要再写别的代码。

在你的 `build.gradle` 里把本模组的 jar 加为编译依赖即可（`compileOnly files("libs/wheelcha-1.0.0.jar")`，或等模组发布到 Maven 仓库后用仓库坐标）。

可用接口：

| 类 | 用途 |
|---|---|
| `WheelchairTiers` | 阶段登记处：`register`、`get`、`getOrDefault`、`itemFor`、`better` |
| `WheelchairTier` / `WheelchairTier.Stats` | 阶段对象和它的全部数值 |
| `WheelChairItem` | 轮椅物品，构造时传入阶段 id |
| `WheelchairConfig` | 读取当前配置值（飞行参数、功能开关） |

## 从源码构建

需要 JDK 17 和网络（首次构建要下载 Gradle、Forge、Minecraft 映射等）。不需要另外安装 Gradle，仓库自带启动器。

```bash
./gradlew build        # Windows: gradlew.bat build
```

产物在 `build/libs/wheelcha-<版本>.jar`，已经做过 reobf，可直接放进 mods。

常用任务：

| 命令 | 用途 |
|---|---|
| `./gradlew build` | 编译并打包 |
| `./gradlew runClient` | 启动开发客户端 |
| `./gradlew runServer` | 启动开发服务端 |

> 国内网络下 Gradle 和 Forge 的下载可能很慢。可以编辑 `gradle/wrapper/gradle-wrapper.properties` 里的
> `distributionUrl` 换成镜像，例如腾讯云的 `https://mirrors.cloud.tencent.com/gradle/gradle-8.10.2-bin.zip`。

`tools/` 下的 Python 脚本用来重新生成配置类资源（物品模型、名称、配方、物品贴图），改了之后运行 `python tools/gen_assets.py`。它们只是辅助工具，不参与构建。

## 目录结构

```
src/main/java/com/xiaojing/wheelcha/
├── WheelchaMod.java           模组入口：物品、实体、创造栏、配置、数据包监听
├── WheelchairTiers.java       阶段登记处（附属模组接口）
├── WheelchairConfig.java      配置文件定义
├── item/
│   ├── WheelchairTier.java    阶段对象与数值
│   └── WheelChairItem.java    轮椅物品
├── entity/WheelChairEntity.java   轮椅实体：骑乘、飞行、阶段同步
├── handler/WheelChairEvents.java  战斗、减伤、不死庇护、烟花加速、攻速
├── data/TierReloadListener.java   数据包里的阶段
├── compat/WheelchairCurios.java   Curios 适配
└── client/                        渲染器、按键
```

## 已知限制

- 实体外观是用代码画的简单几何体，不是精细模型。
- 只支持 Minecraft 1.20.1，其它版本需要重新移植。
- 轮子没有滚动动画。

## 许可

MIT，见 [LICENSE](LICENSE)。欢迎修改、二次开发、做附属。
