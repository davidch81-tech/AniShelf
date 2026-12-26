# AniShelf Android · 手机竖屏 UI 审计

2026-12-26　|　原始审计与 B3/B4 复核　|　[分批实施计划与实机清单](UI_IMPLEMENTATION_PLAN.md)

审计基线为本机 `Documents/ChatGPT/Anishelf Android` 的 `android/main`，HEAD `56486ff0`，0.1.14（15）。审计开始时工作树干净。以本地源码为准，未使用 GitHub 方案。首次审计时未引入另存的 0.1.15 工作副本。

**优先解决可读性、操作可达性和误操作。** 首先统一主题入口和实际颜色对，接着处理评分、选择、长列表面板、危险操作、悬浮导航与错误状态。保留海报主导的浏览、沉浸式详情设计意图、记录磁贴、Cover Flow、悬浮导航和笔记体验。首次审计时尚未修复。下方原始审计只包含静态检查、已有构建记录核对、颜色计算及历史截图对照，未运行新构建、Lint、测试、模拟器或真机。

## B4 复核 · 0.1.16 → 0.1.17

- A03。Cover Flow 中心卡提供读屏动作，拖动可以中止上次吸附。单集增加分页按钮。恢复资料库到 Cover Flow 的倒影和聚焦偏好传递。
- A13/A14。悬浮标签和侧动作按宽度分层，列表末项与消息共享避让。常规滑动保留标签显隐，触摸探索可持续访问目的地。
- A15/A16。资料库标题按实测内容布局，二级页面共用返回按钮。搜索消耗系统边距并处理键盘，首次设置与笔记操作支持换行。导航转场遵守减少动画偏好。
- 实机待测窄屏大字、三键与手势导航、TalkBack、快速拖动、单集返回，以及系统栏和转场。

## B3 复核 · 0.1.15 → 0.1.16

用户指定当日安装包后，核对 08:52 构建的本地 0.1.15（16）与其构建目录 APK，文件 SHA-256 一致。B3 以该目录源码为起点，合入 B1/B2 及本批实现。以下历史行号和数量用于定位最初审计，不代表新版本现状。

| 编号 | 复核结论 | 待验收 |
|---|---|---|
| A04 | SearchHubScreen 改为限高 LazyColumn，整部和单季同列，分季失败可重试。SearchHubViewModel 区分失败和无数据，防重复提交。详情分季和人物作品也将标题纳入滚动区域。 | 30 季末项、断网重试、返回原季与滚动位置。 |
| A05 | 分类删除新增确认，两处作品删除统一，清空、移除提醒、回退和草稿各自说明影响。旧实现 LibraryRepository.deleteEntry 未显式清理 entry_categories，LibraryViewModel.categoryCounts 按关联行计数，单删后可能残留计数。未改存储。 | 真实库只测取消，隔离库测确认、关联数和数据回读。 |
| A12 | 0.1.15 的详情菜单为四项快捷操作与页内展开内容。其余 6 处锚点菜单、7 处底部面板实现、5 处短输入接入共用规则。 | 二级返回、键盘、长标题、保存锁和失败保留。 |
| A13 | 8 个页面统一使用消息宿主，分集面板额外承载消息。时间表翻译问题就地显示，外部跳转失败有反馈。 | B4 继续测浮层与系统栏位置、字体放大及手势。 |
| A19 | 0.1.15 也没有调用 ImmersiveMenu.kt 的旧 Popup。未作为活动菜单接入。 | 留作独立清理候选。 |


## 1. 范围和依据

