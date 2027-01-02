/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 * 页面布局与预览插图参照 compose-miuix-ui/miuix 示例的 ThemeSettingsPage（Apache-2.0）。
 */

package com.rosenii.mafari.ui

import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantBackdrop
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.engine.gecko.GeckoDebug
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.ui.AppCard as Card
import top.yukonga.miuix.kmp.basic.Card as PlainCard
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import kotlin.math.roundToInt

@Composable
fun ThemeScreen(settings: AppSettings, onBack: () -> Unit, blurEnabled: Boolean = true) {
    val context = LocalContext.current
    val backdrop = rememberLayerBackdrop()
    val liquidBackdrop = rememberKyantBackdrop()
    val glass = rememberGlassActive(blurEnabled)
    val liquid = if (glass) liquidBackdrop else null
    val popupBackdrop = if (glass) backdrop else null
    val scrollBehavior = MiuixScrollBehavior()
    val topScrolled = rememberTopBarScrolled(scrollBehavior)
    val dark = isAppDarkTheme()
    val card = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
    var askTexture by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalLiquidBackdrop provides liquid) {
        SubPageScaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                PageGlassTopBar(
                    title = tr("主题"),
                    backdrop = backdrop,
                    glass = glass,
                    scrollBehavior = scrollBehavior,
                    onBack = onBack,
                    backButton = { LiquidGlassBackButton(backdrop = liquid, surfaceVisible = topScrolled, onClick = onBack) },
                )
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .liquidRecord(liquidBackdrop)
                    .appScrollEndHaptic()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .pageBackground(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
            ) {
                item {
                    Row(card.padding(vertical = 12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ModePreview(tr("浅色模式"), false, !dark, Modifier.weight(1f)) { settings.updateThemeMode(1) }
                        ModePreview(tr("深色模式"), true, dark, Modifier.weight(1f)) { settings.updateThemeMode(2) }
                    }
                }
                item {
                    Card(modifier = card, insideMargin = PaddingValues(0.dp)) {
                        AppSwitchPreference(
                            title = tr("跟随系统"),
                            checked = settings.themeMode == 0,
                            onCheckedChange = { settings.updateThemeMode(if (it) 0 else if (dark) 2 else 1) },
                        )
                    }
                }

                item { SmallTitle(text = tr("动态取色")) }
                item {
                    Card(modifier = card, insideMargin = PaddingValues(0.dp)) {
                        AppSwitchPreference(title = tr("莫奈动态取色"), checked = settings.monet, onCheckedChange = settings::updateMonet)
                        if (settings.monet) {
                            AppDropdownPreference(
                                backdrop = popupBackdrop,
                                title = tr("主题色"),
                                items = ThemeKeyColors.map { tr(it.first) },
                                selectedIndex = settings.monetKeyColor,
                                onSelectedIndexChange = settings::updateMonetKeyColor,
                            )
                            if (settings.monetKeyColor > 0) {
                                AppDropdownPreference(
                                    backdrop = popupBackdrop,
                                    title = tr("配色风格"),
                                    items = ThemePaletteStyle.entries.map { it.name },
                                    selectedIndex = settings.monetPalette,
                                    onSelectedIndexChange = settings::updateMonetPalette,
                                )
                                // 只有部分风格支持 2025 色彩规范
                                if (settings.monetPalette in 0..3) {
                                    AppDropdownPreference(
                                        backdrop = popupBackdrop,
                                        title = tr("色彩规范"),
                                        items = ThemeColorSpec.entries.map { it.name },
                                        selectedIndex = settings.monetSpec,
                                        onSelectedIndexChange = settings::updateMonetSpec,
                                    )
                                }
                            }
                        }
                    }
                }

                item { SmallTitle(text = tr("外观与交互")) }
                item {
                    Card(modifier = card, insideMargin = PaddingValues(0.dp)) {
                        if (com.rosenii.mafari.util.advancedMaterialSupported) {
                            AppSwitchPreference(title = tr("卡片使用高级材质"), checked = settings.cardMaterial, onCheckedChange = settings::updateCardMaterial)
                            AppDropdownPreference(
                                backdrop = popupBackdrop,
                                title = tr("卡片边缘高光"),
                                items = listOf(tr("跟随主题"), "BigLight", "MiddleLight", "SmallLight", "BigDark", "MiddleDark", "SmallDark", tr("关闭")),
                                selectedIndex = settings.cardEdgeStroke,
                                onSelectedIndexChange = settings::updateCardEdgeStroke,
                            )
                        }
                        AppSwitchPreference(title = tr("超椭圆圆角"), checked = settings.squircle, onCheckedChange = settings::updateSquircle)
                        if (com.rosenii.mafari.util.advancedMaterialSupported) {
                            AppSwitchPreference(title = tr("模糊效果"), checked = settings.blurEnabled, onCheckedChange = {
                                settings.updateBlurSwitch(it)
                                askTexture = GeckoDebug.onMaterialChanged(context, settings)
                            })
                        }
                        AppDropdownPreference(
                            backdrop = popupBackdrop,
                            title = tr("首页深色模式"),
                            items = listOf(tr("纯黑"), tr("深灰")),
                            selectedIndex = settings.homeDarkStyle,
                            onSelectedIndexChange = settings::updateHomeDarkStyle,
                        )
                        AppSwitchPreference(title = tr("滚动到底振动"), checked = settings.scrollEndHaptic, onCheckedChange = settings::updateScrollEndHaptic)
                        AppSwitchPreference(
                            title = tr("页面滑动切换"),
                            summary = tr("书签与历史页左右滑动切换分页"),
                            checked = settings.pageUserScroll,
                            onCheckedChange = settings::updatePageUserScroll,
                        )
                        if (settings.pageUserScroll) {
                            AppDropdownPreference(
                                backdrop = popupBackdrop,
                                title = tr("分页手势模式"),
                                items = listOf(tr("默认"), tr("跨轴")),
                                selectedIndex = settings.pagerMode,
                                onSelectedIndexChange = settings::updatePagerMode,
                            )
                        }
                        ScalePreference(settings, popupBackdrop)
                    }
                }

                item { SmallTitle(text = tr("导航")) }
                item {
                    Card(modifier = card, insideMargin = PaddingValues(0.dp)) {
                        AppDropdownPreference(
                            backdrop = popupBackdrop,
                            title = tr("过渡样式"),
                            items = listOf("Miuix", "AOSP", "Expansion"),
                            selectedIndex = settings.navStyle,
                            onSelectedIndexChange = settings::updateNavStyle,
                        )
                        AppSwitchPreference(
                            title = tr("圆角裁剪"),
                            summary = tr("过渡时为上层页面裁剪圆角"),
                            checked = settings.navCornerClip,
                            onCheckedChange = settings::updateNavCornerClip,
                        )
                        AppSwitchPreference(
                            title = tr("背景变暗"),
                            summary = tr("过渡时压暗下层页面"),
                            checked = settings.navDim,
                            onCheckedChange = settings::updateNavDim,
                        )
                        AppSwitchPreference(
                            title = tr("过渡时屏蔽触摸"),
                            checked = settings.navBlockInput,
                            onCheckedChange = settings::updateNavBlockInput,
                        )
                        AppSwitchPreference(
                            title = tr("侧滑返回"),
                            summary = tr("滑动页面返回上一页"),
                            checked = settings.swipeBack,
                            onCheckedChange = settings::updateSwipeBack,
                        )
                        // 系统从 Android 14 起支持按应用切换
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            AppSwitchPreference(
                                title = tr("预测性返回"),
                                summary = tr("返回手势预览动画，切换后应用会重启"),
                                checked = settings.predictiveBack,
                                onCheckedChange = {
                                    settings.updatePredictiveBack(it)
                                    com.rosenii.mafari.backup.BackupManager.restartApp(context)
                                },
                            )
                        }
                    }
                }
            }
        }
        GeckoTextureDialog(show = askTexture, backdrop = popupBackdrop, onDismiss = { askTexture = false })
    }
}

