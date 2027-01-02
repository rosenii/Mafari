/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari

import com.rosenii.mafari.translate.TranslateRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslateRulesTest {
    private fun run(lang: String, auto: Boolean = true, page: Boolean = false, never: Set<String> = emptySet()) =
        TranslateRules.shouldAuto(auto, "a.example.com", page, lang, "zh-CN", setOf("en"), setOf("ja"), never)

    @Test fun rules() {
        assertTrue(run("en"))
        assertTrue(run("", page = true))
        assertFalse(run(""))
        assertFalse(run("ja", page = true))
        assertFalse(run("en", auto = false))
        assertFalse(run("en", page = true, never = setOf("example.com")))
    }
}
