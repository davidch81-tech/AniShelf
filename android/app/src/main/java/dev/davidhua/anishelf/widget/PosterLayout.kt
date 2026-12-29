package dev.davidhua.anishelf.widget

import kotlin.math.min
import kotlin.math.roundToInt

/** All distances in dp. The art, caption and action share one inset content box. */
internal data class PosterLayout(
    val top: Int, val bottom: Int, val height: Int,
    val topLeft: Float, val topRight: Float, val bottomRight: Float, val bottomLeft: Float,
    val captionPadding: Int, val stub: Int
)

internal fun PosterShape.layout(kind: Kind, index: Int, width: Int, available: Int, scale: Float): PosterLayout {
    val reverse = index % 2 != 0
    val step = if (this == PosterShape.LEAF) ((available - 150) / 6).coerceIn(0, 18) else 0
    val height = available - step
    val arch = min((width - 5).coerceAtLeast(1) * .5f, height * .44f)
    val round = min(26f, arch)
    val small = min(13f, arch)
    val largePad = maxOf(12, (arch * .35f).roundToInt())
    fun shape(tl: Float, tr: Float, br: Float, bl: Float, pad: Int, stub: Int = 0) =
        PosterLayout(if (reverse) step else 0, if (reverse) 0 else step, height, tl, tr, br, bl, pad, stub)
    return when (this) {
        PosterShape.REGULAR -> shape(round, round, round, round, 12)
        PosterShape.ARCH -> if (reverse) shape(small, small, arch, arch, largePad)
                            else shape(arch, arch, small, small, 12)
        PosterShape.LEAF -> if (reverse) shape(small, arch, small, arch, largePad)
                            else shape(arch, small, arch, small, largePad)
        PosterShape.TICKET -> {
            val lines = 34 + (if (height >= 177) 20 else 0) + (if (kind == Kind.Next && height >= 136) 25 else 0)
            val stub = (lines * scale.coerceIn(1f, 1.2f)).roundToInt() + 25
            shape(round, round, round, round, 12, stub)
        }
    }
}
