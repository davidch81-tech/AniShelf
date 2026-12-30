# AniShelf for Android

这是个人分支中的非官方 Android 移植版。使用 Kotlin、Jetpack Compose 和 Room，工程独立于仓库中的 Apple 应用。原项目及许可见 [NOTICE](NOTICE) 和 [Apache License 2.0](../LICENSE)。

## 构建与测试

在 Android Studio 中打开本目录，或在仓库根目录运行以下命令。需要 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。命令行构建前设置 `ANDROID_HOME` 或在本目录的 `local.properties` 中设置 `sdk.dir`。

```sh
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows 使用 `gradlew.bat`。首次构建需要联网获取 Gradle 8.9 和 Maven 依赖。生成的调试包位于 `app/build/outputs/apk/debug/app-debug.apk`，最低支持 Android 8.0。应用 ID 为 `dev.davidhua.anishelf`。

**覆盖更新前请确认签名。** 默认使用开发机自己的调试证书。已有安装若使用另一把密钥，需在本机使用原调试密钥构建。可通过 `-PaniShelfDebugKeystore=/absolute/path/to/debug.keystore` 指定采用标准 Android 调试别名与口令的密钥库。请将密钥保存在仓库外。卸载会删除应用数据，换签前请先导出备份。Release 构建默认未签名。

## Android behavior and regression checks

- [Behavior baseline and manual regression checklist](docs/behavior-baseline.md)
- [0.2.52 change and validation record](docs/0.2.52-change-record.md)

## 桌面小部件测试范围

小部件的实机测试环境仅为类原生系统 PixelOS 搭配 Pixel 启动器。目前暂无条件验证 One UI、HyperOS、ColorOS 等定制系统及其自带桌面，也未验证其他第三方启动器。小部件的尺寸、排版和交互以当前测试版本在对应设备上的实际表现为准。收到其他用户的反馈后，会根据系统和启动器版本进一步排查和修复。

## 0.2.0 开发版

- **笔记本**支持跨作品搜索、统计、最近编辑和内容预览。作品页使用沉浸式剧照，Logo 和计数位于图下。编辑器提供图片、台词摘录、时间点和自定义标签，首次编辑时显示工具说明。 [设计与验收](../docs-ai/064-android-notebook/000-plan.md)
- **前情回顾**可从观看状态磁贴或分集详情打开。按同季独立已看记录选取剧情简介和个人笔记，默认回顾最近 3 集。 [设计与验收](../docs-ai/065-android-recap/000-plan.md)
- 版本代码为 `34`。本地分发包查到的最高值为 `30`，PR #3 隔离验证包使用过 `33`。开发包沿用 `dev.davidhua.anishelf` 及原调试证书。Room 18 会升级至 19，为整部作品笔记新增独立编辑时间。

## 0.1.2 界面

- 设置首页保留八个入口。常用偏好与服务、数据操作分组显示，子页标题对应当前分类。单选按钮根据实际文字宽度换行。
- 剧集详情保留简介下方的分集入口，评分和追踪位于其后。头图底部加深，提升浅色剧照上文字的可读性。
- 分集按季展开。单集页支持左右翻页、收藏、手动标记已看和保存笔记。底部进度条表示当前浏览位置。
- 设置和详情使用 Compose Material 3 的实验性 Expressive API。依赖版本固定在 `app/build.gradle.kts`。

## 数据与外部服务

- 在「设置 → 同步与数据 → 备份与恢复」中导入或导出 `.mallib` 和 AniShelf JSON。[示例文件](sample/anishelf-export-sample.json) 只包含虚构条目。Android 端使用本地数据库，和 Apple 端通过文件交换数据。
- 在「设置 → 元数据与图片」中输入自己的 TMDb API 密钥。应用使用 TMDb 获取资料和图片，使用 TVmaze 补充播出时间。
- 「智能功能」支持选配 OpenAI 兼容服务或 Gemini。使用 AI 分类时，分类要求和资料库标题会发送至所配置的服务。请使用可信的 HTTPS 地址。

## 已知问题

- **系统选择器侧栏的「下载」可能看不到备份**（0.1.29）。在 Xiaomi 15 Pro（Android 17）实测，
  从侧栏「下载」进入 AndroMeld 的传输子目录时，JSON 所在目录显示「无任何文件」。
  在同一侧栏选「Xiaomi 15 Pro」，依次进入「Download → AndroMeld → 对应传输子目录」可找到文件。
  系统选择器侧栏未列出 MT 管理器或 Google 文件极客。
- **导入方法**。在文件极客中进入「内部存储 → Download → AndroMeld」下对应的传输目录，
  长按一个 `.mallib` 或 AniShelf `.json` 文件，点「分享 → 导入到 AniShelf」，再确认导入。
  如果 MT 管理器点击「分享」后没有弹出分享面板，可以改用文件极客。
  导入会合并到本机资料库，并更新匹配的条目。
