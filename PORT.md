# RykenSlimefunCustomizer — 27.3 静态配置兼容移植（第一版）

**目标：** Java 8、Paper/Spigot 1.12.2 API、同工作区 Slimefun 核心。不是原插件二进制补丁，也不是全量等价实现。编译时使用含核心内置 CSCoreLib 兼容类的核心产物（`BlockTicker` 的 `Config` 签名、`BlockMenuPreset` 的父类）；描述符只依赖 Slimefun。打包 `src/main/java` 的编译产物和 `src/main/resources`，不要包含 `test-packs`。

## 核对范围与状态

- 整合包目录 `1.21.11粘液科技/粘液生存整合包/server/plugins/` 下确认目标 `【RSC自定义粘液科技】RykenSlimefunCustomizer-27.3-Modified.jar`，文件清单大小 557263 字节。本次委派读取原包内容受限，**没有直接反编译或核验内部实现**。另参考工作区 `1.12.2_GeneticChickengineering/RSC功能对照清单.md` 中对同名版本 reader 的记录，未引入其插件或代码。
- 实际核对 `RykenSlimefunCustomizer/config.yml`、`addons/*/info.yml`（16 个目录，两个 Komutech 同 ID），抽查 `GLTC_联合协议`、`【海曼科技院】RSC_HaimanTech2`，以及备选包 `【AG科技】AgTech` 的组、物品、机器、菜单等字段。以这些真实 YAML 为兼容目标；不会扫描备选目录。
- 仅做源码/API 与配置静态核对，**未在本次委派内编译、打包或跑服**。下面是预期验收结果，不是实测记录。未改核心、未下载依赖、未执行包内脚本。

## 使用与隔离测试

空服不自动释放示例、不创建配置目录、不注册测试物品。只读 `plugins/RykenSlimefunCustomizer/addons/<目录>/` 下的固定文件。仅使用管理员审查过的可信 YAML（由 Bukkit YamlConfiguration 解析，非不可信数据沙箱）。停止服务器、先备份，配置变化后完整重启；不支持热重载。注册后核心会按自身逻辑保存物品、研究配置和方块数据，所以请用独立测试服，不要把以下样例直接放进生产服。

1. 仅在测试服复制本模块 **`test-packs/RSCBridgeTest/`** 整个目录至 `plugins/RykenSlimefunCustomizer/addons/RSCBridgeTest/`；确保 `info.yml` 就在这一层。开启核心 `URID.enable-tickers`，以 OP 运行 `/rsc list` 和 `/rsc info`（权限 `rsc.admin`）。预期 `RSCBridgeTest`，以及 `packs=1 groups=1 items=5 machines=2 processes=3 researches=0 warnings=0`。空根目录时上述值均为 0。
2. 指南中找到 `RSC Bridge Test`。强化合成台 1 基格号 2/5/8 竖排纸、铁锭、纸，得到 2 个 `RSC_TEST_PLATE`。4/5/6 横排板、活塞、板，得到 `RSC_TEST_PRESS`。也可用核心的管理员给物品功能按 ID 获取。
3. 放置并右击 `RSC_TEST_PRESS`，普通点击把 2 个板分放到 0 基输入槽 10、11。预期 4 次 SF tick 后在 15/16 得到一个 `RSC_TEST_DUST`，普通铁锭不能替代板。再次放木棍和 2 圆石应产 1 砂砾，木棍不消耗。泥土的 `forDisplay` 配方不得出钻石。装满输出后应暂停；关闭菜单、拆机时应掉回输入输出，不掉装饰。
4. 管理员取得 `RSC_TEST_SOURCE`（无配方）并放置，每 5 SF tick 输出一块测试板；`RSC_TEST_CELL` 为 512 J 电容，接入核心电网验证。上述两台测试机器无需电力。若需验证耗电，另在干净副本将压机 `capacity` 改 64、`energyPerCraft` 改 4，观察断电暂停、充电运行。
5. 可在副本将压机配方中的板改为不存在的 SF ID，重启后应警告且不生成缺原料的合成。删除示例前先回收机器；彻底清理用测试前的备份（核心保存的配置不由本模块删除）。

## 已实现

