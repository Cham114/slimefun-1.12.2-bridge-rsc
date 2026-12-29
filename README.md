[简体中文](README.md) | [English](README.en.md)

# RykenSlimefunCustomizer 27.3 兼容移植

本仓库是 RykenSlimefunCustomizer（RSC）27.3 的静态配置兼容移植，面向 Paper / Spigot 1.12.2 与 Slimefun 1.12.2 Bridge 核心，使用 Java 8 编译和运行。它按 RSC 的 YAML 数据包格式读取配置，并注册其中受支持的一组物品、配方、机器、发电机、电容和研究。这不是原插件的完整实现：本模块自身不内置任何物品，所有内容都来自数据目录中的配置包。实际核对范围、预期验收步骤和已知缺口见 [PORT.md](PORT.md)。

## 已支持的功能

**数据包加载**

- 读取 `addons/<pack>/` 下的 UTF-8 `info.yml`，支持 `id`、`depends`（拓扑排序）、`pluginDepends`（插件存在性检查）和 `enabled`。按目录名排序，重复的包或物品取首个定义；缺少依赖或存在循环依赖时会告警。
- 默认 `strict-plugin-depends: true`。可在数据目录手动创建 `config.yml` 并设为 `false`，把缺失的 Bukkit 插件仅降级为告警；这不会补齐该插件提供的物品或行为。`debug: true` 输出全部诊断，否则默认只输出前 40 条警告。
- 空数据目录不会生成示例包或配置目录，也不会注册任何物品；只读取管理员审查过的可信 YAML 文件。

**物品与分组**

- `groups.yml` 的 `item` 和 `tier`；`nested` / `sub` 分组会平铺，并在首个物品注册时创建指南分类。无效的组图标回退为书本，未知的物品材质不会回退。
- `items.yml` 的 `item_group`、`item`、`name` / `lore` / `glow`、`enchants`（旧版键名映射）、`amount`、`hidden`、`placeable`、`lateInit`。保留原始物品 ID。
- 支持 `&` 色码并剥离 RGB 色；部分 1.13+ 材质会映射为 1.12 的名称和 data 值。`skull_hash` / `skull_base64` / `skull_url` 降级为普通玩家头，不会联网，也不会把纹理头配方降为任意头。

**配方与研究**

- 支持稀疏的 1 基 `recipe.1` … `recipe.9`，材料可以是原版 `mc` 或已注册的 `slimefun` 引用，并支持前向引用重试。`amount` 优先于 `item.amount` 作为合成产量，基准物品数量为 1。
- 按核心实际提供的 `RecipeType` 注册类型；`recipe_types.yml` 只提供自定义指南图标，不自动产生机器工艺。类型为 `NULL`、省略类型或没有材料的配方不会注册为空机器配方；无效材料、无效类型和循环引用不会被强行删格凑数。
- `researches.yml` 支持 `id` / `name` / `levelCost` / `items`，只绑定尚未关联研究的本插件物品。

**机器、发电机与电容**

- `recipe_machines.yml` 以及 `machines.yml` 中的静态 `recipes` 支持无序多输入、多输出、跨槽数量、重复需求、`noConsume`、`forDisplay`（跳过不执行）、`chance` 和 `chooseOne`。
- 机器按 `max(1, ceil(2 × seconds / speed))` 个核心 tick 运行；`energyPerCraft` 按每个工作 tick 扣电解释，能量容量不足时拒绝该配置。
- `mat_generators.yml` 支持 `tickRate` / `outputItem` / `status` / `per`；`capacitors.yml` 支持 `capacity`。电网接入核心的 `ChargableBlock` / `EnergyNet`。
- 输出空间按最大可能产出预留，工作完成时才消耗原料。没有可执行工艺的机器不会生产，并会告警。

**菜单与交互**

- `menus.yml` 按机器同名 ID 读取 `title` / `slots` / `progressbar`。`input` / `output` 是 0 基槽位数组，未配置时默认输入 10、11，输出 15、16。
- 复用核心的菜单、存储、右击、同步 ticker、货运槽和玩家拆机掉落。限制向顶部非输入槽插入、拖拽以及背包快捷转移；投料使用普通点击。

## 环境要求

- Paper 或 Spigot 1.12.2。
- Java 8。
- 与本附属属于同一发布系列的 Slimefun 1.12.2 Bridge 核心（核心编译产物已提供所需的 CSCoreLib 兼容类）。
- 不需要额外安装 CS-CoreLib。
- 运行时不需要原版 RSC 插件。

## 安装

