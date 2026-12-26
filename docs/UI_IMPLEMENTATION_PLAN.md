# AniShelf Android · M3E 分批实施计划

2026-12-26　|　B0–B7 已交付，真机验收按项记录　|　[审计依据与问题编号](UI_AUDIT.md)

首批按本机 `android/main` 的 0.1.14（`56486ff0`）开始实施，B3 改用用户指定的本机 0.1.15（16）构建源码，叠加 B1 主题和 B2 公共组件，产出 0.1.16（17）。规范见 [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md)。基线和改动版的 JVM 测试、Debug 编译已通过。完整 Lint 在两版均遇到库检测器兼容性问题。验证记录见 [Android Expressive theme](../docs-ai/061-android-expressive-theme/001-action.md)。

B2 按 A02 → A09 → A10 → A11 的顺序修复。搜索接入后共 15 处连接选择组。A19 已移除无调用的通用组件，独立旧弹出菜单仍未接入，留给 B3 统一核对。详见[第二批变更与验收](../docs-ai/061-android-expressive-theme/002-shared-controls.md)。实机结果与完整 Gradle Lint 仍待补齐。

B3 已实施长分季、危险操作确认、菜单、面板与消息修复。版本核对、调用范围、未解决风险与验收路径见[第三批记录](../docs-ai/061-android-expressive-theme/003-overlays.md)。B4 从 0.1.16 工作树继续，保留 0.1.15 的沉浸头部、四项快捷操作和笔记配色。

B4 输出 0.1.17（18），统一悬浮标签与侧按钮的避让、普通返回按钮和搜索键盘边距。已复查全部路由与九个设置入口，详情保持原结构。验证范围见[第四批记录](../docs-ai/061-android-expressive-theme/004-navigation.md)。

B5 从本地 0.1.20 继续，输出 0.1.21（22），随后在 0.1.22（23）修复分类 Tab 首帧崩溃，用户已实机验证。首次读取等待与记录失效分开，搜索、时间表和分集的失败保留就地重试，单集顶栏固定。断网、权限变更和滚动仍需真机验收。[状态与恢复记录](../docs-ai/061-android-expressive-theme/006-content-recovery.md)。

B6 从本地 0.1.22 继续，输出 Debug 0.1.23（24）。入口为设置 → 关于 → Debug 组件展示台。展示使用本地样本，支持浅色、深色、动态色、320dp 和大字体。Cover Flow 预览复用生产过渡，并可进入真实资料库核对。

B7 以 0.1.26（27）构建。Debug 和 Release 组装通过，45 项 JVM 测试通过。独立 SDK Lint 报告 0 错误、76 警告。Gradle Lint 的库检测器仍崩溃。真机核对了已安装版本并做只读冒烟，完整设备矩阵仍按下方清单保留。[B7 记录](../docs-ai/061-android-expressive-theme/010-final-verification.md)。

## 1. 范围与交付条件

- 仅手机竖屏。保留沉浸式详情设计意图、磁贴、Cover Flow、悬浮导航、九个设置入口、首次设置、笔记和全部已有操作。维持已有横屏代码，不新增横屏或平板适配。保持 Compose Material 3 技术栈，不引入 Miuix 或 MaterialGlass。
- UI 使用现有 ViewModel 与回调。需区分加载、空、错误时可在表现层增加明确状态。若必须改变核心查询、调度、保存或同步行为，列出差异后另行申请。Room 17、JSON、.mallib、签名材料、包名和业务数据保持原状。不得用卸载、清数据或降级来解决安装问题。
- 只在本地 Android 项目和相关文档中工作。不从 GitHub 同步，不向原作者提交，不主动提交、推送或合并。实施前复核本地 HEAD 和未提交改动，发现工作树变化则重对行号和入口。
- **版本决策**。用户指定的 0.1.15 已确定详情头部基线。继续保留记录磁贴和分集入口。依赖升级先做独立兼容性试验，再决定是否合入。

## 2. 批次和退出条件

