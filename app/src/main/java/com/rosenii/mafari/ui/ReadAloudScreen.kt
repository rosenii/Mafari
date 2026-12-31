/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.books.ui.ReaderSliderRow
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.tts.SpeechEngineStore
import com.rosenii.mafari.tts.SpeechPlayer
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference
import java.util.Locale
import kotlin.math.roundToInt

/** 设置 → 高级 → 网页相关 → 阅读与朗读。 */
@Composable
internal fun ReadAloudScreen(settings: AppSettings, onBack: () -> Unit, blurEnabled: Boolean) {
    val context = LocalContext.current
    remember { SpeechEngineStore.load(context); true }
    val scope = rememberCoroutineScope()
    // 只用于打开引擎管理面板
    val player = remember { SpeechPlayer(context, scope) }
    DisposableEffect(Unit) { onDispose { player.release() } }
    var manage by remember { mutableStateOf(false) }

    SettingsPageFrame(
        title = tr("阅读与朗读"),
        onBack = onBack,
        blurEnabled = blurEnabled,
        overlay = { backdrop ->
            SpeechSheet(
                show = manage,
                backdrop = backdrop,
                onDismiss = { manage = false },
                player = player,
                chapterTitle = "",
                onPlay = {},
                onPause = {},
                onStop = {},
                canPlay = false,
                startPage = 1,
            )
        },
    ) { backdrop ->
        item { SmallTitle(text = tr("网页阅读样式")) }
        item {
            ToolsGroup {
                SliderPad {
                    ReaderSliderRow(tr("字号"), settings.webReaderFontPx.toFloat(), 14f..28f, 1f, { "${it.roundToInt()}" }) {
                        settings.updateWebReader(fontPx = it.roundToInt())
                    }
                    ReaderSliderRow(tr("行距"), settings.webReaderLinePct / 100f, 1.3f..2.4f, 0.1f, { String.format(Locale.US, "%.1f", it) }) {
                        settings.updateWebReader(linePct = (it * 100).roundToInt())
                    }
                    ReaderSliderRow(tr("页边距"), settings.webReaderPadding.toFloat(), 8f..40f, 2f, { "${it.roundToInt()}" }) {
                        settings.updateWebReader(padding = it.roundToInt())
                    }
                }
                AppDropdownPreference(
                    backdrop = backdrop,
                    title = tr("字体"),
                    items = listOf(tr("系统默认"), tr("衬线"), tr("等宽")),
                    selectedIndex = settings.webReaderFont,
                    onSelectedIndexChange = { settings.updateWebReader(font = it) },
                )
                AppDropdownPreference(
                    backdrop = backdrop,
                    title = tr("翻页方式"),
                    items = listOf(tr("上下滚动"), tr("点按翻页"), tr("左右翻页")),
                    selectedIndex = settings.webReaderPageMode,
                    onSelectedIndexChange = { settings.updateWebReader(pageMode = it) },
                )
                AppDropdownPreference(
                    backdrop = backdrop,
                    title = tr("背景"),
                    items = listOf(tr("跟随应用"), tr("白色"), tr("纸张"), tr("护眼绿"), tr("深灰"), tr("纯黑")),
                    selectedIndex = settings.webReaderBackground,
                    onSelectedIndexChange = { settings.updateWebReader(background = it) },
                )
            }
        }
        item { ToolsHint(tr("下次进入阅读模式时生效")) }

        item { SmallTitle(text = tr("朗读")) }
        item {
            val engines = SpeechEngineStore.engines
            ToolsGroup {
                AppDropdownPreference(
                    backdrop = backdrop,
                    title = tr("朗读引擎"),
                    items = engines.map { it.displayName },
                    selectedIndex = engines.indexOfFirst { it.id == SpeechEngineStore.selectedId }.coerceAtLeast(0),
                    onSelectedIndexChange = { i -> engines.getOrNull(i)?.let { SpeechEngineStore.select(context, it.id) } },
                )
                SliderPad {
                    ReaderSliderRow(
                        tr("默认朗读速度"), SpeechEngineStore.speed, 0.5f..10f, 0.1f,
                        { tr("{0}×", String.format(Locale.US, "%.1f", it)) },
                    ) { SpeechEngineStore.setSpeed(context, it) }
                }
                ArrowPreference(title = tr("管理语音引擎"), summary = tr("添加、编辑、导入订阅"), onClick = { manage = true })
            }
        }
    }
}

@Composable
private fun SliderPad(content: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        androidx.compose.foundation.layout.Column { content() }
    }
}