1. 将核心 jar 与本模块的 `RykenSlimefunCustomizer-Bridge.1.jar` 一起放入服务器的 `plugins/` 目录。
2. 重启服务器。本模块只读取 `plugins/RykenSlimefunCustomizer/addons/<pack>/` 下的 YAML，不会自动下载或生成数据包。空数据目录下不会注册物品。
3. 配置变更后必须完整重启服务器，不支持热重载。
4. 建议先在独立测试服验证并备份。物品、研究配置和方块数据会由核心按其自身逻辑保存，本模块不会清理这些数据。

测试时，将仓库中的 `test-packs/RSCBridgeTest/` 整个目录复制到 `plugins/RykenSlimefunCustomizer/addons/RSCBridgeTest/`，并确保 `info.yml` 就在该层目录中。

## 从源码构建

构建机需要 JDK 8 和 Python 3。

```bash
git clone https://github.com/Cham114/slimefun-1.12.2-bridge.git slimefun-work
git clone <本仓库地址> slimefun-work/addons/RykenSlimefunCustomizer
cd slimefun-work/core
python build.py --addons --test
```

构建产物为 `core/dist/RykenSlimefunCustomizer-Bridge.1.jar`，同目录下会有核心 jar。`build.py` 会编译 `addons/` 下的所有附属；如果只放入了本附属，构建结果就是核心加本附属。jar 只包含 `src/main/java` 的编译产物和 `src/main/resources`，不会包含 `test-packs/`。

## 测试包与命令

- `/rsc list`：列出已进入扫描的数据包。
- `/rsc info`：输出加载摘要；不带参数执行 `/rsc` 也会显示摘要。两条命令都需要权限 `rsc.admin`（默认 OP）。
- 将 `test-packs/RSCBridgeTest/` 安装为 `addons/RSCBridgeTest` 并重启后，PORT.md 记录的预期摘要为 `RSCBridgeTest` 以及 `packs=1 groups=1 items=5 machines=2 processes=3 researches=0 warnings=0`。其中 `items` 包含机器和电容。这些是 PORT.md 中的预期验收值，不是实机实测记录；空数据根目录下各项计数均为 0。
- 测试用机器需要开启核心的 `URID.enable-tickers`。该测试包的详细验收步骤（强化合成台、压机、发电机和电容）见 [PORT.md](PORT.md)。

## 仓库结构

```text
PORT.md                    移植范围、核对记录与已知缺口
src/main/java/port/rsc/    Java 源码
src/main/resources/        plugin.yml、config.yml
test-packs/RSCBridgeTest/  可选测试数据包（不会打进 jar）
README.md / README.en.md   中文 / 英文说明
```

## 范围与限制

本模块是配置驱动的兼容层，不是 RSC 的完整替代。尚未实现或不支持的内容包括：脚本与命令、依赖 / 示例 / 更新下载、原版编辑器、打包与热加载、嵌套父页与按钮、独立菜单、`saveditem` 或外部平台、模型 / 纹理 / 组件 / NBT、完整附魔属性、脚本物品、食品护甲特效、掉落、GEO / 世界生成、发电机 / 太阳能、模板 / 联动 / 多方块 / 工作台等其他 reader；脚本驱动的机器会被直接跳过。额外字段不一定会告警，因此不能据此宣称整个整合包可用。

其他限制：

- 只在启动期间解析配置，外部附属必须已经注册其物品，不会等待后来启用的插件；`pluginDepends` 只检查插件是否存在，不保证插件启用成功。
- 材质名映射不完整；现代独有材质或未移植附属可能导致相关项被连带跳过。同种外观的自定义头不保留纹理；`glow` 用隐藏的耐久附魔模拟。
- `recipe_type` 的最终匹配、数量支持和机器行为取决于核心，不保证所有类型都可合成。
- 机器进度保存在内存中，重启后重置，已消耗的电量不返还；输入和输出由核心存储。概率按百分比独立判定；`chooseOne` 使用累计权重，总和不足 100 时留空，超过 100 时归一化。
- 进度以彩色玻璃百分比显示，未复刻 `progressBarItem`、动态脚本、不消耗专槽、显示全部机器工艺、爆炸 / 机器人拆除等行为。节拍和概率语义来自配置推断，尚未与原 JAR 逐项对照。
- 大包启动耗时与内存、老核心的异步货运 / 电网并发、区块卸载和重启持久性仍需在真实服务器上压测。

完整差异说明请以 [PORT.md](PORT.md) 为准。

## 相关仓库

- 核心仓库：[Cham114/slimefun-1.12.2-bridge](https://github.com/Cham114/slimefun-1.12.2-bridge)
