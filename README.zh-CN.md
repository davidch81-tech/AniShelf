<div align="center">
  <img src="docs/images/anishelf-icon.webp" alt="AniShelf 应用图标" width="160" />

  <h1>AniShelf</h1>

  <p>一款适用于 iPhone、iPad 和 Mac 的原生动漫收藏管理应用。</p>

  <p>
    <img src="https://img.shields.io/badge/platform-iOS%20%C2%B7%20iPadOS%20%C2%B7%20macOS%2026%2B-34C759" alt="支持 iOS、iPadOS 和 macOS 26 及以上版本" />
    <img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="Apache 2.0 许可证" />
    <a href="https://apps.apple.com/app/id6759359144"><img src="https://img.shields.io/badge/App%20Store-%E7%AB%8B%E5%8D%B3%E4%B8%8B%E8%BD%BD-007AFF?logo=apple&logoColor=white" alt="从 App Store 下载 AniShelf" /></a>
  </p>

  <p><a href="README.md">English</a> · <a href="https://anishelf.konakona.dev/zh/">官方网站</a> · <a href="docs/anishelf_overview.md">使用教程</a> · <a href="#android-版演示">Android 版演示</a> · <a href="docs/screenshots.zh-CN.md">Apple 平台截图</a> · <a href="https://testflight.apple.com/join/ns3sR38X">TestFlight 测试版</a></p>

  <p>QQ 交流群：1091018757，欢迎交流使用心得、反馈问题。</p>
</div>

## Android 版演示

