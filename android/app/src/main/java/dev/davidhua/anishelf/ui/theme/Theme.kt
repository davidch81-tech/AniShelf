@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui.theme

import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.LocalDisplayClock
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext


/** 强调色候选：Material You 之外的“单独调整”。 */
val accentColors = listOf(
    Color(0xFF3F6E5A), // 苔绿
    Color(0xFF3D5A80), // 雾蓝
    Color(0xFF6B4E71), // 藕紫
    Color(0xFF8A5A2B), // 焦糖
    Color(0xFF7A3E4E), // 酱红
    Color(0xFF2F5D62), // 青灰
)

val accentNames = listOf("苔绿", "雾蓝", "藕紫", "焦糖", "酱红", "青灰")

private val neutralLightSurfaces = listOf(
    "surface" to Color(0xFFFBF9F5),
    "background" to Color(0xFFFBF9F5),
    "surfaceVariant" to Color(0xFFEDE8E0),
    "surfaceContainerLowest" to Color(0xFFFFFFFF),
    "surfaceContainerLow" to Color(0xFFF8F5EF),
    "surfaceContainer" to Color(0xFFF3EFE8),
    "surfaceContainerHigh" to Color(0xFFEEE9E1),
    "surfaceContainerHighest" to Color(0xFFE9E3DA),
    "outlineVariant" to Color(0xFFD8D1C7),
)

private val neutralDarkSurfaces = listOf(
    "surface" to Color(0xFF141312),
    "background" to Color(0xFF141312),
    "surfaceVariant" to Color(0xFF2A2724),
    "surfaceContainerLowest" to Color(0xFF0E0D0C),
    "surfaceContainerLow" to Color(0xFF1A1918),
    "surfaceContainer" to Color(0xFF1D1B19),
    "surfaceContainerHigh" to Color(0xFF272421),
    "surfaceContainerHighest" to Color(0xFF322E2A),
    "outlineVariant" to Color(0xFF3A3734),
)

private fun androidx.compose.material3.ColorScheme.withSurfaces(surfaces: List<Pair<String, Color>>): androidx.compose.material3.ColorScheme {
    var scheme = this
    surfaces.forEach { (name, color) ->
        scheme = when (name) {
            "surface" -> scheme.copy(surface = color)
            "background" -> scheme.copy(background = color)
            "surfaceVariant" -> scheme.copy(surfaceVariant = color)
            "outlineVariant" -> scheme.copy(outlineVariant = color)
            "surfaceContainerLowest" -> scheme.copy(surfaceContainerLowest = color)
            "surfaceContainerLow" -> scheme.copy(surfaceContainerLow = color)
            "surfaceContainer" -> scheme.copy(surfaceContainer = color)
            "surfaceContainerHigh" -> scheme.copy(surfaceContainerHigh = color)
            "surfaceContainerHighest" -> scheme.copy(surfaceContainerHighest = color)
            else -> scheme
        }
    }
    return scheme
}

private val monoLight = lightColorScheme(
    primary = Color(0xFF1B1B1B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E4E4),
    onPrimaryContainer = Color(0xFF101010),
    secondary = Color(0xFF444444),
    secondaryContainer = Color(0xFFE7E7E7),
    onSecondaryContainer = Color(0xFF101010),
    tertiary = Color(0xFF444444),
    tertiaryContainer = Color(0xFFE7E7E7),
    onTertiaryContainer = Color(0xFF101010),
).withSurfaces(
    listOf(
        "surface" to Color(0xFFF8F8F8),
        "background" to Color(0xFFF8F8F8),
        "surfaceVariant" to Color(0xFFEAEAEA),
        "outlineVariant" to Color(0xFFD0D0D0),
        "surfaceContainerLowest" to Color.White,
        "surfaceContainerLow" to Color(0xFFF4F4F4),
        "surfaceContainer" to Color(0xFFF0F0F0),
        "surfaceContainerHigh" to Color(0xFFEBEBEB),
        "surfaceContainerHighest" to Color(0xFFE6E6E6),
    ),
)

private val monoDark = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF3A3A3A),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFBDBDBD),
    secondaryContainer = Color(0xFF2E2E2E),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFBDBDBD),
    tertiaryContainer = Color(0xFF2E2E2E),
    onTertiaryContainer = Color.White,
).withSurfaces(
    listOf(
        "surface" to Color(0xFF101010),
        "background" to Color(0xFF101010),
        "surfaceVariant" to Color(0xFF232323),
        "outlineVariant" to Color(0xFF3A3A3A),
        "surfaceContainerLowest" to Color(0xFF0A0A0A),
        "surfaceContainerLow" to Color(0xFF161616),
        "surfaceContainer" to Color(0xFF1A1A1A),
        "surfaceContainerHigh" to Color(0xFF222222),
        "surfaceContainerHighest" to Color(0xFF2B2B2B),
    ),
)

