/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

/** 固定顶栏锁的状态转换。[BrowserTab] 的三个相关标志只能经由这里改变。探测没有结论时不发事件（保持原状）。 */
internal object TopBarLatch {
    data class State(
        /** 状态栏保持留白（页面固定顶栏在，或沿用上一页） */
        val latched: Boolean = false,
        /** 本页加载完成后的探测已有结论 */
        val checked: Boolean = false,
        /** 智能取色实测过当前没有固定顶栏 */
        val cleared: Boolean = false,
    )

    sealed interface Event {
        /** 换页；[keepLatch] 为 true 时沿用上一页的锁，等探测结果 */
        data class NewPage(val keepLatch: Boolean) : Event
        /** 探测到固定顶栏 */
        data object BarFound : Event
        /** 加载完成后第 [attempt] 轮（从 0 起）检测 */
        data class CheckRound(val hasBar: Boolean, val attempt: Int) : Event
        /** 顶栏消失超过延迟且复测确认 */
        data object BarGone : Event
        /** 智能取色开始新一轮探测 */
        data object LinkProbeStarted : Event
        /** 智能取色连续探测都没有顶栏；[hasBar] 是页面脚本当前的回报 */
        data class LinkCleared(val hasBar: Boolean) : Event
    }

    fun next(state: State, event: Event): State = when (event) {
        is Event.NewPage -> state.copy(latched = event.keepLatch && state.latched, checked = false)
        Event.BarFound -> state.copy(latched = true)
        is Event.CheckRound -> {
            val latched = state.latched || event.hasBar
            state.copy(latched = latched, checked = state.checked || latched || event.attempt >= 1)
        }
        Event.BarGone -> state.copy(latched = false)
        Event.LinkProbeStarted -> state.copy(cleared = false)
        is Event.LinkCleared -> state.copy(latched = state.latched && event.hasBar, cleared = true)
    }
}
