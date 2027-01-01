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

---

## ⚔️ BOSS 战

模组自带三个 BOSS，分布在主世界、下界和末地，击败它们掉落核心材料用于升级轮椅。

### 铸魂铁匠（Soulforge Overseer）

**位置**：下界荒地（Nether Wastes）  
**血量**：140 | **碰撞箱**：2.2 × 2.8  
**掉落**：铸魂金核 ×1-2（下界合金轮椅必需材料）

**外观**：由熔岩与黑金构成的悬浮 Construct，手持比它还大的铸锤。153 个模型部件，包含重甲、熔炉核心、面罩和巨锤。

**技能**：
- **铸锤下砸 AOE**：水平 4 格内触发，前摇 8 刻后砸锤，半径 3 格、8 点伤害、冷却 80 刻
- **熔火灼烧**：砸锤命中附带 3 秒点燃
- **火焰区域**：砸点生成半径 2 格的火圈，持续 60 刻，每 20 刻 2 点火焰伤害
- **半血召唤**：血量首次跌破 50% 召唤 2 只烈焰人（一次性）
- **近战推击**：前摇 6 刻后命中，10 点接触伤害

**动画**：悬浮呼吸、面罩点头、举锤 +55° → 落锤 -70° → 回弹、近战前冲 0.35 格。熔岩橙 `0xFF7A1A` 主题粒子特效。

---

### 坠月龙嗣（Void Dragonkin）

**位置**：末地外岛（End Highlands）  
**血量**：180 | **碰撞箱**：2.5 × 2.0  
**掉落**：龙髓晶 ×1-2（龙轮椅必需材料）

**外观**：末月陨落之夜坠落的幼龙，虚空能量把碎骨缝歪长成骨刺。245 个模型部件，不对称坏翅膀（左翼断翅 + 碎膜，右翼残膜 + 前缘骨刺），紫色骨刺和虚空晶簇。

**技能**：
- **虚空晶弹**：20 格内索敌，蓄力 8 刻后发射紫色晶弹，命中造成 4 点无视护甲真伤
- **蚀月状态**：血量 <50% 触发——移速 +30%、攻击冷却 20→14 刻、晶弹冷却 60→40 刻
- **撕咬**：前摇 6 刻后命中，8 点接触伤害，目标退到攻击距离 +0.6 格外可躲避
- **空中追击**：28 格内玩家会俯冲追击

**动画**：双翼扇动（周期 21 刻，幅度随速度 9°→22°）、左断翅幅度 60%、身体俯仰（-24°~+16°）、尾巴摆动、撕咬前冲 0.6 格、晶弹蓄力抬头。虚空紫 `0x9E4DD9` 主题粒子特效。

---

### 图腾怨灵（Totem Wraith）

**位置**：主世界平原（Plains）  
**血量**：80 | **碰撞箱**：1.8 × 2.4  
**掉落**：凝魂图腾 ×1-2（不死图腾替代品）

**外观**：漂浮的灵体，神环 + 面具 + 灵核 + 悬浮袍片。206 个模型部件，神环持续旋转，袍片移动时后拖。

**技能**：
- **虚化无敌**：被玩家攻击后虚化 20 刻，期间免疫玩家攻击（内置冷却 40 刻）
- **死亡爆炸**：死亡时半径 2 格内玩家受 4 点伤害，不破坏方块
- **瞬移**：12 格外触发，缩身 8 刻后瞬移贴近玩家
- **接触伤害**：前摇 6 刻后命中，6 点伤害

**动画**：悬浮 ±0.10 格、袍片飘动、神环旋转（30°/秒）、面具点头、瞬移缩身放大、虚化抖动。青色 `0x8FD9D9` 主题粒子特效。

---

### 祭坛召唤

找不到 BOSS 时可以用祭坛召唤：

| BOSS | 祭坛 | 召唤材料 |
|---|---|---|
| 铸魂铁匠 | 铸魂祭坛 | 下界合金锭 |
| 坠月龙嗣 | 龙嗣祭坛 | 末影水晶 |
| 图腾怨灵 | 怨灵祭坛 | 不死图腾 |

祭坛配方见 `配方` 章节。

---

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

### 轮椅三阶段数值

```toml
[tier.diamond]
    damage_multiplier = 1.25         # 伤害倍率
    percent_damage = 0.02            # 附加目标最大生命的比例（真实伤害）
    attack_speed_bonus = 0.2         # 攻速加成
    ride_damage_reduction = 0.25     # 骑乘减伤，1.0 = 完全无敌
    totem_cooldown_seconds = 120     # 不死庇护冷却
    can_fly = false                  # 能否跳跃和飞行
    boost_power = 1.0                # 烟花加速强度
    accent_color = 9296370           # 外观点缀色 0xRRGGBB

[tier.netherite]
    damage_multiplier = 1.6
    percent_damage = 0.04
    attack_speed_bonus = 0.4
    ride_damage_reduction = 0.5
    totem_cooldown_seconds = 120
    can_fly = false
    boost_power = 1.0
    accent_color = 13819176

[tier.dragon]
    damage_multiplier = 2.2
    percent_damage = 0.07
    attack_speed_bonus = 0.6
    ride_damage_reduction = 0.75
    totem_cooldown_seconds = 120
    can_fly = true
    boost_power = 1.2
    accent_color = 10284792
```

