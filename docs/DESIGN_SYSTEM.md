# AniShelf Android · Material 3 Expressive 设计规范

范围为手机竖屏。主题以当前 Android 源码和 [UI 审计](UI_AUDIT.md)为基线，控件迁移与验收进度见[实施计划](UI_IMPLEMENTATION_PLAN.md)。

## 主题

- `ui/theme/Theme.kt` 中的 `AniShelfTheme` 在根层提供 MaterialExpressiveTheme。页面直接使用 MaterialTheme 的颜色、字级、形状和动效。详情有剧照色时才使用 `ArtworkColorTheme`，字级、形状、动效继承应用主题。
- “跟随系统”在 Android 12 及以上使用动态配色，在早期系统使用 Material 默认浅深色。黑白、自选强调色、跟随剧照均保持原有入口。自选与剧照色先生成不透明颜色，再分别确定浅深色调和搭配前景。`primary` 用在页面文字或实色控件背景，填充时用 `onPrimary`。浅深切换中应测量实际混合后的颜色。
- 以 `surface` 为页面基底，`surfaceContainerLow` 用于轻量面板，`surfaceContainer` 用于分组卡和容器，`surfaceContainerHigh` 用于抬升控件及浮层，`surfaceContainerHighest` 用于对比更强的容器。用 `onSurface` / `onSurfaceVariant` 表达主次正文。用 `error` / `onError` 和错误容器色对表达错误与危险操作。剧照、占位和沉浸色为单独场景，验收时对实际背景合成取样。
- 普通小字的对比度目标为 4.5∶1，大文字为 3∶1。图标、状态和选择要有可读标签或语义。自绘操作预留至少 48×48dp 的实际触区，并检查相邻命中范围。[Android 无障碍指南](https://developer.android.com/guide/topics/ui/accessibility/apps)
- 采用 Material 的 title、body、label 字级和系统字体回退。主标题用 titleLarge 或折叠大标题，分组标题用 titleMedium/titleSmall，常规内容用 body，短状态和辅助标签用 label。按字体缩放和中日英混排验证换行。
- `ui/theme/Layout.kt` 定义共用的 16dp 页面边距、24dp 面板形状、分组外角 20dp、内角 4dp、间距 2dp。官方组件使用 Material Shapes 默认值。海报 2∶3 裁切、记录磁贴、统计重点卡、媒体圆角按内容定义。
- 通用控件使用 Expressive MotionScheme，减少动画时采用标准的组件动效。保留已有主题过渡开关和页面内减动处理。Cover Flow 拖动与吸附、导航过渡和状态栏处理分别验证。

## 组件目录

| 组件或模式 | 实现与调用范围 | 用法 |
|---|---|---|
| 通用操作 | Button、FilledTonalButton、TextButton、IconButton；设置、详情、笔记、分类、时间表 | 页面主操作、次操作和低强调操作分别选用。图标按钮有动作名称。忙时防止重复提交。 |
| 单选和多选 | `ExpressiveUi.kt/ChoiceButtons`，设置各子页、资料库排序、笔记分组、详情追踪、搜索模式。短菜单单选项用 `ChoiceMenuItem` | 短单选使用可换行按钮组，长选项用菜单或列表。FilterChip 表达可多选筛选，CategorySelectionSheet 表达批量选择。 |
| 开关和输入 | `ExpressiveUi.kt/SettingSwitchRow`；`SharedFields.kt` 的搜索与密钥输入，分类、设置表单，笔记专用编辑器 | 开关整行一个交互节点。搜索用专用清空和键盘动作，表单输入有标签与错误描述，密钥用密码遮罩，笔记编辑保留专用工具栏。 |
| 卡片和图像 | `GroupedList.kt`，设置入口、时间表、分类、分集和搜索；`Artwork.kt` 的 PosterCard、PosterImage、Artwork | 同组使用统一连接形状与间隙。有标题的装饰海报避免重复朗读，媒体信息保留原逻辑。 |
| 评分与观看进度 | `StarRating.kt`、`Components.kt/EpisodeProgressSlider`、`DetailRecordMosaic.kt` | 保留半星、清除、拖动预览与提交。单集浏览页码与已看进度分别表达。 |
| 页面与应用栏 | `MainActivity.kt`、`LibraryScreen.kt` 及各页 Scaffold | 顶栏承担标题与主要动作。悬浮导航承担三个顶层目的地与独立搜索。Inset 由对应布局层消费，实测底部末行、键盘、系统返回。 |
| 浮层与危险操作 | `Overlays.kt`、`MenuSheet.kt`、`CategorySelectionSheet.kt`、日期与草稿专用对话框 | 短菜单就地展开，长列表使用可滚动底部面板，影响数据的动作说明范围并提供明确取消。 |
| 反馈与页面状态 | `TaskProgress.kt` 的 ContentLoading、TaskProgress、InlineProgress，以及 SnackbarHost | 区分首次加载、已有信息刷新、空、筛空、出错和失效。已知进度用确定进度。短反馈进 Snackbar，可修复错误在相应位置留重试。 |
| 产品特色 | `coverflow/CoverFlow.kt`、`DetailRecordMosaic.kt`、`EntryDetailScreen.kt`、`MainActivity.kt` | 保留 0.1.15 的沉浸头部、快捷操作、剧照与 Logo、磁贴、反射和吸附、悬浮导航。手势提供等价读屏操作，精确验收见审计条目。 |

组件选型以当前依赖可用 API 为准。使用官方组件默认状态，跨两个及以上场景且有共同职责时才提取共享实现。按组件复核正常、选中、禁用、等待、失败、长文字和焦点状态。[Compose Material 3 指南](https://developer.android.com/develop/ui/compose/designsystems/material3)

## 公共组件使用约定

- **评分**　`StarRating` 显示 0–5 星，整组是一个可调焦点。设置 `progressBarRangeInfo`、9 个中间刻度、`stateDescription` 和 `setProgress`。轻触星形左右半区选择半星或整星，键盘左右键每次调半星，布局方向反转时同步镜像。调至零或按“清除”写入 null。沿用 1–10 分回调，打开页面时不改写导入的小数分值。[Compose 无障碍语义](https://developer.android.com/develop/ui/compose/accessibility/semantics)
- **选择**　`ChoiceButtons` 使用官方连接按钮形状，按最长标签、最小 48dp 与按钮间隔测宽。四项只能排下三项时排成两行两列。单选传入当前值，点击已选项不重复提交。菜单单选项显示勾选，只有操作的菜单不标单选。展示模式、日期和主题色提供单选语义，播出日期另报完整日期、星期和播出状态。分类多选保留整行 Checkbox 交互。
- **输入**　`LibrarySearchField` 保留实时搜索，提交搜索键收起输入焦点，只有内容非空时显示清空。密钥统一用 `ApiKeyField`，密码键盘与遮罩并用。验证中禁用对应输入与提交。自定义提醒只允许 0–120 的整数，错误时原样保留输入并禁用保存。笔记格式、插图与文本选区由编辑器维护。
- **等待**　内容加载用 `ContentLoading`，保留原内容的任务用 `TaskProgress`，按钮内用 `InlineProgress`。任务使用有名称的进度语义，相邻文字或图标不重复朗读。观看百分比有确定值，保留确定进度条；可调集数由 Slider 预览并在结束回调提交。任务接口只提供文案时不解析文案推算进度。[进度指示器](https://developer.android.com/develop/ui/compose/components/progress)
- **图像**　网格统一使用 `PosterCard`，长按由调用方选择是否传入。`PosterImage` 沿用调用方给定的尺寸与清晰度。通用 `Artwork` 在请求中保留底色和尺寸，无路径或请求出错时显示首字或图标。相邻已有标题时隐藏图像语义，独立剧照与 Cover Flow 需提供描述。Logo 保持标题回退，笔记本地插图独立处理。[合并及清除语义](https://developer.android.com/develop/ui/compose/accessibility/merging-clearing)

## 弹窗、菜单和反馈

- **确认与输入**　`InputDialog` 供分类创建、AI、重命名、密钥和提醒输入使用。危险操作用 `ConfirmAction`，说明对象、范围和是否可撤销。取消、返回和点外侧只关闭。动作按钮继承 Material 禁用色，确认只执行一次。日期使用 DatePickerDialog，草稿采用保存、继续编辑、放弃三条独立路径。[对话框](https://developer.android.com/develop/ui/compose/components/dialog)
- **短菜单**　`AppMenu` 使用 Material DropdownMenu，宽 160–300dp、高度上限 360dp。单选项用 ChoiceMenuItem 标记当前值。普通操作和导出不带选中语义。详情保留打开、分享、收藏、更多四项操作。收藏直接切换，打开、分享和更多使用底部面板。[菜单](https://developer.android.com/develop/ui/compose/components/menu)
- **底部面板**　`AppSheet` 使用官方 ModalBottomSheet，跳过半展开，关闭后移出组合。短内容用 MenuSheet 统一滚动。长列表将标题与条目置于同一个受限高度的 LazyColumn，多选保留独立提交区。保存期间禁用重复操作与关闭，失败保留选择并在当前窗口提示。 分享图片与笔记长图以预览为主，附加设置折叠到「更多选项」，导出操作固定在底部。方向图标使用至少 48dp 的触区，并提供方向名称与选中语义。[底部面板](https://developer.android.com/develop/ui/compose/components/bottom-sheets)与[延迟列表](https://developer.android.com/develop/ui/compose/lists)
- **消息**　`AppSnackbarHost` 处理导航栏和键盘间距，顶层页面额外留出 72dp 避让悬浮控件。分集面板显示时在窗口内承载对应消息。可修复错误使用 SheetError 就地说明，外部应用交接可用 Toast。提醒权限与全局离线状态按 B5 继续核查。[Snackbar](https://developer.android.com/develop/ui/compose/components/snackbar)

## 手机竖屏导航与标题栏

- 顶层三个目的地共用可读选中态的悬浮标签栏，搜索保持独立。展示格式与新建分类复用 56dp 悬浮动作。可用宽度不足 304dp 时侧按钮上移，紧凑布局保留标签的无障碍名称，宽度和字级允许时展开选中文字。末行和提示共用底部避让尺寸。[Compose 窗口 Insets](https://developer.android.com/develop/ui/compose/system/insets-ui)
- 资料库列表与网格以用户滚动方向控制标签栏显隐。触摸探索启用时保持标签栏可达。资料库渐变标题按内容测量。设置入口、概况和资料库笔记保留折叠大标题，其余常规二级页面使用 Material 顶栏及共享返回按钮。作品详情继续使用沉浸式滚动标题。
- Cover Flow 将中心作品的标题、序号、打开、上一个、下一个和更多操作提供给读屏。手势可以接管进行中的吸附。单集添加上／下一集按钮，并保留横滑，翻页不推进观看记录。[Compose 语义](https://developer.android.com/develop/ui/compose/accessibility/semantics)
- “减少动画”覆盖导航转场和悬浮标签显隐。内容减动和系统栏沿用原设置，Cover Flow 吸附仍使用原手势物理。

Cover Flow 跟随应用外观。浅色主题使用浅色背景和深色文字，深色主题使用深色背景和浅色文字。切换展示格式或打开详情时，Cover Flow 不临时改写全局深浅状态。

## 验收

主题颜色对使用 JVM 回归覆盖自选色和边缘剧照色。Debug 组件展示台从设置 → 关于进入，采用真实控件和虚构内容。展示台的主题、筛选、表单和记录状态仅用于预览。可以切换浅色、深色、跟随系统、动态色、自选强调色与黑白，检查 320dp 限宽和大字体。Cover Flow 预览可来回切换，真实资料库另验状态栏、玻璃染色和返回路径。真机须走完整页与浮层，检查浅深、动态色、窄屏大字、TalkBack、减动、软键盘及触控。应用内交互和数据保护要求见[实机验收清单](UI_IMPLEMENTATION_PLAN.md#待执行清单)。
