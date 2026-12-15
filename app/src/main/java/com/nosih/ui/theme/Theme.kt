package com.nosih.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.nosih.app.ThemeMode

/** Design tokens for the NOSIH "Obsidian Neural" dark and "Platinum Mist" light themes. */
@Immutable
data class PuColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val line: Color,
    val lineSoft: Color,
    val inputBorder: Color,
    val text: Color,
    val textSub: Color,
    /** Secondary body text (step lines, card bodies). */
    val text2: Color,
    val bubble: Color,
    /** Fill of primary buttons, send/stop and switches. */
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerBorder: Color,
    val money: Color,
    val moneySoft: Color,
    val moneyBorder: Color,
    val secure: Color,
    val secureSoft: Color,
    val secureBorder: Color,
    val success: Color,
    /** Sunken boxes inside cards (file lists, quoted content). */
    val sunken: Color,
    val chip: Color,
    val segmentBg: Color,
    val segmentOn: Color,
    val switchOff: Color,
    val radioOff: Color,
    val scrim: Color,
    val glow: Color,
    val agentDot: Color,
    val liveBg: Color,
    val liveBorder: Color,
    val liveText: Color,
    /** Memory violet: used-memory chips, the "기억했어요" line. */
    val memory: Color,
    val memorySoft: Color,
    val memoryText: Color,
    /** Background of a memory the app is not sure about ("맞나요?"). */
    val guessBg: Color,
    /** Signature NOSIH "Obsidian Neural" extended tokens (with defaults for binary/source compatibility). */
    val accentSecondary: Color = accent,
    val silver: Color = textSub,
    val glass: Color = sunken,
    val haloStart: Color = accent,
    val haloEnd: Color = accentSecondary,
    val cardRimStart: Color = silver,
    val cardRimEnd: Color = line,
)

val LightPu = PuColors(
    dark = false,
    bg = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    line = Color(0xFFD4DCE8),
    lineSoft = Color(0xFFE3E9F2),
    inputBorder = Color(0xFFD4DCE8),
    text = Color(0xFF0D1117),
    textSub = Color(0xFF526074),
    text2 = Color(0xFF2B3545),
    bubble = Color(0xFFE5ECF5),
    primary = Color(0xFF0086A8),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF0086A8),
    accentText = Color(0xFF006B87),
    accentSoft = Color(0xFFE6F5F9),
    accentBorder = Color(0xFFB5DFEB),
    danger = Color(0xFFC42838),
    dangerSoft = Color(0xFFFEEEF0),
    dangerBorder = Color(0xFFF5C2C8),
    money = Color(0xFF6254E8),
    moneySoft = Color(0xFFEEEBFC),
    moneyBorder = Color(0xFFD2CCF7),
    secure = Color(0xFF0086A8),
    secureSoft = Color(0xFFE6F5F9),
    secureBorder = Color(0xFFB5DFEB),
    success = Color(0xFF0E8A5F),
    sunken = Color(0xFFE9EEF6),
    chip = Color(0xFFE9EEF6),
    segmentBg = Color(0xFFE9EEF6),
    segmentOn = Color(0xFFFFFFFF),
    switchOff = Color(0xFFC4CEDE),
    radioOff = Color(0xFF94A2B8),
    scrim = Color(0x520D1117),
    glow = Color(0xFF0086A8),
    agentDot = Color(0xFF0086A8),
    liveBg = Color(0xFFE6F5F9),
    liveBorder = Color(0xFFB5DFEB),
    liveText = Color(0xFF006B87),
    memory = Color(0xFF6254E8),
    memorySoft = Color(0xFFEEEBFC),
    memoryText = Color(0xFF473AB8),
    guessBg = Color(0xFFF2F0FD),
    accentSecondary = Color(0xFF6254E8),
    silver = Color(0xFFC2CDDE),
    glass = Color(0xFFE9EEF6),
    haloStart = Color(0xFF0086A8),
    haloEnd = Color(0xFF6254E8),
    cardRimStart = Color(0xFFE1E8F3),
    cardRimEnd = Color(0xFFC7D2E2),
)

