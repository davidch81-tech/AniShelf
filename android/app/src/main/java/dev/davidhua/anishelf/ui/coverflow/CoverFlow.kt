package dev.davidhua.anishelf.ui.coverflow

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import dev.davidhua.anishelf.ui.theme.LocalThemeReducedMotion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.davidhua.anishelf.data.EntryEntity
import androidx.compose.foundation.layout.offset
import dev.davidhua.anishelf.ui.PosterImage
import dev.davidhua.anishelf.ui.progressText
import dev.davidhua.anishelf.ui.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt


/**
 * 经典 CoverFlow：连续浮点位置驱动，中心正面最大，两侧朝中心旋转、缩小、变暗并渐隐。
 *
 * 位置读取全部发生在 graphicsLayer / 绘制阶段，只有“当前中心序号”变化时才会重组。
 */
@Composable
fun CoverFlow(
    entries: List<EntryEntity>,
    onOpenEntry: (Long) -> Unit,
    modifier: Modifier = Modifier,
    initialPosition: Float = 0f,
    onPositionChange: (Float) -> Unit = {},
    onOpenPortrait: (Long) -> Unit = onOpenEntry,
    reflectionEnabled: Boolean = true,
    reflectionFraction: Float = 0.22f,
    focusOverviewLines: Int = 3,
    focusShowRating: Boolean = true,
    onLongPressEntry: ((Long) -> Unit)? = null,
) {
    if (entries.isEmpty()) return
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val currentEntries by rememberUpdatedState(entries)
    val currentOnOpenEntry by rememberUpdatedState(onOpenEntry)
    val currentOnLongPress by rememberUpdatedState(onLongPressEntry)
    val flow = remember {
        mutableFloatStateOf(initialPosition.coerceIn(0f, entries.lastIndex.toFloat()))
    }
    val center by remember { derivedStateOf { flow.floatValue.roundToInt() } }
    var settleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val savePosition by rememberUpdatedState(onPositionChange)
    fun moveTo(target: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            settle(flow, target)
            savePosition(flow.floatValue)
        }
    }
    var focusedEntry by remember { mutableStateOf<EntryEntity?>(null) }
    val reducedMotion = LocalThemeReducedMotion.current
    BackHandler(enabled = focusedEntry != null) { focusedEntry = null }

    LaunchedEffect(entries.size) {
        val last = entries.lastIndex.toFloat()
        settleJob?.cancel()
        flow.floatValue = flow.floatValue.coerceIn(0f, last)
    }
    LaunchedEffect(center) { haptics.select() }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { savePosition(flow.floatValue) }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        val density = LocalDensity.current
        val screenHeightPx = constraints.maxHeight.toFloat()
        val boxHeight = maxHeight
        val landscape = maxWidth > maxHeight
        val posterHeightPx = CoverFlowGeometry.posterHeightPx(screenHeightPx, landscape)
        val posterWidthPx = CoverFlowGeometry.posterWidthPx(posterHeightPx)
        val posterHeight = with(density) { posterHeightPx.toDp() }
        val posterWidth = with(density) { posterWidthPx.toDp() }
        val gapPx = with(density) { CoverFlowGeometry.REFLECTION_GAP_DP.dp.toPx() }
        // 倒影保持原绝对高度：海报放大时不跟着变高
        val reflectionHeightPx = if (!reflectionEnabled) {
            0f
        } else if (landscape) {
            screenHeightPx * 0.56f * reflectionFraction
        } else {
            posterHeightPx * reflectionFraction
        }
        val columnHeightPx = posterHeightPx + gapPx + reflectionHeightPx
        // 基准列高（海报放大前的尺寸），用于把标题固定在原位置
        val referenceColumnPx = if (landscape) {
            screenHeightPx * CoverFlowGeometry.REFLECTION_REFERENCE_FRACTION + gapPx + reflectionHeightPx
        } else {
            columnHeightPx
        }
        val stageShiftPx = -(columnHeightPx - referenceColumnPx) / 2f
        val nearFactor = if (landscape) CoverFlowGeometry.LANDSCAPE_NEAR_FACTOR else 0.74f
        val radius = if (landscape) CoverFlowGeometry.VISIBLE_RADIUS_LANDSCAPE else CoverFlowGeometry.VISIBLE_RADIUS
        val stridePx = posterWidthPx * nearFactor

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (focusedEntry != null) {
                        Modifier
                    } else {
                        Modifier
                .pointerInput(entries.size, stridePx) {
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { settleJob?.cancel(); tracker.resetTracking() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            flow.floatValue = (flow.floatValue - dragAmount / stridePx)
                                .coerceIn(0f, entries.lastIndex.toFloat())
                        },
                        onDragEnd = {
                            val velocity = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
                            val target = CoverFlowGeometry.snapTarget(
                                flowPosition = flow.floatValue,
                                velocityPxPerSecond = velocity,
                                stridePx = stridePx,
                                maxIndex = entries.lastIndex,
                            )
                            moveTo(target)
                        },
                        onDragCancel = {
                            moveTo(flow.floatValue.roundToInt().toFloat())
                        },
                    )
                }
                .clearAndSetSemantics {
                    val entry = entries.getOrNull(center) ?: return@clearAndSetSemantics
                    contentDescription = entry.displayTitle
                    stateDescription = "第 ${center + 1} 部，共 ${entries.size} 部"
                    onClick(label = "打开作品") {
                        if (landscape) focusedEntry = entry else currentOnOpenEntry(entry.id)
                        true
                    }
                    customActions = buildList {
                        if (center > 0) add(CustomAccessibilityAction("上一部") {
                            moveTo((center - 1).toFloat())
                            true
                        })
                        if (center < entries.lastIndex) add(CustomAccessibilityAction("下一部") {
                            moveTo((center + 1).toFloat())
                            true
                        })
                    }
                    if (onLongPressEntry != null) {
                        onLongClick(label = "更多操作") {
                            val entry = currentEntries.getOrNull(center) ?: return@onLongClick false
                            currentOnLongPress?.invoke(entry.id)
                            true
                        }
                    }
                }
                .pointerInput(entries.size, stridePx, posterHeightPx, onLongPressEntry != null) {
                    fun indexAt(x: Float) = nearestIndex(
                        entriesCount = currentEntries.size,
                        flowPosition = flow.floatValue,
                        tapX = x,
                        centerX = size.width / 2f,
                        posterWidthPx = posterWidthPx,
                        nearFactor = nearFactor,
                        radius = radius,
                    )
                    detectTapGestures(
                        onLongPress = if (onLongPressEntry == null) null else { position ->
                            val posterTop = (size.height - columnHeightPx) / 2f + stageShiftPx
                            if (position.y in posterTop..(posterTop + posterHeightPx)) {
                                currentEntries.getOrNull(indexAt(position.x))?.let { entry ->
                                    haptics.tick()
                                    currentOnLongPress?.invoke(entry.id)
                                }
                            }
                        },
                        onTap = tap@{ position ->
                            val posterTop = (size.height - columnHeightPx) / 2f + stageShiftPx
                            if (!landscape && position.y !in posterTop..(posterTop + posterHeightPx)) return@tap
                            val tapIndex = indexAt(position.x)
                            val entry = currentEntries.getOrNull(tapIndex) ?: return@tap
                            if (tapIndex == center) {
                                if (landscape) focusedEntry = entry else currentOnOpenEntry(entry.id)
                            } else {
                                moveTo(tapIndex.toFloat())
                            }
                        },
                    )
                }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val first = (center - radius).coerceAtLeast(0)
            val last = (center + radius).coerceAtMost(entries.lastIndex)
            for (index in first..last) {
                val entry = entries[index]
                key(entry.id) {
                    CoverCard(
                        entry = entry,
                        index = index,
                        flow = flow,
                        posterWidth = posterWidth,
                        posterHeight = posterHeight,
                        landscape = landscape,
                        stageShiftPx = stageShiftPx,
                        reflectionHeightPx = reflectionHeightPx,
                        nearFactor = nearFactor,
                        zIndex = CoverFlowGeometry.zIndex((index - center).toFloat()),
                    )
                }
            }

            AnimatedContent(
                targetState = focusedEntry,
                modifier = Modifier.fillMaxSize().zIndex(1f),
                contentKey = { it?.id },
                transitionSpec = {
                    val enter = when {
                        reducedMotion || targetState == null -> EnterTransition.None
                        else -> fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(200))
                    }
                    val exit = if (reducedMotion || initialState == null) ExitTransition.None else fadeOut(tween(220))
                    (enter togetherWith exit).using(null)
                },
                label = "landscapeCoverFocus",
            ) { displayed ->
                displayed?.let { focused ->
                    LandscapeFocusedView(
                        entry = focused,
                        active = focusedEntry?.id == focused.id,
                        onExit = { focusedEntry = null },
                        onOpenPortrait = { onOpenPortrait(focused.id) },
                        overviewLines = focusOverviewLines,
                        showRating = focusShowRating,
                    )
                }
            }

            entries.getOrNull(center)?.takeIf { focusedEntry == null }?.let { current ->
                val columnBottom = with(density) { (referenceColumnPx / 2f).toDp() }
                // 以顶部对齐：位置只跟基准列高有关，海报放大时文字不动
                val captionTop = (boxHeight / 2 + columnBottom + 12.dp)
                CoverCaption(
                    entry = current,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = captionTop),
                )
            }
        }
    }
}

