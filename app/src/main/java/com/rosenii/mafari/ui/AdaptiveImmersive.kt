/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.rosenii.mafari.browser.BrowserTab
import kotlinx.coroutines.delay

/**
 * 「网页自适应」沉浸给页面注入状态栏避让脚本；「网页自适应」和「强制沉浸」都按页面顶部底色切换状态栏图标深浅。
 */
@Composable
internal fun AdaptiveImmersive(tab: BrowserTab, enabled: Boolean, forced: Boolean) {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    val dp = if (enabled) top / density.density else 0f

    // 文档开始脚本管后续页面；地址 / 加载状态变化时对当前页面补执行一次（脚本可重复执行）
    LaunchedEffect(tab.id, tab.url, tab.loading, dp, forced) { tab.setSafeTop(dp, watchColor = forced) }

    val view = LocalView.current
    val active = (enabled || forced) && tab.url.isNotEmpty()
    val window = view.context.activity()?.window ?: return
    DisposableEffect(window, active) {
        val controller = WindowCompat.getInsetsController(window, view)
        val before = controller.isAppearanceLightStatusBars
        onDispose { if (active) controller.isAppearanceLightStatusBars = before }
    }
    // Gecko：颜色由内容脚本推送；WebView 强制沉浸：停在顶部时由 StatusLink 按屏幕像素给出
    LaunchedEffect(tab.id, tab.safeTopColor, tab.displayDark, active) {
        if (!active || !(tab.isGecko || forced)) return@LaunchedEffect
        StatusInsetPolicy.parseColor(tab.safeTopColor)?.let { argb ->
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars =
                androidx.core.graphics.ColorUtils.calculateLuminance(argb) > 0.45
        }
    }
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.displayDark, active) {
        if (!active || tab.isGecko) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        // WebView 的滚动量不是可观察状态：定时看一下，只有滚动过（或刚加载的前几次）才重新取色
        var last = -1
        var round = 0
        while (true) {
            delay(400)
            val y = tab.scrollOffsetY
            // 强制沉浸停在顶部时以 StatusLink 的取样为准（渐变顶栏读不到 backgroundColor）
            if (forced && y == 0) {
                last = y
                continue
            }
            if (y == last && round >= 4) continue
            last = y
            round++
            tab.evaluateCore(STATUS_COLOR_JS, pageFallback = true) { raw ->
                StatusInsetPolicy.parseColor(raw)?.let { argb ->
                    if (forced) tab.safeTopColor = raw
                    controller.isAppearanceLightStatusBars = androidx.core.graphics.ColorUtils.calculateLuminance(argb) > 0.45
                }
            }
        }
    }
}
