/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

/** 状态栏取样的调度：同一时刻只有一个请求，期间的触发合并成一次；作废后旧请求的结果丢弃。只在主线程使用。 */
internal class SampleGate {
    private var generation = 0
    private var inFlight = false
    private var pending: (() -> Unit)? = null

    /** 可以发请求时返回本次的代次；已有请求在途时记下 [retry] 并返回 null */
    fun acquire(retry: () -> Unit): Int? {
        if (inFlight) {
            pending = retry
            return null
        }
        inFlight = true
        return generation
    }

    fun isCurrent(token: Int) = token == generation

    /** 请求结束（成功、失败或没发出去都要调用），补跑合并下来的那一次 */
    fun release() {
        inFlight = false
        val next = pending
        pending = null
        next?.invoke()
    }

    fun invalidate() {
        generation++
        pending = null
    }
}