- UTF-8 `info.yml` 的 `id`、`depends` 拓扑排序、`pluginDepends` 存在性检查、`enabled`。目录名排序，重复包/物品取首个定义，缺依赖或循环有警告。默认 `strict-plugin-depends: true`；在数据目录手动配置 `config.yml` 为 `false` 可只告警缺失的 Bukkit 插件，**不会补齐其物品或行为**。`debug: true` 打开第 40 条以后的完整诊断。`/rsc info` 计数的 packs 表示进入扫描的包，items 包含机器和电容，不表示每个文件均兼容。
- `groups.yml` 的 `item` 和 `tier`；`nested/sub` 平铺，仅在首个物品注册时创建指南分类。无效组图标回退书本，物品未知材质不回退。`items.yml` 的 `item_group`、`item`、`name/lore/glow`、`enchants`（旧版键名映射表）、`amount`、`hidden`、`placeable`、`lateInit`，原 ID 不改名。`&` 色码，剥离 RGB；部分 1.13+ 材质映射为 1.12 名称和 data。展示材质的 `skull_hash/skull_base64/skull_url` 降级为普通玩家头，不联网，不把纹理头配方降为任意头。
- 稀疏 1 基 `recipe.1`…`recipe.9`，原版 `mc` 或已注册 `slimefun` 引用，支持前向引用重试。`amount` 优先于 `item.amount` 作为合成产量；注册基准物品数量为 1。核心 `RecipeType` 常量按核心能力注册，`recipe_types.yml` 为自定义指南图标，**仅展示，不自动产生机器工艺**。`NULL`、省略类型或无材料的合成不注册全空机器配方；无效材料/类型、循环引用不删除单格来凑配方。`researches.yml` 支持 `id/name/levelCost/items`，只绑定未关联研究的本插件物品。
- `recipe_machines.yml` 和带静态 `recipes` 的 `machines.yml`，按顺序匹配无序多输入、多输出、跨格数量、重复需求、`noConsume`、`forDisplay` 跳过、`chance`、`chooseOne`。按 `max(1, ceil(2 × seconds / speed))` 个核心 tick 运行；`energyPerCraft` 解释为每工作 tick 扣电，容量不足拒绝配置。`mat_generators.yml` 的 `tickRate/outputItem/status/per`、`capacitors.yml` 的 `capacity`。电网接核心 `ChargableBlock` / `EnergyNet`。输出空间以最大可能产出预留，工作完成时才扣料；没有可执行工艺的机器不生产并告警。
- `menus.yml` 按机器同名 ID 读取 `title/slots/progressbar`。`input/output` 为 0 基槽位数组，无配置默认 10、11 / 15、16。复用核心菜单、存储、右击、同步 ticker、货运槽和玩家拆机掉落。限制顶部非输入槽插入、拖拽和背包快捷转移；用普通点击投料。

## 已知差异与缺口

- 不加载脚本或命令、不下载依赖/示例/更新；脚本驱动的机器直接跳过。未实现原版编辑器、打包与热加载、嵌套父页与按钮、独立菜单、`saveditem` 或外部平台、模型/纹理/组件/NBT、完整附魔属性、脚本物品、食品护甲特效、掉落、GEO/世界生成、发电机/太阳能、模板/联动/多方块/工作台等其它 reader。额外字段不一定会告警，不能直接宣称整个整合包可用。
- 仅启动期间解析，外部附属须已注册其物品；不等待后来启用的插件。声明插件依赖只检查插件存在而非启用成功。重复 YAML 键遵从 Bukkit 解析器。材质名不全面，现代独有材料或未移植附属会令相关项连带跳过；同种外观的头不保留纹理。`glow` 用隐藏耐久附魔模拟。`recipe_type` 的最终匹配、数量支持和机器行为取决于核心，不保证所有类型都是可合成的。
- 机器进度在内存中，重启重置，已耗电不返还；输入输出随核心存储。概率按百分比独立掷骰；`chooseOne` 使用累计权重，总和不足 100 留空、超过 100 归一化。进度用彩色玻璃百分比，未复刻 `progressBarItem`、动态脚本、不消耗专槽、显示全部机器工艺、爆炸/机器人拆除等。节拍、概率语义取自配置推断，尚未与原 JAR 逐项对照。大包启动耗时与内存、老核心异步货运/电网并发、区块卸载及重启持久性需实服压测。