/** Resolve an artwork or user accent against the surfaces that actually display it. */
internal fun schemeForAccent(accent: Color, dark: Boolean): ColorScheme {
    val base = if (dark) {
        darkColorScheme().withSurfaces(neutralDarkSurfaces)
    } else {
        lightColorScheme().withSurfaces(neutralLightSurfaces)
    }
    val seed = accent.copy(alpha = 1f)
    val extreme = if (dark) Color.White else Color.Black
    // This neutral container is the closest in luminance to the accent ink.
    val accentInk = ensureContrast(seed, base.surfaceContainerHighest, extreme)
    val foreground = readableForeground(accentInk, if (dark) base.surface else Color.White)
    val strongContainer = seed.copy(alpha = if (dark) 0.38f else 0.18f).compositeOver(base.surface)
    val softContainer = seed.copy(alpha = if (dark) 0.32f else 0.16f).compositeOver(base.surface)
    val inversePrimary = ensureContrast(seed, base.inverseSurface, if (dark) Color.Black else Color.White)
    return base.copy(
        primary = accentInk,
        onPrimary = foreground,
        primaryContainer = strongContainer,
        onPrimaryContainer = readableForeground(strongContainer, base.onSurface),
        inversePrimary = inversePrimary,
        secondary = accentInk,
        onSecondary = foreground,
        secondaryContainer = softContainer,
        onSecondaryContainer = readableForeground(softContainer, base.onSurface),
        tertiary = accentInk,
        onTertiary = foreground,
        tertiaryContainer = softContainer,
        onTertiaryContainer = readableForeground(softContainer, base.onSurface),
        surfaceTint = accentInk,
    )
}

internal fun contrastRatio(first: Color, second: Color): Float {
    val firstLuminance = first.luminance()
    val secondLuminance = second.luminance()
    return (maxOf(firstLuminance, secondLuminance) + 0.05f) /
        (minOf(firstLuminance, secondLuminance) + 0.05f)
}

private fun readableForeground(background: Color, preferred: Color): Color {
    if (contrastRatio(background, preferred) >= 4.5f) return preferred
    return if (contrastRatio(background, Color.White) >= contrastRatio(background, Color.Black)) {
        Color.White
    } else {
        Color.Black
    }
}

private fun ensureContrast(seed: Color, background: Color, target: Color): Color {
    val seedIsOnTargetSide = (seed.luminance() >= background.luminance()) == (target == Color.White)
    if (seedIsOnTargetSide && contrastRatio(seed, background) >= 4.5f) return seed
    var low = 0f
    var high = 1f
    var result = target
    repeat(14) {
        val fraction = (low + high) / 2
        val color = lerp(seed, target, fraction)
        val onTargetSide = (color.luminance() >= background.luminance()) == (target == Color.White)
        if (onTargetSide && contrastRatio(color, background) >= 4.5f) {
            high = fraction
            result = color
        } else {
            low = fraction
        }
    }
    return result
}

