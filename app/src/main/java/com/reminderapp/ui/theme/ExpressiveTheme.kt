package com.reminderapp.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppThemePreset(
    val key: String,
    val label: String,
    val lightAccent: Color,
    val darkAccent: Color
) {
    DYNAMIC("DYNAMIC", "Dynamic", Color(0xFF2962FF), Color(0xFF82B1FF)),
    COBALT("COBALT", "Cobalt", Color(0xFF2356E8), Color(0xFF8EB2FF)),
    CORAL("CORAL", "Coral", Color(0xFFE0485A), Color(0xFFFF96A1)),
    MINT("MINT", "Mint", Color(0xFF0E9F6E), Color(0xFF6BE4B5)),
    VIOLET("VIOLET", "Violet", Color(0xFF6D4AFF), Color(0xFFC0AEFF)),
    AMBER("AMBER", "Amber", Color(0xFFD96B00), Color(0xFFFFBA6B));

    companion object {
        fun fromKey(key: String?): AppThemePreset {
            if (key.isNullOrBlank()) return COBALT
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: COBALT
        }
    }
}

enum class AppearanceMode(
    val key: String,
    val label: String
) {
    SYSTEM("SYSTEM", "System"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark");

    companion object {
        fun fromKey(key: String?): AppearanceMode {
            if (key.isNullOrBlank()) return SYSTEM
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
        }
    }
}

object ExpressiveMotion {
    fun <T> spatialBouncy(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> snappy(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    val BouncyFloatSpec: SpringSpec<Float> = spatialBouncy()
    val SnappyColorSpec: SpringSpec<Color> = snappy()
}

private val CobaltLightColorScheme = lightColorScheme(
    primary = Color(0xFF2356E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBE4FF),
    onPrimaryContainer = Color(0xFF00184D),
    secondary = Color(0xFF006783),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC2ECFF),
    onSecondaryContainer = Color(0xFF001F2A),
    tertiary = Color(0xFFB34F1E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCCB),
    onTertiaryContainer = Color(0xFF391200),
    background = Color(0xFFF6F8FF),
    onBackground = Color(0xFF121829),
    surface = Color(0xFFF6F8FF),
    onSurface = Color(0xFF121829),
    surfaceVariant = Color(0xFFE0E6F7),
    onSurfaceVariant = Color(0xFF424A63),
    surfaceTint = Color(0xFF2356E8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4FF),
    surfaceContainer = Color(0xFFE9EEFD),
    surfaceContainerHigh = Color(0xFFE1E8FA),
    surfaceContainerHighest = Color(0xFFD8E1F7),
    outline = Color(0xFF6B7490),
    outlineVariant = Color(0xFFC6CEE5),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF21293E),
    inverseOnSurface = Color(0xFFF0F4FF),
    inversePrimary = Color(0xFF8EB2FF),
    scrim = Color(0xFF000000)
)

private val CobaltDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8EB2FF),
    onPrimary = Color(0xFF002770),
    primaryContainer = Color(0xFF193C9C),
    onPrimaryContainer = Color(0xFFE0E8FF),
    secondary = Color(0xFF6CD6FF),
    onSecondary = Color(0xFF003546),
    secondaryContainer = Color(0xFF004D64),
    onSecondaryContainer = Color(0xFFC2ECFF),
    tertiary = Color(0xFFFFB694),
    onTertiary = Color(0xFF562004),
    tertiaryContainer = Color(0xFF7B3310),
    onTertiaryContainer = Color(0xFFFFDCCB),
    background = Color(0xFF0C1222),
    onBackground = Color(0xFFE8EEFF),
    surface = Color(0xFF0C1222),
    onSurface = Color(0xFFE8EEFF),
    surfaceVariant = Color(0xFF212B4A),
    onSurfaceVariant = Color(0xFFBCC7E6),
    surfaceTint = Color(0xFF8EB2FF),
    surfaceContainerLowest = Color(0xFF080D1A),
    surfaceContainerLow = Color(0xFF131B31),
    surfaceContainer = Color(0xFF1B2542),
    surfaceContainerHigh = Color(0xFF243054),
    surfaceContainerHighest = Color(0xFF2E3C66),
    outline = Color(0xFF7E8BB3),
    outlineVariant = Color(0xFF2F3C63),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE8EEFF),
    inverseOnSurface = Color(0xFF131B31),
    inversePrimary = Color(0xFF2356E8),
    scrim = Color(0xFF000000)
)

