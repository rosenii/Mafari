/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.basic.TextField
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
import com.rosenii.mafari.data.IMMERSIVE_ADAPTIVE
import com.rosenii.mafari.data.IMMERSIVE_FORCED
import com.rosenii.mafari.data.IMMERSIVE_HIDE_STATUS
import com.rosenii.mafari.data.IMMERSIVE_NATIVE
import com.rosenii.mafari.data.IMMERSIVE_OFF
import com.rosenii.mafari.data.immersiveForEngine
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
    var editUa by remember { mutableStateOf(false) }
    var uaDraft by remember { mutableStateOf("") }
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
            item { SectionTitle(tr("内容")) }
            item {
                val globalZoom = if (isGecko) GeckoDebug.pageZoom else WebViewDebug.pageZoom
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("字体大小"),
                    options = (WebViewDebug.ZOOM_CHOICES + globalZoom).distinct().sorted().map { "$it%" to it },
                    default = globalZoom,
                    current = config.textZoom,
                ) { v -> save { it.copy(textZoom = v) } }
            }
            item {
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("导航栏样式"),
                    // 顺序与 BAR_POS_* 数值一致（0..5），6 是 SiteSettings.BAR_HIDDEN，悬浮侧边单独追加
                    options = listOf(tr("顶部"), tr("底部"), tr("始终最小化"), tr("固定在底部"), tr("固定在顶部"), tr("悬浮三段式"), tr("隐藏"))
                        .mapIndexed { i, label -> label to i } + (tr("悬浮侧边") to com.rosenii.mafari.data.BAR_POS_SIDE),
                    default = settings.barPosition,
                    current = config.barPos,
                ) { v -> save { it.copy(barPos = v) } }
            }
            item {
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("沉浸式浏览体验"),
                    options = listOf(
                        tr("关闭") to IMMERSIVE_OFF,
                        tr("网页自适应") to IMMERSIVE_ADAPTIVE,
                        tr("智能取色") to IMMERSIVE_FORCED,
                        tr("原生沉浸") to IMMERSIVE_NATIVE,
                        tr("隐藏状态栏") to IMMERSIVE_HIDE_STATUS,
                    ).filterNot { isGecko && it.second == IMMERSIVE_FORCED },
                    default = immersiveForEngine(settings.webImmersiveMode, isGecko),
                    current = config.immersive?.let { immersiveForEngine(it, isGecko) },
                ) { v -> save { it.copy(immersive = v) } }
            }
            item {
                val ua = config.ua ?: settings.userAgent
                val presetIndex = UA_PRESETS.indexOfFirst { it.value == ua }
                val names = UA_PRESETS.map { it.name } + tr("自定义")
                val index = if (presetIndex >= 0) presetIndex else UA_PRESETS.size
                AppDropdownPreference(
                    title = tr("浏览器标识"),
                    items = names,
                    selectedIndex = index,
                    onSelectedIndexChange = { picked ->
                        val preset = UA_PRESETS.getOrNull(picked)
                        if (preset == null) {
                            // 「自定义」：已选中时再点一次即修改
                            uaDraft = if (presetIndex < 0) ua else ""
                            editUa = true
                        } else {
                            save { it.copy(ua = preset.value.takeIf { v -> v != settings.userAgent }) }
                        }
                    },
                    backdrop = backdrop,
                    summary = names[index],
                    showValue = false,
                    enabled = on,
                )
            }
            item {
                Choice(on, backdrop, tr("电脑模式"), listOf(tr("打开") to true, tr("关闭") to false), false, config.desktop) { v ->
                    save { it.copy(desktop = v) }
                }
            }
            item {
                Choice(on, backdrop, tr("图片"), listOf(tr("允许") to true, tr("拒绝") to false), true, config.images, !isGecko) { v ->
                    save { it.copy(images = v) }
                }
            }
            item { SectionTitle(tr("基本")) }
            item {
                // 站点「打开」可以盖过去广告白名单，但盖不过全局总开关
                val listed = AdBlock.allowHosts.any { host == it || host.endsWith(".$it") }
                Choice(
                    on = on,
                    backdrop = backdrop,
                    title = tr("广告拦截"),
                    options = listOf(tr("打开") to true, tr("关闭") to false),
                    default = AdBlock.enabled && !listed,
                    current = config.adblock,
                    supported = !isGecko,
                ) { v -> save { it.copy(adblock = v) } }
            }
            item { SectionTitle(tr("权限")) }
            item { Perm(on, backdrop, host, config, ::save, tr("麦克风"), GeckoSitePerms.MIC, settings.micPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("摄像头"), GeckoSitePerms.CAMERA, settings.cameraPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("剪贴板"), GeckoSitePerms.CLIPBOARD, settings.clipboardPermission, canAsk = false, supported = !isGecko) }
            item { Perm(on, backdrop, host, config, ::save, tr("打开应用"), GeckoSitePerms.EXTERNAL_APP, settings.externalAppPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("页面重定向"), GeckoSitePerms.REDIRECT, settings.redirectPermission) }
            item { Perm(on, backdrop, host, config, ::save, tr("位置信息"), GeckoSitePerms.LOCATION, settings.locationPermission) }
            item { SectionTitle(tr("高级")) }
            item {
                Choice(on, backdrop, "JavaScript", listOf(tr("允许") to true, tr("拒绝") to false), true, config.javaScript) { v ->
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
                    default = true,
                    current = config.backCache,
                    supported = supported,
                    unsupportedText = if (isGecko) tr("Gecko 内核不支持") else tr("当前 WebView 版本不支持"),
                ) { v -> save { it.copy(backCache = v) } }
            }
        }
    }

    AppGlassDialog(
        show = show && editUa,
        title = tr("自定义"),
        backdrop = backdrop,
        onDismissRequest = { editUa = false },
    ) {
        Column {
            TextField(
                value = uaDraft,
                onValueChange = { uaDraft = it },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                label = tr("浏览器标识"),
                maxLines = 5,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppDialogButton(onClick = { editUa = false }, modifier = Modifier.weight(1f)) {
                    Text(tr("取消"), style = MiuixTheme.textStyles.button)
                }
                AppDialogButton(
                    onClick = {
                        // UA 是单行请求头，换行合并掉；留空 = 跟随全局
                        val value = uaDraft.replace(Regex("[\\r\\n]+"), " ").trim()
                        SiteSettings.update(host) { it.copy(ua = value.ifEmpty { null }) }
                        onChanged()
                        editUa = false
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(tr("保存"), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

// 分组标题与下面的设置行左对齐（SmallTitle 默认缩进更深）
@Composable
private fun SectionTitle(text: String) =
    SmallTitle(text = text, insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp))

// 一行下拉：勾选实际生效的值；选回全局默认值时存 null（继续跟随全局）
@Composable
private fun <T> Choice(
    on: Boolean,
    backdrop: Backdrop?,
    title: String,
    options: List<Pair<String, T>>,
    default: T,
    current: T?,
    supported: Boolean = true,
    unsupportedText: String = tr("Gecko 内核不支持"),
    onSelect: (T?) -> Unit,
) {
    val names = options.map { it.first }
    val index = options.indexOfFirst { it.second == (current ?: default) }.coerceAtLeast(0)
    AppDropdownPreference(
        title = title,
        items = names,
        selectedIndex = index,
        onSelectedIndexChange = { i -> onSelect(options.getOrNull(i)?.second?.takeIf { it != default }) },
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
    val default = if (!canAsk && fallback != 2) 1 else fallback.coerceIn(0, 2)
    Choice(on, backdrop, title, options, default, config.perms[key], supported) { v ->
        save { it.copy(perms = if (v == null) it.perms - key else it.perms + (key to v)) }
    }
}
