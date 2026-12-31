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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.browser.BrowserTab
import com.rosenii.mafari.browser.pollPageBottomBar
import com.rosenii.mafari.browser.probePageTopBar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 滚动这么多倍状态栏高度后，状态栏填充条完全滑出屏幕 */
private const val LINK_RANGE = 4

/** 网页顶部取样小条的高度 */
private val StatusStripHeight = 1.dp

/** 状态栏填充最上沿的模糊半径，向下递减到 0 */
private val StatusFillBlurRadius = 13.dp

/** 取样的横向降采样倍数 */
private const val STRIP_DOWNSCALE = 4

/** 填充图的行数（拉伸到状态栏高度） */
private const val FILL_ROWS = 32

/** 主色占到这个比例就用纯色填充 */
private const val SOLID_COVERAGE = 0.6f

/**
 * 取样像素里的主色（每通道按高 4 位分桶，取最大桶的平均色）和它占的比例。
 * 纯色顶栏 / 页面底色上的文字、图标占比小，不会被拉进状态栏。
 */
internal fun dominantColor(pixels: IntArray): Pair<Int, Float> {
    val buckets = pixels.groupBy { it and 0xF0F0F0 }
    val top = buckets.values.maxByOrNull { it.size } ?: return 0 to 0f
    fun avg(shift: Int) = top.sumOf { (it shr shift) and 0xFF } / top.size
    val argb = (0xFF shl 24) or (avg(16) shl 16) or (avg(8) shl 8) or avg(0)
    return argb to top.size.toFloat() / pixels.size
}

/**
 * 把取样小条（宽 [width]，任意行数）纵向取平均成一行底色，再生成 [rows] 行的渐进模糊图：
 * 最下面一行不模糊（与网页顶边颜色一致，接缝看不出），越往上横向模糊越强，最上面一行半径为 [radius]。
 */
internal fun progressiveStripBlur(strip: IntArray, width: Int, rows: Int, radius: Int): IntArray {
    val height = strip.size / width
    // 各通道前缀和
    val sums = Array(3) { IntArray(width + 1) }
    for (x in 0 until width) {
        for (c in 0..2) {
            var total = 0
            for (y in 0 until height) total += (strip[y * width + x] shr (16 - c * 8)) and 0xFF
            sums[c][x + 1] = sums[c][x] + (total + height / 2) / height
        }
    }
    val out = IntArray(width * rows)
    for (row in 0 until rows) {
        val r = if (rows > 1) (radius * (rows - 1 - row) + (rows - 1) / 2) / (rows - 1) else 0
        for (x in 0 until width) {
            val from = (x - r).coerceAtLeast(0)
            val to = (x + r + 1).coerceAtMost(width)
            var argb = 0xFF
            for (c in 0..2) argb = (argb shl 8) or ((sums[c][to] - sums[c][from] + (to - from) / 2) / (to - from))
            out[row * width + x] = argb
        }
    }
    return out
}

/**
 * WebView 沉浸浏览：
 * - 有固定顶栏：网页停在状态栏下面，状态栏是加载完成时取好的一条固定填充，滑动时都不变。
 * - 没有固定顶栏：网页铺到屏幕顶，用 translationY 下移一个状态栏高度，下移量随滚动归零，
 *   所以填充条和网页一起上移，不改网页尺寸，也没有跳变。
 * 本函数画填充条（放在网页下层），并负责检测、取样和平移。
 */
