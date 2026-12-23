package dev.davidhua.anishelf.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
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

private fun lightWithAccent(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.18f),
    onPrimaryContainer = Color(0xFF10201A),
    secondary = accent,
    onSecondary = Color.White,
    secondaryContainer = accent.copy(alpha = 0.16f),
    onSecondaryContainer = Color(0xFF10201A),
    tertiary = accent,
    tertiaryContainer = accent.copy(alpha = 0.16f),
    onTertiaryContainer = Color(0xFF10201A),
).withSurfaces(neutralLightSurfaces)

private fun darkWithAccent(accent: Color) = darkColorScheme(
    primary = accent.copy(alpha = 0.92f),
    onPrimary = Color(0xFF10140F),
    primaryContainer = accent.copy(alpha = 0.38f),
    onPrimaryContainer = Color.White,
    secondary = accent.copy(alpha = 0.92f),
    onSecondary = Color(0xFF10140F),
    secondaryContainer = accent.copy(alpha = 0.32f),
    onSecondaryContainer = Color.White,
    tertiary = accent.copy(alpha = 0.92f),
    tertiaryContainer = accent.copy(alpha = 0.32f),
    onTertiaryContainer = Color.White,
).withSurfaces(neutralDarkSurfaces)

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

/** 由主色生成一套完整的 Monel 风格配色（详情页跟随剧照时使用）。 */
fun schemeForAccent(accent: Color, dark: Boolean): androidx.compose.material3.ColorScheme =
    if (dark) darkWithAccent(accent) else lightWithAccent(accent)

@Composable
fun AniShelfTheme(
    mode: String = "system",
    accentIndex: Int = 0,
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val accent = accentColors[accentIndex.coerceIn(accentColors.indices)]

    fun scheme(dark: Boolean): ColorScheme = when (mode) {
        "mono" -> if (dark) monoDark else monoLight
        "custom" -> if (dark) darkWithAccent(accent) else lightWithAccent(accent)
        else -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
            dark -> darkColorScheme()
            else -> lightColorScheme()
        }
    }

    // CoverFlow 之类会临时切暗色；用颜色插值让"变亮/变暗"有 320ms 过渡而不是闪一下
    val progress by animateFloatAsState(
        targetValue = if (darkTheme) 1f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 320),
        label = "themeBlend",
    )
    val colors = blendSchemes(scheme(false), scheme(true), progress)
    MaterialTheme(colorScheme = colors, content = content)
}

/** 在浅色/深色两套 scheme 之间按 t (0..1) 插值。 */
private fun blendSchemes(light: ColorScheme, dark: ColorScheme, t: Float): ColorScheme {
    if (t <= 0f) return light
    if (t >= 1f) return dark
    fun m(l: Color, d: Color): Color = lerp(l, d, t)
    return dark.copy(
        primary = m(light.primary, dark.primary),
        onPrimary = m(light.onPrimary, dark.onPrimary),
        primaryContainer = m(light.primaryContainer, dark.primaryContainer),
        onPrimaryContainer = m(light.onPrimaryContainer, dark.onPrimaryContainer),
        inversePrimary = m(light.inversePrimary, dark.inversePrimary),
        secondary = m(light.secondary, dark.secondary),
        onSecondary = m(light.onSecondary, dark.onSecondary),
        secondaryContainer = m(light.secondaryContainer, dark.secondaryContainer),
        onSecondaryContainer = m(light.onSecondaryContainer, dark.onSecondaryContainer),
        tertiary = m(light.tertiary, dark.tertiary),
        onTertiary = m(light.onTertiary, dark.onTertiary),
        tertiaryContainer = m(light.tertiaryContainer, dark.tertiaryContainer),
        onTertiaryContainer = m(light.onTertiaryContainer, dark.onTertiaryContainer),
        background = m(light.background, dark.background),
        onBackground = m(light.onBackground, dark.onBackground),
        surface = m(light.surface, dark.surface),
        onSurface = m(light.onSurface, dark.onSurface),
        surfaceVariant = m(light.surfaceVariant, dark.surfaceVariant),
        onSurfaceVariant = m(light.onSurfaceVariant, dark.onSurfaceVariant),
        surfaceTint = m(light.surfaceTint, dark.surfaceTint),
        inverseSurface = m(light.inverseSurface, dark.inverseSurface),
        inverseOnSurface = m(light.inverseOnSurface, dark.inverseOnSurface),
        error = m(light.error, dark.error),
        onError = m(light.onError, dark.onError),
        errorContainer = m(light.errorContainer, dark.errorContainer),
        onErrorContainer = m(light.onErrorContainer, dark.onErrorContainer),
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
