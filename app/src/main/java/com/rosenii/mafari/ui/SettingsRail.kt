/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState

/** 宽屏（横屏手机 / 平板）：设置页改用侧栏 / 顶部胶囊，判断条件与 miuix 示例一致。 */
@Composable
internal fun isSettingsWideLayout(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    if (size.width <= 0) return false
    return with(LocalDensity.current) {
        val width = size.width.toDp()
        width >= 840.dp || (width >= 600.dp && size.height.toDp() < width * 1.2f)
    }
}

/** 默认收成顶部胶囊；很宽的窗口（≥1200dp）默认展开成侧栏。之后以用户的选择为准。 */
@Composable
internal fun rememberSettingsRailState(): GlassNavigationRailState {
    val width = LocalWindowInfo.current.containerSize.width
    val expanded = with(LocalDensity.current) { width.toDp() >= 1200.dp }
    return rememberGlassNavigationRailState(initialExpanded = expanded)
}

/**
 * 侧栏展开时给左侧让位，收起时占满。进度只在布局阶段读取，动画期间不逐帧重组。
 */
internal fun Modifier.avoidSettingsRail(state: GlassNavigationRailState): Modifier =
    layout { measurable, constraints ->
        val panel = GlassNavigationRailDefaults.Margin + GlassNavigationRailDefaults.ExpandedWidth
        val shift = (panel * state.progress.coerceIn(0f, 1f)).roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = -shift))
        layout(constraints.constrainWidth(placeable.width + shift), placeable.height) {
            placeable.placeRelative(shift, 0)
        }
    }

/**
 * 设置页宽屏导航：展开是左侧悬浮面板，收起是顶部居中胶囊（miuix GlassNavigationRail）。
 * 它会铺满整个父布局自行定位，需放在内容录制层之外。
 */
@Composable
internal fun SettingsRail(
    state: GlassNavigationRailState,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop?,
) {
    val dark = isAppDarkTheme()
    val items = remember { settingsNavigationItems() }
    // 「液态玻璃」模式下非空：和底栏一样改用 Kyant 背景
    val liquid = activeLiquidBackdrop(backdrop)
    GlassNavigationRail(
        items = items,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        backdrop = backdrop,
        state = state,
        style = GlassLook.style(dark),
        material = GlassLook.material(dark),
        expandContentDescription = tr("展开侧栏"),
        collapseContentDescription = tr("收起侧栏"),
        surface = liquid?.let { liquidBarSurface(it) },
    )
}
