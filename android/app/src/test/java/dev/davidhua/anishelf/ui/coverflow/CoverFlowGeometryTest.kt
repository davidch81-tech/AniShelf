package dev.davidhua.anishelf.ui.coverflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoverFlowGeometryTest {

    private val posterWidth = 300f
    private val posterHeight = 450f

    @Test
    fun centerIsFlatAndFullSize() {
        assertEquals(0f, CoverFlowGeometry.rotationY(0f), 0.001f)
        assertEquals(1f, CoverFlowGeometry.scale(0f), 0.001f)
        assertEquals(0f, CoverFlowGeometry.offsetXPx(0f, posterWidth), 0.001f)
        assertEquals(1f, CoverFlowGeometry.alpha(0f), 0.001f)
    }

    @Test
    fun rotationFacesCenter() {
        // 左侧为正、右侧为负
        assertTrue(CoverFlowGeometry.rotationY(-1f) > 0f)
        assertTrue(CoverFlowGeometry.rotationY(1f) < 0f)
        assertEquals(54f, CoverFlowGeometry.rotationY(-1f), 0.001f)
        assertEquals(-54f, CoverFlowGeometry.rotationY(1f), 0.001f)
        // 超过 1 张后角度不再增加
        assertEquals(-54f, CoverFlowGeometry.rotationY(2.5f), 0.001f)
    }

    @Test
    fun scaleNeverBelowFloor() {
        assertEquals(0.84f, CoverFlowGeometry.scale(1f), 0.001f)
        assertEquals(0.79f, CoverFlowGeometry.scale(2f), 0.001f)
        assertEquals(0.55f, CoverFlowGeometry.scale(10f), 0.001f)
        assertTrue(CoverFlowGeometry.scale(0.5f) in 0.84f..1f)
    }

    @Test
    fun landscapeOffsetsUseNearAndStepFactors() {
        // 中心到第一张侧海报 0.70W，之后每张 +0.42W
        val first = CoverFlowGeometry.offsetXPx(
            1f, posterWidth,
            CoverFlowGeometry.LANDSCAPE_NEAR_FACTOR,
            CoverFlowGeometry.LANDSCAPE_STEP_FACTOR,
        )
        val second = CoverFlowGeometry.offsetXPx(
            2f, posterWidth,
            CoverFlowGeometry.LANDSCAPE_NEAR_FACTOR,
            CoverFlowGeometry.LANDSCAPE_STEP_FACTOR,
        )
        val third = CoverFlowGeometry.offsetXPx(
            3f, posterWidth,
            CoverFlowGeometry.LANDSCAPE_NEAR_FACTOR,
            CoverFlowGeometry.LANDSCAPE_STEP_FACTOR,
        )
        assertEquals(0.70f * posterWidth, first, 0.01f)
        assertEquals(1.12f * posterWidth, second, 0.01f)
        assertEquals(1.54f * posterWidth, third, 0.01f)
    }

    @Test
    fun landscapeScaleStepsDown() {
        assertEquals(1f, CoverFlowGeometry.landscapeScale(0f), 0.001f)
        assertEquals(0.86f, CoverFlowGeometry.landscapeScale(1f), 0.001f)
        assertEquals(0.82f, CoverFlowGeometry.landscapeScale(2f), 0.001f)
        assertEquals(0.78f, CoverFlowGeometry.landscapeScale(3f), 0.001f)
        assertEquals(0.62f, CoverFlowGeometry.landscapeScale(20f), 0.001f)
    }

    @Test
    fun landscapeMaskGrowsOutwards() {
        assertEquals(0f, CoverFlowGeometry.landscapeMaskAlpha(0f), 0.001f)
        assertEquals(0.12f, CoverFlowGeometry.landscapeMaskAlpha(1f), 0.001f)
        assertEquals(0.17f, CoverFlowGeometry.landscapeMaskAlpha(2f), 0.001f)
        assertEquals(0.40f, CoverFlowGeometry.landscapeMaskAlpha(20f), 0.001f)
        // 中心半格内几乎透明，避免滑动时中间出现黑块
        assertTrue(CoverFlowGeometry.landscapeMaskAlpha(0.5f) < 0.04f)
    }

    @Test
    fun outermostCardsFadeInAndOut() {
        assertEquals(1f, CoverFlowGeometry.landscapeEdgeFade(0f), 0.001f)
        assertEquals(1f, CoverFlowGeometry.landscapeEdgeFade(4f), 0.001f)
        assertEquals(1f, CoverFlowGeometry.landscapeEdgeFade(5f), 0.001f)
        assertTrue(CoverFlowGeometry.landscapeEdgeFade(5.5f) in 0.01f..0.99f)
        assertEquals(0f, CoverFlowGeometry.landscapeEdgeFade(6.5f), 0.001f)
    }

    @Test
    fun landscapeReflectionStaysAbsolute() {
        // 横屏倒影按 0.56 基准计算，海报放大到 0.585 时倒影高度不变
        val refl = CoverFlowGeometry.landscapeReflectionHeightPx(1000f)
        assertEquals(0.56f * 1000f * 0.22f, refl, 0.01f)
    }

    @Test
    fun offsetsAreMirrorSymmetric() {
        for (d in listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 3f)) {
            assertEquals(
                CoverFlowGeometry.offsetXPx(-d, posterWidth),
                -CoverFlowGeometry.offsetXPx(d, posterWidth),
                0.001f,
            )
        }
    }

    @Test
    fun offsetFollowsFormula() {
        // d = 1：0.74W
        assertEquals(0.74f * posterWidth, CoverFlowGeometry.offsetXPx(1f, posterWidth), 0.01f)
        // d = 2：0.74W + 0.42W
        assertEquals(1.16f * posterWidth, CoverFlowGeometry.offsetXPx(2f, posterWidth), 0.01f)
        // 连续的中间位置：d = 1.5 介于两者之间
        val between = CoverFlowGeometry.offsetXPx(1.5f, posterWidth)
        assertTrue(between > CoverFlowGeometry.offsetXPx(1f, posterWidth))
        assertTrue(between < CoverFlowGeometry.offsetXPx(2f, posterWidth))
    }

    @Test
    fun zIndexPutsCenterOnTop() {
        assertEquals(0f, CoverFlowGeometry.zIndex(0f), 0.001f)
        assertTrue(CoverFlowGeometry.zIndex(0.2f) < CoverFlowGeometry.zIndex(0f))
        assertTrue(CoverFlowGeometry.zIndex(2f) < CoverFlowGeometry.zIndex(1f))
    }

    @Test
    fun alphaFadesOutwards() {
        assertTrue(CoverFlowGeometry.alpha(1f) < CoverFlowGeometry.alpha(0f))
        assertTrue(CoverFlowGeometry.alpha(2f) < CoverFlowGeometry.alpha(1f))
        assertTrue(CoverFlowGeometry.alpha(20f) >= 0.25f)
    }

    @Test
    fun reflectionIsShallow() {
        assertEquals(0.22f * posterHeight, CoverFlowGeometry.reflectionHeightPx(posterHeight), 0.01f)
        assertEquals(0.2f, CoverFlowGeometry.REFLECTION_TOP_ALPHA, 0.001f)
    }

    @Test
    fun posterKeepsTwoByThree() {
        val width = CoverFlowGeometry.posterWidthPx(posterHeight)
        assertEquals(2f / 3f, width / posterHeight, 0.0001f)
        assertEquals(0.54f * 1000f, CoverFlowGeometry.posterHeightPx(1000f), 0.01f)
        assertEquals(0.585f * 1000f, CoverFlowGeometry.posterHeightPx(1000f, landscape = true), 0.01f)
    }

    @Test
    fun snapTargetRoundsToNearestWithoutVelocity() {
        assertEquals(2f, CoverFlowGeometry.snapTarget(1.6f, 0f, 200f, 10), 0.001f)
        assertEquals(1f, CoverFlowGeometry.snapTarget(1.4f, 0f, 200f, 10), 0.001f)
        assertEquals(0f, CoverFlowGeometry.snapTarget(-1f, 0f, 200f, 10), 0.001f)
        assertEquals(10f, CoverFlowGeometry.snapTarget(20f, 0f, 200f, 10), 0.001f)
    }

    @Test
    fun flingMovesFurtherWhenFast() {
        // 负速度 = 向左甩 = 往后翻（flowPosition 增大）
        val slow = CoverFlowGeometry.snapTarget(1f, -100f, 200f, 10)
        val fast = CoverFlowGeometry.snapTarget(1f, -3000f, 200f, 10)
        assertTrue("快速滑动应跨多张: slow=$slow fast=$fast", fast > slow)
        // 向右甩应当往回翻
        val back = CoverFlowGeometry.snapTarget(3f, 3000f, 200f, 10)
        assertTrue("向右甩应回到更小的序号: back=$back", back < 3f)
    }

    @Test
    fun cameraDistanceGrowsWithCardSize() {
        val small = CoverFlowGeometry.cameraDistancePx(2f, 400f)
        val large = CoverFlowGeometry.cameraDistancePx(2f, 900f)
        assertTrue(large > small)
        assertTrue(small >= 28f)
    }

    @Test
    fun positionsAreContinuous() {
        // 采样同一区间，相邻采样点的偏移变化应平滑（不会跳变）
        var previous = CoverFlowGeometry.offsetXPx(-2f, posterWidth)
        var t = -2f
        while (t <= 2f) {
            val current = CoverFlowGeometry.offsetXPx(t, posterWidth)
            assertTrue(abs(current - previous) < posterWidth * 0.1f)
            previous = current
            t += 0.05f
        }
    }
}
