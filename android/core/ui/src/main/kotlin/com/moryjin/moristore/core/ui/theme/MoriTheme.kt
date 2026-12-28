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
    background = Color(0xFF0A0F14),
    surface = Color(0xFF121A22),
    surfaceElevated = Color(0xFF1A2530),
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF062523),
    officialBg = Color(0xFF102D2A),
    officialFg = Color(0xFF6EE7B7),
    externalBg = Color(0xFF2B2212),
    externalFg = Color(0xFFF6C667),
    githubBg = Color(0xFF122638),
    githubFg = Color(0xFF7DD3FC),
    foreground = Color(0xFFF4F6F8),
    muted = Color(0xFFB3C0CC),
    border = Color(0xFF243342),
    borderInteractive = Color(0xFF58718A),
    error = Color(0xFFFF9E9E),
    isDark = true,
)

private val LightColors = MoriColors(
    background = Color(0xFFF6F5F0),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFECEAE2),
    primary = Color(0xFF0F5B58),
    onPrimary = Color(0xFFFFFFFF),
    officialBg = Color(0xFFE0F2EE),
    officialFg = Color(0xFF0D524A),
    externalBg = Color(0xFFF8EED8),
    externalFg = Color(0xFF7C4F0B),
    githubBg = Color(0xFFE0F0FA),
    githubFg = Color(0xFF0B4F78),
    foreground = Color(0xFF141B22),
    muted = Color(0xFF4D5966),
    border = Color(0xFFD6D3C8),
    borderInteractive = Color(0xFF6E7781),
    error = Color(0xFFB42323),
    isDark = false,
)

private val AmoledColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0B1016),
    surfaceElevated = Color(0xFF141C24),
    border = Color(0xFF212F3D),
    borderInteractive = Color(0xFF5B738B),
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
    headlineMedium = TextStyle(fontFamily = MoriDisplayFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 31.sp),
    headlineSmall = TextStyle(fontFamily = MoriDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 27.sp),
    titleLarge = TextStyle(fontFamily = MoriDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = MoriBodyFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val MoriShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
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
