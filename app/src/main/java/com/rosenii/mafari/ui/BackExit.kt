/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import com.rosenii.mafari.browser.BrowserState
import com.rosenii.mafari.browser.CookieControl
import com.rosenii.mafari.data.AppDatabase
import com.rosenii.mafari.data.FavoritesStore
import com.rosenii.mafari.engine.EngineSupport
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.script.ExtensionStore

/** 返回手势退出应用的二次确认：第一次提示，[WINDOW_MS] 内再返回一次才彻底退出。 */
internal object BackExit {

    private const val WINDOW_MS = 2_000L
    private var armedAt = 0L
    private var toast: Toast? = null

    fun request(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (armedAt == 0L || now - armedAt > WINDOW_MS) {
            armedAt = now
            toast = Toast.makeText(context, tr("再返回一次退出应用"), Toast.LENGTH_SHORT).also { it.show() }
            return
        }
        armedAt = 0L
        toast?.cancel()
        quit(context)
    }

    private fun quit(context: Context) {
        val app = context.applicationContext
        // 结束进程后走不到 onStop：先把该落盘的都提交掉
        FavoritesStore.flushCurrent()
        ExtensionStore.flushCurrent()
        BrowserState.flushCurrent()
        CookieControl.flush(app)
        if (EngineSupport.SYNC_BUNDLED) listOf("fxaAppState", "mafari_fxa_sync").forEach { name ->
            runCatching { app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().commit() }
        }
        var c: Context? = context
        while (c is android.content.ContextWrapper && c !is Activity) c = c.baseContext
        (c as? Activity)?.finishAffinity()
        // 写库是单线程按序执行的：排在最后结束进程，前面的写入一定已经完成
        AppDatabase.io.execute { android.os.Process.killProcess(android.os.Process.myPid()) }
    }
}
