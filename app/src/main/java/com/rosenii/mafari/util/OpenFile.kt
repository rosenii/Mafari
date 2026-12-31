/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.rosenii.mafari.i18n.tr

internal const val APK_MIME = "application/vnd.android.package-archive"

/** 安装包按扩展名认定类型（服务器常给 octet-stream / zip），其余沿用服务器类型 */
internal fun isApk(name: String, mime: String?): Boolean =
    name.endsWith(".apk", ignoreCase = true) || mime?.substringBefore(';')?.trim().equals(APK_MIME, true)

/**
 * 打开下载好的文件的 Intent：统一直接 ACTION_VIEW（系统「打开方式」/ 默认应用），类型缺失时按扩展名推断。
 * 安装包没有任何应用可打开时，退回系统选择器（createChooser）。
 */
internal fun openFileIntent(context: Context, uri: Uri, name: String?, mime: String?): Intent {
    val fileName = name?.takeIf { '.' in it } ?: runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull().orEmpty()
    val apk = isApk(fileName, mime)
    val type = if (apk) {
        APK_MIME
    } else {
        mime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
            ?: "*/*"
    }
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, type)
        clipData = ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    // 清单里的 <queries> 声明了安装包的 VIEW，否则 Android 11+ 的包可见性会让这里查不到处理应用
    val noHandler = apk && view.resolveActivity(context.packageManager) == null
    val intent = if (noHandler) Intent.createChooser(view, tr("打开方式")) else view
    return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