val DarkPu = PuColors(
    dark = true,
    bg = Color(0xFF08090C),
    surface = Color(0xFF101218),
    line = Color(0xFF262D3D),
    lineSoft = Color(0xFF1C2230),
    inputBorder = Color(0xFF262D3D),
    text = Color(0xFFF2F5FA),
    textSub = Color(0xFF9AA6BA),
    text2 = Color(0xFFC8D2E2),
    bubble = Color(0xFF1A202E),
    primary = Color(0xFF5BE2FF),
    onPrimary = Color(0xFF08090C),
    accent = Color(0xFF5BE2FF),
    accentText = Color(0xFF8BEBFF),
    accentSoft = Color(0xFF0E232E),
    accentBorder = Color(0xFF1F4C63),
    danger = Color(0xFFFF6B7A),
    dangerSoft = Color(0xFF33151B),
    dangerBorder = Color(0xFF5E2430),
    money = Color(0xFF8B7CFF),
    moneySoft = Color(0xFF1D1A33),
    moneyBorder = Color(0xFF3A3266),
    secure = Color(0xFF5BE2FF),
    secureSoft = Color(0xFF0F202A),
    secureBorder = Color(0xFF204558),
    success = Color(0xFF4ADE9A),
    sunken = Color(0xFF171B24),
    chip = Color(0xFF171B24),
    segmentBg = Color(0xFF121620),
    segmentOn = Color(0xFF1F2636),
    switchOff = Color(0xFF2D3548),
    radioOff = Color(0xFF515E78),
    scrim = Color(0xA6040508),
    glow = Color(0xFF5BE2FF),
    agentDot = Color(0xFF5BE2FF),
    liveBg = Color(0xFF112230),
    liveBorder = Color(0xFF244C66),
    liveText = Color(0xFF8BEBFF),
    memory = Color(0xFF8B7CFF),
    memorySoft = Color(0xFF1D1A33),
    memoryText = Color(0xFFD7D1FF),
    guessBg = Color(0xFF171A29),
    accentSecondary = Color(0xFF8B7CFF),
    silver = Color(0xFFD8E0EC),
    glass = Color(0xFF171B24),
    haloStart = Color(0xFF5BE2FF),
    haloEnd = Color(0xFF8B7CFF),
    cardRimStart = Color(0xFF3B465E),
    cardRimEnd = Color(0xFF1E2433),
)

val LocalPu = staticCompositionLocalOf { LightPu }

/** Shorthand for the current palette. */
val pu: PuColors
    @Composable get() = LocalPu.current

/** Offline-safe system sans-serif typography (zero Google Play Services font downloads in FULLY_OFFLINE). */
val PlexSans: FontFamily = FontFamily.SansSerif

/** Offline-safe system monospace typography for times, distances, telemetry, and counts. */
val PlexMono: FontFamily = FontFamily.Monospace

/** Tabular figures, as the boards' `.mono` class. */
val MonoStyle = TextStyle(fontFamily = PlexMono, fontFeatureSettings = "tnum")

private val BaseText = TextStyle(fontFamily = PlexSans, fontSize = 15.sp, lineHeight = 24.sp)

private val PuTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = PlexSans),
        displayMedium = t.displayMedium.copy(fontFamily = PlexSans),
        displaySmall = t.displaySmall.copy(fontFamily = PlexSans),
        headlineLarge = t.headlineLarge.copy(fontFamily = PlexSans),
        headlineMedium = t.headlineMedium.copy(fontFamily = PlexSans),
        headlineSmall = t.headlineSmall.copy(fontFamily = PlexSans),
        titleLarge = t.titleLarge.copy(fontFamily = PlexSans),
        titleMedium = t.titleMedium.copy(fontFamily = PlexSans),
        titleSmall = t.titleSmall.copy(fontFamily = PlexSans),
        bodyLarge = BaseText,
        bodyMedium = BaseText,
        bodySmall = t.bodySmall.copy(fontFamily = PlexSans),
        labelLarge = t.labelLarge.copy(fontFamily = PlexSans),
        labelMedium = t.labelMedium.copy(fontFamily = PlexSans),
        labelSmall = t.labelSmall.copy(fontFamily = PlexSans),
    )
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** [fontScale]: Settings "글자 크기", on top of the system font size. */
@Composable
fun NosihTheme(dark: Boolean, fontScale: Float = 1f, content: @Composable () -> Unit) {
    val c = if (dark) DarkPu else LightPu
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, secondary = c.accentSecondary, onSecondary = c.text,
            background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, onSurfaceVariant = c.textSub, outline = c.inputBorder,
            outlineVariant = c.line, error = c.danger, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.glass, surfaceContainerHighest = c.glass, scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, secondary = c.accentSecondary, onSecondary = Color.White,
            background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, onSurfaceVariant = c.textSub, outline = c.inputBorder,
            outlineVariant = c.line, error = c.danger, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.glass, surfaceContainerHighest = c.glass, scrim = Color.Black,
        )
    }
    val selection = TextSelectionColors(handleColor = c.accent, backgroundColor = c.accent.copy(alpha = 0.28f))
    MaterialTheme(colorScheme = scheme, typography = PuTypography) {
        CompositionLocalProvider(
            LocalPu provides c,
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selection,
        ) {
            if (fontScale == 1f) {
                content()
            } else {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * fontScale), content = content)
            }
        }
    }
}
