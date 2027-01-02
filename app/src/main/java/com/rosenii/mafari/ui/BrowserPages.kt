/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import com.rosenii.mafari.data.BLUR_OFF
import android.os.Build
import com.rosenii.mafari.books.ui.BookshelfScreen
import com.rosenii.mafari.books.ui.ReaderScreen


import com.rosenii.mafari.browser.AppRoute
import com.rosenii.mafari.browser.BrowserState
import com.rosenii.mafari.browser.BrowserTab
import com.rosenii.mafari.data.AppSettings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.rosenii.mafari.appContainer

import com.rosenii.mafari.download.DownloadsScreen
import com.rosenii.mafari.data.FavoritesStore
import com.rosenii.mafari.data.HistoryStore
import com.rosenii.mafari.script.ExtensionStore

/** 浏览页的二级页面（设置 / 关于 / 下载 / 扩展 / 书签历史等）需要的共享依赖。 */
internal class BrowserNav(
    val settings: AppSettings,
    val state: BrowserState,
    val favorites: FavoritesStore,
    val history: HistoryStore,
    val extensions: ExtensionStore,
    val pushPage: (AppRoute) -> Unit,
    val popPage: () -> Unit,
    val popToBrowser: () -> Unit,
    /** 返回栈里是否有设置页 */
    val isUnderSettings: () -> Boolean,
    /** 一路弹回设置页 */
    val popToSettings: () -> Unit,
    val openInBrowser: (String) -> Unit,
    /** 设置 → 关于 → 使用指南：回到浏览主界面并从第一步重放引导 */
    val onOpenGuide: () -> Unit,
) {
    val tab: BrowserTab get() = state.activeTab
}

@Composable
internal fun BrowserNav.SubPage(route: AppRoute) {
    // 只有从设置进入的二级页面带侧栏。进页面时记一次：退场动画期间返回栈变了也不跳版
    val fromSettings = remember { route != AppRoute.Settings && route !is AppRoute.Reader && isUnderSettings() }
    val host = LocalSettingsRailHost.current
    val sub = if (fromSettings && host != null) {
        SubPageRail(host, settings.blurEnabled) { index ->
            host.tab.intValue = index
            popToSettings()
        }
    } else {
        null
    }
    // 记下本页根布局：卡片底图按「相对本页」的位置取样，不受页面转场平移影响
    val cardPage = remember { CardPage() }
    CompositionLocalProvider(LocalSubPageRail provides sub, LocalCardPage provides cardPage) {
        Box(Modifier.fillMaxSize().onPlaced { cardPage.coordinates = it }) { SubPageContent(route) }
    }
}

