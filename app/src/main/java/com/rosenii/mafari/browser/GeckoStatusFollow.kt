/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/** Gecko「原生沉浸」：状态栏收起量跟着手指走，松手吸附到全收或全显。只在主线程使用 */
internal class GeckoStatusFollow {
    /** 当前收起量（像素） */
    var collapsePx by mutableFloatStateOf(0f)
        private set
    /** 最大可收起高度，0 = 未启用 */
    var maxPx = 0
    private var touching = false
    private var animator: android.animation.ValueAnimator? = null

    fun touchStart() {
        animator?.cancel()
        touching = true
    }

    /** [dy] > 0 表示手指上滑；页面已滚不动时不再收起 */
    fun drag(dy: Float, canScrollDown: Boolean) {
        if (maxPx <= 0 || (dy > 0f && !canScrollDown)) return
        collapsePx = (collapsePx + dy).coerceIn(0f, maxPx.toFloat())
    }

    fun touchEnd() {
        touching = false
        animateTo(if (collapsePx > maxPx / 2f) maxPx.toFloat() else 0f)
    }

    /** 惯性滑动回到页面顶部时放回状态栏 */
    fun onScroll(scrollY: Int) {
        if (!touching && scrollY <= 0 && collapsePx > 0f && animator?.isRunning != true) animateTo(0f)
    }

    fun reset() {
        animator?.cancel()
        collapsePx = 0f
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        if (collapsePx == target) return
        animator = android.animation.ValueAnimator.ofFloat(collapsePx, target).apply {
            duration = 180
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { collapsePx = it.animatedValue as Float }
            start()
        }
    }
}
