package dev.davidhua.anishelf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherMonochromeTest {
    @Test fun themedArtworkFitsTheCircularSafeZone() {
        val app = RuntimeEnvironment.getApplication()
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val launcher = app.getDrawable(id) as AdaptiveIconDrawable
            val mark = requireNotNull(launcher.monochrome)
            val image = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
            mark.setBounds(0, 0, 432, 432)
            mark.draw(Canvas(image))
            var left = 432
            var right = 0
            for (x in 0 until 432) for (y in 0 until 432) {
                if (Color.alpha(image.getPixel(x, y)) == 0) continue
                assertTrue(hypot(x - 215.5, y - 215.5) <= 132)
                left = minOf(left, x)
                right = maxOf(right, x)
            }
            assertTrue((right - left + 1) / 288.0 in 0.58..0.65)
        }
    }
}
