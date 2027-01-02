/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

/** 轻应用与浏览器「原生沉浸」共用的滚动判定：下滚收起状态栏留白，上滚或回顶恢复 */
internal class NativeImmersiveScroll(
    private val clock: () -> Long = { android.os.SystemClock.uptimeMillis() },
) {
    private var lastY = 0
    private var lastShow = 0
    private var down = 0
    private var up = 0
    private var settleUntil = 0L

    /** 传入新的滚动偏移和当前收起状态，返回新的收起状态 */
    fun onScroll(scrollY: Int, collapsed: Boolean): Boolean {
        val offset = scrollY.coerceAtLeast(0)
        val dy = offset - lastY
        lastY = offset
        val now = clock()
        var next = collapsed
        when {
            // 留白动画 / 视口重排期间只重置累计
            now < settleUntil -> { lastShow = offset; down = 0; up = 0 }
            offset <= 12 -> { next = false; lastShow = offset; down = 0; up = 0 }
            dy > 0 -> {
                up = 0
                down += dy
                if (down >= 100 && offset - lastShow >= 96) { next = true; down = 0 }
            }
            dy < 0 -> {
                down = 0
                up -= dy
                if (collapsed && up >= 120) { next = false; lastShow = offset; up = 0 }
                else if (!collapsed) lastShow = offset
            }
        }
        if (next != collapsed) hold()
        return next
    }

    /** 留白开始变化（含滚动以外的原因，如换页放回）：这段时间内忽略滚动判定 */
    fun hold() {
        settleUntil = clock() + 360
    }

    fun reset() {
        lastY = 0
        lastShow = 0
        down = 0
        up = 0
        settleUntil = 0L
    }
}
