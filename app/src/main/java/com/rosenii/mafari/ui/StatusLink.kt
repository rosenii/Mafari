/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewTreeObserver
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.rosenii.mafari.browser.BrowserTab
import com.rosenii.mafari.browser.pollPageBottomBar
import com.rosenii.mafari.browser.probePageTopBar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 滚动这么多倍状态栏高度后，状态栏填充条完全滑出屏幕 */
private const val LINK_RANGE = 4

/**
 * WebView 沉浸浏览：
 * - 有固定顶栏：网页停在状态栏下面，状态栏是加载完成时取好的一条固定填充，滑动时都不变。
 * - 没有固定顶栏：网页铺到屏幕顶，用 translationY 下移一个状态栏高度，下移量随滚动归零，
 *   所以填充条和网页一起上移，不改网页尺寸，也没有跳变。
 * 本函数画填充条（放在网页下层），并负责检测、取样和平移。
 */
@Composable
internal fun StatusLink(tab: BrowserTab, linked: Boolean) {
    val web = tab.webViewOrNull ?: return
    val host = LocalView.current
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)

    // 加载完成后实测两次都没有固定顶栏，才允许铺满
    LaunchedEffect(tab.id, tab.url, tab.loading) {
        tab.topBarCleared = false
        if (!linked || tab.loading) return@LaunchedEffect
        for (wait in longArrayOf(300L, 700L)) {
            delay(wait)
            tab.pollPageBottomBar()
            val found = tab.probePageTopBar() ?: return@LaunchedEffect
            if (found) {
                tab.pageHasTopBar = true
                tab.statusKeepLatched = true
                return@LaunchedEffect
            }
        }
        tab.topBarCleared = true
    }

    // 换页作废旧填充
    LaunchedEffect(tab.id, tab.url, tab.displayDark) { tab.statusFill = null }

    // 停在顶部时从窗口画面里拷一行网页顶边（PixelCopy 只读屏幕像素，不会让网页重绘变模糊）
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.statusExactTop, tab.displayDark) {
        if (!linked || tab.loading || !tab.statusExactTop) return@LaunchedEffect
        delay(400)
        if (tab.statusFill != null || web.scrollY != 0 || !web.isAttachedToWindow) return@LaunchedEffect
        val window = host.context.activity()?.window ?: return@LaunchedEffect
        val at = IntArray(2)
        web.getLocationInWindow(at)
        val y = at[1] + 1
        if (web.width <= 0 || y < top) return@LaunchedEffect
        val bitmap = Bitmap.createBitmap((web.width / 4).coerceAtLeast(1), 1, Bitmap.Config.ARGB_8888)
        val url = tab.url
        runCatching {
            PixelCopy.request(window, Rect(at[0], y, at[0] + web.width, y + 1), bitmap, { result ->
                if (result == PixelCopy.SUCCESS && tab.url == url) tab.statusFill = bitmap.asImageBitmap()
            }, Handler(Looper.getMainLooper()))
        }
    }

    DisposableEffect(web, linked, top) {
        val listener = ViewTreeObserver.OnPreDrawListener {
            applyLink(tab, web, linked, top)
            true
        }
        web.viewTreeObserver.addOnPreDrawListener(listener)
        onDispose {
            if (web.viewTreeObserver.isAlive) web.viewTreeObserver.removeOnPreDrawListener(listener)
            web.translationY = 0f
            fitBottom(web, 0)
            tab.statusLinkEngaged = false
        }
    }

    if (linked && top > 0) {
        val height = Modifier.fillMaxWidth().height(with(density) { top.toDp() })
        val fill = tab.statusFill
        if (fill != null) {
            Image(fill, contentDescription = null, modifier = height, contentScale = ContentScale.FillBounds)
        } else {
            Box(height.background(MiuixTheme.colorScheme.surface))
        }
    }
}

/** 每帧绘制前：决定是否进入铺满模式，并按滚动量设置下移距离 */
private fun applyLink(tab: BrowserTab, web: WebView, linked: Boolean, top: Int) {
    val range = top * LINK_RANGE
    val scroll = web.scrollY.coerceAtLeast(0)
    val allowed = linked && top > 0 && tab.topBarCleared && !tab.statusKeepLatched
    if (!allowed) {
        tab.statusLinkEngaged = false
    } else if (!tab.statusLinkEngaged && (scroll == 0 || scroll >= range + top)) {
        // 只在两种模式画面一致（顶部）或可以等量补偿（已滑远）时切换
        tab.statusLinkEngaged = true
    }
    var shift = 0f
    if (tab.statusLinkEngaged) {
        val at = IntArray(2)
        web.getLocationInWindow(at)
        // 布局还没铺到屏幕顶的那一帧不平移，避免叠加出两倍下移
        if (at[1] - web.translationY < top / 2f) shift = top * (1f - (scroll.toFloat() / range).coerceAtMost(1f))
    }
    if (web.translationY != shift) web.translationY = shift
    // 有固定底栏的页面：底边收回与下移相同的距离，底栏始终贴在原位；只改底边，正文位置不受影响
    fitBottom(web, if (tab.pageHasBottomBar) shift.roundToInt() else 0)
}

private fun fitBottom(web: WebView, inset: Int) {
    val parent = web.parent as? View ?: return
    val bottom = parent.height - inset
    if (bottom > web.top && web.bottom != bottom) web.bottom = bottom
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
