package dev.davidhua.anishelf.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.ui.theme.PagePadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val Port = "https://github.com/davidch81-tech/AniShelf-Android-unofficial-"
private const val Original = "https://github.com/samuelhe52/AniShelf"
private const val Tmdb = "https://www.themoviedb.org/"

private enum class Article(val title: String, val body: String = "", val file: String? = null) {
    Credits("开发者与致谢", """
        原作与产品设计
        Samuel He · @samuelhe52

        Android 移植与维护
        David Hua · @davidch81-tech

        贡献者
        感谢 lume 改进流媒体链接匹配与剧透保护，也感谢为原项目与 Android 移植版提交改进、报告问题和参与测试的贡献者。
    """),
    Brands("第三方服务与商标声明", """
        作品、海报、剧照、作品标识以及第三方服务名称、商标和图形标识的权利归各自权利人所有。

        平台名称与标识仅用于识别资料、评分来源、相关网站及外部观看渠道，不代表合作、赞助、认证或官方关联。

        本应用不托管或分发未经授权的影视内容。第三方服务的内容、地区限制、订阅要求及使用条款由各服务提供方决定。
    """),
    License("Apache License 2.0", file = "LICENSE.txt"),
    Copyright("版权与修改声明", """
        原项目及相关代码的版权归 Samuel He 和相应贡献者所有。使用、修改和再分发源代码时，请遵守适用许可证并保留必要的版权、许可及修改声明。

        Android 版为个人学习、研究和自用而开发，采用 Kotlin 独立实现。平台适配、Material 3 Expressive 界面、观看记录与笔记等功能均有调整，数据结构和使用体验可能与原版不同。此版本由 Android 移植开发者独立维护，未经原作者官方认证。
    """, "NOTICE.txt"),
    Libraries("第三方开源许可", "以下清单由当前构建的运行时依赖及 Maven 许可信息生成。完整的 Apache License 2.0 可在上一页离线阅读。", "third-party.txt"),
    Privacy("隐私与本地数据", """
        本机存储
        资料库、进度、评分、笔记、附件与偏好保存在设备上。卸载或清除应用数据会删除本机副本。

        联网请求
        搜索、作品发现、资料更新和图片加载会向 TMDB 等服务发送查询词、作品标识、语言或图片路径等信息。播出时间查询可访问 TVmaze，观看渠道查询会使用地区信息，可能访问 JustWatch。打开网站或其他应用后，相关服务按各自的隐私政策处理请求。

        可选的智能功能
        使用 AI 分类时，分类要求与作品标题将发送到你配置的 OpenAI 兼容服务或 Gemini。请使用可信的服务并妥善保管 API 密钥。

        备份与分享
        Android 可能根据系统设置备份或迁移资料库、笔记图片和部分偏好。更换设备或卸载前，请在「同步与数据」中导出备份并妥善保存。主动分享或导出的内容可能含个人记录，请先核对接收方。
    """),
}

