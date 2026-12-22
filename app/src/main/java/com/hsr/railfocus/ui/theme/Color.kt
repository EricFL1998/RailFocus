package com.hsr.railfocus.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Rail Focus Color Palette - Material 3 Expressive
 * 绿色主题配色方案，灵感来自铁路与自然
 */
object RailColors {
    // Primary Colors - 铁路绿
    val Primary = Color(0xFF2E7D32)           // 深绿色 - 主色调
    val OnPrimary = Color(0xFFFFFFFF)         // 白色文字
    val PrimaryContainer = Color(0xFFA5D6A7)  // 浅绿色容器
    val OnPrimaryContainer = Color(0xFF1B5E20)// 深绿色文字

    // Secondary Colors - 辅助色（确保与 OnSecondary 满足 WCAG AA >= 4.5:1 对比度）
    val Secondary = Color(0xFF3B6B42)         // 沉稳林绿
    val OnSecondary = Color(0xFFFFFFFF)       // 白色文字
    val SecondaryContainer = Color(0xFFC8E6C9)// 极浅绿色
    val OnSecondaryContainer = Color(0xFF1B5E20)

    // Tertiary Colors - 第三色（铁轨暖棕）
    val Tertiary = Color(0xFF795548)          // 暖棕色
    val OnTertiary = Color(0xFFFFFFFF)
    val TertiaryContainer = Color(0xFFE7D6CF)
    val OnTertiaryContainer = Color(0xFF3E2723)

    // Error Colors
    val Error = Color(0xFFBA1A1A)
    val OnError = Color(0xFFFFFFFF)
    val ErrorContainer = Color(0xFFFFDAD6)
    val OnErrorContainer = Color(0xFF410002)

    // Background & Surface（Material 3 Expressive 浅色五级表面容器）
    val Background = Color(0xFFF6F7F2)        // 暖纸浅底
    val OnBackground = Color(0xFF191D19)      // 深炭绿字
    val Surface = Color(0xFFF6F7F2)           // 主表面
    val OnSurface = Color(0xFF191D19)         // 深炭绿字
    val SurfaceVariant = Color(0xFFE0E8DE)    // 浅绿灰变体
    val OnSurfaceVariant = Color(0xFF414941)  // 次级可读文字
    val SurfaceContainerLowest = Color(0xFFFFFFFF)
    val SurfaceContainerLow = Color(0xFFF0F3EC)
    val SurfaceContainer = Color(0xFFEAEFE6)
    val SurfaceContainerHigh = Color(0xFFE3E9DF)
    val SurfaceContainerHighest = Color(0xFFDCE4D8)

    // Dark Mode Specific Colors（带铁路绿暗色调性，避免死黑且满足 WCAG 对比度）
    val DarkBackground = Color(0xFF0D130F)    // 极暗绿黑背景
    val DarkSurface = Color(0xFF111813)       // 深绿灰表面
    val DarkSurfaceVariant = Color(0xFF26322A) // 绿调表面变体
    val DarkOnSurfaceVariant = Color(0xFFC1CCC3)
    val DarkSurfaceContainerLowest = Color(0xFF0A0F0C)
    val DarkSurfaceContainerLow = Color(0xFF161E18)
    val DarkSurfaceContainer = Color(0xFF1B241E)
    val DarkSurfaceContainerHigh = Color(0xFF242F27)
    val DarkSurfaceContainerHighest = Color(0xFF2E3B32)
    val DarkPrimaryContainer = Color(0xFF1B5E20)
    val DarkOnPrimaryContainer = Color(0xFFC8E6C9)
    val DarkSecondary = Color(0xFFA2D2A6)
    val DarkOnSecondary = Color(0xFF0B3814)
    val DarkSecondaryContainer = Color(0xFF254D2B)
    val DarkOnSecondaryContainer = Color(0xFFD2F0D5)
    val DarkTertiary = Color(0xFFD7CCC8)
    val DarkOnTertiary = Color(0xFF3E2723)
    val DarkTertiaryContainer = Color(0xFF533A31)
    val DarkOnTertiaryContainer = Color(0xFFF3E2DC)
    val DarkError = Color(0xFFFFB4AB)
    val DarkOnError = Color(0xFF690005)
    val DarkErrorContainer = Color(0xFF93000A)
    val DarkOnErrorContainer = Color(0xFFFFDAD6)
    val DarkOutline = Color(0xFF8B958C)
    val DarkOutlineVariant = Color(0xFF404A42)

    // Outline & Other
    val Outline = Color(0xFFBDBDBD)           // 边框灰色
    val OutlineVariant = Color(0xFFE0E0E0)    // 淡边框
    val Scrim = Color(0x80000000)             // 半透明黑色遮罩

    // Surface Tint
    val SurfaceTint = Primary

    // Inverse Colors
    val InverseSurface = Color(0xFF2E2E2E)
    val InverseOnSurface = Color(0xFFF5F5F5)
    val InversePrimary = Color(0xFF81C784)

    // 信号色（高能，每屏最多一个）
    val SignalYellow = Color(0xFFF2A93B)      // 到站/成就
    val SignalRed = Color(0xFFD9432F)         // 警报/中断

    // 地图专用色（浅色）
    val MapLand = Color(0xFFF3EEE4)           // 纸感陆地
    val MapWater = Color(0xFFB8D4E0)          // 水系渐变起点
    val MapWaterDeep = Color(0xFF9FC4D4)      // 水系渐变终点
    val MapRail = Color(0xFF7C6F5F)           // 铁路线（比公路更暖更深）
    val MapRoad = Color(0xFFD9D1C5)           // 公路
    val MapPark = Color(0xFFE4EDDF)           // 植被

    // 地图专用色（夜行模式）
    val MapNightLand = Color(0xFF0B0F0C)
    val MapNightWater = Color(0xFF0F2A30)
    val MapNightRail = Color(0xFFC9A227)      // 信号金铁路
    val MapNightRoad = Color(0xFF2A2E28)
    val MapNightLabel = Color(0xFFC9D1C4)
}