private val CoralLightColorScheme = lightColorScheme(
    primary = Color(0xFFC83448),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDADE),
    onPrimaryContainer = Color(0xFF400010),
    secondary = Color(0xFFA64B2A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCF),
    onSecondaryContainer = Color(0xFF391204),
    tertiary = Color(0xFF8C5D00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDF9E),
    onTertiaryContainer = Color(0xFF2B1A00),
    background = Color(0xFFFFF7F8),
    onBackground = Color(0xFF25161B),
    surface = Color(0xFFFFF7F8),
    onSurface = Color(0xFF25161B),
    surfaceVariant = Color(0xFFF6E3E6),
    onSurfaceVariant = Color(0xFF5A4147),
    surfaceTint = Color(0xFFC83448),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0F2),
    surfaceContainer = Color(0xFFFCE8EB),
    surfaceContainerHigh = Color(0xFFF7DFE3),
    surfaceContainerHighest = Color(0xFFF1D6DB),
    outline = Color(0xFF8A6C73),
    outlineVariant = Color(0xFFE3C8CD),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF382329),
    inverseOnSurface = Color(0xFFFFF0F2),
    inversePrimary = Color(0xFFFF96A1),
    scrim = Color(0xFF000000)
)

private val CoralDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF96A1),
    onPrimary = Color(0xFF5F0A1C),
    primaryContainer = Color(0xFF8E1B31),
    onPrimaryContainer = Color(0xFFFFDADE),
    secondary = Color(0xFFFFB59C),
    onSecondary = Color(0xFF581E09),
    secondaryContainer = Color(0xFF7B3319),
    onSecondaryContainer = Color(0xFFFFDBCF),
    tertiary = Color(0xFFF9C851),
    onTertiary = Color(0xFF422A00),
    tertiaryContainer = Color(0xFF614000),
    onTertiaryContainer = Color(0xFFFFDF9E),
    background = Color(0xFF1A1016),
    onBackground = Color(0xFFFBE9EE),
    surface = Color(0xFF1A1016),
    onSurface = Color(0xFFFBE9EE),
    surfaceVariant = Color(0xFF392330),
    onSurfaceVariant = Color(0xFFE0C2CC),
    surfaceTint = Color(0xFFFF96A1),
    surfaceContainerLowest = Color(0xFF130B10),
    surfaceContainerLow = Color(0xFF24161E),
    surfaceContainer = Color(0xFF2F1D28),
    surfaceContainerHigh = Color(0xFF3B2532),
    surfaceContainerHighest = Color(0xFF472E3D),
    outline = Color(0xFFA07E8B),
    outlineVariant = Color(0xFF49303E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFFBE9EE),
    inverseOnSurface = Color(0xFF24161E),
    inversePrimary = Color(0xFFC83448),
    scrim = Color(0xFF000000)
)

private val MintLightColorScheme = lightColorScheme(
    primary = Color(0xFF067A53),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB5F7DA),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF006A6A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFAEF2F0),
    onSecondaryContainer = Color(0xFF002020),
    tertiary = Color(0xFF6B6500),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7EC6D),
    onTertiaryContainer = Color(0xFF201E00),
    background = Color(0xFFF4FBF7),
    onBackground = Color(0xFF10201A),
    surface = Color(0xFFF4FBF7),
    onSurface = Color(0xFF10201A),
    surfaceVariant = Color(0xFFDCEEE6),
    onSurfaceVariant = Color(0xFF3A4F46),
    surfaceTint = Color(0xFF067A53),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFECF7F2),
    surfaceContainer = Color(0xFFE3F2EB),
    surfaceContainerHigh = Color(0xFFDAECE4),
    surfaceContainerHighest = Color(0xFFD0E5DC),
    outline = Color(0xFF627A70),
    outlineVariant = Color(0xFFBDD4CA),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF1D332B),
    inverseOnSurface = Color(0xFFECF7F2),
    inversePrimary = Color(0xFF6BE4B5),
    scrim = Color(0xFF000000)
)