| 批次 | 对应问题与交付 | 本批完成条件 |
|---|---|---|
| B0 基线与规范 | A20。复核工具链、依赖图和实验接口，跑基线检查。按仓库写作规则在实质改动前记录设计决策。创建 `docs/DESIGN_SYSTEM.md`，内含组件目录、调用清单、适用与禁用场景、主题角色、交互、例外、测试和负责人所在文件。 | 记录现有测试、Lint、版本和设备基线。已知故障与新回归可区分。依赖试验单独成批，不阻塞现有 API 能做的修复。 |
| B1 主题 | A01、A08、A16。先修复颜色角色和前景，再让 AniShelfTheme 统一提供 MaterialExpressiveTheme、Typography、Shapes 与 MotionScheme。ExpressivePage 仅保留确需的局部覆盖。建立少量容器、间距和沉浸色定义。 | 六种自选色、黑白、动态色与系统回退均可读。检查详情作品色、Cover Flow 进入/退出、系统栏图标、长文字和主题切换，无重复颜色修正或闪色。 |
| B2 公共组件 | A02、A09–A11、A19。先更新 ExpressiveUi、Components、GroupedList 和 Haptics 的职责，再改 14 个选择调用点及搜索、分类、设置、笔记、日期、评分、追踪、进度、海报。核实未用实现。 | 半星、清除、松手提交、自动换行、禁用、忙碌与键盘路径有测试。单选与多选可读，图片无路径和加载失败都有回退。删除候选先证明无使用方。 |
| B3 弹层和反馈 | A04、A05、A12、A13。对照初始审计和 0.1.15 实际入口，逐一检查确认框、表单、日期框、6 个锚点菜单、详情页内菜单、7 个面板实现和全部消息入口。长分季列表优先。 | 30 季末项可达。长按平台子菜单、日期取消、分类保存锁、失败重试、草稿退出和返回重开分集均保持。危险操作说明后果，取消不写数据。 |
| B4 导航与页面 | A03、A13–A16。整合悬浮动作与 Insets，处理选中语义、标题栏、手势、首启、九项设置、统计、分类、时间表、笔记、搜索、作品和单集。 | 按下方清单走完 12 条路由。边界宽度无按钮重叠，末行与提示可达。TalkBack 可换片、打开、长按，返回位置与原有状态一致。 |
| B5 状态与恢复 | A06、A07、A17、A18。先复用已有空态和进度模式，按页面区分初次加载、已有数据刷新、确实为空、无匹配、缺配置、权限受限、请求失败和记录失效。 | 不把失败显示为无结果，不把未知网络错误断言为离线。重试只针对失败任务。保留本地内容、查询、选项和草稿，提醒不作无依据的送达承诺。 |
| B6 Debug 展示台 | A20。以 B1–B5 的实际组件制作 Gallery，使用本地虚构数据。 | Debug 可进入且可操作，Release 合并清单、类、资源与路由不含调试入口。切换展示状态不写正式偏好或数据库。 |
| B7 验证与交付 | 全项。复跑编译、Lint、JVM、必要的真机 UI 测试与回归，生成可安装 Debug APK。 | 附变更记录、测试与 Lint 明细、APK 包名/版本/签名核对和 SHA-256、设备证据、未解决问题及偏差。未测项明确保留，不宣布全局达标。 |

每批按“公共组件 → 全部调用点 → 复扫遗漏 → 受影响测试 → 对照实机”的顺序收尾。各批保留独立文件清单和可逆差异，只撤回本批修改，不覆盖其他本地工作。P1 先于同批视觉润色。B3 的危险操作和 B5 的提醒确认应在试用包交付前完成。

## 3. 设计系统拟采用的规则

B0–B7 的实际实现见设计规范，后续批次按以下方案规划。尺寸来自本地现状，Google 的通用要求和 AniShelf 的设计选择分开记录。

