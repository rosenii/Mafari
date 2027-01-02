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
import android.view.SurfaceView
import android.view.ViewGroup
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.browser.BrowserTab
import com.rosenii.mafari.browser.pollPageBottomBar
import com.rosenii.mafari.browser.probePageTopBar
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.rosenii.mafari.util.Diag
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme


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

/** 取样的可复用状态：单飞保证复用 [bitmap] 时不会有两个请求同时写它 */
private class StripSampler {
    val gate = SampleGate()
    private var bitmap: Bitmap? = null
    private var allocations = 0
    private var failures = 0

    /** 尺寸变化时才重建；交给 PixelCopy 的图不手动 recycle */
    fun bitmap(width: Int, height: Int): Bitmap =
        bitmap?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                bitmap = it
                allocations++
                Diag.log("status sample bitmap ${width}x$height, allocations=$allocations")
            }

    fun failed(reason: String) {
        failures++
        Diag.log("status sample failed: $reason, failures=$failures")
    }
}

/**
 * 智能取色沉浸浏览（WebView 与 Gecko 共用）：
 * - 有固定顶栏：网页停在状态栏下面，状态栏是加载完成时取好的一条固定填充，滑动时都不变。
 * - 没有固定顶栏：网页铺到屏幕顶，用 translationY 下移一个状态栏高度，下移量随滚动归零，
 *   所以填充条和网页一起上移，不改网页尺寸，也没有跳变。
 * 本函数画填充条（放在网页下层），并负责检测、取样和平移。
 */
