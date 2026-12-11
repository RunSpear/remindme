package com.reminderapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

@Composable
fun ReminderAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    themePreset: AppThemePreset? = null,
    appearanceMode: AppearanceMode? = null,
    animateColors: Boolean = true,
    content: @Composable () -> Unit
) {
    val resolvedPreset = themePreset ?: if (dynamicColor) AppThemePreset.DYNAMIC else AppThemePreset.COBALT
    val resolvedAppearance = appearanceMode ?: if (darkTheme) AppearanceMode.DARK else AppearanceMode.LIGHT

    ExpressiveTheme(
        themePreset = resolvedPreset,
        appearanceMode = resolvedAppearance,
        animateColors = animateColors,
        content = content
    )
}
