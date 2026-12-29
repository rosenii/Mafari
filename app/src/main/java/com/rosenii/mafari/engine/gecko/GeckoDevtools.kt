/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.engine.gecko

import com.rosenii.mafari.util.Diag
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension

/** Gecko 版网页调试面板：开关打开时安装内置扩展，关闭时卸载；页面刷新后生效 */
object GeckoDevtools {
    private const val EXT_URI = "resource://android/assets/mafari-devtools-ext/"
    private const val EXT_ID = "devtools@mafari.dev"

    /** [onApplied]：扩展装好 / 卸掉后回调（主线程） */
    fun sync(runtime: GeckoRuntime, onApplied: () -> Unit = {}) {
        val controller = runtime.webExtensionController
        if (GeckoDebug.devtools) {
            controller.ensureBuiltIn(EXT_URI, EXT_ID).then(
                { _: WebExtension? ->
                    onApplied()
                    GeckoResult<Void>()
                },
                { t: Throwable ->
                    Diag.log("devtools: ensureBuiltIn failed: $t")
                    GeckoResult<Void>()
                },
            )
        } else {
            controller.list().accept(
                { list ->
                    val ext = list?.firstOrNull { it.id == EXT_ID }
                    if (ext != null) controller.uninstall(ext).accept { onApplied() } else onApplied()
                },
                { t -> Diag.log("devtools: list failed: $t") },
            )
        }
    }
}