@Composable
internal fun ArtworkColorTheme(colors: ColorScheme?, content: @Composable () -> Unit) {
    // Keep the content in the same composition while an asynchronous accent arrives.
    MaterialExpressiveTheme(
        colorScheme = colors ?: MaterialTheme.colorScheme,
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

internal val LocalThemeDarkFraction = staticCompositionLocalOf { 0f }
internal val LocalThemeReducedMotion = staticCompositionLocalOf { false }
internal val LocalAppLightColors = staticCompositionLocalOf { lightColorScheme() }
internal val LocalAppDarkColors = staticCompositionLocalOf { darkColorScheme() }

@Composable
fun AniShelfTheme(
    mode: String = "system",
    accentIndex: Int = 0,
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = false,
    useDynamicColors: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val accent = accentColors[accentIndex.coerceIn(accentColors.indices)]

    fun scheme(dark: Boolean): ColorScheme = when (mode) {
        "mono" -> if (dark) monoDark else monoLight
        "custom" -> schemeForAccent(accent, dark)
        else -> when {
            useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
            useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
            dark -> darkColorScheme()
            else -> lightColorScheme()
        }
    }

    // Interpolate when system appearance or the Debug palette changes.
    val progress by animateFloatAsState(
        targetValue = if (darkTheme) 1f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 320),
        label = "themeBlend",
    )
    val light = remember(mode, accent, context, configuration, useDynamicColors) { scheme(false) }
    val dark = remember(mode, accent, context, configuration, useDynamicColors) { scheme(true) }
    val colors = remember(light, dark, progress) { blendSchemes(light, dark, progress) }
    val motion = remember(reducedMotion) {
        if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive()
    }
    val clock = (context.applicationContext as AniShelfApp).container.clock.collectAsState().value
    CompositionLocalProvider(
        LocalDisplayClock provides clock,
        LocalThemeDarkFraction provides progress,
        LocalThemeReducedMotion provides reducedMotion,
        LocalAppLightColors provides light,
        LocalAppDarkColors provides dark,
    ) {
        MaterialExpressiveTheme(colorScheme = colors, motionScheme = motion, content = content)
    }
}

/** 在浅色/深色两套 scheme 之间按 t (0..1) 插值。 */
internal fun blendSchemes(light: ColorScheme, dark: ColorScheme, t: Float): ColorScheme {
    if (t <= 0f) return light
    if (t >= 1f) return dark
    fun m(l: Color, d: Color): Color = lerp(l, d, t)
    val surface = m(light.surface, dark.surface)
    val primary = readableForeground(surface, m(light.primary, dark.primary))
    return dark.copy(
        primary = primary,
        onPrimary = readableForeground(primary, m(light.onPrimary, dark.onPrimary)),
        primaryContainer = m(light.primaryContainer, dark.primaryContainer),
        onPrimaryContainer = readableForeground(m(light.primaryContainer, dark.primaryContainer), m(light.onPrimaryContainer, dark.onPrimaryContainer)),
        inversePrimary = m(light.inversePrimary, dark.inversePrimary),
        secondary = m(light.secondary, dark.secondary),
        onSecondary = readableForeground(m(light.secondary, dark.secondary), m(light.onSecondary, dark.onSecondary)),
        secondaryContainer = m(light.secondaryContainer, dark.secondaryContainer),
        onSecondaryContainer = readableForeground(m(light.secondaryContainer, dark.secondaryContainer), m(light.onSecondaryContainer, dark.onSecondaryContainer)),
        tertiary = m(light.tertiary, dark.tertiary),
        onTertiary = readableForeground(m(light.tertiary, dark.tertiary), m(light.onTertiary, dark.onTertiary)),
        tertiaryContainer = m(light.tertiaryContainer, dark.tertiaryContainer),
        onTertiaryContainer = readableForeground(m(light.tertiaryContainer, dark.tertiaryContainer), m(light.onTertiaryContainer, dark.onTertiaryContainer)),
        background = m(light.background, dark.background),
        onBackground = readableForeground(m(light.background, dark.background), m(light.onBackground, dark.onBackground)),
        surface = surface,
        onSurface = readableForeground(m(light.surface, dark.surface), m(light.onSurface, dark.onSurface)),
        surfaceVariant = m(light.surfaceVariant, dark.surfaceVariant),
        onSurfaceVariant = readableForeground(m(light.surfaceVariant, dark.surfaceVariant), m(light.onSurfaceVariant, dark.onSurfaceVariant)),
        surfaceTint = m(light.surfaceTint, dark.surfaceTint),
        inverseSurface = m(light.inverseSurface, dark.inverseSurface),
        inverseOnSurface = readableForeground(m(light.inverseSurface, dark.inverseSurface), m(light.inverseOnSurface, dark.inverseOnSurface)),
        error = m(light.error, dark.error),
        onError = readableForeground(m(light.error, dark.error), m(light.onError, dark.onError)),
        errorContainer = m(light.errorContainer, dark.errorContainer),
        onErrorContainer = readableForeground(m(light.errorContainer, dark.errorContainer), m(light.onErrorContainer, dark.onErrorContainer)),
        outline = m(light.outline, dark.outline),
        outlineVariant = m(light.outlineVariant, dark.outlineVariant),
        scrim = m(light.scrim, dark.scrim),
        surfaceBright = m(light.surfaceBright, dark.surfaceBright),
        surfaceDim = m(light.surfaceDim, dark.surfaceDim),
        surfaceContainer = m(light.surfaceContainer, dark.surfaceContainer),
        surfaceContainerHigh = m(light.surfaceContainerHigh, dark.surfaceContainerHigh),
        surfaceContainerHighest = m(light.surfaceContainerHighest, dark.surfaceContainerHighest),
        surfaceContainerLow = m(light.surfaceContainerLow, dark.surfaceContainerLow),
        surfaceContainerLowest = m(light.surfaceContainerLowest, dark.surfaceContainerLowest),
    )
}
