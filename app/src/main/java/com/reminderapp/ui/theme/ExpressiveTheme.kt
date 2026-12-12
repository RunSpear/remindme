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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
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
    DYNAMIC("DYNAMIC", "Dynamic", Color(0xFF2356E8), Color(0xFF8EB2FF)),
    COBALT("COBALT", "Cobalt", Color(0xFF2356E8), Color(0xFF8EB2FF)),
    CORAL("CORAL", "Coral", Color(0xFFC83A4E), Color(0xFFFF98A3)),
    MINT("MINT", "Mint", Color(0xFF0A855C), Color(0xFF67D8AC)),
    VIOLET("VIOLET", "Violet", Color(0xFF5E3EE6), Color(0xFFBEB0FF)),
    AMBER("AMBER", "Amber", Color(0xFFB55606), Color(0xFFFFBA6B));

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

    fun <T> gentleSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMediumLow
    )

    val BouncyFloatSpec: SpringSpec<Float> = spatialBouncy()
    val SnappyColorSpec: SpringSpec<Color> = snappy()
}

@Immutable
data class ExpressiveSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color
)

private val LightExpressiveSemanticColors = ExpressiveSemanticColors(
    success = Color(0xFF137333),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD7F2DF),
    onSuccessContainer = Color(0xFF062E13),
    warning = Color(0xFFB25E09),
    warningContainer = Color(0xFFFFE6C2),
    onWarningContainer = Color(0xFF3A1C00)
)

private val DarkExpressiveSemanticColors = ExpressiveSemanticColors(
    success = Color(0xFF6DD58C),
    onSuccess = Color(0xFF003919),
    successContainer = Color(0xFF0D5228),
    onSuccessContainer = Color(0xFFD7F2DF),
    warning = Color(0xFFFFB95C),
    warningContainer = Color(0xFF5D3400),
    onWarningContainer = Color(0xFFFFE6C2)
)

val LocalExpressiveColors = staticCompositionLocalOf { LightExpressiveSemanticColors }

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
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF121829),
    surface = Color(0xFFF7F9FC),
    onSurface = Color(0xFF121829),
    surfaceVariant = Color(0xFFE0E6F2),
    onSurfaceVariant = Color(0xFF434C63),
    surfaceTint = Color(0xFF2356E8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4FA),
    surfaceContainer = Color(0xFFE9EFF8),
    surfaceContainerHigh = Color(0xFFE1E8F5),
    surfaceContainerHighest = Color(0xFFD8E1F0),
    outline = Color(0xFF6A748E),
    outlineVariant = Color(0xFFC6CFE0),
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
    background = Color(0xFF0C101B),
    onBackground = Color(0xFFE8EEFA),
    surface = Color(0xFF0C101B),
    onSurface = Color(0xFFE8EEFA),
    surfaceVariant = Color(0xFF1E263B),
    onSurfaceVariant = Color(0xFFBCC6DF),
    surfaceTint = Color(0xFF8EB2FF),
    surfaceContainerLowest = Color(0xFF080B14),
    surfaceContainerLow = Color(0xFF121827),
    surfaceContainer = Color(0xFF182033),
    surfaceContainerHigh = Color(0xFF1F2940),
    surfaceContainerHighest = Color(0xFF27334F),
    outline = Color(0xFF7B87A6),
    outlineVariant = Color(0xFF2C3754),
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
    primary = Color(0xFFC2374A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDADE),
    onPrimaryContainer = Color(0xFF400010),
    secondary = Color(0xFF9F4A2D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDDD2),
    onSecondaryContainer = Color(0xFF381205),
    tertiary = Color(0xFF875B09),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEE0A7),
    onTertiaryContainer = Color(0xFF2B1A00),
    background = Color(0xFFFCF7F8),
    onBackground = Color(0xFF24161A),
    surface = Color(0xFFFCF7F8),
    onSurface = Color(0xFF24161A),
    surfaceVariant = Color(0xFFF3E4E7),
    onSurfaceVariant = Color(0xFF584146),
    surfaceTint = Color(0xFFC2374A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8EFF1),
    surfaceContainer = Color(0xFFF3E7E9),
    surfaceContainerHigh = Color(0xFFEDDFE2),
    surfaceContainerHighest = Color(0xFFE6D5D9),
    outline = Color(0xFF876B71),
    outlineVariant = Color(0xFFDEC5CA),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF372328),
    inverseOnSurface = Color(0xFFF8EFF1),
    inversePrimary = Color(0xFFFF98A3),
    scrim = Color(0xFF000000)
)