### 飞行参数

```toml
[flight]                # 所有能飞的阶段共用
    launch_speed = 1.2   # 开启飞行时的初速
    thrust = 0.05        # 平飞持续加速度
    max_speed = 1.5      # 水平速度上限（格/刻）
    gravity_scale = 0.5  # 相对原版鞘翅的重力

[jump]                  # 固定高度，不随按住空格的时长变化
    strength = 0.8       # 跳跃力度，越大跳得越高
```

### 功能开关

```toml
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

在你的 `build.gradle` 里把本模组的 jar 加为编译依赖即可（`compileOnly files("libs/wheelcha-1.1.0.jar")`，或等模组发布到 Maven 仓库后用仓库坐标）。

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

`tools/` 下的 Python 脚本用来重新生成资源，它们只是辅助工具，不参与构建：

| 脚本 | 用途 |
|---|---|
| `python tools/gen_assets.py` | 物品模型、名称、配方、Curios 标签 |
| `python tools/gen_item_textures.py` | 三个阶段的 16×16 物品贴图（把金色像素换成阶段色） |
| `python tools/gen_entity_models.py` | 三个阶段的**实体模型 JSON**（`assets/wheelcha/models/entity/`）和 **128×128 实体贴图图集**（`assets/wheelcha/textures/entity/`） |
| `python tools/preview_entity_models.py [输出目录]` | 离线预览：不开游戏，直接读上面的 JSON 和图集，软渲染出三视图 PNG（默认写到 `preview/`） |

改实体外观的流程：改 `gen_entity_models.py` 里的几何 / 贴图函数 → 重新运行它 → 用 `preview_entity_models.py` 看效果 → `gradlew build`。

## 实体模型

三个阶段的轮椅各有自己的一套模型和贴图，都是 `gen_entity_models.py` 生成的：

| 阶段 | 造型 | 贴图 |
|---|---|---|
| 钻石 | 竞速轻量：五辐涡轮轮、亮面座下气动舱、尾翼式侧板、靠背冰晶菱形徽记（发光） | 冷调碳纤维 + 打孔皮 + 明亮式切割宝石 |
| 下界合金 | 黑金装甲：八辐粗轮、带金色脊线的弧形挡泥板、侧装甲裙板、靠背金冠四芒星（发光） | 暖调碳纤维 + 菱形绗缝皮 + 四芒星 |
| 龙 | 龙翼：每侧 4 片后掠翼刃、两根龙角 + 中央脊鳍、尾翼、靠背龙眼核心（发光）、轮毂紫瞳 | 鳞片碳纤维 + 鳞片皮 + 竖瞳龙眼 |

- 模型文件：`assets/wheelcha/models/entity/wheelchair_<阶段路径>.json`，是本模组自己的简单格式（`box` / `cyl` / `torus` 三种图元 + 材质名 + 可选旋转；带 `spin` 的组渲染时绕 X 轴滚动）。格式说明写在 `gen_entity_models.py` 顶部。
- 贴图：`assets/wheelcha/textures/entity/wheelchair_<阶段路径>.png`，128×128 的 4×4 图集，每格 32px 一种材质。带 tint 的材质（`accent*`、`hub`、`glow`、`gem`）画成灰度，渲染时乘阶段的 `accent_color`，所以改配置/数据包的点缀色，车架、轮毂、徽记、发光件会跟着变色；`glow` / `gem` 用 `RenderType.eyes` 单独画一遍，不受光照影响。
- 车轮：后大轮和前万向轮是 `spin` 组，按实体水平走过的距离累计转角（转角 = 距离 / 半径），推着走、骑着走都会滚。
- **座位对齐**：玩家骑上来用的是原版骑乘姿势（腿前伸、手臂前伸），髋部在玩家原点上方 0.704 格。`WheelChairEntity.getPassengersRidingOffset()` 返回 `0.23`，让髋部正好落在座垫上（默认的「身高×0.75」会让玩家悬空半格）。如果改了模型里座垫顶面的高度（现在是 y≈0.586），这个常量要跟着改：新值 = 座垫顶面高度 − 0.354。
- **附属模组 / 数据包新阶段**：没有专属模型文件时自动退回下界合金的外观（颜色仍按你的 `accent_color` 染）。想要自己的模型，就在你的模组里放
  `assets/<你的命名空间>/models/entity/wheelchair_<阶段路径>.json` 和 `assets/<你的命名空间>/textures/entity/wheelchair_<阶段路径>.png`（照抄一份自带 JSON 改一改也行）。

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
└── client/
    ├── WheelChairRenderer.java    画模型：盒子/圆柱/圆环、按阶段染色、自发光第二遍、车轮滚动
    ├── WheelChairModel.java       读实体模型 JSON（带缓存，缺模型时退回下界合金）
    └── …                          按键、客户端钩子
```

## 已知限制

- 实体模型是盒子 / 圆柱 / 圆环拼的低多边形风格，不是 Blockbench 那种自由曲面模型。
- 只支持 Minecraft 1.20.1，其它版本需要重新移植。
- 轮椅在飞行时轮子也按水平位移滚动；没有单独的转向/倾斜动画。

## 许可

MIT，见 [LICENSE](LICENSE)。欢迎修改、二次开发、做附属。
