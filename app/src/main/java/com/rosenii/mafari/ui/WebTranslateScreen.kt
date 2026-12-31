/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.translate.TranslateLangs
import com.rosenii.mafari.translate.TranslateManager
import com.rosenii.mafari.translate.TranslateSourceId
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.preference.ArrowPreference

/** 设置 → 高级 → 网页相关 → 网页翻译。与网页里的翻译面板读写同一份设置。 */
@Composable
internal fun WebTranslateScreen(settings: AppSettings, currentUrl: String, onBack: () -> Unit, blurEnabled: Boolean) {
    val context = LocalContext.current
    var addSite by remember { mutableStateOf(false) }

    SettingsPageFrame(
        title = tr("网页翻译"),
        onBack = onBack,
        blurEnabled = blurEnabled,
        overlay = { backdrop ->
            AddSiteDialog(
                show = addSite,
                backdrop = backdrop,
                onDismiss = { addSite = false },
                onAdd = { input ->
                    val host = siteHostOf(input)
                    if (host == null) {
                        Toast.makeText(context, tr("请输入有效的域名"), Toast.LENGTH_SHORT).show()
                    } else {
                        addSite = false
                        settings.updateTranslateNeverHosts(settings.translateNeverHosts + host)
                    }
                },
            )
        },
    ) { backdrop ->
        item {
            ToolsGroup {
                AppSwitchPreference(
                    title = tr("自动翻译"),
                    summary = tr("打开网页时按下面的名单自动翻译"),
                    checked = settings.translateAuto,
                    onCheckedChange = { settings.updateTranslateAuto(it) },
                )
            }
        }

        item { SmallTitle(text = tr("翻译源")) }
        item {
            val ids = TranslateSourceId.ALL
            ToolsGroup {
                AppDropdownPreference(
                    backdrop = backdrop,
                    title = tr("翻译源"),
                    summary = sourceHint(settings.translateSource),
                    items = ids.map(::sourceName),
                    selectedIndex = ids.indexOf(settings.translateSource).coerceAtLeast(0),
                    onSelectedIndexChange = { i -> ids.getOrNull(i)?.let { settings.updateTranslate(source = it) } },
                )
                AppDropdownPreference(
                    backdrop = backdrop,
                    title = tr("翻译为"),
                    items = TranslateLangs.ALL.map { it.name },
                    selectedIndex = TranslateLangs.ALL.indexOfFirst { it.code == settings.translateTarget }.coerceAtLeast(0),
                    onSelectedIndexChange = { i -> TranslateLangs.ALL.getOrNull(i)?.let { settings.updateTranslate(target = it.code) } },
                )
                if (settings.translateSource == TranslateSourceId.CUSTOM) {
                    var url by remember { mutableStateOf(settings.translateCustomUrl) }
                    var key by remember { mutableStateOf(settings.translateCustomKey) }
                    val fieldModifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    TextField(
                        value = url,
                        onValueChange = { url = it; settings.updateTranslate(customUrl = it); TranslateManager.reset() },
                        modifier = fieldModifier,
                        label = tr("服务地址（例如 https://libretranslate.example.com）"),
                        singleLine = true,
                    )
                    TextField(
                        value = key,
                        onValueChange = { key = it; settings.updateTranslate(customKey = it); TranslateManager.reset() },
                        modifier = fieldModifier,
                        label = tr("API Key（可选）"),
                        singleLine = true,
                    )
                }
            }
        }
        item { ToolsHint(tr("翻译时，页面上的文字会发送到所选翻译源。")) }

        item { SmallTitle(text = tr("一律翻译")) }
        item { LanguageList(settings, backdrop, always = true) }

        item { SmallTitle(text = tr("一律不翻译")) }
        item { LanguageList(settings, backdrop, always = false) }
        item {
            ToolsGroup {
                ArrowPreference(title = tr("添加网站"), summary = tr("该网站及其子域名不自动翻译"), onClick = { addSite = true })
                settings.translateNeverHosts.sorted().forEach { host ->
                    ArrowPreference(
                        title = host,
                        summary = tr("点击移除"),
                        onClick = { settings.updateTranslateNeverHosts(settings.translateNeverHosts - host) },
                    )
                }
            }
        }

        item { SmallTitle(text = tr("始终翻译")) }
        item {
            val key = settings.translatePageKey(currentUrl)
            ToolsGroup {
                if (key != null && key !in settings.alwaysTranslatePages) {
                    ArrowPreference(title = tr("添加当前网页"), summary = key, onClick = { settings.setAlwaysTranslate(currentUrl, true) })
                }
                settings.alwaysTranslatePages.sorted().forEach { page ->
                    ArrowPreference(title = page, summary = tr("点击移除"), onClick = { settings.removeAlwaysTranslatePage(page) })
                }
            }
        }
        item { ToolsHint(tr("也可在网页的翻译面板里勾选「始终翻译此页面」")) }
    }
}

@Composable
private fun LanguageList(settings: AppSettings, backdrop: Backdrop?, always: Boolean) {
    val selected = if (always) settings.translateAlwaysLangs else settings.translateNeverLangs
    val rest = TranslateLangs.ALL.filterNot { it.code in selected }
    ToolsGroup {
        AppDropdownPreference(
            backdrop = backdrop,
            title = tr("添加语言"),
            summary = if (always) tr("这些语言的网页自动翻译") else tr("这些语言的网页不自动翻译"),
            items = listOf(tr("请选择")) + rest.map { it.name },
            selectedIndex = 0,
            showValue = false,
            onSelectedIndexChange = { i -> rest.getOrNull(i - 1)?.let { settings.setTranslateLang(it.code, always, true) } },
        )
        TranslateLangs.ALL.filter { it.code in selected }.forEach { lang ->
            ArrowPreference(title = lang.name, summary = tr("点击移除"), onClick = { settings.setTranslateLang(lang.code, always, false) })
        }
    }
}
