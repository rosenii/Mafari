/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.download

import com.rosenii.mafari.i18n.tr

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.core.content.FileProvider

/** 一个可交接下载的第三方下载器 */
data class ExternalApp(val pkg: String, val label: String)

/**
 * 第三方下载器适配：把下载请求通过 ACTION_VIEW 交给 ADM / 1DM / FDM 等外部应用。
 *
 * 目标值 [target]：
 *  - ""         使用内置下载器（默认）
 *  - [SYSTEM]   交给系统下载器（DownloadManager），保存到 Download/mafari
 *  - [CHOOSER]  每次弹出系统选择器
 *  - 包名       固定交给该应用
 *
 * 交接失败（应用被卸载、没有处理该链接的组件等）时返回 false，调用方回退到内置下载器。
 */
object ExternalDownloader {

    const val CHOOSER = "chooser"
    const val SYSTEM = "system"

    @Volatile
    var target: String = ""

    /**
     * 已知的下载器：排在列表前面；固定使用某个应用时，只有它们会收到 Cookie。
     * 其他下载器靠 [installed] 自动发现。
     */
    private val KNOWN = listOf(
        ExternalApp("com.dv.adm.pay", "ADM Pro"),
        ExternalApp("com.dv.adm", "ADM"),
        ExternalApp("idm.internet.download.manager.plus", "1DM+"),
        ExternalApp("idm.internet.download.manager", "1DM"),
        ExternalApp("org.freedownloadmanager.fdm", "Free Download Manager"),
        ExternalApp("com.gopeed", "Gopeed"),
        ExternalApp("com.gopeed.gopeed", "Gopeed"),
        ExternalApp("com.abdownloadmanager", "AB Download Manager"),
        ExternalApp("com.fluxdown.app", "FluxDown"),
        ExternalApp("dev.fluxdown.mobile", "FluxDown Mobile"),
        ExternalApp("com.xychr.ghostdownloader", "Ghost Downloader"),
        ExternalApp("com.misterdownloadmanager.android", "Mister Download Manager"),
        ExternalApp("com.tachibana.downloader", "Download Navi"),
        ExternalApp("com.xunlei.downloadprovider", tr("迅雷")),
    )

    /** 自动发现时查询的链接类型（Manifest 的 <queries> 要同步） */
    private val PROBE_TYPES = listOf(
        "application/octet-stream",
        "application/zip",
        "application/vnd.android.package-archive",
        "application/x-bittorrent",
    )

