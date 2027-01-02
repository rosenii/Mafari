/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

import androidx.webkit.WebViewFeature
import com.rosenii.mafari.engine.webview.OneWayBridge
import com.rosenii.mafari.util.Diag

/** 沉浸浏览页面监听（assets/mafari_immersive_watch.js）的消息桥。脚本只在开启沉浸时按需注入。 */
internal object ImmersiveWatcher {
    private const val BRIDGE = "MafariImm"
    private const val MAX_CHARS = 48

    /** 须在首次加载网页前调用；返回 false 时调用方退回轮询 */
    fun install(tab: BrowserTab): Boolean = runCatching {
        val core = tab.core
        if (core != null && core.available && core.addOneWay(BRIDGE, MAX_CHARS) { tab.onImmersiveMessage(it) }) return true
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return false
        OneWayBridge.install(tab.webView, BRIDGE, MAX_CHARS) { tab.onImmersiveMessage(it) }
    }.onFailure { Diag.log("immersive watcher install failed: ${it.message}") }.getOrDefault(false)
}

/** 页面回报（主线程）："p:进度" 或 "c:是否已滚动:r,g,b" */
internal fun BrowserTab.onImmersiveMessage(msg: String) {
    when {
        msg.startsWith("p:") -> pageProgress = msg.substring(2).toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
        msg.startsWith("c:") -> pageTopColor = msg.substring(2)
    }
}