private val CoralDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF98A3),
    onPrimary = Color(0xFF5F0A1C),
    primaryContainer = Color(0xFF8C1E33),
    onPrimaryContainer = Color(0xFFFFDADE),
    secondary = Color(0xFFFFB59D),
    onSecondary = Color(0xFF561F0C),
    secondaryContainer = Color(0xFF78341C),
    onSecondaryContainer = Color(0xFFFFDDD2),
    tertiary = Color(0xFFF0C363),
    onTertiary = Color(0xFF412A00),
    tertiaryContainer = Color(0xFF5F4000),
    onTertiaryContainer = Color(0xFFFEE0A7),
    background = Color(0xFF171014),
    onBackground = Color(0xFFF7E9ED),
    surface = Color(0xFF171014),
    onSurface = Color(0xFFF7E9ED),
    surfaceVariant = Color(0xFF33222B),
    onSurfaceVariant = Color(0xFFDCC0C9),
    surfaceTint = Color(0xFFFF98A3),
    surfaceContainerLowest = Color(0xFF110B0E),
    surfaceContainerLow = Color(0xFF1F161B),
    surfaceContainer = Color(0xFF271C22),
    surfaceContainerHigh = Color(0xFF31232B),
    surfaceContainerHighest = Color(0xFF3B2B34),
    outline = Color(0xFF9A7B86),
    outlineVariant = Color(0xFF452E3A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFF7E9ED),
    inverseOnSurface = Color(0xFF1F161B),
    inversePrimary = Color(0xFFC2374A),
    scrim = Color(0xFF000000)
)

private val MintLightColorScheme = lightColorScheme(
    primary = Color(0xFF087853),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBDF5DC),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF076868),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB8EEEC),
    onSecondaryContainer = Color(0xFF002020),
    tertiary = Color(0xFF686018),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEEE8B2),
    onTertiaryContainer = Color(0xFF211E00),
    background = Color(0xFFF5FAF7),
    onBackground = Color(0xFF10201A),
    surface = Color(0xFFF5FAF7),
    onSurface = Color(0xFF10201A),
    surfaceVariant = Color(0xFFDDECE4),
    onSurfaceVariant = Color(0xFF3B4F46),
    surfaceTint = Color(0xFF087853),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF6F1),
    surfaceContainer = Color(0xFFE4F0EA),
    surfaceContainerHigh = Color(0xFFDBEAE2),
    surfaceContainerHighest = Color(0xFFD1E3D9),
    outline = Color(0xFF62786F),
    outlineVariant = Color(0xFFBED3C9),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF1D322A),
    inverseOnSurface = Color(0xFFEDF6F1),
    inversePrimary = Color(0xFF67D8AC),
    scrim = Color(0xFF000000)
)

private val MintDarkColorScheme = darkColorScheme(
    primary = Color(0xFF67D8AC),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF055539),
    onPrimaryContainer = Color(0xFFBDF5DC),
    secondary = Color(0xFF6FD3D1),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF064E4E),
    onSecondaryContainer = Color(0xFFB8EEEC),
    tertiary = Color(0xFFD5CE78),
    onTertiary = Color(0xFF353200),
    tertiaryContainer = Color(0xFF4C4710),
    onTertiaryContainer = Color(0xFFEEE8B2),
    background = Color(0xFF0B1411),
    onBackground = Color(0xFFE2F2EB),
    surface = Color(0xFF0B1411),
    onSurface = Color(0xFFE2F2EB),
    surfaceVariant = Color(0xFF1B3028),
    onSurfaceVariant = Color(0xFFB6CFC5),
    surfaceTint = Color(0xFF67D8AC),
    surfaceContainerLowest = Color(0xFF070E0C),
    surfaceContainerLow = Color(0xFF111D19),
    surfaceContainer = Color(0xFF172621),
    surfaceContainerHigh = Color(0xFF1E3029),
    surfaceContainerHighest = Color(0xFF253A32),
    outline = Color(0xFF708C80),
    outlineVariant = Color(0xFF284037),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE2F2EB),
    inverseOnSurface = Color(0xFF111D19),
    inversePrimary = Color(0xFF087853),
    scrim = Color(0xFF000000)
)