本分支的非官方 Android 移植版使用 Kotlin 和 Jetpack Compose，资料库通过 Room 保存在本机。[查看源码](android/app/src/main/java/dev/davidhua/anishelf) · [构建与测试](android/README.md#构建与测试)

### 资料库的三种视图

点左下角的「展示格式」切换视图。下图从左到右依次是**平铺**、**列表**和 **CoverFlow**。平铺适合按海报找片，列表把简介、观看进度和个人评分放在一起。切到 CoverFlow 后，左右滑动浏览海报，点中央海报进入详情。

<p align="center">
  <a href=".marketing/screenshots/Android/Phone/01_Poster_Grid.png"><img width="32%" src=".marketing/screenshots/Android/Phone/01_Poster_Grid.png" alt="平铺视图中，每张海报下方显示片名和观看状态或集数进度" /></a>
  <a href=".marketing/screenshots/Android/Phone/04_Detailed_List.png"><img width="32%" src=".marketing/screenshots/Android/Phone/04_Detailed_List.png" alt="列表视图中，每部作品旁显示简介、收藏状态和个人评分" /></a>
  <a href=".marketing/screenshots/Android/Phone/02_CoverFlow.png"><img width="32%" src=".marketing/screenshots/Android/Phone/02_CoverFlow.png" alt="竖屏 CoverFlow 居中显示《恶搞之家》的海报，下方显示年份与观看进度" /></a>
</p>

### 横屏 CoverFlow

在 CoverFlow 中横置手机，即可全屏浏览。当前海报居中放大，相邻海报向两侧展开。点两侧的海报可将它移到中央。

<p align="center">
  <a href=".marketing/screenshots/Android/Phone/07_Landscape_CoverFlow.jpg"><img width="100%" src=".marketing/screenshots/Android/Phone/07_Landscape_CoverFlow.jpg" alt="横屏 CoverFlow 中，《六三四之剑》居中，两侧的海报向后倾斜，下方带有倒影" /></a>
</p>

### 从播出时间表到观看记录

- **时间表**（左）　点选日期，查看当天的播出时间和集数。图中选中的 12 月 27 日有四集更新。
- **剧集详情**（中）　先看播出状态、TMDb 评分和每集时长，再点简介下方的「查看详细剧集」打开分集列表。
- **我的记录**（右）　选择观看状态，记录开始和完成日期。用加减按钮或滑块调整集数，也可以打分、写下感想。

<p align="center">
  <a href=".marketing/screenshots/Android/Phone/03_Airing_Schedule.png"><img width="32%" src=".marketing/screenshots/Android/Phone/03_Airing_Schedule.png" alt="最近播出页面选中 12 月 27 日，列出四集动画及各自的播出时间" /></a>
  <a href=".marketing/screenshots/Android/Phone/05_Anime_Details.png"><img width="32%" src=".marketing/screenshots/Android/Phone/05_Anime_Details.png" alt="剧集头图显示 TMDb 评分 7.2、全 12 集、每集 24 分钟，简介下方有分集入口" /></a>
  <a href=".marketing/screenshots/Android/Phone/06_Watch_Log.png"><img width="32%" src=".marketing/screenshots/Android/Phone/06_Watch_Log.png" alt="追踪区域选中「看过」，下方显示观看日期、集数滑块和感想笔记按钮" /></a>
</p>

### Android 版贡献者

| 贡献者 | 在本分支中的工作 |
| --- | --- |
| [@davidch81-tech](https://github.com/davidch81-tech) | 维护个人分支，规划 Android 移植并进行真机测试。 |
| [DeepSeek Harness](https://github.com/deepseek-ai/deepseek-harness) | 作为 AI 开发工具，协助实现早期 Android 版本。 |
| [OpenAI Codex](https://openai.com/codex/) | 协助用 Material 3 Expressive 改写设置、剧集和单集详情页，完善构建与测试。 |

[AniShelf 原项目](https://github.com/samuelhe52/AniShelf)由 [@samuelhe52](https://github.com/samuelhe52) 开发。详见 [Android 版权声明](android/NOTICE)和 [Apache License 2.0](LICENSE)。

### Android 数据与外部服务

- 在「设置 → 同步与数据」中导入或导出 JSON。[示例文件](android/sample/anishelf-export-sample.json) 只包含虚构条目。Android 端使用本地数据库，和 Apple 端通过文件交换数据。
- 在「设置 → 元数据与图片」中输入自己的 TMDb API 密钥。应用使用 TMDb 获取资料和图片，使用 TVmaze 补充播出时间。
- 「智能功能」支持选配 OpenAI 兼容服务或 Gemini。使用 AI 分类时，分类要求和资料库标题会发送至所配置的服务。请使用可信的 HTTPS 地址。

---

## 功能

### 📚 浏览与追踪

- **四种视图**：海报网格、CoverFlow 图库、详细列表和播出时间轴，任你切换。
- **分类**：自定义分类整理番剧，用自然语言描述，自动筛选匹配作品。
- **进度追踪**：标记观看状态、打分，精准记录单集观看进度和重看次数，还可以给单集添加书签。
- **分集笔记**：为每一集单独记录笔记，也可以为系列或单季写整体笔记。
- **播出与提醒**：查看符合条件番剧的播出时间，并为新番每集设置播出前或播出后的提醒。时间轴（Mac 上为“最近播出”）集中显示资料库中最近和即将播出的剧集。
- **打开方式**：从条目直接跳转到 Infuse、Kazumi 或哔哩哔哩。

<p align="center">
  <img width="32%" src=".marketing/screenshots/ios/01-poster-grid-view.jpeg" alt="海报网格视图" />
  <img width="32%" src=".marketing/screenshots/ios/02-coverflow-gallery.jpeg" alt="CoverFlow 图库" />
  <img width="32%" src=".marketing/screenshots/ios/07-timeline.jpeg" alt="播出时间轴" />
  <br />
  <img width="32%" src=".marketing/screenshots/ios/03-library-list-view.jpeg" alt="列表视图" />
  <img width="32%" src=".marketing/screenshots/ios/04-anime-detail-overview.jpeg" alt="作品详情" />
  <img width="32%" src=".marketing/screenshots/ios/05-watch-management-sheet.jpeg" alt="观看管理" />
</p>

### 🖥️ iPad 与 Mac

分类位于侧边栏，选中的条目在资料库旁的检查器中打开。可以打开多个窗口，每个窗口分别记住自己的分类、筛选、排序和视图模式。

<p align="center">
  <img width="640" src=".marketing/screenshots/ipad/01-grid-view-inspector.jpeg" alt="iPad：海报网格与条目检查器" />
</p>

### 🌌 Mac 屏保

把资料库的海报和背景图变成 macOS 屏幕保护程序。选择要展示的作品、布局以及每张幻灯片显示的信息，在设置中即可安装。资料库变化时，屏保会自动更新。

<p align="center">
  <img width="640" src=".marketing/screenshots/mac/screen-saver/01-editorial-cover.jpeg" alt="杂志封面屏保布局" />
</p>

### ☁️ 同步、备份与终端

- **iCloud 同步**：在所有设备间同步资料库和偏好设置。
- **备份与导出**：备份和还原资料库与设置，或导出为 CSV、JSON、电子表格等格式。
- **中文、英文、日文元数据**：通过 TMDb 检索和获取。
- **[anishelf-cli](https://github.com/samuelhe52/anishelf-cli)**：提供 `ani` 命令，让你或你的编程 Agent 以只读方式访问资料库。Agent 可以按照它的 [SKILL.md](https://github.com/samuelhe52/anishelf-cli/blob/main/skills/anishelf-cli/SKILL.md) 操作。

**更多截图（包括深色模式、iPhone Duo、Mac 和全部屏保布局）请见[截图](docs/screenshots.zh-CN.md)。**

## 获取 AniShelf

从 [App Store](https://apps.apple.com/app/id6759359144) 下载，支持 iPhone、iPad 和 Mac（iOS、iPadOS 和 macOS 26 及以上版本）；也可以加入 [TestFlight 测试版](https://testflight.apple.com/join/ns3sR38X)，抢先体验新功能。

> 使用 AniShelf 需要一个 TMDb API 密钥，可以从 [The Movie Database](https://www.themoviedb.org/settings/api) 免费获取。

## 开发
### Android
在 Android Studio 中打开本目录，或在仓库根目录运行以下命令。需要 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。命令行构建前设置 `ANDROID_HOME` 或在本目录的 `local.properties` 中设置 `sdk.dir`。

```sh
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows 使用 `gradlew.bat`。首次构建需要联网获取 Gradle 8.9 和 Maven 依赖。生成的调试包位于 `app/build/outputs/apk/debug/app-debug.apk`，最低支持 Android 8.0。应用 ID 为 `dev.davidhua.anishelf`。

**覆盖更新前请确认签名。** 默认使用开发机自己的调试证书。已有安装若使用另一把密钥，需在本机使用原调试密钥构建。可通过 `-PaniShelfDebugKeystore=/absolute/path/to/debug.keystore` 指定采用标准 Android 调试别名与口令的密钥库。请将密钥保存在仓库外。卸载会删除应用数据，换签前请先导出备份。Release 构建默认未签名。
### Apple
需要 Xcode 27 和 Swift 6。

```bash
git clone https://github.com/samuelhe52/AniShelf.git
cd AniShelf
make hooks                   # 启用提交前检查
open MyAnimeList.xcodeproj   # 然后按 ⌘R；首次启动时应用会提示输入 TMDb API 密钥
```

`make help` 会列出构建、运行和测试命令。Xcode 项目和内部目录仍沿用应用的旧名 **MyAnimeList**。

欢迎提交 Pull Request。Commit message 遵循 [Conventional Commits](https://www.conventionalcommits.org/)，主题使用祈使语气并首字母大写，例如 `feat: Add library search`。

## 许可证

Apache License 2.0，详见 [LICENSE](LICENSE)。

## 致谢

- 感谢 [The Movie Database (TMDb)](https://www.themoviedb.org/) 提供全面的动画数据库
- 感谢 [Kingfisher](https://github.com/onevcat/Kingfisher) 提供图片加载与缓存功能
