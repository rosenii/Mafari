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

/** 「网页自适应」与「强制沉浸」：给页面注入状态栏避让脚本，并按页面顶部底色切换状态栏图标深浅。 */
@Composable
internal fun AdaptiveImmersive(tab: BrowserTab, enabled: Boolean, forced: Boolean) {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    val dp = if (enabled) top / density.density else 0f

    // 文档开始脚本管后续页面；地址 / 加载状态变化时对当前页面补执行一次（脚本可重复执行）
    LaunchedEffect(tab.id, tab.url, tab.loading, dp, forced) { tab.setSafeTop(dp, forced) }

    val view = LocalView.current
    val active = enabled && tab.url.isNotEmpty()
    val window = view.context.activity()?.window ?: return
    DisposableEffect(window, active) {
        val controller = WindowCompat.getInsetsController(window, view)
        val before = controller.isAppearanceLightStatusBars
        onDispose { if (active) controller.isAppearanceLightStatusBars = before }
    }
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.displayDark, active) {
        if (!active) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        // WebView 的滚动量不是可观察状态：定时看一下，只有滚动过（或刚加载的前几次）才重新取色
        var last = -1
        var round = 0
        while (true) {
            delay(400)
            if (tab.isGecko) {
                // Gecko 由页面里的 inset.js 回报颜色
                StatusInsetPolicy.parseColor(tab.geckoStatusRgb)?.let { argb ->
                    controller.isAppearanceLightStatusBars = androidx.core.graphics.ColorUtils.calculateLuminance(argb) > 0.45
                }
                continue
            }
            val y = tab.scrollOffsetY
            if (y == last && round >= 4) continue
            last = y
            round++
            tab.evaluateCore(STATUS_COLOR_JS, pageFallback = true) { raw ->
                StatusInsetPolicy.parseColor(raw)?.let { argb ->
                    controller.isAppearanceLightStatusBars = androidx.core.graphics.ColorUtils.calculateLuminance(argb) > 0.45
                }
            }
        }
    }
}

/** 当前标签所用内核的「沉浸式浏览体验」取值（IMMERSIVE_*） */
internal fun immersiveModeOf(tab: BrowserTab, settings: com.rosenii.mafari.data.AppSettings): Int =
    if (tab.isGecko) com.rosenii.mafari.engine.gecko.GeckoDebug.immersiveMode else settings.webImmersiveMode
