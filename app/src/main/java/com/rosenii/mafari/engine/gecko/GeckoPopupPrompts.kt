/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.engine.gecko

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import com.rosenii.mafari.ext.ExtPageFileChooser
import com.rosenii.mafari.util.Diag
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import java.io.File

/**
 * 拓展弹出页的 `<input type="file">`（floccus 的「导入配置」等）：弹出页没有标签页，
 * 和 WebView 版一样走 [ExtPageFileChooser]；不接的话点按没有任何反应。
 */
internal class GeckoPopupPrompts(private val context: Context) : PromptDelegate {

    override fun onFilePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.FilePrompt,
    ): GeckoResult<PromptDelegate.PromptResponse>? {
        val result = GeckoResult<PromptDelegate.PromptResponse>()
        if (prompt.type == PromptDelegate.FilePrompt.Type.FOLDER) {
            result.complete(prompt.dismiss())
            return result
        }
        val multiple = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE
        val accepts = prompt.mimeTypes?.filter { it.isNotBlank() }?.toTypedArray() ?: emptyArray()
        val params = object : WebChromeClient.FileChooserParams() {
            override fun getMode(): Int = if (multiple) MODE_OPEN_MULTIPLE else MODE_OPEN
            override fun getAcceptTypes(): Array<String> = accepts
            override fun isCaptureEnabled(): Boolean = false
            override fun getTitle(): CharSequence? = prompt.title
            override fun getFilenameHint(): String? = null
            override fun createIntent(): Intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
        }
        fun confirm(list: List<Uri>): PromptDelegate.PromptResponse? = runCatching {
            if (multiple && list.size > 1) prompt.confirm(context, list.toTypedArray())
            else prompt.confirm(context, list[0])
        }.onFailure { Diag.log("ext popup file confirm failed: $it") }.getOrNull()

        val callback = ValueCallback<Array<Uri>> { uris ->
            val response = if (uris.isNullOrEmpty()) null else {
                // 部分机型的选择器 Uri Gecko 读不了：拷进缓存再交一次（导入的配置文件很小）
                confirm(uris.toList()) ?: confirm(uris.mapIndexedNotNull(::stage).ifEmpty { uris.toList() })
            }
            runCatching { result.complete(response ?: prompt.dismiss()) }
        }
        if (!ExtPageFileChooser.open(params, callback)) result.complete(prompt.dismiss())
        return result
    }

    private fun stage(index: Int, uri: Uri): Uri? = runCatching {
        val dir = File(context.cacheDir, "gecko_upload/popup$index").apply { mkdirs() }
        val file = File(dir, "upload.json")
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        Uri.fromFile(file)
    }.getOrNull()
}