@Composable
internal fun StatusLink(tab: BrowserTab, linked: Boolean, blur: Boolean) {
    val web = tab.webViewOrNull ?: return
    val host = LocalView.current
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)

    // 铺满模式下「让出状态栏」的锁由本函数解除：换页时沿用上一页的状态，探测出结果后才切换，避免网页先缩回再铺满
    tab.statusLinkOwnsLatch = linked

    // 默认铺满；加载完成后实测两次都没有固定顶栏，才解除上一页留下的顶栏锁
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
        if (!tab.pageHasTopBar) tab.statusKeepLatched = false
    }

    // 换页时沿用旧填充，直到取到新画面（清掉会闪一下占位色）；离开网页 / 深浅色 / 模糊开关变化才作废
    val lastFill = remember { arrayOfNulls<IntArray>(1) }
    LaunchedEffect(tab.id, tab.url.isEmpty(), tab.displayDark, blur) {
        tab.statusFill = null
        lastFill[0] = null
    }

    // 网页在顶部时从窗口画面里拷网页顶部约 1dp 的小条作为底色，再做渐进模糊填满状态栏（PixelCopy 只读屏幕像素，不会让网页重绘变模糊）。
    // 加载期间就持续取样（空白页的纯色背景也跟着铺到状态栏）；加载完成后再补几次，跟上晚渲染的顶部内容
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.statusExactTop, tab.displayDark, blur) {
        if (!linked || !tab.statusExactTop) return@LaunchedEffect

        fun sample() {
            if (web.scrollY != 0 || !web.isAttachedToWindow) return
            val window = host.context.activity()?.window ?: return
            val at = IntArray(2)
            web.getLocationInWindow(at)
            // 始终跳过贴顶的细条：原生进度条盖在网页顶边，页内进度条（站内跳转）在加载完成后也会出现
            @Suppress("DEPRECATION")
            val skip = (STATUS_SAMPLE_SKIP_CSS_PX * web.scale).roundToInt()
            val y = at[1] + skip
            if (web.width <= 0 || at[1] + 1 < top) return
            val strip = with(density) { StatusStripHeight.roundToPx() }.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap((web.width / STRIP_DOWNSCALE).coerceAtLeast(1), strip, Bitmap.Config.ARGB_8888)
            val radius = if (blur) (with(density) { StatusFillBlurRadius.toPx() } / STRIP_DOWNSCALE).roundToInt() else 0
            val url = tab.url
            runCatching {
                PixelCopy.request(window, Rect(at[0], y, at[0] + web.width, y + strip), bitmap, { result ->
                    if (result == PixelCopy.SUCCESS && tab.url == url) {
                        val w = bitmap.width
                        val pixels = IntArray(w * bitmap.height)
                        bitmap.getPixels(pixels, 0, w, 0, 0, w, bitmap.height)
                        val (main, coverage) = dominantColor(pixels)
                        val out = if (coverage >= SOLID_COVERAGE) {
                            IntArray(w * FILL_ROWS) { main }
                        } else {
                            progressiveStripBlur(pixels, w, FILL_ROWS, radius)
                        }
                        // 状态栏图标深浅跟随实际铺上去的颜色（见 AdaptiveImmersive）
                        tab.safeTopColor = "${(main shr 16) and 0xFF},${(main shr 8) and 0xFF},${main and 0xFF}"
                        if (!out.contentEquals(lastFill[0])) {
                            lastFill[0] = out
                            tab.statusFill = Bitmap.createBitmap(out, w, FILL_ROWS, Bitmap.Config.ARGB_8888).asImageBitmap()
                        }
                    }
                }, Handler(Looper.getMainLooper()))
            }
        }

        if (tab.loading) {
            var round = 0
            while (true) {
                delay(if (round++ < 50) 80L else 500L)
                sample()
            }
        } else {
            for (wait in longArrayOf(50L, 150L, 300L, 700L, 1500L)) {
                delay(wait)
                sample()
            }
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
            tab.statusLinkCovered = false
        }
    }

    if (linked && top > 0) {
        val height = Modifier.fillMaxWidth().height(with(density) { top.toDp() })
        val fill = tab.statusFill
        if (fill != null) {
            Image(fill, contentDescription = null, modifier = height, contentScale = ContentScale.FillBounds)
        } else {
            // 拷到顶边之前先用页面底色占位，避免深色顶栏上面闪一条白
            val placeholder = tab.statusFrozenColor?.let { Color(it) } ?: MiuixTheme.colorScheme.surface
            Box(height.background(placeholder))
        }
    }
}

/** 每帧绘制前：决定是否进入铺满模式，并按滚动量设置下移距离 */
private fun applyLink(tab: BrowserTab, web: WebView, linked: Boolean, top: Int) {
    val range = top * LINK_RANGE
    val scroll = web.scrollY.coerceAtLeast(0)
    val allowed = linked && top > 0 && !tab.statusKeepLatched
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
    val covered = tab.statusLinkEngaged && scroll >= range
    if (tab.statusLinkCovered != covered) tab.statusLinkCovered = covered
    // 有固定底栏的页面：底边收回与下移相同的距离，底栏始终贴在原位；只改底边，正文位置不受影响
    fitBottom(web, if (tab.pageHasBottomBar) shift.roundToInt() else 0)
}

private fun fitBottom(web: WebView, inset: Int) {
    val parent = web.parent as? View ?: return
    val bottom = parent.height - inset
    if (bottom > web.top && web.bottom != bottom) web.bottom = bottom
}

internal tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
