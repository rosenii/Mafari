/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.rosenii.mafari.data.AppSettings
import top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 莫奈主题色；下标 0 为跟随系统取色。 */
internal val ThemeKeyColors: List<Pair<String, Color?>> = listOf(
    "默认" to null,
    "蓝色" to Color(0xFF3482FF),
    "绿色" to Color(0xFF36D167),
    "紫色" to Color(0xFF7C4DFF),
    "黄色" to Color(0xFFFFB21D),
    "橙色" to Color(0xFFFF5722),
    "粉色" to Color(0xFFE91E63),
    "青色" to Color(0xFF00BCD4),
)

internal val LocalScrollEndHaptic = staticCompositionLocalOf { true }

/** 受「主题 → 滚动到底振动」开关控制的 scrollEndHaptic。 */
fun Modifier.appScrollEndHaptic(): Modifier = composed {
    if (LocalScrollEndHaptic.current) Modifier.scrollEndHaptic() else Modifier
}

/** 全应用统一的主题入口：深浅色、莫奈取色、超椭圆圆角、全局缩放、滚动振动。 */
@Composable
fun AppTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val mode = when (settings.themeMode) {
        1 -> if (settings.monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        2 -> if (settings.monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
        else -> if (settings.monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
    }
    // 系统深浅色切换时重组
    isSystemInDarkTheme()
    val keyColor = ThemeKeyColors.getOrNull(settings.monetKeyColor)?.second
    val style = ThemePaletteStyle.entries.getOrNull(settings.monetPalette) ?: ThemePaletteStyle.TonalSpot
    val spec = ThemeColorSpec.entries.getOrNull(settings.monetSpec) ?: ThemeColorSpec.Spec2021
    val controller = remember(mode, keyColor, style, spec) {
        ThemeController(mode, keyColor = keyColor, colorSpec = spec, paletteStyle = style)
    }
    val base = LocalDensity.current
    val scale = settings.uiScale
    val density = remember(base, scale) { Density(base.density * scale, base.fontScale) }
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalSquircleEnabled provides settings.squircle,
        LocalScrollEndHaptic provides settings.scrollEndHaptic,
    ) {
        MiuixTheme(controller = controller, content = content)
    }
}
