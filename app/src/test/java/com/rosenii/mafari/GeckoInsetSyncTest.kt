package com.rosenii.mafari

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Gecko 拓展里的沉浸脚本是 WebView 那两份包了一层函数，内容必须一致 */
class GeckoInsetSyncTest {
    private fun check(asset: String, copy: String, fn: String) {
        val core = File("src/main/assets/$asset").readText(Charsets.UTF_8).trimEnd('\n')
        assertEquals(
            "window.$fn = function (__MAFARI_DP__) {\n$core\n};\n",
            File("src/gecko/assets/mafari-reader-ext/$copy").readText(Charsets.UTF_8),
        )
    }

    @Test fun adaptiveCopyInSync() = check("mafari_safe_top.js", "safe-top.js", "__mafariTopAdaptive")

    @Test fun forcedCopyInSync() = check("mafari_forced_top.js", "forced-top.js", "__mafariTopForced")
}