| 职责 | 优先实现与复用边界 |
|---|---|
| 主题与层级 | 以[Material 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3)为基础。明确 surfaceContainer 各层、强调与 on 色对、危险色、禁用、图片遮罩及系统栏。用已定义的标题、正文和标签层级。页面常用边距16dp，分组间缝2dp、外20/内4dp 为候选默认值，磁贴、图片与重点卡单列例外。 |
| 选择和操作 | 遵循[按钮](https://developer.android.com/develop/ui/compose/components/button)、[按钮组](https://developer.android.com/develop/ui/compose/components/button-group)与[单选](https://developer.android.com/develop/ui/compose/components/radio-button)的职责。优先用 Button、FilledTonalButton、TextButton、IconButton、ToggleButton、FilterChip、Switch。保留 ChoiceButtons 的测宽与整行开关，多选不套单选。禁用时不触发回调或触感。 |
| 输入和等待 | 参考[文本输入](https://developer.android.com/develop/ui/compose/text/user-input)与[进度指示](https://developer.android.com/develop/ui/compose/components/progress)。搜索、带标签表单、密码和笔记分别处理。整页等待可用 LoadingIndicator，按钮内部保留尺寸稳定的小指示器，已知进度传比例，刷新保留内容。避免为追求表现力让每处进度都持续动。 |
| 反馈 | [Dialog](https://developer.android.com/develop/ui/compose/components/dialog)处理重要确认和短输入，[Menu](https://developer.android.com/develop/ui/compose/components/menu)处理锚点附近的短操作，[ModalBottomSheet](https://developer.android.com/develop/ui/compose/components/bottom-sheets)处理多项选择与滚动详情，关闭后移出组合。[Snackbar](https://developer.android.com/develop/ui/compose/components/snackbar)用于短暂反馈，需用户修复的问题保留在原处。 |
| 导航与语义 | 按[应用栏](https://developer.android.com/develop/ui/compose/components/app-bars)与[系统 Insets](https://developer.android.com/develop/ui/compose/system/insets)分配安全区域。按[手势层级](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures)和[语义](https://developer.android.com/develop/ui/compose/accessibility/semantics)为自绘交互提供等价操作，方向图标按需镜像，装饰图不重复播报。触区至少48×48dp，普通小字至少4.5∶1、大字至少3∶1。 |
| 特色组件 | Cover Flow 的几何、反射、吸附和暗场，详情的图像、Logo、局部配色及记录磁贴，悬浮导航和半星值有专门交互。保留自定义结构，官方组件能满足时只替换内部控件。避免引入通用页面框架或为每个官方组件增加包装。 |

### Debug Gallery

采用[构建变体专用源码集](https://developer.android.com/build/build-variants)。Gallery 页面、模拟数据和入口实现放在 `android/app/src/debug/`，在“设置 → 关于”提供仅 Debug 可见的入口。主代码只调用小型插槽，`src/release/` 提供同签名空实现，不注册公开深链。检查 Release 合并清单与 DEX，确保展示台实现和样本均未打包。

- 展示色板、字号、形状、间距、按钮、连接选择组、开关、表单、搜索、进度、分组行、海报、星级、滑块、磁贴、浮层、消息、导航与状态页。使用生产组件和模拟回调，禁止复制一套展示专用控件。
- 允许切换默认、按下、选中、禁用、加载、成功、空、长文本、错误与重试。支持跟随系统、强制浅/深、Android 12+ 动态色、旧系统回退、六种强调色、黑白、亮暗剧照、字体缩放和已有减少动画设置。
- 组件样本使用局部状态，不改 AppContainer、真实库、授权、备份和服务配置。对涉及真实业务的动作只显示模拟结果。

## 4. 验证与实机验收

从本地仓库的 `android/` 目录运行以下命令。每批记录实际执行项与结果。

```sh
./gradlew :app:dependencies --configuration debugRuntimeClasspath
./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency androidx.compose.material3:material3
./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency androidx.compose.runtime:runtime
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- 用 `app/build/reports/` 中的报告核对测试数、失败和 Lint 级别，比较基线与增量，Release 仅本地检查隔离。覆盖现有六类 JVM 测试。新增最小测试集覆盖颜色合成和对比度、选择换行边界、评分往返、空和错误状态分流。新增 Compose 语义测试覆盖 Tab、半星、日期、长面板、警示取消和保存锁。按[无障碍测试指南](https://developer.android.com/develop/ui/compose/accessibility/testing)核实当前依赖兼容后启用自动检查。
- 仅连接指定实体手机。先核对包名 `dev.davidhua.anishelf`、已装版本码和证书。若手机版本高于本地基线或签名不符，停止覆盖，记录原因，保留现有安装与数据。使用匹配的本地调试签名，密钥不进仓库和交付包。具备隔离的测试数据且已配置测试运行器后，仅对选定实体设备执行 `./gradlew :app:connectedDebugAndroidTest`。不使用模拟器。
- APK 预计为 `app/build/outputs/apk/debug/app-debug.apk`，交付前使用 apksigner 验证签名并核对包元数据。测试前后对照资料库数量、抽样评分与分季进度、分类归属、收藏、笔记及插图、提醒和备份可读性。清空、覆盖导入、首次运行和删除确认的实际提交只使用隔离测试库。真实资料库只验证取消路径，禁止用真实凭据和私人内容制作展示样本。

### 待执行清单

每项填写设备与系统、可用宽度、字体倍率、主题、操作、预期、实际、截图或测试记录。结果记为通过、失败、未测或不适用。手机竖屏覆盖实际可用的小屏和常规宽度，目标 320/360/412dp。缺少对应物理设备时可用 Gallery 限宽辅助排查，并明确未完成的设备验证。

- [ ] **外观**。浅/深、动态/回退、黑白、六强调色、极亮/暗剧照。字体 1.0、1.3、2.0，磁贴边界另测 1.25 和 310dp。检查对比、截断、状态栏和手势/三键区域。
- [ ] **首启与设置**。四步前进、返回、跳过、密钥遮罩和验证。九页逐一打开，含概况零值、通知拒绝、提醒编辑、导入导出取消、服务失败和关于。
- [ ] **三个顶层入口**。资料库平铺/列表/Cover Flow 互切，滚动隐藏、筛选、排序、长按、搜索与返回。分类创建、重命名、添加/移除、删除取消。时间表日期切换、回到今天、无排期、刷新、收藏和翻译失败。
- [ ] **搜索**。本地与 TMDb，空查询、无结果、弱网、断网、未配置、重试、整部、单季、末季与重复添加，确认提示与当前模式匹配。
- [ ] **作品与单集**。电影、长剧、多季、无图、无 Logo、渐变和遮罩。半星与清除、开始/结束日期、未知总集、滑块、分集返回重开、演员作品跳转、回退进度取消。仅翻页不改已看。
- [ ] **笔记**。总览分组和列表、作品笔记、单集编辑、长文、工具栏、图片导入取消、预览、部分保存失败、退出草稿和软键盘。
- [ ] **辅助功能与系统边界**。TalkBack 逐项操作，键盘焦点、目标大小与相邻误触、选中/禁用/加载朗读、减少动画、外部客户端缺失、返回到原位置。
- [ ] **交付**。Debug 画廊状态覆盖、Release 无入口与实现、签名和版本可更新、数据对照无意外变化。逐项列出设计偏差和剩余风险。

此处为整体验收矩阵。B7 记录列出了已观察的实体手机路径和仍待验证的组合。
