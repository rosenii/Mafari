/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.engine.gecko.GeckoExtItem
import com.rosenii.mafari.engine.gecko.GeckoExtensionStore
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.net.InstallFailureHint
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Gecko 内核没有内置去广告：引导安装 uBlock Origin */
object GeckoAdBlock {
    private const val UBO_ID = "uBlock0@raymondhill.net"
    private const val UBO_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

    /** 放在对象里：离开设置页后安装继续进行，回来仍显示「安装中」 */
    var installing by mutableStateOf(false); private set
    private val scope = MainScope()

    fun find(): GeckoExtItem? = GeckoExtensionStore.items.firstOrNull { it.id == UBO_ID }

    fun install(context: Context) {
        if (installing) return
        installing = true
        val app = context.applicationContext
        scope.launch {
            try {
                GeckoExtensionStore.install(app, UBO_URL)
                    .onSuccess { Toast.makeText(app, tr("已添加 {0}", "uBlock Origin"), Toast.LENGTH_SHORT).show() }
                    .onFailure {
                        if (it.message != tr("已取消安装")) {
                            val msg = InstallFailureHint.message(UBO_URL, it.message ?: tr("安装失败"))
                            Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                runCatching { GeckoExtensionStore.refresh(app) }
            } finally {
                installing = false
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun GeckoAdBlockSheetContent(context: Context, onOpenExtensions: () -> Unit) {
    val ubo = GeckoAdBlock.find()
    Column(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
        Text(
            text = when {
                ubo == null -> tr("Gecko 内核不使用内置去广告。安装开源扩展 uBlock Origin 即可拦截广告，订阅和自定义规则在扩展里设置。")
                ubo.enabled -> tr("uBlock Origin 已启用。订阅和自定义规则请在扩展里设置。")
                else -> tr("uBlock Origin 已安装但未启用，请到拓展页开启。")
            },
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        TextButton(
            text = when {
                ubo != null -> tr("打开拓展页")
                GeckoAdBlock.installing -> tr("安装中…")
                else -> tr("安装 uBlock Origin")
            },
            enabled = ubo != null || !GeckoAdBlock.installing,
            onClick = { if (ubo != null) onOpenExtensions() else GeckoAdBlock.install(context) },
            colors = ButtonDefaults.textButtonColorsPrimary(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
