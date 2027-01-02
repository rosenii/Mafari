/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantBackdrop
import com.rosenii.mafari.adblock.AdBlock
import com.rosenii.mafari.browser.BrowserState
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.data.SiteSettings
import com.rosenii.mafari.engine.EngineSupport
import com.rosenii.mafari.engine.gecko.GeckoDebug
import com.rosenii.mafari.engine.gecko.GeckoNetLog
import com.rosenii.mafari.engine.gecko.GeckoSitePerms
import com.rosenii.mafari.engine.webview.WebViewDebug
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.util.hostOf
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.rosenii.mafari.ui.AppCard as Card

/**
 * 设置 → 高级 → 网页相关：网络请求、网站设定、调试工具的集中入口。
 * 这里只是入口，状态与菜单里的「网络请求」「网站设定」和「实验性与调试」页是同一份。
 */
@Composable
internal fun WebToolsScreen(
    settings: AppSettings,
    state: BrowserState,
    onBack: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenReading: () -> Unit,
    blurEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val gecko = settings.geckoMode
    remember {
        AdBlock.init(context)
        SiteSettings.load(context)
        GeckoSitePerms.load(context)
        if (gecko) GeckoDebug.load(context) else WebViewDebug.load(context)
        true
    }
    LaunchedEffect(gecko) { if (gecko) GeckoDebug.load(context) else WebViewDebug.load(context) }

    val tab = state.activeTab
    val currentHost = remember(tab, tab.url) {
        // 无痕标签不保存网站设定（与菜单里的规则一致）
        if (!tab.incognito && (tab.url.startsWith("http://", true) || tab.url.startsWith("https://", true))) hostOf(tab.url) else ""
    }

    val backdrop = rememberLayerBackdrop()
    val liquidBackdrop = rememberKyantBackdrop()
    val glass = rememberGlassActive(blurEnabled)
    val liquid = if (glass) liquidBackdrop else null
    val scrollBehavior = MiuixScrollBehavior()
    val topScrolled = rememberTopBarScrolled(scrollBehavior)

    var showRequests by remember { mutableStateOf(false) }
    var showAddBlock by remember { mutableStateOf(false) }
    var siteHost by remember { mutableStateOf("") }
    var showSite by remember { mutableStateOf(false) }
    var siteDirty by remember { mutableStateOf(false) }
    var showAddSite by remember { mutableStateOf(false) }

    // 和菜单里的「网站设定」一致：立即套用到同一站点的标签，当前标签重新加载一次
    fun applySite(host: String) {
        state.tabs.filter { it.pageHost.equals(host, ignoreCase = true) }.forEach { it.applySiteProfile(host) }
    }
    fun reloadIfCurrent(host: String) {
        val active = state.activeTab
        if (active.url.isNotEmpty() && active.pageHost.equals(host, ignoreCase = true)) active.refresh()
    }
    fun openSite(host: String) {
        siteHost = host
        showSite = true
    }

    CompositionLocalProvider(LocalLiquidBackdrop provides liquid) {
        SubPageScaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                PageGlassTopBar(
                    title = tr("网页相关"),
                    backdrop = backdrop,
                    glass = glass,
                    scrollBehavior = scrollBehavior,
                    onBack = onBack,
                    backButton = {
                        LiquidGlassBackButton(backdrop = liquid, surfaceVisible = topScrolled, onClick = onBack)
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .liquidRecord(liquidBackdrop)
                    .appScrollEndHaptic()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .pageBackground(),
            ) {
                val sites = SiteSettings.all()
                LazyColumn(
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                    ),
                ) {
                    item { SmallTitle(text = tr("翻译与阅读")) }
                    item {
                        ToolsGroup {
                            ArrowPreference(title = tr("网页翻译"), summary = tr("自动翻译、语言与网站名单、翻译源"), onClick = onOpenTranslate)
                            ArrowPreference(title = tr("阅读与朗读"), summary = tr("阅读样式、翻页、背景、朗读引擎与语速"), onClick = onOpenReading)
                        }
                    }

                    item { SmallTitle(text = tr("网络请求")) }
                    item {
                        ToolsGroup {
                            AppSwitchPreference(
                                title = tr("记录和管理网页请求"),
                                summary = tr("统计请求域名，可屏蔽 / 放行；开启后刷新生效"),
                                checked = AdBlock.requestLogEnabled,
                                onCheckedChange = { AdBlock.updateRequestLog(it) },
                            )
                            ArrowPreference(
                                title = tr("查看与管理请求"),
                                summary = tr("已屏蔽 {0} 个 · 已放行 {1} 个域名", AdBlock.userBlocked.size, AdBlock.userAllowed.size),
                                onClick = { showRequests = true },
                            )
                            ArrowPreference(
                                title = tr("添加屏蔽域名"),
                                summary = if (!gecko && (!AdBlock.enabled || !settings.pageEnhancements)) {
                                    tr("去广告已关闭，屏蔽暂不生效")
                                } else {
                                    tr("同时屏蔽其子域名")
                                },
                                onClick = { showAddBlock = true },
                            )
                        }
                    }

                    item { SmallTitle(text = tr("网站设定")) }
                    item {
                        ToolsGroup {
                            if (currentHost.isNotEmpty() && sites.none { it.first.equals(currentHost, ignoreCase = true) }) {
                                ArrowPreference(
                                    title = tr("设置当前网站"),
                                    summary = currentHost,
                                    onClick = { openSite(currentHost) },
                                )
                            }
                            ArrowPreference(
                                title = tr("手动添加网站"),
                                summary = tr("输入域名或网址，单独设定"),
                                onClick = { showAddSite = true },
                            )
                        }
                    }
                    if (sites.isEmpty()) {
                        item { ToolsHint(tr("还没有单独设定的网站。可手动添加，或打开网页后在这里或菜单「网站设定」里添加")) }
                    }
                    items(sites, key = { "site:" + it.first }) { (host, config) ->
                        SiteRow(
                            host = host,
                            enabled = config.enabled,
                            onOpen = { openSite(host) },
                            onToggle = { on ->
                                SiteSettings.update(host) { it.copy(enabled = on) }
                                applySite(host)
                                reloadIfCurrent(host)
                            },
                        )
                    }

                    item { SmallTitle(text = tr("调试工具（DevTools）")) }
                    item {
                        ToolsGroup {
                            AppSwitchPreference(
                                title = tr("网页调试面板"),
                                summary = tr("页面上显示 Eruda 调试按钮（控制台 / 元素 / 网络 / 存储）；需开启 JavaScript，刷新后生效"),
                                checked = if (gecko) GeckoDebug.devtools else WebViewDebug.devtools,
                                onCheckedChange = { if (gecko) GeckoDebug.updateDevtools(it) else WebViewDebug.updateDevtools(it) },
                            )
                            AppSwitchPreference(
                                title = tr("USB 远程调试"),
                                summary = if (gecko) {
                                    tr("允许桌面 Firefox 通过 USB 连接并检查页面，立即生效；下次冷启动时自动关闭")
                                } else {
                                    tr("允许电脑 Chrome 通过 USB 连接，在 chrome://inspect 里检查本应用的网页（元素 / 控制台 / 网络），立即生效；下次冷启动时自动关闭")
                                },
                                checked = if (gecko) GeckoDebug.remoteDebug else WebViewDebug.remoteDebug,
                                onCheckedChange = { if (gecko) GeckoDebug.updateRemoteDebug(it) else WebViewDebug.updateRemoteDebug(it) },
                            )
                        }
                    }
                }
            }

            // 弹层必须放在 Scaffold 内容里，否则不显示
            RequestLogSheet(
                show = showRequests,
                backdrop = if (glass) backdrop else null,
                log = if (EngineSupport.GECKO_BUNDLED && tab.isGecko) {
                    remember(tab, tab.url) { GeckoNetLog.logFor(tab.url) }
                } else {
                    tab.requestLog
                },
                isGecko = tab.isGecko,
                onDismiss = { showRequests = false },
            )

            SiteSettingsSheet(
                show = showSite,
                backdrop = if (glass) backdrop else null,
                host = siteHost,
                isGecko = gecko,
                settings = settings,
                onChanged = {
                    siteDirty = true
                    applySite(siteHost)
                },
                onDismiss = {
                    showSite = false
                    if (siteDirty) {
                        siteDirty = false
                        reloadIfCurrent(siteHost)
                    }
                },
            )

            AddSiteDialog(
                show = showAddSite,
                backdrop = if (glass) backdrop else null,
                onDismiss = { showAddSite = false },
                onAdd = { input ->
                    val host = siteHostOf(input)
                    if (host == null) {
                        Toast.makeText(context, tr("请输入有效的域名"), Toast.LENGTH_SHORT).show()
                    } else {
                        showAddSite = false
                        // 新网站直接启用（下面的选项要启用后才能改）；已添加过的保留原配置，只打开设定
                        if (SiteSettings.all().none { it.first == host }) {
                            SiteSettings.update(host) { it.copy(enabled = true) }
                            applySite(host)
                        }
                        openSite(host)
                    }
                },
            )

            AddBlockDialog(
                show = showAddBlock,
                backdrop = if (glass) backdrop else null,
                onDismiss = { showAddBlock = false },
                onAdd = { input ->
                    val host = blockableHost(input)
                    if (host == null) {
                        Toast.makeText(context, tr("请输入有效的域名"), Toast.LENGTH_SHORT).show()
                    } else {
                        AdBlock.blockHost(host)
                        showAddBlock = false
                        Toast.makeText(context, tr("已屏蔽 {0}，刷新页面生效", host), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

/** 从域名或网址里取可屏蔽的主机名；不像域名返回 null */
private fun blockableHost(input: String): String? {
    val host = input.trim().substringAfter("://").substringBefore('/').substringBefore('?')
        .substringBefore(':').trimEnd('.').lowercase()
    return host.takeIf { it.contains('.') && !it.startsWith('.') && it.none { c -> c.isWhitespace() || c == '@' || c == '*' } }
}

/** 从域名或网址里取网站设定用的主机名（小写）；只接受 http(s) 网址、带点的域名 / IP 和 localhost */
internal fun siteHostOf(input: String): String? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val url = if ("://" in text) text else "http://$text"
    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return null
    val host = android.net.Uri.parse(url).host?.trimEnd('.')?.lowercase() ?: return null
    return host.takeIf { (it == "localhost" || '.' in it) && !it.startsWith('.') && '*' !in it }
}

@Composable
internal fun AddSiteDialog(
    show: Boolean,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var draft by remember(show) { mutableStateOf("") }
    AppGlassDialog(show = show, title = tr("手动添加网站"), backdrop = backdrop, onDismissRequest = onDismiss) {
        Column {
            TextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                label = "example.com",
                singleLine = true,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppDialogButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(tr("取消"), style = MiuixTheme.textStyles.button)
                }
                AppDialogButton(
                    onClick = { onAdd(draft) },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(tr("添加"), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun AddBlockDialog(
    show: Boolean,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var draft by remember(show) { mutableStateOf("") }
    AppGlassDialog(show = show, title = tr("添加屏蔽域名"), backdrop = backdrop, onDismissRequest = onDismiss) {
        Column {
            TextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                label = "example.com",
                singleLine = true,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppDialogButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(tr("取消"), style = MiuixTheme.textStyles.button)
                }
                AppDialogButton(
                    onClick = { onAdd(draft) },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(tr("屏蔽"), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun SiteRow(host: String, enabled: Boolean, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).clickable(onClick = onOpen).padding(end = 12.dp)) {
                Text(
                    text = host,
                    fontSize = 16.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (enabled) tr("已开启 · 点击修改") else tr("已关闭 · 点击修改"),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            AppSwitch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
internal fun ToolsGroup(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
        insideMargin = PaddingValues(0.dp),
    ) { Column { content() } }
}

@Composable
internal fun ToolsHint(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}
