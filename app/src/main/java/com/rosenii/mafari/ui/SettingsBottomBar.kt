/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Compass
import top.yukonga.miuix.kmp.icon.symbol.ControlCenter
import top.yukonga.miuix.kmp.icon.symbol.MoreCircleFill
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.VolumeConversion
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 设置页分页，顺序即底栏顺序。 */
internal const val SETTINGS_TAB_GENERAL = 0
internal const val SETTINGS_TAB_BROWSING = 1
internal const val SETTINGS_TAB_ADVANCED = 2
internal const val SETTINGS_TAB_MORE = 3
internal const val SETTINGS_TAB_COUNT = 4

/** 四个分页的图标和文字，底栏与宽屏侧栏共用。 */
internal fun settingsNavigationItems(): List<GlassNavigationItem> = listOf(
    MiuixIcons.Symbol.ControlCenter to tr("通用"),
    MiuixIcons.Symbol.Compass to tr("浏览"),
    MiuixIcons.Symbol.VolumeConversion to tr("高级"),
    MiuixIcons.Symbol.MoreCircleFill to tr("更多"),
).map { (symbol, label) -> GlassNavigationItem(symbol.toImageVector(), label) }

/**
 * 设置页的玻璃悬浮底栏：四个分页 + 右侧独立的搜索圆钮。
 * 背景随「高级材质」切换：液态玻璃走 Kyant，其余走 miuix glass；
 * [backdrop] 为 null 时（关闭模糊 / 不支持）退回不透明底。
 */
@Composable
internal fun SettingsBottomBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    backdrop: Backdrop?,
) {
    val haptic = LocalHapticFeedback.current
    val dark = isAppDarkTheme()
    val style = GlassLook.style(dark)
    val material = GlassLook.material(dark)
    // 「液态玻璃」模式下非空：背景改用 Kyant 采样，与弹窗 / 按钮的适配方式一致
    val liquid = activeLiquidBackdrop(backdrop)
    val items = remember { settingsNavigationItems() }
    GlassNavigationBar(
        items = items,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        style = style,
        material = material,
        surface = liquid?.let { liquidBarSurface(it) },
        trailingAction = {
            val search = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSearch()
            }
            if (liquid != null) {
                // 与顶栏返回键等圆钮同一个组件（自带按压形变和震动）
                LiquidGlassButton(
                    onClick = onSearch,
                    backdrop = liquid,
                    size = GlassNavigationBarDefaults.Height,
                ) { SettingsSearchIcon() }
            } else {
                GlassIconButton(
                    onClick = search,
                    backdrop = backdrop,
                    size = GlassNavigationBarDefaults.Height,
                    style = style,
                    // 圆钮收到 null 会退回默认按钮材质；柔光自定义参数下改传 barMaterial，效果与底栏的 null 一致
                    material = if (GlassLook.custom()) GlassLook.barMaterial(dark) else material,
                    stroke = GlassNavigationBarDefaults.stroke(),
                    shadow = GlassShadows.Float,
                ) { SettingsSearchIcon() }
            }
        },
    )
}

@Composable
internal fun SettingsSearchIcon(size: Dp = 28.dp) {
    Icon(
        imageVector = MiuixIcons.Symbol.Search.toImageVector(),
        contentDescription = tr("搜索"),
        modifier = Modifier.size(size),
        tint = MiuixTheme.colorScheme.onSurface,
    )
}
