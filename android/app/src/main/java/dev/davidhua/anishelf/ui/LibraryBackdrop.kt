package dev.davidhua.anishelf.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

internal class LibraryBackdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf<Offset?>(null)

    fun source(modifier: Modifier): Modifier = modifier
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithContent {
            // Record only the page content. Bars consuming this layer must be siblings.
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
}

@Composable
internal fun rememberLibraryBackdrop(): LibraryBackdrop? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { LibraryBackdrop(layer) }
}

@Composable
internal fun Modifier.libraryGlass(
    backdrop: LibraryBackdrop?,
    tint: Color,
    opacity: Float = 0.75f,
): Modifier {
    if (backdrop == null) return drawWithContent {
        drawRect(tint)
        drawContent()
    }
    val crop = rememberGraphicsLayer()
    var origin by remember { mutableStateOf<Offset?>(null) }
    return onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithContent {
            val target = origin
            val source = backdrop.origin
            if (target != null && source != null && target != Offset.Unspecified && source != Offset.Unspecified &&
                size.width > 0 && size.height > 0 && backdrop.layer.size != IntSize.Zero
            ) {
                val radius = 14.dp.toPx()
                val bleed = ceil(radius * 2).toInt()
                val offset = source - target
                crop.record(size = IntSize(
                    ceil(size.width).toInt() + bleed * 2,
                    ceil(size.height).toInt() + bleed * 2,
                )) {
                    drawRect(tint)
                    translate(offset.x + bleed, offset.y + bleed) { drawLayer(backdrop.layer) }
                }
                // Include pixels beyond the visible edge so the blur stays even at the clip.
                val effect = BlurEffect(radiusX = radius, radiusY = radius, edgeTreatment = TileMode.Clamp)
                if (crop.renderEffect != effect) crop.renderEffect = effect
                translate(-bleed.toFloat(), -bleed.toFloat()) { drawLayer(crop) }
                drawRect(tint.copy(alpha = opacity))
            } else {
                drawRect(tint)
            }
            drawContent()
        }
}
