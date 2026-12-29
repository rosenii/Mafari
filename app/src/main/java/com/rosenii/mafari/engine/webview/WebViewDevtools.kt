/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.engine.webview

import android.webkit.WebView
import com.rosenii.mafari.util.Diag

/** WebView 版网页调试面板：把打包的 Eruda 注入当前页面（evaluateJavascript 不受页面 CSP 的脚本限制） */
object WebViewDevtools {
    private var source: String? = null

    /** 从当前页面移除已注入的面板（没注入过则什么都不做） */
    fun remove(webView: WebView) {
        runCatching {
            webView.evaluateJavascript("typeof window.__mafariDevtools==='function'&&window.__mafariDevtools()", null)
        }.onFailure { Diag.log("devtools remove failed: ${it.message}") }
    }

    fun inject(webView: WebView, url: String?) {
        if (!WebViewDebug.devtools) return
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return
        runCatching {
            val js = source ?: webView.context.assets.open("mafari-devtools-ext/inject.js")
                .bufferedReader().use { it.readText() }.also { source = it }
            webView.evaluateJavascript(js, null)
        }.onFailure { Diag.log("devtools inject failed: ${it.message}") }
    }
}
