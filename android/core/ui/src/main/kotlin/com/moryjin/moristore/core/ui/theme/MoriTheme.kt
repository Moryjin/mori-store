package com.moryjin.moristore.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moristore.core.model.MoriThemeMode
import com.moryjin.moristore.core.ui.R

val MoriBodyFont = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

val MoriDisplayFont = FontFamily(
    Font(R.font.readex_pro_semibold, FontWeight.SemiBold),
    Font(R.font.readex_pro_bold, FontWeight.Bold),
)

@Immutable
data class MoriColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val primary: Color,
    val onPrimary: Color,
    val officialBg: Color,
    val officialFg: Color,
    val externalBg: Color,
    val externalFg: Color,
    val githubBg: Color,
    val githubFg: Color,
    val foreground: Color,
    val muted: Color,
    val border: Color,
    val borderInteractive: Color,
    val error: Color,
    val isDark: Boolean,
)

private val DarkColors = MoriColors(
    background = Color(0xFF111318),
    surface = Color(0xFF1A1D24),
    surfaceElevated = Color(0xFF242934),
    primary = Color(0xFF26D9A3),
    onPrimary = Color(0xFF04241B),
    officialBg = Color(0xFF0F2D24),
    officialFg = Color(0xFF5CE8BC),
    externalBg = Color(0xFF2D2211),
    externalFg = Color(0xFFF8CA69),
    githubBg = Color(0xFF13273B),
    githubFg = Color(0xFF7FD0FF),
    foreground = Color(0xFFF1F3F5),
    muted = Color(0xFFA6AEBC),
    border = Color(0xFF2A303C),
    borderInteractive = Color(0xFF667388),
    error = Color(0xFFFF8F8F),
    isDark = true,
)

private val LightColors = MoriColors(
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF6F8FA),
    surfaceElevated = Color(0xFFEBEEF3),
    primary = Color(0xFF017A55),
    onPrimary = Color(0xFFFFFFFF),
    officialBg = Color(0xFFE0F4EC),
    officialFg = Color(0xFF0A5941),
    externalBg = Color(0xFFFDF1DA),
    externalFg = Color(0xFF7A4E08),
    githubBg = Color(0xFFE1F0FB),
    githubFg = Color(0xFF0B4E78),
    foreground = Color(0xFF191C20),
    muted = Color(0xFF535B66),
    border = Color(0xFFE1E5EB),
    borderInteractive = Color(0xFF6F7785),
    error = Color(0xFFC22222),
    isDark = false,
)

private val AmoledColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0E1116),
    surfaceElevated = Color(0xFF191E28),
    border = Color(0xFF222834),
    borderInteractive = Color(0xFF606E84),
)

fun moriColorsFor(mode: MoriThemeMode): MoriColors = when (mode) {
    MoriThemeMode.DARK -> DarkColors
    MoriThemeMode.LIGHT -> LightColors
    MoriThemeMode.AMOLED -> AmoledColors
}

val LocalMoriColors = staticCompositionLocalOf { DarkColors }

object MoriTheme {
    val colors: MoriColors
        @Composable get() = LocalMoriColors.current
}

private val MoriTypography = Typography(
    headlineMedium = TextStyle(fontFamily = MoriDisplayFont, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = MoriDisplayFont, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = MoriDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val MoriShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun MoriStoreTheme(
    themeMode: MoriThemeMode = MoriThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val c = moriColorsFor(themeMode)
    val scheme = if (c.isDark) {
        darkColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            secondaryContainer = c.officialBg,
            onSecondaryContainer = c.primary,
            background = c.background,
            onBackground = c.foreground,
            surface = c.surface,
            onSurface = c.foreground,
            surfaceVariant = c.surfaceElevated,
            onSurfaceVariant = c.muted,
            outline = c.borderInteractive,
            outlineVariant = c.border,
            error = c.error,
        )
    } else {
        lightColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            secondaryContainer = c.officialBg,
            onSecondaryContainer = c.primary,
            background = c.background,
            onBackground = c.foreground,
            surface = c.surface,
            onSurface = c.foreground,
            surfaceVariant = c.surfaceElevated,
            onSurfaceVariant = c.muted,
            outline = c.borderInteractive,
            outlineVariant = c.border,
            error = c.error,
        )
    }

    CompositionLocalProvider(
        LocalMoriColors provides c,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MoriTypography,
            shapes = MoriShapes,
            content = content,
        )
    }
}
