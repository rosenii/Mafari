package com.rosenii.mafari.engine.webview

import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.rosenii.mafari.R
import com.rosenii.mafari.browser.InjectAssets
import com.rosenii.mafari.util.Diag

/** 「强制网页缩放」的 WebView 实现：按 [WebViewDebug.forceZoom] 给页面装上 / 撤掉改写 viewport 的脚本。 */
object WebViewForceZoom {

    /** 须在主线程调用。可重复调用：首次加载前、页面加载完成后、开关变化时 */
    fun apply(web: WebView) {
        runCatching {
            // 句柄挂在 View 的 tag 上，随 WebView 一起回收
            val handler = web.getTag(R.id.tag_force_zoom_script) as? ScriptHandler
            if (!WebViewDebug.forceZoom) {
                handler?.remove()
                web.setTag(R.id.tag_force_zoom_script, null)
                web.evaluateJavascript("window.__mafariForceZoom&&window.__mafariForceZoom.off()", null)
                return
            }
            val script = InjectAssets.read(web.context, "mafari_force_zoom.js") ?: return
            if (handler == null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                web.setTag(R.id.tag_force_zoom_script, WebViewCompat.addDocumentStartJavaScript(web, script, setOf("*")))
            }
            // 当前页面（以及不支持 document-start 的旧内核）直接执行一次
            web.evaluateJavascript(script, null)
        }.onFailure { Diag.log("force zoom failed: ${it.message}") }
    }
}
