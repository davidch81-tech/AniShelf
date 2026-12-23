package dev.davidhua.anishelf.ui.coverflow

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * CoverFlow 的纯几何计算：全部由连续浮点位置 d = itemIndex - flowPosition 驱动。
 *
 * 这些函数不依赖 Compose / Android，方便单元测试。
 */
object CoverFlowGeometry {

    /** 最大旋转角（度）。 */
    const val MAX_ROTATION = 54f

    /** 倒影高度占海报高度的比例。 */
    const val REFLECTION_HEIGHT_FRACTION = 0.22f

    /** 倒影顶部透明度。 */
    const val REFLECTION_TOP_ALPHA = 0.20f

    /** 海报与倒影之间的间隙（dp）。 */
    const val REFLECTION_GAP_DP = 3f

    /** 竖屏海报高度占屏幕高度的比例。 */
    const val POSTER_HEIGHT_SCREEN_FRACTION = 0.54f

    /** 横屏海报高度占屏幕高度的比例（比竖屏大约 10%）。 */
    const val POSTER_HEIGHT_LANDSCAPE_FRACTION = 0.585f

    /** 倒影高度以这个基准海报高度计算，海报放大时倒影不加高。 */
    const val REFLECTION_REFERENCE_FRACTION = 0.56f

    /** 左右各保留的卡片数量。 */
    const val VISIBLE_RADIUS = 4

    /** 横屏两侧各保留 6 张，最外两张溢出屏幕，保证左右铺满。 */
    const val VISIBLE_RADIUS_LANDSCAPE = 6

    /** 横屏：中心到第一张侧海报的中心距（×W）。 */
    const val LANDSCAPE_NEAR_FACTOR = 0.70f

    /** 横屏：后续每张侧海报递增的中心距（×W）。 */
    const val LANDSCAPE_STEP_FACTOR = 0.42f

    /** near = min(|d|, 1)，远侧继续线性衰减用的量。 */
    fun near(d: Float): Float = min(abs(d), 1f)

    fun far(d: Float): Float = max(abs(d) - 1f, 0f)

    /** 朝中心旋转：左侧为正，右侧为负。 */
    fun rotationY(d: Float): Float = -sign(d) * MAX_ROTATION * near(d)

    /** 近大远小，最小 0.55。 */
    fun scale(d: Float): Float =
        max(0.55f, 1f - 0.16f * near(d) - 0.05f * far(d))

    /** 横屏：近侧 0.86，之后每张 -0.04，最低 0.62。 */
    fun landscapeScale(d: Float): Float =
        max(0.62f, 1f - 0.14f * near(d) - 0.04f * far(d))

    /**
     * 横屏侧海报的黑色遮罩：近侧 0.12，每张 +0.05，上限 0.40。
     * 中心附近为 0（near² 衰减），滑动过程中不会在正中间出现黑色块。
     */
    fun landscapeMaskAlpha(d: Float): Float {
        val n = near(d)
        return (0.12f * n * n + 0.05f * far(d)).coerceIn(0f, 0.40f)
    }

    /** 最外两张卡片的淡入淡出：靠近屏幕边缘时逐渐透明，避免突然出现/消失。 */
    fun landscapeEdgeFade(d: Float): Float {
        val a = abs(d)
        val start = VISIBLE_RADIUS_LANDSCAPE - 1f
        return if (a <= start) 1f else (1f - (a - start)).coerceIn(0f, 1f)
    }

    /** 相对中心在屏幕上的横向偏移（像素）。 */
    fun offsetXPx(
        d: Float,
        posterWidthPx: Float,
        nearFactor: Float = 0.74f,
        farFactor: Float = 0.42f,
    ): Float =
        sign(d) * (nearFactor * posterWidthPx * near(d) + farFactor * posterWidthPx * far(d))

    /** 绘制层级：越靠近中心越大。 */
    fun zIndex(d: Float): Float = -abs(d)

    /** 远侧继续变暗并渐隐。 */
    fun alpha(d: Float): Float =
        (1f - 0.18f * near(d) - 0.30f * far(d)).coerceIn(0.25f, 1f)

    /** 相机距离（像素），随卡片尺寸适当放大。 */
    fun cameraDistancePx(density: Float, posterHeightPx: Float): Float =
        14f * density * (1f + posterHeightPx / 4000f)

    /** 倒影高度（像素）。默认按海报高度算。 */
    fun reflectionHeightPx(posterHeightPx: Float): Float =
        posterHeightPx * REFLECTION_HEIGHT_FRACTION

    /** 横屏倒影：以基准海报高度计算，海报放大时倒影保持原绝对高度。 */
    fun landscapeReflectionHeightPx(screenHeightPx: Float): Float =
        screenHeightPx * REFLECTION_REFERENCE_FRACTION * REFLECTION_HEIGHT_FRACTION

    fun posterHeightPx(screenHeightPx: Float, landscape: Boolean = false): Float =
        screenHeightPx * if (landscape) POSTER_HEIGHT_LANDSCAPE_FRACTION else POSTER_HEIGHT_SCREEN_FRACTION

    /** 海报 2:3，宽度由高度反推。 */
    fun posterWidthPx(posterHeightPx: Float): Float = posterHeightPx * 2f / 3f

    /**
     * 松手后的吸附目标。
     *
     * @param flowPosition 当前浮点位置
     * @param velocityPxPerSecond 横向速度（正 = 向右滑）
     * @param stridePx 相邻两张卡片之间的基准间距
     */
    fun snapTarget(
        flowPosition: Float,
        velocityPxPerSecond: Float,
        stridePx: Float,
        maxIndex: Int,
    ): Float {
        if (maxIndex <= 0) return 0f
        val fling = (velocityPxPerSecond / stridePx) * 0.25f
        val target = flowPosition - fling
        return target.coerceIn(0f, maxIndex.toFloat()).roundToInt().toFloat()
    }
}