    /** 自动发现到的应用名，供 [labelOf] 使用 */
    private val discoveredLabels = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * 设备上可选的下载器：已知的在前，其后是能接收下载类型链接的其他应用。
     * 只在本机查询，结果不保存、不上传。
     */
    fun installed(context: Context): List<ExternalApp> {
        val pm = context.packageManager
        val known = KNOWN.filter { isInstalled(pm, it.pkg) }
        val skip = known.mapTo(mutableSetOf(context.packageName)) { it.pkg }
        val others = PROBE_TYPES.flatMap { type ->
            val probe = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("https://example.com/file"), type)
            @Suppress("DEPRECATION")
            runCatching { pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
        }
            .filter { it.activityInfo.packageName !in skip }
            .distinctBy { it.activityInfo.packageName }
            .map { ExternalApp(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
        others.forEach { discoveredLabels[it.pkg] = it.label }
        return (known + others).also { lastInstalled = it }
    }

    /** 上一次 [installed] 的结果；还没查过为 null。页面先用它出首帧，再在后台刷新。 */
    @Volatile
    var lastInstalled: List<ExternalApp>? = null
        private set

    @Suppress("DEPRECATION")
    private fun isInstalled(pm: PackageManager, pkg: String): Boolean =
        runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess

    /** 目标显示名，用于提示 */
    fun labelOf(value: String): String = when (value) {
        "" -> tr("内置下载器")
        SYSTEM -> tr("系统下载器")
        CHOOSER -> tr("下载器")
        else -> KNOWN.firstOrNull { it.pkg == value }?.label ?: discoveredLabels[value] ?: value
    }

    /** 是否配置了外部下载器，且（固定包名时）仍然安装着 */
    fun active(context: Context): Boolean = when (val t = target) {
        "" -> false
        SYSTEM, CHOOSER -> true
        else -> isInstalled(context.packageManager, t)
    }

    /**
     * 把下载交给外部应用。只处理 http/https；成功拉起返回 true。必须在主线程调用。
     * [cookie] 由调用方在后台线程取好（Gecko 的 Cookie 只能异步拿）。
     * 请求头走 Browser.EXTRA_HEADERS（多数下载器都读这个），文件名走常见的 title / filename extra。
     */
    fun hand(
        context: Context,
        url: String,
        userAgent: String?,
        fileName: String,
        mimeType: String?,
        referer: String?,
        cookie: String?,
    ): Boolean {
        if (!active(context)) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return false

        if (target == SYSTEM) return handToSystem(context, uri, userAgent, fileName, mimeType, referer, cookie)

        val headers = Bundle().apply {
            if (!userAgent.isNullOrBlank()) putString("User-Agent", userAgent)
            if (!referer.isNullOrBlank() && referer.startsWith("http", ignoreCase = true)) putString("Referer", referer)
            // Cookie 是登录凭据：只交给已知下载器，或「每次询问」时用户当场选中的应用；固定使用的自动发现应用不带
            if (!cookie.isNullOrBlank() && (target == CHOOSER || KNOWN.any { it.pkg == target })) putString("Cookie", cookie)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            if (mimeType.isNullOrBlank() || mimeType == "application/octet-stream") data = uri
            else setDataAndType(uri, mimeType)
            putExtra("com.android.browser.headers", headers)
            putExtra("android.intent.extra.TITLE", fileName)
            putExtra("com.android.extra.filename", fileName)
            if (!userAgent.isNullOrBlank()) putExtra("user_agent", userAgent)
            if (!referer.isNullOrBlank()) putExtra("referer", referer)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val t = target
        return try {
            if (t == CHOOSER) {
                context.startActivity(
                    Intent.createChooser(intent, tr("选择下载器")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else {
                intent.setPackage(t)
                // 有的下载器只声明了通用二进制类型：具体类型匹配不到时换 octet-stream 再试一次
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(intent.setDataAndType(uri, "application/octet-stream"))
                }
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** 交给系统 DownloadManager：通知栏显示进度，文件保存到 Download/mafari；任何异常都返回 false（调用方回退内置）。 */
    /**
     * 页面内 blob / 缓存文件交给外部下载器：content:// + 临时读权限。
     * 系统下载器读不到应用私有 provider，返回 false 让调用方回退内置下载。
     */
    fun handLocal(context: Context, file: java.io.File, fileName: String, mimeType: String?): Boolean {
        if (!active(context)) return false
        if (!file.isFile || file.length() <= 0) return false
        val uri = runCatching {
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        }.getOrNull() ?: return false
        val mime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        if (target == SYSTEM) {
            return runCatching {
                // 系统下载器以 Downloads provider 身份读文件：显式授权一次
                context.grantUriPermission("com.android.providers.downloads", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val safe = fileName.replace('/', '_').replace('\\', '_').ifBlank { "download" }
                val req = DownloadManager.Request(uri)
                    .setTitle(safe)
                    .setMimeType(mime)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "mafari/$safe")
                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                true
            }.getOrDefault(false)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_TITLE, fileName)
            putExtra("android.intent.extra.TITLE", fileName)
            putExtra("com.android.extra.filename", fileName)
        }
        val t = target
        return try {
            if (t == CHOOSER) {
                context.startActivity(Intent.createChooser(intent, tr("选择下载器")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                intent.setPackage(t)
                context.startActivity(intent)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun handToSystem(
        context: Context,
        uri: Uri,
        userAgent: String?,
        fileName: String,
        mimeType: String?,
        referer: String?,
        cookie: String?,
    ): Boolean = runCatching {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val safeName = fileName.replace('/', '_').replace('\\', '_').ifBlank { "download" }
        val request = DownloadManager.Request(uri)
            .setTitle(safeName)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "mafari/$safeName")
        if (!mimeType.isNullOrBlank() && mimeType != "application/octet-stream") request.setMimeType(mimeType)
        if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
        if (!referer.isNullOrBlank() && referer.startsWith("http", ignoreCase = true)) request.addRequestHeader("Referer", referer)
        if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)
        dm.enqueue(request)
        true
    }.getOrDefault(false)
}