private val MintDarkColorScheme = darkColorScheme(
    primary = Color(0xFF6BE4B5),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF00573A),
    onPrimaryContainer = Color(0xFFB5F7DA),
    secondary = Color(0xFF6ADAD8),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF005050),
    onSecondaryContainer = Color(0xFFAEF2F0),
    tertiary = Color(0xFFDBE05F),
    onTertiary = Color(0xFF363400),
    tertiaryContainer = Color(0xFF4F4C00),
    onTertiaryContainer = Color(0xFFF7EC6D),
    background = Color(0xFF0B1613),
    onBackground = Color(0xFFE2F4EC),
    surface = Color(0xFF0B1613),
    onSurface = Color(0xFFE2F4EC),
    surfaceVariant = Color(0xFF1D362E),
    onSurfaceVariant = Color(0xFFB6D2C7),
    surfaceTint = Color(0xFF6BE4B5),
    surfaceContainerLowest = Color(0xFF07100D),
    surfaceContainerLow = Color(0xFF11211C),
    surfaceContainer = Color(0xFF182D26),
    surfaceContainerHigh = Color(0xFF203930),
    surfaceContainerHighest = Color(0xFF28463B),
    outline = Color(0xFF729185),
    outlineVariant = Color(0xFF2A453B),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE2F4EC),
    inverseOnSurface = Color(0xFF11211C),
    inversePrimary = Color(0xFF067A53),
    scrim = Color(0xFF000000)
)

private val VioletLightColorScheme = lightColorScheme(
    primary = Color(0xFF5B38EE),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF1B0063),
    secondary = Color(0xFF8B3A8F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD6FC),
    onSecondaryContainer = Color(0xFF36003B),
    tertiary = Color(0xFF00668B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC5E7FF),
    onTertiaryContainer = Color(0xFF001E2D),
    background = Color(0xFFF8F7FF),
    onBackground = Color(0xFF161329),
    surface = Color(0xFFF8F7FF),
    onSurface = Color(0xFF161329),
    surfaceVariant = Color(0xFFE6E2F8),
    onSurfaceVariant = Color(0xFF474263),
    surfaceTint = Color(0xFF5B38EE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F0FF),
    surfaceContainer = Color(0xFFECE8FE),
    surfaceContainerHigh = Color(0xFFE4E0FC),
    surfaceContainerHighest = Color(0xFFDBD6F8),
    outline = Color(0xFF706B8F),
    outlineVariant = Color(0xFFCBC5E6),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF282346),
    inverseOnSurface = Color(0xFFF2F0FF),
    inversePrimary = Color(0xFFC0AEFF),
    scrim = Color(0xFF000000)
)

private val VioletDarkColorScheme = darkColorScheme(
    primary = Color(0xFFC0AEFF),
    onPrimary = Color(0xFF2E0B96),
    primaryContainer = Color(0xFF4725C7),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFF0A8F3),
    onSecondary = Color(0xFF530E58),
    secondaryContainer = Color(0xFF6F2474),
    onSecondaryContainer = Color(0xFFFFD6FC),
    tertiary = Color(0xFF7FD1FF),
    onTertiary = Color(0xFF00344A),
    tertiaryContainer = Color(0xFF004C69),
    onTertiaryContainer = Color(0xFFC5E7FF),
    background = Color(0xFF110F22),
    onBackground = Color(0xFFECE9FF),
    surface = Color(0xFF110F22),
    onSurface = Color(0xFFECE9FF),
    surfaceVariant = Color(0xFF28224A),
    onSurfaceVariant = Color(0xFFC8C2E8),
    surfaceTint = Color(0xFFC0AEFF),
    surfaceContainerLowest = Color(0xFF0B0917),
    surfaceContainerLow = Color(0xFF191630),
    surfaceContainer = Color(0xFF231E42),
    surfaceContainerHigh = Color(0xFF2D2754),
    surfaceContainerHighest = Color(0xFF383166),
    outline = Color(0xFF8881B0),
    outlineVariant = Color(0xFF393263),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFECE9FF),
    inverseOnSurface = Color(0xFF191630),
    inversePrimary = Color(0xFF5B38EE),
    scrim = Color(0xFF000000)
)

private val AmberLightColorScheme = lightColorScheme(
    primary = Color(0xFFA84E00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC0),
    onPrimaryContainer = Color(0xFF351300),
    secondary = Color(0xFF8C5E00),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFE0A6),
    onSecondaryContainer = Color(0xFF2C1B00),
    tertiary = Color(0xFFB83E4B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDADC),
    onTertiaryContainer = Color(0xFF3E0510),
    background = Color(0xFFFFF8F2),
    onBackground = Color(0xFF23180E),
    surface = Color(0xFFFFF8F2),
    onSurface = Color(0xFF23180E),
    surfaceVariant = Color(0xFFF5E6D6),
    onSurfaceVariant = Color(0xFF574433),
    surfaceTint = Color(0xFFA84E00),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF2E6),
    surfaceContainer = Color(0xFFFAEAD9),
    surfaceContainerHigh = Color(0xFFF4E1CE),
    surfaceContainerHighest = Color(0xFFEDD8C2),
    outline = Color(0xFF87705B),
    outlineVariant = Color(0xFFE0CCB8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF362618),
    inverseOnSurface = Color(0xFFFFF2E6),
    inversePrimary = Color(0xFFFFBA6B),
    scrim = Color(0xFF000000)
)

