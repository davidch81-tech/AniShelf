package dev.davidhua.anishelf.widget

import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

@Composable
internal fun WidgetEditor(
    title: String, busy: Boolean, failed: Boolean, bounds: Bounds, preview: RemoteViews?,
    onClose: () -> Unit, onSave: () -> Unit, options: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
        Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 960.dp).fillMaxWidth().heightIn(min = 64.dp)
                .padding(start = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, enabled = !busy) {
                    Icon(Icons.Rounded.Close, stringResource(android.R.string.cancel))
                }
                Text(title, Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Button(onClick = onSave, enabled = !busy) { Text("保存") }
            }
            if (failed) Text("无法更新小部件，请重试", color = colors.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            BoxWithConstraints(Modifier.weight(1f).widthIn(max = 960.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                val scroll = rememberScrollState()
                val controls: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.verticalScroll(scroll).padding(top = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp), content = options)
                }
                if (maxWidth >= 600.dp || (maxWidth >= 480.dp && maxHeight < 360.dp)) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        LivePreview(preview, bounds, failed, Modifier.weight(1f).padding(bottom = 16.dp).fillMaxHeight())
                        controls(Modifier.weight(1.1f))
                    }
                } else {
                    val previewHeight = minOf(bounds.height.dp + 32.dp, maxHeight * .43f, 312.dp)
                    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().align(Alignment.TopCenter)) {
                        LivePreview(preview, bounds, failed, Modifier.fillMaxWidth()
                            .height(previewHeight))
                        controls(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePreview(views: RemoteViews?, bounds: Bounds, failed: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge) {
        val wash = Brush.linearGradient(listOf(
            lerp(colors.surfaceContainerHigh, colors.primary, .17f),
            lerp(colors.surfaceContainerHigh, colors.tertiary, .09f)
        ))
        Box(Modifier.background(wash).padding(14.dp), contentAlignment = Alignment.Center) {
            if (views == null) {
                if (!failed) CircularProgressIndicator(Modifier.size(28.dp))
            } else key(views) {
                AndroidView(
                    // Measure at launcher size so wrapping and responsive layouts match the home screen.
                    modifier = Modifier.layout { measurable, constraints ->
                        val width = bounds.width.dp.roundToPx().coerceAtLeast(1)
                        val height = bounds.height.dp.roundToPx().coerceAtLeast(1)
                        val child = measurable.measure(Constraints.fixed(width, height))
                        val scale = minOf(1f, constraints.maxWidth.toFloat() / width, constraints.maxHeight.toFloat() / height)
                        layout((width * scale).roundToInt(), (height * scale).roundToInt()) {
                            child.placeWithLayer(0, 0) {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = scale
                                scaleY = scale
                            }
                        }
                    },
                    factory = { context ->
                        object : FrameLayout(context) {
                            override fun onInterceptTouchEvent(event: android.view.MotionEvent) = true
                        }.apply {
                            importantForAccessibility = ViewGroup.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            addView(views.apply(context, this))
                        }
                    }
                )
            }
        }
    }
}