private data class AboutItem(
    val title: String,
    val icon: ImageVector,
    val subtitle: String? = null,
    val link: String? = null,
    val article: Article? = null,
    val copyable: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(onBack: () -> Unit, tools: @Composable () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    var article by rememberSaveable { mutableStateOf<Article?>(null) }
    val current = article
    val aboutListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val back: () -> Unit = { if (current == null) onBack() else article = null }
    BackHandler(enabled = current != null, onBack = back)
    val uri = LocalUriHandler.current
    val open: (String) -> Unit = { url ->
        runCatching { uri.openUri(url) }.onFailure {
            Toast.makeText(context, "无法打开链接，请检查浏览器设置", Toast.LENGTH_SHORT).show()
        }
    }
    val c = MaterialTheme.colorScheme
    Scaffold(topBar = {
        TopAppBar(title = { Text(current?.title ?: "关于") }, navigationIcon = { PageBackButton(back) })
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val width = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            if (current != null) {
                ArticleReader(current, width, open)
            }
            if (current == null) {
                val show: (Article) -> Unit = { article = it }
                LazyColumn(
                    modifier = width,
                    state = aboutListState,
                    contentPadding = PaddingValues(start = PagePadding, end = PagePadding, top = 10.dp, bottom = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Surface(Modifier.size(84.dp), MaterialTheme.shapes.extraLarge, c.primaryContainer) {
                                Icon(painterResource(R.drawable.ic_launcher_monochrome), null,
                                    Modifier.fillMaxSize().scale(1.5f), tint = c.onPrimaryContainer)
                            }
                            Text("AniShelf", style = MaterialTheme.typography.headlineLarge)
                            Text("Android · $version", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                            Surface(shape = CircleShape, color = c.secondaryContainer) {
                                Text("非官方 Android 移植版", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            Text("记录观看历程，整理属于自己的动画资料库。", Modifier.padding(top = 5.dp),
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                        }
                    }
                    item {
                        AboutPanel {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Info, null, Modifier.size(20.dp), tint = c.primary)
                                Text("关于此版本", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("基于 Samuel He 的 AniShelf 原项目独立开发，采用 Material 3 Expressive 设计。")
                            Text("本版本主要供个人学习和自用，未由原作者发布、认证或维护。", color = c.onSurfaceVariant)
                        }
                    }
                    item {
                        AboutGroup("开发与项目", listOf(
                            AboutItem("Android 版本源码", Icons.Outlined.Code, "David Hua · GitHub", Port, copyable = true),
                            AboutItem("原始项目", Icons.Outlined.AccountTree, "Samuel He · AniShelf", Original, copyable = true),
                            AboutItem(Article.Credits.title, Icons.Outlined.PeopleOutline, article = Article.Credits),
                            AboutItem("问题反馈", Icons.Outlined.Feedback, link = "$Port/issues"),
                            AboutItem("版本更新记录", Icons.Outlined.History, link = "$Port/releases"),
                        ), open, show)
                    }
                    item {
                        AboutSection("数据来源") {
                            AboutPanel {
                                AsyncImage(model = remember(context) {
                                    ImageRequest.Builder(context).data("file:///android_asset/tmdb.svg").crossfade(false).build()
                                }, contentDescription = "TMDB",
                                    modifier = Modifier.width(112.dp).aspectRatio(273.42f / 35.52f))
                                Text("This product uses the TMDB API but is not endorsed or certified by TMDB.")
                                Text("本应用使用 TMDB API，但未获得 TMDB 的认可或认证。", color = c.onSurfaceVariant)
                                TextButton(onClick = { open(Tmdb) }, contentPadding = PaddingValues(0.dp)) {
                                    Text("访问 TMDB")
                                    Spacer(Modifier.weight(1f))
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    item {
                        AboutGroup("第三方品牌与服务", listOf(
                            AboutItem(Article.Brands.title, Icons.Outlined.Public,
                                "名称及标识仅用于识别相关服务，不代表合作、授权或官方关联。", article = Article.Brands),
                        ), open, show)
                    }
                    item {
                        AboutGroup("开源与法律信息", listOf(
                            AboutItem(Article.License.title, Icons.Outlined.Balance, article = Article.License),
                            AboutItem(Article.Copyright.title, Icons.Outlined.Description, article = Article.Copyright),
                            AboutItem(Article.Libraries.title, Icons.Outlined.Layers, article = Article.Libraries),
                            AboutItem(Article.Privacy.title, Icons.Outlined.PrivacyTip, article = Article.Privacy),
                        ), open, show)
                    }
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            tools()
                            Text("Original project by Samuel He\nIndependently developed for Android",
                                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = groupedItemShape(0, 1), color = MaterialTheme.colorScheme.surfaceContainer) {
        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
private fun AboutSection(name: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(name, Modifier.padding(start = 12.dp).semantics { heading() }, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun AboutGroup(name: String, items: List<AboutItem>, open: (String) -> Unit, show: (Article) -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    AboutSection(name) {
        GroupedColumn {
            items.forEachIndexed { index, item ->
                Surface(onClick = { if (item.link != null) open(item.link) else show(requireNotNull(item.article)) },
                    shape = groupedItemShape(index, items.size), color = c.surfaceContainer) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(item.icon, null, tint = c.primary) },
                        headlineContent = { Text(item.title, style = MaterialTheme.typography.titleMedium) },
                        supportingContent = item.subtitle?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (item.copyable && item.link != null) IconButton(onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText(item.title, item.link))
                                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "已复制地址", Toast.LENGTH_SHORT).show()
                                }) { Icon(Icons.Outlined.ContentCopy, "复制${item.title}地址", Modifier.size(19.dp)) }
                                Icon(if (item.link == null) Icons.AutoMirrored.Outlined.KeyboardArrowRight else Icons.AutoMirrored.Outlined.OpenInNew,
                                    null, Modifier.size(19.dp))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArticleReader(article: Article, modifier: Modifier, open: (String) -> Unit) {
    val context = LocalContext.current
    val document by produceState("", article) {
        article.file?.let { name ->
            value = withContext(Dispatchers.IO) { context.assets.open(name).bufferedReader().use { it.readText() } }
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(PagePadding), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SelectionContainer {
            Text(listOf(article.body.trimIndent(), document).filter { it.isNotBlank() }.joinToString("\n\n"),
                style = if (article.file == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium)
        }
        if (article == Article.Credits) TextButton(onClick = { open("$Port/graphs/contributors") }) { Text("查看项目贡献者") }
    }
}
