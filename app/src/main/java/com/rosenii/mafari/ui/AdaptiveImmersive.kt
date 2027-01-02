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
import com.rosenii.mafari.browser.InjectAssets
import com.rosenii.mafari.browser.PageThemeColor
import com.rosenii.mafari.browser.onImmersiveMessage
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * 「网页自适应」沉浸给页面注入状态栏避让脚本；「网页自适应」和「智能取色」都按页面顶部底色切换状态栏图标深浅。
 */
@Composable
internal fun AdaptiveImmersive(tab: BrowserTab, enabled: Boolean, forced: Boolean, native: Boolean) {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    val dp = if (enabled) top / density.density else 0f

    val widthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    // 文档开始脚本管后续页面；地址 / 加载状态变化时对当前页面补执行一次（脚本可重复执行）
    LaunchedEffect(tab.id, tab.url, tab.loading, dp, widthDp, forced, native) { tab.setSafeTop(dp, watchColor = forced || native) }

    val view = LocalView.current
    val active = (enabled || forced || native) && tab.url.isNotEmpty()
    val window = view.context.activity()?.window ?: return
    DisposableEffect(window, active) {
        val controller = WindowCompat.getInsetsController(window, view)
        val before = controller.isAppearanceLightStatusBars
        onDispose { if (active) controller.isAppearanceLightStatusBars = before }
    }
    // WebView：页面监听脚本事件驱动回报顶部底色与网页进度条（见 ImmersiveWatcher.kt）
    DisposableEffect(tab.id, active) {
        onDispose {
            if (active && !tab.isGecko) tab.evaluateCore("window.__mafariImm&&window.__mafariImm.off()", pageFallback = true) {}
            tab.pageProgress = 0f
            tab.pageTopColor = null
        }
    }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.displayDark, active, forced, native) {
        if (!active || tab.isGecko || native) return@LaunchedEffect
        val context = tab.webViewOrNull?.context?.applicationContext ?: return@LaunchedEffect
        val script = InjectAssets.read(context, "mafari_immersive_watch.js") ?: return@LaunchedEffect
        tab.pageProgress = 0f
        tab.pageTopColor = null
        tab.evaluateCore("$script;window.__mafariImm&&window.__mafariImm.start($forced)", pageFallback = true) {}
        if (tab.immersiveBridgeActive) return@LaunchedEffect
        // 旧 WebView 没有消息桥：退回轮询，应用在后台时暂停
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { while (true) {
            delay(500)
            tab.evaluateCore("window.__mafariImm?window.__mafariImm.state():''", pageFallback = true) { raw ->
                val parts = raw?.trim('"')?.split('|') ?: return@evaluateCore
                if (parts.size != 2) return@evaluateCore
                tab.onImmersiveMessage("p:${parts[0]}")
                if (parts[1].isNotEmpty()) tab.onImmersiveMessage("c:${parts[1]}")
            }
        } }
    }
    // 智能取色下页面回报的颜色写进 safeTopColor；停在顶部（"0:"）时以 StatusLink 的屏幕取样为准（渐变顶栏读不到 backgroundColor）
    LaunchedEffect(tab.id, tab.pageTopColor, tab.displayDark, active, forced) {
        if (!active || tab.isGecko || !forced) return@LaunchedEffect
        val message = tab.pageTopColor ?: return@LaunchedEffect
        if (message.startsWith("0:")) return@LaunchedEffect
        val raw = message.substringAfter(':')
        if (StatusInsetPolicy.parseColor(raw) != null) tab.safeTopColor = raw
    }
    // 原生沉浸（WebView）：与轻应用一致，取 theme-color / 页面背景色，加载完稍后再取一次
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.displayDark, active, native) {
        if (!active || !native || tab.isGecko) return@LaunchedEffect
        repeat(2) {
            tab.evaluateCore(PageThemeColor.JS, pageFallback = true) { raw ->
                // safeTopColor 用 "r,g,b"；取不到时回落到主题底色
                tab.safeTopColor = PageThemeColor.parse(raw)?.let { "${(it shr 16) and 0xFF},${(it shr 8) and 0xFF},${it and 0xFF}" }
            }
            delay(600)
        }
    }
    // 状态栏图标深浅只在这里写：Gecko / 智能取色看 safeTopColor，WebView 自适应看页面回报
    val iconColor = if (tab.isGecko || forced || native) tab.safeTopColor else tab.pageTopColor?.substringAfter(':')
    LaunchedEffect(tab.id, iconColor, tab.displayDark, active, forced, native) {
        if (!active) return@LaunchedEffect
        StatusInsetPolicy.parseColor(iconColor)?.let { argb ->
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars =
                androidx.core.graphics.ColorUtils.calculateLuminance(argb) > 0.45
        }
    }
}