private val AmberDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFBA6B),
    onPrimary = Color(0xFF522300),
    primaryContainer = Color(0xFF7B3700),
    onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFFF9C863),
    onSecondary = Color(0xFF442B00),
    secondaryContainer = Color(0xFF634100),
    onSecondaryContainer = Color(0xFFFFE0A6),
    tertiary = Color(0xFFFF9CA5),
    onTertiary = Color(0xFF5C111C),
    tertiaryContainer = Color(0xFF83222F),
    onTertiaryContainer = Color(0xFFFFDADC),
    background = Color(0xFF19120B),
    onBackground = Color(0xFFFAEDE0),
    surface = Color(0xFF19120B),
    onSurface = Color(0xFFFAEDE0),
    surfaceVariant = Color(0xFF37291A),
    onSurfaceVariant = Color(0xFFDCC7B2),
    surfaceTint = Color(0xFFFFBA6B),
    surfaceContainerLowest = Color(0xFF120C07),
    surfaceContainerLow = Color(0xFF231A10),
    surfaceContainer = Color(0xFF2E2215),
    surfaceContainerHigh = Color(0xFF3A2B1C),
    surfaceContainerHighest = Color(0xFF473624),
    outline = Color(0xFF9C836B),
    outlineVariant = Color(0xFF4A3724),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFFAEDE0),
    inverseOnSurface = Color(0xFF231A10),
    inversePrimary = Color(0xFFA84E00),
    scrim = Color(0xFF000000)
)

val ExpressiveTypography: Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.4).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.4).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

fun colorSchemeForPreset(
    preset: AppThemePreset,
    darkTheme: Boolean,
    context: Context
): ColorScheme {
    return when (preset) {
        AppThemePreset.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) CobaltDarkColorScheme else CobaltLightColorScheme
            }
        }
        AppThemePreset.COBALT -> if (darkTheme) CobaltDarkColorScheme else CobaltLightColorScheme
        AppThemePreset.CORAL -> if (darkTheme) CoralDarkColorScheme else CoralLightColorScheme
        AppThemePreset.MINT -> if (darkTheme) MintDarkColorScheme else MintLightColorScheme
        AppThemePreset.VIOLET -> if (darkTheme) VioletDarkColorScheme else VioletLightColorScheme
        AppThemePreset.AMBER -> if (darkTheme) AmberDarkColorScheme else AmberLightColorScheme
    }
}

fun accentColorForThemeKey(themeKey: String, darkTheme: Boolean): Color {
    val preset = AppThemePreset.fromKey(themeKey)
    return if (darkTheme) preset.darkAccent else preset.lightAccent
}

@Composable
fun resolveDarkTheme(appearanceMode: AppearanceMode): Boolean {
    return when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
}

@Composable
fun ExpressiveTheme(
    themePreset: AppThemePreset = AppThemePreset.COBALT,
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    animateColors: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = resolveDarkTheme(appearanceMode)
    val context = LocalContext.current
    val targetScheme = colorSchemeForPreset(themePreset, darkTheme, context)

    val colorScheme = if (animateColors) {
        animatedColorScheme(targetScheme)
    } else {
        targetScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ExpressiveTypography,
        content = content
    )
}

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    val spec = ExpressiveMotion.SnappyColorSpec
    val primary by animateColorAsState(target.primary, spec, label = "theme_primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "theme_onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "theme_primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "theme_onPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "theme_secondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "theme_secondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "theme_tertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "theme_tertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "theme_background")
    val surface by animateColorAsState(target.surface, spec, label = "theme_surface")
    val surfaceContainerLowest by animateColorAsState(target.surfaceContainerLowest, spec, label = "theme_surfaceContainerLowest")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "theme_surfaceContainerLow")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "theme_surfaceContainer")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "theme_surfaceContainerHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "theme_surfaceContainerHighest")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "theme_outlineVariant")

    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        secondaryContainer = secondaryContainer,
        tertiary = tertiary,
        tertiaryContainer = tertiaryContainer,
        background = background,
        surface = surface,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outlineVariant = outlineVariant
    )
}