- 阅读根目录 `AGENTS.md`、`README.zh-CN.md`、`android/README.md`、`docs-ai/060-android-port/{000-plan,001-action}.md` 及仓库 `write-ai-doc` 规则。审计不新增历史决策记录。根目录现有 `docs/` 承载本报告，尚无 `DESIGN_SYSTEM.md`。Apple 专用的构建、样式和本地化规则不移植到 Android。
- 单应用模块，`AniShelfApp.kt:18–65` 提供依赖容器、主题与偏好流，`MainActivity.kt:84–153,171–383` 先处理初始设置，之后进入 Compose Navigation。页面通过 ViewModel 和 Flow 获取状态，数据来自 Room、仓库和外部服务。两个笔记文件内也定义了 ViewModel。已覆盖 Manifest、资源、53 个生产 Kotlin 文件的清点，其中逐项排查 `MainActivity.kt` 与 `ui/` 共 34 个文件，并追查关联数据、权限和通知路径。
- 以下未写目录的 Kotlin 文件位于 `android/app/src/main/java/dev/davidhua/anishelf/ui/`，`MainActivity.kt`、`AniShelfApp.kt`、`data/`、`reminder/` 在上一级。行号基于上述提交。计数按源码调用点，不等于实际弹出次数或缺陷数量。
- 参考图位于 `.marketing/screenshots/Android/Phone/`。01 Poster Grid、04 Detailed List 对照海报比例、标题、进度和悬浮按钮。02 CoverFlow 对照近黑背景、中心封面、倒影与独立按钮。03 Airing Schedule 对照日期、圆点和分组。05 Anime Details、06 Watch Log 对照头图可读性、收藏、分集、评分与追踪。07 为横屏，排除。图片是历史参考，未据此认定当前渲染效果。
- **版本差异**。旧移植记录提到 8 个设置入口、Room 15、简介下方分集入口。当前代码为 9 个设置入口、Room **17**（`data/AppDatabase.kt:10–20`），详情按头部、记录磁贴、简介、分类、来源排列。05、06 的沉浸头图与折叠操作栏和当前 `DetailTopBar` 加内嵌 16∶9 剧照存在差异。当前分集入口位于磁贴。保留入口、顺序和能力，沉浸头部的具体调整需单列对照确认，避免在主题改造时重排。另存 0.1.15 的 `EntryDetailHeader.kt` 不在本工作树。

### 构建基线

| 项目 | 本地证据 | 结论 |
|---|---|---|
| 工具链 | `android/build.gradle.kts:1–7`、`android/gradle/wrapper/gradle-wrapper.properties`、`android/app/build.gradle.kts:9–44` | Gradle 8.9、AGP 8.7.2、Kotlin 与 Compose 插件 2.0.21、KSP 2.0.21-1.0.28、JDK 17、min 26、compile/target 35。单独运行 Android Gradle 任务。 |
| Compose 声明 | `android/app/build.gradle.kts:50–77` | BOM 2024.10.01，Material 3 单独指定 **1.5.0-alpha01**。Expressive API 在同一个库中。Activity 1.9.3、Lifecycle 2.8.7、Navigation 2.8.4、Coil 2.7.0、Room 2.6.1。 |
| 既有 Debug 合并记录 | `android/app/build/outputs/logs/manifest-merger-debug-report.txt` 和相邻 APK 元数据（本地忽略项） | 0.1.14 的记录含 Material 3 1.5.0-alpha01、UI/Foundation/Animation 1.8.2、Runtime/Saveable 1.9.0-beta03、Material 与扩展图标 1.7.5、Ripple 1.8.1。它们待重新解析确认。未发现直接使用 Compose Material 2 控件的导入。 |
| 组件可用性 | `ExpressiveUi.kt:26–125`、`GroupedList.kt:10–31`，本机同版 Material 3 AAR 的 `ListItemKt` | 已有 MaterialExpressiveTheme、ToggleButton、连接形状与 LoadingIndicator。当前 AAR 的 ListItemKt 只有 ListItem，未发现 SegmentedListItem。分组适配暂留，更新过时的 1.3 注释。 |
| 测试和 Lint | `android/app/src/test/`、`android/app/build.gradle.kts:33–36,75–77` | 6 个 JVM 测试类、30 个 @Test，覆盖导出、笔记、播出、选择布局、标题和 Cover Flow 几何。未见 androidTest、Compose UI 测试或 Debug 画廊。Lint 的 abortOnError 与 checkReleaseBuilds 均为 false，任务退出成功仍须检查报告。 |

