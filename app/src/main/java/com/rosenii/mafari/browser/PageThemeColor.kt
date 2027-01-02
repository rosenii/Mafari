/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

/** 轻应用与浏览器「原生沉浸」共用的页面取色：theme-color，其次 body / html 背景色 */
internal object PageThemeColor {
    const val JS = """(function(){
  function ok(s){return s&&s!=='transparent'&&!/rgba\(.*,\s*0\)${'$'}/.test(s)}
  var m=document.querySelector('meta[name="theme-color"]'),c=m&&m.content;
  if(c){var d=document.createElement('div');d.style.color=c;document.documentElement.appendChild(d);
    var r=getComputedStyle(d).color;d.remove();if(ok(r))return r}
  var b=document.body&&getComputedStyle(document.body).backgroundColor;if(ok(b))return b;
  var h=getComputedStyle(document.documentElement).backgroundColor;return ok(h)?h:''
})()"""

    private val RGB = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)""")

    /** evaluateJavascript 的返回值 → 不透明 ARGB；解析不出返回 null */
    fun parse(raw: String?): Int? {
        val m = RGB.find(raw.orEmpty()) ?: return null
        val (r, g, b) = m.groupValues.drop(1).map { it.toInt().coerceIn(0, 255) }
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