private val VioletLightColorScheme = lightColorScheme(
    primary = Color(0xFF593CE2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7E0FF),
    onPrimaryContainer = Color(0xFF1A045E),
    secondary = Color(0xFF813F86),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF7DCFA),
    onSecondaryContainer = Color(0xFF330838),
    tertiary = Color(0xFF086588),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC8E7FA),
    onTertiaryContainer = Color(0xFF001E2C),
    background = Color(0xFFF8F7FC),
    onBackground = Color(0xFF161328),
    surface = Color(0xFFF8F7FC),
    onSurface = Color(0xFF161328),
    surfaceVariant = Color(0xFFE6E2F4),
    onSurfaceVariant = Color(0xFF474361),
    surfaceTint = Color(0xFF593CE2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F0FA),
    surfaceContainer = Color(0xFFEBE8F6),
    surfaceContainerHigh = Color(0xFFE3DFF1),
    surfaceContainerHighest = Color(0xFFDAD5EC),
    outline = Color(0xFF6F6B8C),
    outlineVariant = Color(0xFFCAC4E0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF272342),
    inverseOnSurface = Color(0xFFF2F0FA),
    inversePrimary = Color(0xFFBEB0FF),
    scrim = Color(0xFF000000)
)

private val VioletDarkColorScheme = darkColorScheme(
    primary = Color(0xFFBEB0FF),
    onPrimary = Color(0xFF2C0E8F),
    primaryContainer = Color(0xFF4528BD),
    onPrimaryContainer = Color(0xFFE7E0FF),
    secondary = Color(0xFFE6ACEB),
    onSecondary = Color(0xFF4E1053),
    secondaryContainer = Color(0xFF68276E),
    onSecondaryContainer = Color(0xFFF7DCFA),
    tertiary = Color(0xFF82CEF6),
    onTertiary = Color(0xFF003449),
    tertiaryContainer = Color(0xFF064B67),
    onTertiaryContainer = Color(0xFFC8E7FA),
    background = Color(0xFF100E1D),
    onBackground = Color(0xFFECE9FA),
    surface = Color(0xFF100E1D),
    onSurface = Color(0xFFECE9FA),
    surfaceVariant = Color(0xFF252040),
    onSurfaceVariant = Color(0xFFC6C0E2),
    surfaceTint = Color(0xFFBEB0FF),
    surfaceContainerLowest = Color(0xFF0B0914),
    surfaceContainerLow = Color(0xFF17152B),
    surfaceContainer = Color(0xFF1F1C38),
    surfaceContainerHigh = Color(0xFF282446),
    surfaceContainerHighest = Color(0xFF312D55),
    outline = Color(0xFF837DA8),
    outlineVariant = Color(0xFF353059),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFECE9FA),
    inverseOnSurface = Color(0xFF17152B),
    inversePrimary = Color(0xFF593CE2),
    scrim = Color(0xFF000000)
)

