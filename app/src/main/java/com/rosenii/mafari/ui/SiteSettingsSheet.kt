/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.webkit.WebViewFeature
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rosenii.mafari.adblock.AdBlock
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.data.SiteSettings
import com.rosenii.mafari.data.UA_PRESETS
import com.rosenii.mafari.engine.gecko.GeckoDebug
import com.rosenii.mafari.engine.gecko.GeckoSitePerms
import com.rosenii.mafari.engine.webview.WebViewDebug
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.layout.LocalBottomSheetInsets
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 菜单 → 网站设定（底部 Sheet）：只对 [host] 生效的内容 / 广告拦截 / 权限覆盖。 */
@Composable
fun SiteSettingsSheet(
    show: Boolean,
    backdrop: Backdrop?,
    host: String,
    isGecko: Boolean,
    settings: AppSettings,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(
        show = show,
        title = tr("网站设定"),
        backdrop = backdrop,
        onDismissRequest = onDismiss,
        endAction = {
            Text(
                text = tr("重置"),
                color = MiuixTheme.colorScheme.error,
                fontSize = 15.sp,
                modifier = Modifier.clickable { SiteSettings.reset(host); onChanged() }.padding(8.dp),
            )
        },
        scrollContent = true,
    ) {
        val config = SiteSettings.get(host)
        val on = config.enabled
        fun save(change: (SiteSettings.Config) -> SiteSettings.Config) {
            SiteSettings.update(host, change)
            onChanged()
        }

        val insets = LocalBottomSheetInsets.current
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp + insets.top + insets.bottom),
            contentPadding = PaddingValues(top = insets.top, bottom = insets.bottom + 16.dp),
        ) {
            item {
                AppSwitchPreference(
                    title = tr("启用 \"{0}\" 的网站设定", host),
                    checked = on,
                    onCheckedChange = { v -> save { it.copy(enabled = v) } },
                )
            }
            item { SmallTitle(text = tr("内容")) }
            item {
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("字体大小"),
                    options = WebViewDebug.ZOOM_CHOICES.map { "$it%" to it },
                    default = "${if (isGecko) GeckoDebug.pageZoom else WebViewDebug.pageZoom}%",
                    current = config.textZoom,
                ) { v -> save { it.copy(textZoom = v) } }
            }
            item {
                val globalUa = UA_PRESETS.firstOrNull { it.value == settings.userAgent }?.name ?: tr("自定义")
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("浏览器标识"),
                    options = UA_PRESETS.map { it.name to it.value },
                    default = globalUa,
                    current = config.ua,
                ) { v -> save { it.copy(ua = v) } }
            }
            item {
                Choice(on, backdrop, tr("电脑模式"), listOf(tr("打开") to true, tr("关闭") to false), tr("关闭"), config.desktop) { v ->
                    save { it.copy(desktop = v) }
                }
            }
            item {
                Choice(on, backdrop, tr("图片"), listOf(tr("允许") to true, tr("拒绝") to false), tr("允许"), config.images, !isGecko) { v ->
                    save { it.copy(images = v) }
                }
            }
            item { SmallTitle(text = tr("基本")) }
            item {
                // 站点「打开」可以盖过去广告白名单，但盖不过全局总开关
                val listed = AdBlock.allowHosts.any { host == it || host.endsWith(".$it") }
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("广告拦截"),
                    options = listOf(tr("打开") to true, tr("关闭") to false),
                    default = if (AdBlock.enabled && !listed) tr("打开") else tr("关闭"),
                    current = config.adblock,
                    supported = !isGecko,
                ) { v -> save { it.copy(adblock = v) } }
            }
            item { SmallTitle(text = tr("权限")) }
            item { Perm(on, backdrop, host, config, ::save, tr("麦克风"), GeckoSitePerms.MIC, settings.micPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("摄像头"), GeckoSitePerms.CAMERA, settings.cameraPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("剪贴板"), GeckoSitePerms.CLIPBOARD, settings.clipboardPermission, canAsk = false, supported = !isGecko) }
            item { Perm(on, backdrop, host, config, ::save, tr("打开应用"), GeckoSitePerms.EXTERNAL_APP, settings.externalAppPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("页面重定向"), GeckoSitePerms.REDIRECT, settings.redirectPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("位置信息"), GeckoSitePerms.LOCATION, settings.locationPermission) }
            item { SmallTitle(text = tr("高级")) }
            item {
                Choice(on, backdrop, "JavaScript", listOf(tr("允许") to true, tr("拒绝") to false), tr("允许"), config.javaScript) { v ->
                    save { it.copy(javaScript = v) }
                }
            }
            item {
                val supported = !isGecko && WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("返回不重载"),
                    options = listOf(tr("打开") to true, tr("关闭") to false),
                    default = tr("打开"),
                    current = config.backCache,
                    supported = supported,
                    unsupportedText = if (isGecko) tr("Gecko 内核不支持") else tr("当前 WebView 版本不支持"),
                ) { v -> save { it.copy(backCache = v) } }
            }
        }
    }
}

// 一行下拉：第一项是「默认」（value = null），摘要显示当前值
@Composable
private fun <T> Choice(
    on: Boolean,
    backdrop: Backdrop?,
    title: String,
    options: List<Pair<String, T>>,
    default: String,
    current: T?,
    supported: Boolean = true,
    unsupportedText: String = tr("Gecko 内核不支持"),
    onSelect: (T?) -> Unit,
) {
    val names = listOf(tr("{0}（默认）", default)) + options.map { it.first }
    val index = options.indexOfFirst { it.second == current } + 1
    AppDropdownPreference(
        title = title,
        items = names,
        selectedIndex = index,
        onSelectedIndexChange = { i -> onSelect(options.getOrNull(i - 1)?.second) },
        backdrop = backdrop,
        summary = if (supported) names[index] else unsupportedText,
        showValue = false,
        enabled = on && supported,
    )
}

@Composable
private fun Perm(
    on: Boolean,
    backdrop: Backdrop?,
    host: String,
    config: SiteSettings.Config,
    save: ((SiteSettings.Config) -> SiteSettings.Config) -> Unit,
    title: String,
    key: String,
    global: Int,
    canAsk: Boolean = true,
    supported: Boolean = true,
) {
    val labels = listOf(tr("优先询问"), tr("允许"), tr("拒绝"))
    // 没有单独设置时实际生效的值：例外网站优先，其次全局
    val fallback = GeckoSitePerms.exceptions[host]?.get(key) ?: global
    val options = (if (canAsk) listOf(0, 1, 2) else listOf(1, 2)).map { labels[it] to it }
    val default = if (!canAsk && fallback != 2) labels[1] else labels[fallback.coerceIn(0, 2)]
    Choice(on, backdrop, title, options, default, config.perms[key], supported) { v ->
        save { it.copy(perms = if (v == null) it.perms - key else it.perms + (key to v)) }
    }
}
