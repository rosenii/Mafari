/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 检测页面自己是否带「固定在屏幕顶部的整宽栏」（网站的顶部导航 / 搜索栏 / 标题栏）。
 * 网页态的状态栏沉浸据此分两种处理：
 *  - 有：上滑进入沉浸浏览时，网页不再铺到状态栏下，状态栏区域保持原样（页面自己的栏不会被状态栏压住）；
 *  - 无：上滑后网页铺到屏幕顶，状态栏区域的渐进模糊直接采样下层网页（不镜像）。
 *
 * 判据（与 [PageBottomBar] 对称）：取屏幕最顶边中点，沿元素链向上找候选，要求同时满足：
 *  - position 为 fixed，或设了 top 偏移的 sticky（普通文档流里的头部不算）；可见、不透明
 *  - 整宽：宽度 ≥ 视口 90%，左右贴边；高度 36px ~ min(200px, 视口 30%)；上沿贴着视口顶边（-3 ~ +3px）
 *  - 自己（或点击链上 ≥ 60% 宽的元素）有底色 / 背景图 / 阴影 / 毛玻璃 / 下边框：纯透明的定位容器不算
 *  - 栏内至少 1 个可点元素（链接 / 按钮 / tab / 输入框）
 *  - 不是对话框，类名 / id 不含 cookie / consent / toast / popup / 广告 / 下载 App 之类横幅
 *  - 定位属性与外形可以分别落在祖先链的不同元素上
 */
internal object PageTopBar {
    const val DETECT_JS = """(function(){
function hasPaint(e, w) {
  var r = e.getBoundingClientRect();
  if (r.width < w * 0.6) return false;
  var cs = getComputedStyle(e);
  var bg = cs.backgroundColor || '';
  var m = bg.match(/rgba?\(([^)]+)\)/);
  if (m) {
    var p = m[1].split(',');
    if (p.length < 4 || parseFloat(p[3]) >= 0.3) return true;
  } else if (bg && bg !== 'transparent') {
    return true;
  }
  if (cs.backgroundImage && cs.backgroundImage !== 'none') return true;
  if (cs.boxShadow && cs.boxShadow !== 'none') return true;
  if (cs.backdropFilter && cs.backdropFilter !== 'none') return true;
  return parseFloat(cs.borderBottomWidth) > 0 && cs.borderBottomStyle !== 'none';
}
var BAD = /cookie|consent|gdpr|snackbar|toast|modal|dialog|popup|smartbanner|app-?install|install-?app|open-?in-?app|advert|adsbygoogle/;
function pinned(e) {
  var cs = getComputedStyle(e);
  return cs.position === 'fixed' || (cs.position === 'sticky' && cs.top !== 'auto');
}
// 栏的外形：贴顶、整宽、高度合理、可见、有底色
function barShape(e, w, h, painted) {
  var cs = getComputedStyle(e);
  if (cs.visibility === 'hidden' || parseFloat(cs.opacity) < 0.05 || !painted) return false;
  var r = e.getBoundingClientRect();
  if (r.width < w * 0.9 || r.left > w * 0.05 || r.right < w * 0.95) return false;
  if (r.height < 28 || r.height > Math.min(200, h * 0.3)) return false;
  if (r.top < -3 || r.top > 3) return false;
  var role = e.getAttribute('role');
  if (role === 'dialog' || role === 'alertdialog' || e.getAttribute('aria-modal') === 'true') return false;
  var tag = ((e.id || '') + ' ' + (typeof e.className === 'string' ? e.className : '')).toLowerCase();
  if (BAD.test(tag)) return false;
  // 很多论坛 / 移动站的顶栏按钮是带点击事件的 <i> / <div>，只有标题文字也算
  return !!e.querySelector('a,button,input,textarea,svg,img,i,[role=button],[onclick]') || (e.textContent || '').trim().length > 0;
}
function hasTopBar() {
  try {
    var w = window.innerWidth, h = window.innerHeight;
    if (!w || !h) return false;
    var y = 3;
    var xs = [0.5, 0.15, 0.85];
    for (var k = 0; k < xs.length; k++) {
      var st = document.elementsFromPoint(w * xs[k], y);
      for (var j = 0; j < st.length && j < 8; j++) {
        // 定位属性和栏的外形常常不在同一个元素上（外层定位容器高度为 0 或盖住整页），所以整条祖先链分开判断
        var e = st[j], painted = false, shaped = false, fixed = false;
        while (e && e.nodeType === 1 && e !== document.body && e !== document.documentElement) {
          if (!painted) painted = hasPaint(e, w);
          if (!shaped) shaped = barShape(e, w, h, painted);
          if (!fixed) fixed = pinned(e);
          if (shaped && fixed) return true;
          e = e.parentElement;
        }
      }
    }
  } catch (x) {}
  return false;
}
return hasTopBar();})()"""
}

/** 顶栏检测的唯一入口：同一网址已有检测在途时直接共用它的结果。只在主线程调用。 */
private suspend fun BrowserTab.detectTopBar(): String? {
    val url = this.url
    val running = topBarDetecting?.takeIf { it.first == url }?.second
    val result = running ?: CompletableDeferred<String?>().also { d ->
        topBarDetecting = url to d
        com.rosenii.mafari.util.Diag.log("topbar detect tab=$id")
        evaluateCore(PageTopBar.DETECT_JS, pageFallback = true) {
            if (topBarDetecting?.second === d) topBarDetecting = null
            d.complete(it)
        }
    }
    // 引擎可能不回调（页面销毁等）：超时后丢掉这次，免得后面的检测一直等它
    val done = withTimeoutOrNull(DETECT_TIMEOUT_MS) { result.await() }
    if (!result.isCompleted && topBarDetecting?.second === result) topBarDetecting = null
    return done
}

private const val DETECT_TIMEOUT_MS = 2000L

/** 立即检测一次（不带滞后）。脚本没跑起来返回 null，调用方按「可能有顶栏」处理 */
internal suspend fun BrowserTab.probePageTopBar(source: String): Boolean? {
    val raw = detectTopBar()
    com.rosenii.mafari.util.Diag.log("topbar probe[$source] tab=$id result=$raw")
    return when (raw) { "true" -> true; "false" -> false; else -> null }
}

/**
 * WebView：执行一次检测并写进 [BrowserTab.pageHasTopBar]（Gecko 由 scroll-metrics.js 回报）。
 * 带滞后：页面的栏随滚动短暂滑走时不立刻翻转，连续两次没检测到才算没有（否则留白会来回跳）。
 */
internal suspend fun BrowserTab.pollPageTopBar(source: String) {
    val raw = detectTopBar() ?: return
    com.rosenii.mafari.util.Diag.log("topbar poll[$source] tab=$id result=$raw")
    if (raw == "true") {
        topBarMisses = 0
        pageHasTopBar = true
    } else if (pageHasTopBar && ++topBarMisses >= 2) {
        topBarMisses = 0
        pageHasTopBar = false
    }
}
