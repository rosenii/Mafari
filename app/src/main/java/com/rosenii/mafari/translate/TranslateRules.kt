/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.translate

/** 自动翻译的判定规则（纯 JVM）。优先级：总开关 > 一律不翻译 > 始终翻译（网页） > 一律翻译（语言）。 */
object TranslateRules {
    fun hostBlocked(host: String, never: Set<String>): Boolean =
        never.any { host.equals(it, true) || host.endsWith(".$it", true) }

    fun shouldAuto(
        auto: Boolean,
        host: String,
        pageAlways: Boolean,
        lang: String,
        target: String,
        alwaysLangs: Set<String>,
        neverLangs: Set<String>,
        neverHosts: Set<String>,
    ): Boolean {
        if (!auto || hostBlocked(host, neverHosts)) return false
        if (lang.isNotEmpty() && lang in neverLangs) return false
        if (pageAlways) return true
        return lang.isNotEmpty() && lang != target && lang in alwaysLangs
    }
}
