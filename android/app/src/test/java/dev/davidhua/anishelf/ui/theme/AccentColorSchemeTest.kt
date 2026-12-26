package dev.davidhua.anishelf.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentColorSchemeTest {
    @Test
    fun customAccentsStayReadableInLightAndDark() {
        accentColors.forEach(::assertAccentRoles)
    }

    @Test
    fun artworkAccentsStayReadableAtExtremeTones() {
        listOf(Color.Black, Color.White, Color.Yellow, Color.Blue, Color(0xFF777777))
            .forEach(::assertAccentRoles)
    }

    @Test
    fun coverFlowThemeTransitionKeepsForegroundsReadable() {
        accentColors.forEach { accent ->
            val light = schemeForAccent(accent, dark = false)
            val dark = schemeForAccent(accent, dark = true)
            assertEquals(light, blendSchemes(light, dark, 0f))
            assertEquals(dark, blendSchemes(light, dark, 1f))
            for (step in 1..19) {
                val frame = blendSchemes(light, dark, step / 20f)
                val label = "accent=$accent frame=$step"
                assertReadable(frame.onBackground, frame.background, "$label background")
                assertReadable(frame.onSurface, frame.surface, "$label surface")
                assertReadable(frame.primary, frame.surface, "$label surface accent")
                assertReadable(frame.onPrimary, frame.primary, "$label primary")
                assertReadable(frame.onPrimaryContainer, frame.primaryContainer, "$label primary container")
            }
        }
    }

    private fun assertAccentRoles(accent: Color) {
        for (dark in listOf(false, true)) {
            val scheme = schemeForAccent(accent, dark)
            val context = "accent=$accent dark=$dark"
            val surfaces = listOf(
                scheme.surface, scheme.surfaceContainerLowest, scheme.surfaceContainerLow,
                scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest,
            )
            for (surface in surfaces) {
                assertReadable(scheme.primary, surface, "$context primary text")
                assertReadable(scheme.onSurface, surface, "$context surface text")
            }
            assertReadable(scheme.onPrimary, scheme.primary, "$context primary fill")
            assertReadable(scheme.onSecondary, scheme.secondary, "$context secondary fill")
            assertReadable(scheme.onTertiary, scheme.tertiary, "$context tertiary fill")
            assertReadable(scheme.onPrimaryContainer, scheme.primaryContainer, "$context primary container")
            assertReadable(scheme.onSecondaryContainer, scheme.secondaryContainer, "$context secondary container")
            assertReadable(scheme.onTertiaryContainer, scheme.tertiaryContainer, "$context tertiary container")
            assertReadable(scheme.inversePrimary, scheme.inverseSurface, "$context inverse primary")
            for (color in listOf(scheme.primary, scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer)) {
                assertEquals(context, 1f, color.alpha, 0f)
            }
        }
    }

    private fun assertReadable(foreground: Color, background: Color, context: String) {
        val ratio = contrastRatio(foreground, background)
        assertTrue("$context has contrast $ratio", ratio >= 4.5f)
    }
}