@Composable
private fun CoverCard(
    entry: EntryEntity,
    index: Int,
    flow: androidx.compose.runtime.MutableFloatState,
    posterWidth: androidx.compose.ui.unit.Dp,
    posterHeight: androidx.compose.ui.unit.Dp,
    landscape: Boolean,
    stageShiftPx: Float,
    reflectionHeightPx: Float,
    nearFactor: Float,
    zIndex: Float,
) {
    val gap = CoverFlowGeometry.REFLECTION_GAP_DP.dp
    val reflectionHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
        reflectionHeightPx.toDp()
    }
    val columnHeight = posterHeight + gap + reflectionHeight
    // 旋转原点放在海报本体中心
    val posterCenterFraction = (posterHeight / 2f) / columnHeight

    val layer = rememberGraphicsLayer()
    val posterShape = RoundedCornerShape(5.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(posterWidth)
            .zIndex(zIndex)
            .graphicsLayer {
                val d = index - flow.floatValue
                translationX = CoverFlowGeometry.offsetXPx(
                    d = d,
                    posterWidthPx = posterWidth.toPx(),
                    nearFactor = nearFactor,
                    farFactor = CoverFlowGeometry.LANDSCAPE_STEP_FACTOR,
                )
                translationY = stageShiftPx
                rotationY = CoverFlowGeometry.rotationY(d)
                cameraDistance = CoverFlowGeometry.cameraDistancePx(density, posterHeight.toPx())
                val s = if (landscape) CoverFlowGeometry.landscapeScale(d) else CoverFlowGeometry.scale(d)
                scaleX = s
                scaleY = s
                alpha = if (landscape) CoverFlowGeometry.landscapeEdgeFade(d) else CoverFlowGeometry.alpha(d)
                transformOrigin = TransformOrigin(0.5f, posterCenterFraction)
            },
    ) {
        // 录制“已经过圆角裁剪、四角带 alpha”的海报渲染结果
        Box(
            modifier = Modifier
                .size(posterWidth, posterHeight)
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(posterShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                PosterImage(entry, width = 780, description = entry.displayTitle)
            }
        }
        Spacer(modifier = Modifier.height(gap))
        // 倒影：从录制层里按 srcRect 取海报最底部 R 像素，垂直翻转后画出来。
        // 圆角直接继承录制层（同一 alpha 蒙版），上面用 DstIn 渐变淡出。
        Canvas(
            modifier = Modifier
                .size(posterWidth, reflectionHeight)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            val posterHeightPx = posterHeight.toPx()
            val reflectionHeightPx = reflectionHeight.toPx()
            withTransform({
                // 先垂直翻转、再上移一屏：倒影第一行严格对应海报最后一行
                scale(1f, -1f, pivot = androidx.compose.ui.geometry.Offset.Zero)
                translate(0f, -posterHeightPx)
            }) {
                drawLayer(layer)
            }
            // 只保留顶部约 18% 的不透明度，向下渐隐到 0
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.18f),
                    0.75f to Color.Transparent,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }
}

