package com.hsr.railfocus.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val RailLightColorScheme = lightColorScheme(
    primary = RailColors.Primary,
    onPrimary = RailColors.OnPrimary,
    primaryContainer = RailColors.PrimaryContainer,
    onPrimaryContainer = RailColors.OnPrimaryContainer,

    secondary = RailColors.Secondary,
    onSecondary = RailColors.OnSecondary,
    secondaryContainer = RailColors.SecondaryContainer,
    onSecondaryContainer = RailColors.OnSecondaryContainer,

    tertiary = RailColors.Tertiary,
    onTertiary = RailColors.OnTertiary,
    tertiaryContainer = RailColors.TertiaryContainer,
    onTertiaryContainer = RailColors.OnTertiaryContainer,

    error = RailColors.Error,
    onError = RailColors.OnError,
    errorContainer = RailColors.ErrorContainer,
    onErrorContainer = RailColors.OnErrorContainer,

    background = RailColors.Background,
    onBackground = RailColors.OnBackground,
    surface = RailColors.Surface,
    onSurface = RailColors.OnSurface,
    surfaceVariant = RailColors.SurfaceVariant,
    onSurfaceVariant = RailColors.OnSurfaceVariant,
    surfaceContainerLowest = RailColors.SurfaceContainerLowest,
    surfaceContainerLow = RailColors.SurfaceContainerLow,
    surfaceContainer = RailColors.SurfaceContainer,
    surfaceContainerHigh = RailColors.SurfaceContainerHigh,
    surfaceContainerHighest = RailColors.SurfaceContainerHighest,

    outline = RailColors.Outline,
    outlineVariant = RailColors.OutlineVariant,
    scrim = RailColors.Scrim,
    surfaceTint = RailColors.SurfaceTint,

    inverseSurface = RailColors.InverseSurface,
    inverseOnSurface = RailColors.InverseOnSurface,
    inversePrimary = RailColors.InversePrimary,
)

internal val RailDarkColorScheme = darkColorScheme(
    primary = RailColors.InversePrimary,
    onPrimary = RailColors.OnPrimaryContainer,
    primaryContainer = RailColors.DarkPrimaryContainer,
    onPrimaryContainer = RailColors.DarkOnPrimaryContainer,

    secondary = RailColors.DarkSecondary,
    onSecondary = RailColors.DarkOnSecondary,
    secondaryContainer = RailColors.DarkSecondaryContainer,
    onSecondaryContainer = RailColors.DarkOnSecondaryContainer,

    tertiary = RailColors.DarkTertiary,
    onTertiary = RailColors.DarkOnTertiary,
    tertiaryContainer = RailColors.DarkTertiaryContainer,
    onTertiaryContainer = RailColors.DarkOnTertiaryContainer,

    error = RailColors.DarkError,
    onError = RailColors.DarkOnError,
    errorContainer = RailColors.DarkErrorContainer,
    onErrorContainer = RailColors.DarkOnErrorContainer,

    background = RailColors.DarkBackground,
    onBackground = RailColors.InverseOnSurface,
    surface = RailColors.DarkSurface,
    onSurface = RailColors.InverseOnSurface,
    surfaceVariant = RailColors.DarkSurfaceVariant,
    onSurfaceVariant = RailColors.DarkOnSurfaceVariant,
    surfaceContainerLowest = RailColors.DarkSurfaceContainerLowest,
    surfaceContainerLow = RailColors.DarkSurfaceContainerLow,
    surfaceContainer = RailColors.DarkSurfaceContainer,
    surfaceContainerHigh = RailColors.DarkSurfaceContainerHigh,
    surfaceContainerHighest = RailColors.DarkSurfaceContainerHighest,

    outline = RailColors.DarkOutline,
    outlineVariant = RailColors.DarkOutlineVariant,
    scrim = RailColors.Scrim,
    surfaceTint = RailColors.InversePrimary,

    inverseSurface = RailColors.Surface,
    inverseOnSurface = RailColors.OnSurface,
    inversePrimary = RailColors.Primary,
)

/**
 * Rail Focus Theme
 * Material 3 Expressive Design System
 */
@Composable
fun RailFocusTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false, // 默认关闭动态取色，保持品牌铁道绿
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) RailDarkColorScheme else dynamicLightColorScheme(context)
        }
        darkTheme -> RailDarkColorScheme
        else -> RailLightColorScheme
    }

    // 同步系统状态栏与导航栏图标对比度，避免应用内手动切换浅/深色主题后图标不可读
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RailTypography,
        shapes = RailShapes,
        content = {
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground,
                LocalReduceMotion provides rememberReduceMotion(),
                content = content,
            )
        },
    )
}