[Google Material 3 发布记录](https://developer.android.com/jetpack/androidx/releases/compose-material3)列出 1.5.0 稳定版，项目锁定的 alpha01 发布于 2025-07-30。[Compose BOM 说明](https://developer.android.com/develop/ui/compose/bom)解释了覆盖版本可能连带改变传递依赖。建议先保留现有版本取得可比较的基线，再独立试验稳定版与匹配的 BOM，核查 SDK、Kotlin、实验 API、二进制兼容和视觉差异。无证据表明混合版本本身已导致故障。

## 2. 问题清单

共 20 项，P1 有 7 项，P2 有 12 项，P3 有 1 项。P1 表示影响阅读、关键操作、数据判断或操作安全，P2 表示跨页一致性或布局风险，P3 表示维护问题。**已确认**指代码路径或计算可证，**待测**指影响依赖设备、内容、时序或辅助功能。B1–B5 对应实施批次。未发现可仅凭本次检查判定为阻断启动的缺陷。

| ID · 优先级 | 文件和证据 | 影响 | 建议和验收 |
|---|---|---|---|
| A01 · P1 · B1 | `theme/Theme.kt:55–81,157–185` 根层 MaterialTheme，`ExpressiveUi.kt:26–49` 仅局部重新算 primary 和容器，`SearchHubScreen.kt:317–345` 用原始色对。已确认 | 分类、时间表、资料库、搜索与设置/详情共用控件时得到不同的主题与动效。深色自选色搜索标签对比不足，见下表。 | 统一 Expressive 根入口，先合成底色再配对前景，局部仅覆盖作品配色。测全部主题的 primary、secondary、tertiary、容器、错误及反色文本。 |
| A02 · P1 · B2 | `Components.kt:150–192` 五个 46dp 星用 pointerInput 分左右半区，只有图标描述。`DetailRecordMosaic.kt:195–198` 提供清除。已确认 | 触摸可半星评分，语义树缺同等可调操作，图标逐个朗读也未表达当前分值。 | 保留半星手势、清除和 0–10 存储映射。提供单个可调评分节点、当前值、半星增减与键盘操作，实测触点互不抢占。 |
| A03 · P1 · B4 | `coverflow/CoverFlow.kt:160–230,373,408–435,468–475` 已有长按语义，打开、换片依赖手势。已确认 | 读屏用户难以定位和打开中心作品。 | 为中心项提供标题、位置、打开、上/下一部和更多操作，首尾正确禁用。保留吸附、拖拽、倒影、点击侧卡和长按，避免重复朗读。 |
| A04 · P1 · B3 | `SearchHubScreen.kt:186–253` 面板内普通 Column 逐季展开，未见内容滚动。待测 | 多季长片、窄屏或大字体下末季可能无法点击。 | 使用受限高度的可滚动列表，保留整部、已添加、加载和失败状态。用 30 季样本验证最后一季、键盘、返回与重复点击。 |
| A05 · P1 · B3 | `CategoriesScreen.kt:193–199` 直接删除，`LibraryViewModel.kt:623–628` → `data/LibraryRepository.kt:105–108` 删除关联及分类。`EntryDetailScreen.kt:229–242` 与 `LibraryEntryActions.kt:205–215` 同名删除确认的范围说明和颜色不一。已确认 | 分类误删，或用户不了解本机作品、进度、笔记和归属的影响。 | 分类增加确认，明确作品保留。统一两个作品入口的影响说明与危险按钮。清空、移除提醒、回退进度、放弃草稿保留各自后果和回调，取消零写入。 |
| A06 · P1 · B5 | `SearchHubViewModel.kt:66–85,148–154` 请求失败后返回空列表，`SearchHubScreen.kt:75–91,244–250,394–401` 显示无结果。已确认 | 网络/密钥失败可显示成无匹配或无分季。本地模式也订阅远端结果和 busy，存在串提示风险。 | 区分输入不足、查询中、成功为空、失败与可重试。仅在证据充分时标离线，保留本地模式。查询调度或数据层行为变更另议。 |
| A07 · P1 · B5 | `SettingsScreen.kt:149–151,422–437` 权限结果为空回调，`LibraryViewModel.kt:446–451` 写偏好，`reminder/ReminderNotifier.kt:39–49,84–92` 检查权限，`ScheduleScreen.kt:481–487` 仅按未播和时间给出“会提前提醒”。已确认 | 偏好已开、实际无法通知时，页面仍可能暗示会送达。 | 区分用户偏好、作品订阅和系统可用状态，拒绝时解释并提供系统设置入口。保留提醒计划、权限请求时机和存储规则。 |
| A08 · P2 · B1 | `GroupedList.kt:15–44` 外20/内4/缝2，`ExpressiveUi.kt:52–62` 面板24，`SettingsScreen.kt:701–707` 卡片24，`StatsScreen.kt:132–165` 32/24，`DetailRecordMosaic.kt:77–84,142–169` 26/5/3。已确认 | 通用分组与特色磁贴的边界未文档化，重复参数易分叉。 | 定义小规模形状、间距、文字层级。只合并同用途的值，保留封面裁切、磁贴和统计重点卡层级，测试磁贴 310dp 与字级 1.25 两侧。 |
| A09 · P2 · B2 | `ExpressiveUi.kt:73–124` 有测宽和选择组，`SearchHubScreen.kt:317–345` 手绘两段，`LibraryScreen.kt:472–501` 仅勾选图，`ScheduleScreen.kt:345–389` 日期仅着色，`SettingsScreen.kt:347–364` 色块有单选角色。已确认 | 多种单选表达，选中态和播出圆点的含义无法稳定读出。 | 搜索复用实测可换行的连接按钮，其他控件按语义使用 selectableGroup、selected、完整日期和播出描述。多选仍用 FilterChip 或 Checkbox。 |
| A10 · P2 · B2 | `SearchHubScreen.kt:119–144` 与 `CategorySelectionSheet.kt:134–154` 搜索框风格分叉。`SettingsScreen.kt:305–318,525–550,619–666` 密钥、测试及提醒输入分散。普通设置的“保存并测试”在 busy 时仍启用，提醒输入空值回退15、越界截断。已确认 | 清空、错误、重复提交及实际保存值不明确。 | 统一搜索框焦点、清空与键盘动作。保留密码遮罩及原保存语义，反馈有效范围和实际值，任务期间避免重复提交。笔记编辑器独立。 |
| A11 · P2 · B2 | `LibraryScreen.kt:506–538` 与 `CategoryDetailScreen.kt:96–124` 都实现 2∶3 海报、标题、进度。`Components.kt:104–141,278–328` 仅按路径为空回退，网络失败缺少同等占位。已确认 | 同一作品网格和人物卡载图失败时表现不一，图片与邻接文字可能重复朗读。 | 抽取海报内容，点击和长按由调用方传入。区分无图、请求中、失败。保留 Logo 特有的文字回退、Cover Flow 高清请求和笔记本地图片语义。 |
| A12 · P2 · B3 | `MenuSheet.kt:20–49`、`ScheduleScreen.kt:290–316`、`LibraryEntryActions.kt:107–188`、`CategorySelectionSheet.kt:100–123`、`EntryDetailScreen.kt:187–225` 的标题、表面和滚动约定不同。`NotebookScreen.kt:470–495` 标记当前选项，`SettingsScreen.kt:744–762` 与 `DetailRecordMosaic.kt:271–284` 未标记。已确认 | 同类选择器当前值不一致，盲目统一会破坏多选保存锁和二级返回。 | 分短菜单、长内容、带提交的多选三类。共享必要默认值，统一选项标识。动作菜单和导出操作不伪装成单选。 |
| A13 · P2 · B3/B4 | `MainActivity.kt:386–435` 在 NavHost 后绘制底部控件，`LibraryScreen.kt:287–290`、`CategoriesScreen.kt:101–107` 消息留白不同，`ScheduleScreen.kt:318–327` 直接绘制顶部 Snackbar。`MainActivity.kt:444–513` 外部跳转部分失败无反馈。待测 | 提示可能遮住标题或被悬浮控件、模态层遮挡，部分提示需手动清除。 | 按窗口放置 SnackbarHost，提示避开悬浮区和键盘，弹层内的持续错误就地显示。保留外部应用跳转专用反馈，验证失败与返回。 |
| A14 · P2 · B4 | `MainActivity.kt:415–433,517–579`、`LibraryScreen.kt:438–470`、`CategoriesScreen.kt:205–224` 三处悬浮动作有不同阴影。Tab 使用 clickable，图标22加上下各10，未声明选中角色。已确认样式，命中待测 | 选中图标文字有重复朗读风险，窄屏放大后左右按钮可能挤占导航。 | 保留三目的地、选中展开、滚动隐藏和独立搜索。统一按钮外壳，Tab 用 Role.Tab 和选中语义，预留实际触区，按宽度检查碰撞。 |
| A15 · P2 · B4 | `LibraryScreen.kt:199–212,319–360` 两处固定58dp，忙进度在状态栏占位之前。`CategoriesScreen.kt:102`、`SearchHubScreen.kt:109` 将内容 Insets 清零。`ScheduleScreen.kt:252–258,345–378,438–452` 日期34、时间52dp。`NotebookScreen.kt:347–365` 单行工具栏。待测 | 大字体下标题、计数、日期、时间或预览按钮裁切，底行和键盘可能相撞。 | 同一层负责系统栏与 IME，顶栏按内容测量并同步占位。区分固定、大标题折叠和沉浸三种场景。检查末行、输入焦点和返回。 |
| A16 · P2 · B1/B4 | `theme/Theme.kt:177–185` 处理减少动画，`DetailRecordMosaic.kt:139`、`NotebookScreen.kt:403` 分别处理。`MainActivity.kt:184–229,412–413,527–555` 固定转场，`coverflow/CoverFlow.kt:468–475` 使用弹簧。已确认 | 页面切换、导航显隐和设置描述缺少共同边界，动画与方向切换延时存在耦合。 | 记录主题、导航、内容、手势吸附的动效分工，优先主题 MotionScheme。保留已有减动范围和手势物理，扩展大幅运动减动前确认。横屏策略不动。 |
| A17 · P2 · B5 | `LibraryViewModel.kt:84–85,143–144,207,239`、`ScheduleViewModel.kt:61–62`、`EpisodeDetailViewModel.kt:30–40` 以空值启动。`CategoryDetailScreen.kt:73–96` 未加载时为空网格，`EntryDetailScreen.kt:159–162` 与 `NotebookScreen.kt:322–324` 用 null 表示等待。待测 | 首帧可能误报无内容，条目被删除后可能持续转圈。`LibraryNotebookScreen.kt:225–238` 缺条目时可能提示点击并不存在的按钮。 | 区分未就绪、成功为空、已失效、失败、已有内容刷新。只有确定缺失时才提供返回，不靠超时猜测。保留筛选、草稿和阅读位置。 |
| A18 · P2 · B5 | `ScheduleViewModel.kt:46–58,72–81,84–108` 加载分集失败转 null，翻译错误单独传递。`ScheduleScreen.kt:606–675`、`EntryDetailScreen.kt:592–602` 空内容和请求失败易混。已确认 | “暂无简介”可能掩盖未获取成功，网络错误或原始异常不易操作。 | 保留已显示资料和译文，错误与重试绑定当前集/季。区分缺配置、不可达、服务失败和确无资料。避免暴露请求内容或密钥。 |
| A19 · P3 · B2 | `ImmersiveMenu.kt:37–171` 的 Popup、菜单项、分隔线与 `Components.kt:237,261,331` 的 MetricTile、SectionCard、HorizontalPeopleRow 在生产源码只见定义。 | 旧实现带来误判，尤其独立色表和动画，不能据此认定线上存在第二套菜单。 | 标记待清理，先核对全部变体、预览及调用，再决定是否移除。保留使用中的渐变顶栏、分组形状和沉浸状态。 |
| A20 · P2 · B0/B6 | `android/app/build.gradle.kts:33–36,50–77`、`android/app/src/`。已有 JVM 测试但缺 UI 回归和展示台。 | 只靠编译无法守住大字、动态色、无障碍、返回行为和 Release 隔离。 | 记录依赖图和 Lint 明细，补针对性语义测试与 Debug Gallery，检查 Release 产物。 |

### A01 可重复计算

取 `theme/Theme.kt:20–28,43–52,69–81` 六个源色。深色自定义 primary 用 0.92 不透明度，onPrimary 为 `#10140F`。搜索选中项为 labelLarge。先按 sRGB 通道计算 `0.92 × 强调色 + 0.08 × 底色`，将结果和文字转线性 RGB，以 `0.2126R + 0.7152G + 0.0722B` 求相对亮度，再算 `(亮 + 0.05) / (暗 + 0.05)`。实际控件还叠有轨道层，第二行用白底给出亮度上界。两行均为模型值，未取真机像素。

| 比值（相对 1） | 苔绿 | 雾蓝 | 藕紫 | 焦糖 | 酱红 | 青灰 |
|---|---:|---:|---:|---:|---:|---:|
| 合成在深色 surface #141312 | 2.88 | 2.41 | 2.40 | 2.87 | 2.15 | 2.33 |
| 合成在纯白底的上界 | 3.80 | 3.21 | 3.20 | 3.77 | 2.85 | 3.10 |

即使用上界也达不到普通小字 4.5∶1。此结论只针对未经过 ExpressivePage 修正的这组颜色。局部修正逻辑仅检查 primary 与 surface，不能据此推断全主题均安全。[Google 文字对比度](https://developer.android.com/guide/topics/ui/accessibility/apps)区分普通文字 4.5∶1 与大文字 3∶1。[Compose 无障碍默认行为](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)说明小控件可能自动扩展命中区域，视觉尺寸小于 48dp 只作为排查信号，需验证实际范围与相邻冲突。

## 3. 全部入口与特殊状态

入口位置均为 `MainActivity.kt` 行号。E 表示已有局部 ExpressivePage，R 表示继承当前根主题。首次使用流程不计入 NavHost 的 12 条路由。

| 入口 | 页面和分支 | 核查项目 |
|---|---|---|
| 130–148 初始设置 · E | SettingsScreen:92–107,191–324，语言 → TMDb（apikey-legacy）→ AI → 导入和备份 | 返回、验证、跳过、焦点、忙时按钮和结束。A10、A15 |
| 230 library · R | LibraryScreen:123–298,304–654，平铺、列表、竖屏 Cover Flow、筛选/排序、展示格式、长按操作 | 初始空库、过滤为空、刷新、吸附、收藏、底栏滚动。A01、A03、A09、A11–A17 |
| 243 categories · R | CategoriesScreen:66–375，手动/AI 新建、长按重匹配、重命名、删除 | 空分类、忙、标题、海报条和关联删除。A05、A10–A15、A17 |
| 253 schedule · R | ScheduleScreen:82–327,331–490,557–687，周条、今日、刷新、分集详情、收藏、翻译 | 无排期、某日无播出、下一次播出、未配置、提醒和失败。A07、A09、A12–A18 |
| 264 category/{categoryId} · R | CategoryDetailScreen:43–132，海报网格、添加作品、搜索多选 | 加载、失效、空、无可添加、保存失败。A10–A12、A17 |
| 275 search · R | SearchHubScreen:69–255,317–590，资料库与 TMDb、电影/系列、整部/分季 | 输入门槛、无结果、已添加、部分添加、失败、长列表、键盘。A01、A04、A06、A09–A12、A15 |
| 289 library-notebook · E | LibraryNotebookScreen:119–192,273–387,505–569，按作品/平铺 | 无笔记、加载、长标题、两套滚动位置。A08、A09、A11、A17 |
| 299 library-notebook/{entryId} · E | LibraryNotebookScreen:194–268,389–504，作品与分集笔记、写笔记 | 作品缺失、空笔记、首条入口和返回。A11、A17 |
| 311 settings · E | SettingsHubScreen:34–115，5＋3＋1 组，折叠大标题 | 保留九项与顺序，检查分组、返回、读屏标题。A08、A15 |
| 319 settings/{section} · E | overview → StatsScreen:48–210，其余 → SettingsScreen:101–762 | 逐项见下表。A07–A10、A12、A15–A17 |
| 331 entry/{id} · E | EntryDetailScreen:90–815、DetailRecordMosaic:42–310，头图、Logo、记录、简介、分类、季集、人物作品 | 作品色、亮暗图、电影禁用、半星、日期、分季、刷新、删除，返回重开分集面板。A01、A02、A05、A08、A11–A13、A16–A18 |
| 354 notebook/{id}/{season}/{number} · E | NotebookScreen:105–460,470–586，阅读、编辑、预览、插图、整部/单集 | 工具栏、IME、空白、锁定、部分保存失败、草稿退出。A10–A13、A15–A17 |
| 366 episode/{id}/{season}/{number} · E | EpisodeDetailScreen:68–374，横向翻页手势、收藏、笔记、标记与回退 | 无分集、无图、页码、已看确认。浏览页码不能写入观看进度。A05、A11、A15、A17 |

### 设置子页逐项检查

| 键与位置 | 保留内容与检查重点 |
|---|---|
| language 325–339 | 简介、集名与海报语言。混排长标签、换行与首次设置复用。 |
| library 397–414 | 默认观看状态、默认筛选、隐藏搁置。菜单当前值和开关全行操作。 |
| overview 单独的 StatsScreen 48–200 | 总数、双列统计与时长说明。零值、长数字和大字重排。 |
| appearance 340–396,415–421 | 系统、六强调色、黑白、剧照色、Logo、倒影、减动与搜索偏好。保留已有横屏选项，暂不改变行为。 |
| playback 422–490 | 提醒权限、默认及自定义提前时间、空排期、单项和全部移除。 |
| metadata 491–519,619–642 | 密钥更改、图片与刷新设置。遮罩、失效反馈、缓存提示。 |
| smart 520–557 | 服务切换、地址、密钥、模型、测试中、失败和未配置。禁止把真实凭据录入截图或 Gallery。 |
| sync 558–603,681–695 | 系统备份入口、JSON 和 .mallib、导入导出、补全、清空。取消、失败、禁用和危险说明。 |
| about 604–614 | 版本、授权、服务声明和本地数据说明。长文滚动与大字。 |

### 公共组件与浮层核对

- **主干**。ChoiceButtons 有 14 处使用，设置 11、资料库排序 1、笔记分组 1、记录状态 1。保留 `choiceColumnCount` 的四项两两换行。SettingSwitchRow、CategorySelectionSheet 已将开关或复选交给整行。EpisodeProgressSlider 有状态描述和松手提交语义。不要再为子控件叠一层点击。
- **对话框**。11 处 AlertDialog，包括分类 250/272/302、作品 229、长按菜单 205、分集回退 360、笔记退出 453、设置 619/645/670/681。另有 EntryDetailScreen:713 的 DatePickerDialog，由磁贴 228–229 的起止日期共用。
- **菜单与面板**。7 处 DropdownMenu，分类177、作品265、季选择278、笔记305/336/484、设置756。7 处 ModalBottomSheet，MenuSheet:28（资料库筛选和展示、分类新建）、CategorySelectionSheet:104（归属与添加）、LibraryEntryActions:107（含平台二级内容）、SearchHubScreen:188、ScheduleScreen:292、EntryDetailScreen:188/209。另有未找到使用方的 ImmersiveMenu Popup。
- **消息与进度**。7 处 SnackbarHost（资料库、分类、搜索、作品、单集、笔记、设置），另有时间表手动 Snackbar 与 VidHub 的 Toast。5 处 LoadingIndicator、6 处 LinearProgressIndicator、4 处 CircularProgressIndicator。分别服务整页等待、局部等待、后台忙碌及确定进度，避免把记录进度和网络等待混用。
- **样式扫描**。对上述 34 个文件剔除 import、整行注释和块注释后，检出 544 处整数 dp、57 处 RoundedCornerShape 构造、181 处 MaterialTheme.typography、22 处显式 FontWeight、0 处整数 sp、0 处直接 MaterialTheme.shapes。97 处十六进制 Color 构造中主题62、未见调用的 ImmersiveMenu 19，其余16含占位、沉浸与 Logo 底板。24 处 tween 含非竖屏和未用分支。计数用于定位重复项，不能直接换算合规率。
- **辅助路径**。保留 `Haptics.kt` 的 tick/select/toggle，统一触发归属。核对 `theme/ImmersiveMode.kt` 的恢复，`theme/OrientationPolicy.kt` 只读，`coverflow/CoverFlowGeometry.kt` 和 `TrimTransparentTransformation.kt` 保持几何与图片裁剪。系统文件/图片选择器、分享、外部客户端、通知和系统设置只检查入口、取消、权限与返回。应用内主题不接管系统界面。

详细批次、Google 规范链接、测试命令和未决事项见[实施计划](UI_IMPLEMENTATION_PLAN.md)。本次无实机合规结论。