/** 中心海报下方的标题，独立于卡片变换，保证所有海报垂直居中对齐。 */
@Composable
private fun CoverCaption(
    entry: EntryEntity,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = entry.displayTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = listOfNotNull(
                entry.year?.toString(),
                progressText(entry),
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 点击位置反推最近的卡片序号。 */
internal fun nearestIndex(
    entriesCount: Int,
    flowPosition: Float,
    tapX: Float,
    centerX: Float,
    posterWidthPx: Float,
    nearFactor: Float = 0.74f,
    radius: Int = CoverFlowGeometry.VISIBLE_RADIUS,
): Int {
    if (entriesCount == 0) return -1
    val from = (flowPosition.roundToInt() - radius).coerceAtLeast(0)
    val to = (flowPosition.roundToInt() + radius).coerceAtMost(entriesCount - 1)
    var best = -1
    var bestDistance = Float.MAX_VALUE
    for (i in from..to) {
        val d = i - flowPosition
        val x = centerX + CoverFlowGeometry.offsetXPx(
            d = d,
            posterWidthPx = posterWidthPx,
            nearFactor = nearFactor,
            farFactor = CoverFlowGeometry.LANDSCAPE_STEP_FACTOR,
        )
        val distance = abs(x - tapX)
        if (distance < bestDistance) {
            bestDistance = distance
            best = i
        }
    }
    return best
}

private suspend fun settle(flow: androidx.compose.runtime.MutableFloatState, target: Float) {
    val animatable = Animatable(flow.floatValue)
    animatable.animateTo(
        targetValue = target,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
    ) { flow.floatValue = value }
    flow.floatValue = target
}

/** 横屏 CoverFlow 的聚焦态：左侧海报、右侧简介，点空白退出，右下角箭头转竖屏打开详情。 */
@Composable
private fun LandscapeFocusedView(
    entry: EntryEntity,
    active: Boolean,
    onExit: () -> Unit,
    onOpenPortrait: () -> Unit,
    overviewLines: Int,
    showRating: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(active) { if (active) detectTapGestures { onExit() } },
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 40.dp, vertical = 28.dp)
                .pointerInput(active) { if (active) detectTapGestures { onExit() } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.86f)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                // 复用 CoverCard 已加载的同一 URL/尺寸，避免聚焦态二次解码黑一下
                PosterImage(entry, width = 780, description = entry.displayTitle)
            }
            Spacer(modifier = Modifier.width(32.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = listOfNotNull(
                        entry.year?.toString(),
                        when (entry.animeType) {
                            "movie" -> "剧场版"
                            "season" -> "第 ${entry.seasonNumber ?: 1} 季"
                            else -> "TV 动画"
                        },
                        entry.voteAverage?.let { "★ " + "%.1f".format(it) }.takeIf { showRating },
                        entry.totalEpisodes?.let { "$it 集" }.takeIf { showRating && entry.animeType != "movie" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = entry.overview.orEmpty().ifBlank { "还没有简介。" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (overviewLines <= 0) Int.MAX_VALUE else overviewLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        androidx.compose.material3.Surface(
            onClick = onOpenPortrait,
            enabled = active,
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 32.dp, bottom = 28.dp)
                .size(52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "竖屏打开详情",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