@Composable
private fun ModePreview(title: String, dark: Boolean, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val primary = MiuixTheme.colorScheme.primary
    PlainCard(
        modifier = modifier.semantics(mergeDescendants = true) {
            role = Role.RadioButton
            selected = isSelected
        },
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(vertical = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
        onClick = onClick,
    ) {
        Box(
            Modifier.fillMaxWidth()
                .squircleBorder(width = 3.dp, color = if (isSelected) primary else Color.Transparent, cornerRadius = 26.dp)
                .padding(6.dp),
        ) {
            val wide = isSettingsWideLayout()
            Spacer(
                Modifier.fillMaxWidth().aspectRatio(if (wide) 2f else 1f).squircleClip(20.dp).drawWithCache {
                    val background = Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA)))
                    val panel = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
                    val line = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
                    onDrawBehind {
                        drawRect(background)
                        val width = size.width * if (wide) 0.7f else 1f
                        val start = (size.width - width) / 2f
                        val x = width / 680f
                        val y = size.height / 680f
                        val unit = minOf(x, y)
                        for (top in listOf(148f, 356f)) {
                            drawRoundRect(panel, Offset(start + 48f * x, top * y), Size(584f * x, 176f * y), CornerRadius(44f * unit))
                            for ((offset, length) in listOf(52f to 460f, 100f to 312f)) {
                                drawRoundRect(line, Offset(start + 112f * x, (top + offset) * y), Size(length * x, 24f * y), CornerRadius(12f * unit))
                            }
                        }
                    }
                },
            )
        }
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (isSelected) primary else MiuixTheme.colorScheme.onSurfaceSecondary,
            style = MiuixTheme.textStyles.body2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ScalePreference(settings: AppSettings, backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?) {
    var draft by remember(settings.uiScale) { mutableFloatStateOf(settings.uiScale * 100f) }
    var show by remember { mutableStateOf(false) }
    val input = rememberTextFieldState()
    ArrowPreference(
        title = tr("全局缩放"),
        endActions = { Text("${draft.roundToInt()}%", color = MiuixTheme.colorScheme.onSurfaceVariantActions) },
        bottomAction = {
            // 松手才生效：拖动中改密度会让滑块自己跟着缩放
            Slider(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                valueRange = 80f..110f,
                onValueChangeFinished = { settings.updateUiScale(draft.roundToInt() / 100f) },
                showKeyPoints = true,
                keyPoints = listOf(80f, 90f, 100f, 110f),
                magnetThreshold = 0.01f,
            )
        },
        onClick = {
            input.setTextAndPlaceCursorAtEnd(draft.roundToInt().toString())
            show = true
        },
    )
    GlassDialog(show = show, backdrop = backdrop, title = tr("全局缩放"), summary = "80% - 110%", onDismissRequest = { show = false }) {
        GlassTextField(state = input, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassDialogButton(onClick = { show = false }, modifier = Modifier.weight(1f)) { Text(tr("取消")) }
            GlassDialogButton(
                onClick = {
                    input.text.toString().toIntOrNull()?.let { settings.updateUiScale(it / 100f) }
                    show = false
                },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            ) { Text(tr("确定")) }
        }
    }
}