private val AmberLightColorScheme = lightColorScheme(
    primary = Color(0xFFA64F06),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDEC3),
    onPrimaryContainer = Color(0xFF351300),
    secondary = Color(0xFF875B0E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFAE0B0),
    onSecondaryContainer = Color(0xFF2B1B00),
    tertiary = Color(0xFFAF414C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCDBDE),
    onTertiaryContainer = Color(0xFF3D0610),
    background = Color(0xFFFCF8F3),
    onBackground = Color(0xFF23180E),
    surface = Color(0xFFFCF8F3),
    onSurface = Color(0xFF23180E),
    surfaceVariant = Color(0xFFF2E5D7),
    onSurfaceVariant = Color(0xFF564434),
    surfaceTint = Color(0xFFA64F06),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F0E7),
    surfaceContainer = Color(0xFFF2E8DC),
    surfaceContainerHigh = Color(0xFFEBE0D1),
    surfaceContainerHighest = Color(0xFFE3D5C3),
    outline = Color(0xFF856F5B),
    outlineVariant = Color(0xFFDCC9B6),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF352619),
    inverseOnSurface = Color(0xFFF7F0E7),
    inversePrimary = Color(0xFFFFBA6B),
    scrim = Color(0xFF000000)
)

private val AmberDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFBA6B),
    onPrimary = Color(0xFF522300),
    primaryContainer = Color(0xFF793702),
    onPrimaryContainer = Color(0xFFFFDEC3),
    secondary = Color(0xFFF2C46C),
    onSecondary = Color(0xFF432B00),
    secondaryContainer = Color(0xFF604004),
    onSecondaryContainer = Color(0xFFFAE0B0),
    tertiary = Color(0xFFF7A0A8),
    onTertiary = Color(0xFF5A121C),
    tertiaryContainer = Color(0xFF7E2631),
    onTertiaryContainer = Color(0xFFFCDBDE),
    background = Color(0xFF17120C),
    onBackground = Color(0xFFF7ECE0),
    surface = Color(0xFF17120C),
    onSurface = Color(0xFFF7ECE0),
    surfaceVariant = Color(0xFF332619),
    onSurfaceVariant = Color(0xFFD8C4B0),
    surfaceTint = Color(0xFFFFBA6B),
    surfaceContainerLowest = Color(0xFF110D08),
    surfaceContainerLow = Color(0xFF201911),
    surfaceContainer = Color(0xFF292016),
    surfaceContainerHigh = Color(0xFF33281C),
    surfaceContainerHighest = Color(0xFF3E3122),
    outline = Color(0xFF968069),
    outlineVariant = Color(0xFF453423),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFF7ECE0),
    inverseOnSurface = Color(0xFF201911),
    inversePrimary = Color(0xFFA64F06),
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
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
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
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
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
        letterSpacing = 0.25.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp,
        fontFeatureSettings = "tnum"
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

    val targetSemanticColors = if (darkTheme) {
        DarkExpressiveSemanticColors
    } else {
        LightExpressiveSemanticColors
    }

    val colorScheme = if (animateColors) {
        animatedColorScheme(targetScheme)
    } else {
        targetScheme
    }

    val semanticColors = if (animateColors) {
        animatedSemanticColors(targetSemanticColors)
    } else {
        targetSemanticColors
    }

    CompositionLocalProvider(LocalExpressiveColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ExpressiveTypography,
            content = content
        )
    }
}

@Composable
private fun animatedSemanticColors(target: ExpressiveSemanticColors): ExpressiveSemanticColors {
    val spec = ExpressiveMotion.SnappyColorSpec
    val success by animateColorAsState(target.success, spec, label = "semantic_success")
    val onSuccess by animateColorAsState(target.onSuccess, spec, label = "semantic_onSuccess")
    val successContainer by animateColorAsState(target.successContainer, spec, label = "semantic_successContainer")
    val onSuccessContainer by animateColorAsState(target.onSuccessContainer, spec, label = "semantic_onSuccessContainer")
    val warning by animateColorAsState(target.warning, spec, label = "semantic_warning")
    val warningContainer by animateColorAsState(target.warningContainer, spec, label = "semantic_warningContainer")
    val onWarningContainer by animateColorAsState(target.onWarningContainer, spec, label = "semantic_onWarningContainer")

    return ExpressiveSemanticColors(
        success = success,
        onSuccess = onSuccess,
        successContainer = successContainer,
        onSuccessContainer = onSuccessContainer,
        warning = warning,
        warningContainer = warningContainer,
        onWarningContainer = onWarningContainer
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