@Composable
private fun BrowserNav.SubPageContent(route: AppRoute) {
    when (route) {
        AppRoute.Settings -> {
            val appCtx = LocalContext.current.applicationContext
            SettingsScreen(
                settings = settings,
                onBack = { popPage() },
                onApplyUserAgent = { state.applyUserAgent(it) },
                onOpenDownloads = { pushPage(AppRoute.Downloads) },
                onOpenBookshelf = { pushPage(AppRoute.Bookshelf) },
                onOpenScripts = { pushPage(AppRoute.Extensions) },
                // 「拓展」页：按默认内核进对应的管理页（两个内核共用同一套界面）
                onOpenExtensions = { pushPage(if (settings.geckoMode) AppRoute.GeckoExtensions else AppRoute.WebViewExtensions) },
                onOpenGeckoProtection = { pushPage(AppRoute.GeckoProtectionPage) },
                onOpenGeckoDebug = { pushPage(AppRoute.GeckoDebugPage) },
                onOpenWebViewDebug = { pushPage(AppRoute.WebViewDebugPage) },
                onOpenWebTools = { pushPage(AppRoute.WebToolsPage) },
                onOpenAdBlock = { pushPage(AppRoute.AdBlockPage) },
                onOpenMediaSniff = { pushPage(AppRoute.MediaSniffPage) },
                onOpenCookies = { pushPage(AppRoute.CookiePage) },
                onOpenPasswords = { pushPage(AppRoute.PasswordPage) },
                onOpenPrivacyEnhance = { pushPage(AppRoute.PrivacyEnhancePage) },
                onOpenBookmarks = { pushPage(AppRoute.Library(0)) },
                onOpenBackup = { pushPage(AppRoute.BackupPage) },
                onOpenFxa = { pushPage(AppRoute.FxaPage) },
                onOpenTheme = { pushPage(AppRoute.ThemePage) },
                onOpenAutoClean = { pushPage(AppRoute.AutoCleanPage) },
                onOpenAbout = { pushPage(AppRoute.About) },
                onOpenGuide = onOpenGuide,
                onPageEnhancementsChange = {
                    extensions.setAllEnabled(it)
                    // 拓展 / 去广告随总开关启停（不改每个拓展自己的启用状态）；已打开标签的拓展注入同步撤销 / 重装
                    com.rosenii.mafari.StartupCoordinator.onPageEnhancementsChanged(appCtx, it)
                    state.tabs.forEach { t -> t.applyWebExtensions() }
                },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.About -> {
            AboutScreen(
                onBack = { popPage() },
                onOpenUrl = { openInBrowser(it) },
                blurEnabled = settings.blurEnabled,
                updateChannel = settings.updateChannel,
                onUpdateChannelChange = { settings.updateUpdateChannel(it) },
                onOpenPrivacyPolicy = { pushPage(AppRoute.PrivacyPolicyPage) },
            )
        }
        AppRoute.PrivacyPolicyPage -> {
            PrivacyPolicyScreen(
                onBack = { popPage() },
                onOpenUrl = { openInBrowser(it) },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.Downloads -> {
            DownloadsScreen(
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
                multiThread = settings.downloadMultiThread,
                onMultiThreadChange = { settings.updateDownloadMultiThread(it) },
                blobConfirmFirst = settings.downloadBlobConfirmFirst,
                onBlobConfirmFirstChange = { settings.updateDownloadBlobConfirmFirst(it) },
                threads = settings.downloadThreads,
                onThreadsChange = { settings.updateDownloadThreads(it) },
                multiThreadMinMb = settings.downloadMultiThreadMinMb,
                onMultiThreadMinMbChange = { settings.updateDownloadMultiThreadMinMb(it) },
                downloadDirUri = settings.downloadDirUri,
                onDownloadDirChange = { settings.updateDownloadDir(it) },
                externalDownloader = settings.externalDownloader,
                onExternalDownloaderChange = { settings.updateExternalDownloader(it) },
                deleteLocal = settings.downloadDeleteLocal,
                onDeleteLocalChange = { settings.updateDownloadDeleteLocal(it) },
            )
        }
        AppRoute.Bookshelf -> {
            BookshelfScreen(
                settings = settings,
                onBack = { popPage() },
                onOpenBook = { pushPage(AppRoute.Reader(it)) },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.PlayerGesturePage -> {
            PlayerGestureScreen(settings = settings, onBack = { popPage() }, blurEnabled = settings.blurEnabled)
        }
        AppRoute.MediaSniffPage -> {
            MediaSniffScreen(
                settings = settings,
                onBack = { popPage() },
                onOpenGestures = { pushPage(AppRoute.PlayerGesturePage) },
                // 总开关：一键启停 M3U8 媒体下载器脚本；其余（嗅探、自动画中画、自动悬浮播放、宿主能力）由 MediaFeatures 即时生效
                onMasterChange = { on -> extensions.setMediaScriptsEnabled(on) },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.WebToolsPage -> {
            WebToolsScreen(
                settings = settings,
                state = state,
                onBack = { popPage() },
                onOpenTranslate = { pushPage(AppRoute.WebTranslatePage) },
                onOpenReading = { pushPage(AppRoute.ReadAloudPage) },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.WebTranslatePage -> {
            WebTranslateScreen(settings, currentUrl = tab.url, onBack = { popPage() }, blurEnabled = settings.blurEnabled)
        }
        AppRoute.ReadAloudPage -> {
            ReadAloudScreen(settings, onBack = { popPage() }, blurEnabled = settings.blurEnabled)
        }
        AppRoute.AdBlockPage -> {
            AdBlockScreen(
                settings = settings,
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.CookiePage -> {
            CookieScreen(
                settings = settings,
                currentUrl = tab.url,
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.PasswordPage -> {
            PasswordScreen(
                onBack = { popPage() },
                onOpenFxa = { pushPage(AppRoute.FxaPage) },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.FxaPage -> {
            FxaScreen(
                onBack = { popPage() },
                currentTitle = tab.title,
                currentUrl = tab.url,
                onOpenUrl = { u -> state.newTab(u); popToBrowser() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.BackupPage -> {
            BackupScreen(
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.ThemePage -> {
            ThemeScreen(settings = settings, onBack = { popPage() }, blurEnabled = settings.blurEnabled)
        }
        AppRoute.AutoCleanPage -> {
            AutoCleanScreen(
                settings = settings,
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.PrivacyEnhancePage -> {
            PrivacyEnhanceScreen(
                settings = settings,
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.Extensions -> {
            ExtensionsScreen(
                store = extensions,
                settings = settings,
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.GeckoProtectionPage -> {
            GeckoProtectionScreen(
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.WebViewDebugPage -> {
            WebViewDebugScreen(
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.GeckoDebugPage -> {
            GeckoDebugScreen(
                onBack = { popPage() },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.GeckoExtensions -> {
            GeckoExtensionsScreen(
                settings = settings,
                onBack = { popPage() },
                // 拓展的「选项」页（moz-extension://…）在新标签里打开
                onOpenUrl = { url ->
                    popToBrowser()
                    state.newTab(target = url, incognito = false)
                },
                blurEnabled = settings.blurEnabled,
            )
        }
        AppRoute.WebViewExtensions -> {
            WebViewExtensionsScreen(
                settings = settings,
                onBack = { popPage() },
                // 拓展集合变了：已打开的 WebView 标签重新装配 content script（对下一次页面加载生效）
                onChanged = { state.tabs.forEach { it.applyWebExtensions() } },
                blurEnabled = settings.blurEnabled,
            )
        }
        is AppRoute.Reader -> {
            ReaderScreen(
                bookId = route.bookId,
                onBack = { popPage() },
                settings = settings,
                blurEnabled = settings.blurEnabled,
            )
        }
        is AppRoute.Library -> {
            // Adreno 830 在本页开玻璃会 VK_ERROR_DEVICE_LOST，整页按纯色模式处理
            val noGlass = Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.startsWith("SM8750")
            CompositionLocalProvider(
                LocalBlurMode provides if (noGlass) BLUR_OFF else LocalBlurMode.current,
                LocalCardGlass provides if (noGlass) null else LocalCardGlass.current,
                LocalControlGlass provides if (noGlass) null else LocalControlGlass.current,
            ) {
                LibraryScreen(
                    favorites = favorites,
                    store = history,
                    onBack = { popPage() },
                    onOpen = { url ->
                        popToBrowser()
                        state.openOrReuse(url, tab.incognito, navigateIfDeepLink = true)
                    },
                    initialTab = route.tab,
                    blurEnabled = settings.blurEnabled && !noGlass,
                    initialGroup = route.group,
                )
            }
        }
        else -> Unit
    }
}
