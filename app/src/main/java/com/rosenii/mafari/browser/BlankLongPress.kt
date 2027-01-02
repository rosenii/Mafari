/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

/**
 * 长按网页空白处（WebView）：导航栏被网站设定隐藏时用它呼出「更多」菜单。
 * 只有界面挂了 [BrowserTab.onLongPressBlank] 才计时、才在页面里执行脚本。Gecko 走 scroll-metrics.js。
 *
 * 延时 600ms：晚于广告浮层检测（520ms，见 [TabElementInspector]），同一次长按由它优先。
 */
internal class BlankLongPress(private val tab: BrowserTab, private val webView: WebView) {
    private val slop = ViewConfiguration.get(webView.context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var x = 0f
    private var y = 0f
    /** 每次手势结束 / 作废都递增，让还没回来的脚本结果失效 */
    private var generation = 0

    private val fire = Runnable {
        if (tab.onLongPressBlank == null) return@Runnable
        @Suppress("DEPRECATION")
        val scale = webView.scale.takeIf { it > 0f } ?: webView.context.resources.displayMetrics.density
        val asked = generation
        tab.evaluateCore(script(x / scale, y / scale), pageFallback = false) { raw ->
            // 手指在结果回来前已经抬起也照常打开；开始滑动 / 多指 / 新手势则作废
            if (raw?.trim() == "1" && asked == generation) tab.onLongPressBlank?.invoke()
        }
    }

    fun onTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancel()
                if (tab.onLongPressBlank == null) return
                downX = event.rawX
                downY = event.rawY
                x = event.x
                y = event.y
                webView.postDelayed(fire, DELAY_MS)
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(event.rawX - downX) > slop || abs(event.rawY - downY) > slop) cancel()
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> cancel()
            MotionEvent.ACTION_UP -> webView.removeCallbacks(fire)
        }
    }

    private fun cancel() {
        generation++
        webView.removeCallbacks(fire)
    }

    /** 判定规则与 scroll-metrics.js 的 isBlankAt 一致，改一处要同时改另一处 */
    private fun script(cssX: Float, cssY: Float): String = """(function(){try{
  var sel = getSelection(); if (sel && !sel.isCollapsed) return 0;
  var vv = window.visualViewport;
  var x = $cssX + (vv ? vv.offsetLeft : 0), y = $cssY + (vv ? vv.offsetTop : 0);
  var el = document.elementFromPoint(x, y);
  while (el && el.shadowRoot) {
    var inner = el.shadowRoot.elementFromPoint(x, y);
    if (!inner || inner === el) break;
    el = inner;
  }
  if (!el) return 1;
  if (el.closest('a[href],button,input,textarea,select,label,summary,video,audio,img,picture,canvas,svg,iframe,embed,object,[contenteditable]:not([contenteditable=false]),[role=button],[role=link],[onclick]')) return 0;
  var range = document.createRange();
  for (var n = el.firstChild; n; n = n.nextSibling) {
    if (n.nodeType !== 3 || !n.nodeValue.trim()) continue;
    range.selectNodeContents(n);
    var rs = range.getClientRects();
    for (var i = 0; i < rs.length; i++) {
      if (x >= rs[i].left - 4 && x <= rs[i].right + 4 && y >= rs[i].top - 4 && y <= rs[i].bottom + 4) return 0;
    }
  }
  return 1;
}catch(e){return 0}})()"""

    private companion object {
        const val DELAY_MS = 600L
    }
}