@Composable
internal fun StatusLink(tab: BrowserTab, linked: Boolean, blur: Boolean) {
    // Gecko 引擎可能还没建出来（恢复标签时），接管时直接取 contentView，和随后的 AndroidView 是同一个
    val web: View = (if (tab.isGecko && linked) tab.contentView else contentOf(tab)) ?: return
    val host = LocalView.current
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)

    // 铺满模式下「让出状态栏」的锁由本函数解除：换页时沿用上一页的状态，探测出结果后才切换，避免网页先缩回再铺满
    tab.statusLinkOwnsLatch = linked

    // 默认铺满；加载完成后实测两次都没有固定顶栏，才解除上一页留下的顶栏锁
    LaunchedEffect(tab.id, tab.url, tab.loading) {
        tab.onTopBar(com.rosenii.mafari.browser.TopBarLatch.Event.LinkProbeStarted)
        if (!linked || tab.loading) return@LaunchedEffect
        for (wait in longArrayOf(300L, 700L)) {
            delay(wait)
            // Gecko 不能回读脚本结果：顶栏 / 底栏由 scroll-metrics.js 主动回报
            val found = if (tab.isGecko) {
                tab.pageHasTopBar
            } else {
                tab.pollPageBottomBar()
                tab.probePageTopBar("link") ?: return@LaunchedEffect
            }
            if (found) {
                tab.pageHasTopBar = true
                tab.onTopBar(com.rosenii.mafari.browser.TopBarLatch.Event.BarFound)
                return@LaunchedEffect
            }
        }
        tab.onTopBar(com.rosenii.mafari.browser.TopBarLatch.Event.LinkCleared(tab.pageHasTopBar))
    }

    // 换页时沿用旧填充，直到取到新画面（清掉会闪一下占位色）；离开网页 / 深浅色 / 模糊开关变化才作废
    val lastFill = remember { arrayOfNulls<IntArray>(1) }
    LaunchedEffect(tab.id, tab.url.isEmpty(), tab.displayDark, blur) {
        // 切标签会重新进入组合：条件没变就保留这个标签自己的填充，清掉会闪一下占位色
        val key = Triple(tab.url.isEmpty(), tab.displayDark, blur)
        if (tab.statusFillKey != key) {
            tab.statusFillKey = key
            tab.statusFill = null
            lastFill[0] = null
        }
    }

    val sampler = remember { StripSampler() }
    // 标签、网址、深浅色、模糊开关变化或离开组合时，在途请求的结果作废
    DisposableEffect(tab.id, tab.url, tab.displayDark, blur, linked) {
        onDispose { sampler.gate.invalidate() }
    }
    // 开始加载（含同网址刷新）同样作废
    DisposableEffect(tab.id, tab.loading) {
        if (tab.loading) sampler.gate.invalidate()
        onDispose {}
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // 网页在顶部时从窗口画面里拷网页顶部约 1dp 的小条作为底色，再做渐进模糊填满状态栏（PixelCopy 只读屏幕像素，不会让网页重绘变模糊）。
    // 加载期间就持续取样（空白页的纯色背景也跟着铺到状态栏）；加载完成后再补几次，跟上晚渲染的顶部内容
    LaunchedEffect(tab.id, tab.url, tab.loading, tab.statusExactTop, tab.displayDark, blur) {
        if (!linked || !tab.statusExactTop) return@LaunchedEffect

        fun sample() {
            // 整体上移途中状态栏里不是网页顶边，不取样
            if (scrollOf(tab, web) != 0 || tab.statusCollapse > 0f || !web.isAttachedToWindow || contentOf(tab) !== web) return
            val window = host.context.activity()?.window ?: return
            val at = IntArray(2)
            web.getLocationInWindow(at)
            // 页内进度条已由 mafari_immersive_watch.js 藏掉；只有原生进度条正盖在网页顶边时才向下避让
            @Suppress("DEPRECATION")
            val skip = ((if (tab.progressOverlayShown) STATUS_SAMPLE_SKIP_CSS_PX else STATUS_SAMPLE_SKIP_LOADED_CSS_PX) * ((web as? WebView)?.scale ?: density.density)).roundToInt()
            val y = at[1] + skip
            if (web.width <= 0 || at[1] + 1 < top) return
            val strip = with(density) { StatusStripHeight.roundToPx() }.coerceAtLeast(1)
            val radius = if (blur) (with(density) { StatusFillBlurRadius.toPx() } / STRIP_DOWNSCALE).roundToInt() else 0
            val url = tab.url
            val token = sampler.gate.acquire(::sample) ?: return
            val started = System.nanoTime()
            runCatching {
                val bitmap = sampler.bitmap((web.width / STRIP_DOWNSCALE).coerceAtLeast(1), strip)
                val done = PixelCopy.OnPixelCopyFinishedListener { result ->
                    if (result != PixelCopy.SUCCESS) sampler.failed("result=$result")
                    val took = (System.nanoTime() - started) / 1_000_000
                    if (took > 32) Diag.log("status sample slow: ${took}ms")
                    // 失败或过期时保留上一次的填充
                    if (result == PixelCopy.SUCCESS && sampler.gate.isCurrent(token) && tab.url == url &&
                        contentOf(tab) === web && web.isAttachedToWindow && scrollOf(tab, web) == 0
                    ) {
                        val w = bitmap.width
                        val pixels = IntArray(w * bitmap.height)
                        bitmap.getPixels(pixels, 0, w, 0, 0, w, bitmap.height)
                        val (main, coverage) = dominantColor(pixels)
                        // Gecko 首帧画出来之前 Surface 是纯黑的，加载中丢掉这种结果，保留占位色
                        if (tab.isGecko && tab.loading && main == 0xFF000000.toInt()) {
                            sampler.gate.release()
                            return@OnPixelCopyFinishedListener
                        }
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
                    // 像素读完之后才放行下一个请求，复用的图不会被提前覆盖
                    sampler.gate.release()
                }
                val handler = Handler(Looper.getMainLooper())
                // SurfaceView（Gecko 默认后端）不在窗口画面里，直接从它自己的 Surface 拷
                val surface = findSurfaceView(web)
                if (surface != null) {
                    PixelCopy.request(surface, Rect(0, skip, web.width, skip + strip), bitmap, done, handler)
                } else {
                    PixelCopy.request(window, Rect(at[0], y, at[0] + web.width, y + strip), bitmap, done, handler)
                }
            }.onFailure {
                sampler.failed(it.javaClass.simpleName)
                sampler.gate.release()
            }
        }

        // 应用退到后台时暂停，回到前台重新取样
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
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
    }

    DisposableEffect(web, linked, top) {
        val listener = ViewTreeObserver.OnPreDrawListener {
            applyLink(tab, web, linked, top)
            true
        }
        web.viewTreeObserver.addOnPreDrawListener(listener)
        // Compose 可能在预绘制之后（绘制阶段）才把网页重排到屏幕顶：只靠预绘制会有一帧没平移、网页压住状态栏。
        // 重排时立即补上平移
        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyShift(tab, web, top) }
        web.addOnLayoutChangeListener(layoutListener)
        onDispose {
            web.removeOnLayoutChangeListener(layoutListener)
            if (web.viewTreeObserver.isAlive) web.viewTreeObserver.removeOnPreDrawListener(listener)
            web.translationY = 0f
            if (tab.isGecko) tab.geckoApplyImmersive(0, 0) else fitBottom(web, 0)
            tab.statusLinkEngaged = false
            tab.statusLinkCovered = false
            tab.statusCollapse = 0f
        }
    }

    if (linked && top > 0) {
        // 填充条的下边缘始终贴着网页顶边，一起上移
        val height = Modifier.fillMaxWidth().height(with(density) { top.toDp() })
            .graphicsLayer { translationY = -tab.statusCollapse }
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

/** 每帧绘制前：决定是否进入铺满模式，并让网页位置跟随收起量 */
private fun applyLink(tab: BrowserTab, web: View, linked: Boolean, top: Int) {
    val scroll = scrollOf(tab, web).coerceAtLeast(0)
    val allowed = linked && top > 0 && !tab.statusKeepLatched
    tab.statusLinkTop = top
    if (!allowed) {
        tab.statusLinkEngaged = false
    } else if (!tab.statusLinkEngaged && (scroll == 0 || scroll >= top)) {
        tab.statusLinkEngaged = true
        tab.statusCollapse = if (scroll == 0) 0f else top.toFloat()
    }
    if (!tab.statusLinkEngaged) {
        tab.statusCollapse = 0f
        tab.statusExpanding = false
    } else if (scroll > 0) {
        // 锚点跳转、脚本滚动等没经过手势：网页已滚开，直接视为收起
        tab.statusCollapse = top.toFloat()
        tab.statusExpanding = false
    } else if (!tab.statusTouching && (tab.statusLastScroll > 0 || tab.loading) && tab.statusCollapse > 0f) {
        // 惯性滑回顶部或换页：没有手指在拉，补一段展开动画
        tab.statusExpanding = true
    }
    tab.statusLastScroll = scroll
    if (tab.statusExpanding) {
        tab.statusCollapse = (tab.statusCollapse - top / 8f).coerceAtLeast(0f)
        if (tab.statusCollapse == 0f) tab.statusExpanding = false
    }
    val shift = applyShift(tab, web, top)
    val covered = tab.statusLinkEngaged && tab.statusCollapse >= top
    if (tab.statusLinkCovered != covered) tab.statusLinkCovered = covered
    // 有固定底栏的页面：底边收回与下移相同的距离，底栏始终贴在原位；只改底边，正文位置不受影响
    // Gecko 改 View 边界会重建视口，固定底栏改用动态工具栏裁剪让位（见 applyShift）
    if (!tab.isGecko) fitBottom(web, if (tab.pageHasBottomBar) shift.roundToInt() else 0)
}

/** 按网页当前的布局位置设置平移量；只改位置、不推进动画，可在一帧内重复调用 */
private fun applyShift(tab: BrowserTab, web: View, top: Int): Float {
    var shift = 0f
    if (tab.statusLinkEngaged) {
        val at = IntArray(2)
        web.getLocationInWindow(at)
        // 布局还没铺到屏幕顶时不平移，避免叠加出两倍下移
        if (at[1] - web.translationY < top / 2f) shift = top - tab.statusCollapse
    }
    if (web.translationY != shift) web.translationY = shift
    // 只在智能取色接管时下发，免得覆盖「原生沉浸」的参数；网页停在状态栏下面时不声明可收起高度
    if (tab.isGecko && tab.statusLinkOwnsLatch) {
        tab.geckoApplyImmersive(if (tab.statusLinkEngaged) top else 0, shift.roundToInt())
    }
    return shift
}

private fun contentOf(tab: BrowserTab): View? = if (tab.isGecko) tab.gecko?.hostView else tab.webViewOrNull

private fun scrollOf(tab: BrowserTab, view: View): Int = (view as? WebView)?.scrollY ?: tab.scrollOffsetY

private fun findSurfaceView(v: View): SurfaceView? {
    if (v is SurfaceView) return v
    if (v is ViewGroup && v !is WebView) {
        for (i in 0 until v.childCount) findSurfaceView(v.getChildAt(i))?.let { return it }
    }
    return null
}

private fun fitBottom(web: View, inset: Int) {
    val parent = web.parent as? View ?: return
    val bottom = parent.height - inset
    if (bottom > web.top && web.bottom != bottom) web.bottom = bottom
}

internal tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
