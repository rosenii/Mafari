/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantBackdrop
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState

/** 提到导航层的侧栏状态：设置页与它的二级页面共用同一个分页下标和展开状态。 */
internal class SettingsRailHost(
    val tab: MutableIntState,
    val rail: GlassNavigationRailState,
)

@Composable
internal fun rememberSettingsRailHost(): SettingsRailHost {
    val tab = rememberSaveable { mutableIntStateOf(SETTINGS_TAB_GENERAL) }
    val rail = rememberSettingsRailState()
    return remember(tab, rail) { SettingsRailHost(tab, rail) }
}

/** 某个二级页面要显示侧栏时需要的东西；不是从设置进入的页面为 null。 */
internal class SubPageRail(
    val host: SettingsRailHost,
    val blurEnabled: Boolean,
    val onSelect: (Int) -> Unit,
)

internal val LocalSettingsRailHost = staticCompositionLocalOf<SettingsRailHost?> { null }
internal val LocalSubPageRail = staticCompositionLocalOf<SubPageRail?> { null }

/** 非 null 表示顶栏处在侧栏布局里：只用紧凑栏，标题按返回值淡入淡出。 */
internal val LocalRailTitleAlpha = staticCompositionLocalOf<(() -> Float)?> { null }

/** 内容被侧栏推开的像素数（绘制阶段读取），让壁纸仍按整页尺寸对齐。 */
internal val LocalPageBackgroundShift = staticCompositionLocalOf<(() -> Float)?> { null }

/**
 * 设置二级页面的 Scaffold：宽屏时带上与设置页相同的侧栏 / 顶部胶囊。
 * 侧栏放在 bottomBar 槽，层级在顶栏之上、弹窗和底部面板之下。
 *
 * [yieldTitle]：顶栏标题需要完整显示（多选计数）时传 true，收起的胶囊暂时让位。
 */
@Composable
internal fun SubPageScaffold(
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = WindowInsets(0, 0, 0, 0),
    topBar: @Composable () -> Unit = {},
    yieldTitle: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val sub = LocalSubPageRail.current
    val isWide = isSettingsWideLayout()
    val wide = sub != null && isWide
    val rail = sub?.host?.rail
    // 等收起动画走完（progress 归零）才摘掉胶囊，避免让位宽度停在半路
    val hidden by remember(rail, yieldTitle) {
        derivedStateOf { yieldTitle && rail != null && !rail.expanded && rail.progress <= 0.001f }
    }
    val pageBackdrop = rememberLayerBackdrop()
    val liquidBackdrop = rememberKyantBackdrop()
    val glass = rememberGlassActive(sub?.blurEnabled ?: false)
    val insets = if (wide && rail != null) {
        Modifier
            .windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.Horizontal))
            .avoidSettingsRail(rail)
    } else {
        Modifier
    }
    val shift: (() -> Float)? = if (wide && rail != null) {
        val px = with(androidx.compose.ui.platform.LocalDensity.current) {
            (GlassNavigationRailDefaults.Margin + GlassNavigationRailDefaults.ExpandedWidth).toPx()
        }
        ({ px * rail.progress.coerceIn(0f, 1f) })
    } else {
        null
    }
    val titleAlpha: (() -> Float)? = if (wide && rail != null) {
        ({ if (hidden) 1f else rail.progress.coerceIn(0f, 1f) })
    } else {
        null
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = contentWindowInsets,
        topBar = {
            CompositionLocalProvider(LocalRailTitleAlpha provides titleAlpha) {
                Box(insets) { topBar() }
            }
        },
        bottomBar = {
            if (wide && sub != null && !hidden) {
                CompositionLocalProvider(LocalLiquidBackdrop provides if (glass) liquidBackdrop else null) {
                    SettingsRail(
                        state = sub.host.rail,
                        selectedIndex = sub.host.tab.intValue,
                        onSelect = sub.onSelect,
                        backdrop = if (glass) pageBackdrop else null,
                    )
                }
            }
        },
    ) { padding ->
        // 录制整页（含侧栏下方的背景）供侧栏取样
        val record = if (wide && glass && !hidden) {
            Modifier.layerBackdrop(pageBackdrop).liquidRecord(liquidBackdrop).pageBackground()
        } else if (wide) {
            Modifier.pageBackground()
        } else {
            Modifier
        }
        Box(Modifier.fillMaxSize().then(record)) {
            CompositionLocalProvider(LocalPageBackgroundShift provides shift) {
                Box(Modifier.fillMaxSize().then(insets)) {
                    // bottomBar 槽里是铺满全屏的侧栏，它的高度不能当底部留白
                    content(PaddingValues(top = padding.calculateTopPadding()))
                }
            }
        }
    }
}
