/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantBackdrop
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.glass.GlassTabRow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import top.yukonga.miuix.kmp.blur.Backdrop
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.RectangleShape
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import com.rosenii.mafari.BuildConfig
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.data.BAR_POS_BOTTOM
import com.rosenii.mafari.data.BAR_POS_SIDE
import com.rosenii.mafari.data.BAR_POS_SPLIT_BOTTOM
import com.rosenii.mafari.data.BAR_POS_TOP
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val GuidedStyles = listOf(BAR_POS_TOP, BAR_POS_BOTTOM, BAR_POS_SPLIT_BOTTOM, BAR_POS_SIDE)

private enum class Gesture(val side: Boolean = false) {
    HORIZONTAL, UP, DOWN, FAST_UP, FAST_DOWN, LONG_PRESS,
    // 悬浮侧边
    SIDE_TAP(true), SIDE_MOVE(true), SIDE_SWITCH(true), SIDE_TUCK(true), SIDE_UNTUCK(true), SIDE_TABS_HOLD(true),
}

/** 指引页的状态，放在导航栈外面：页面退场动画期间内容不变，离栈后还能记下「不再显示」。 */
@Stable
internal class GestureGuideState {
    var style by mutableIntStateOf(BAR_POS_BOTTOM)
    var dontShow by mutableStateOf(false)
}

/**
 * 决定何时弹出手势指引：
 * 1. 版本更新（含首次安装、引导结束后）第一次打开时弹一次；
 * 2. 导航栏切换到 顶部 / 底部 / 悬浮三段式 / 悬浮侧边 时弹出（设置里切换或快速滑动换边都算）。
 * 勾过「切换样式时不再显示」后两种都不再自动弹，只能从设置里手动打开。
 * 例外：[AppSettings.gestureGuideForced]（指引有重要新内容）时向所有人弹一次，原有的勾选状态保留。
 * [blocked]：新手引导进行中，不弹。
 * 页面本身是导航栈里的 AppRoute.GestureGuide，这里只负责压栈 / 出栈和记录已看过。
 */
@Composable
internal fun NavGestureGuideHost(
    settings: AppSettings,
    blocked: Boolean,
    guide: GestureGuideState,
    onStack: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    var lastPos by rememberSaveable { mutableIntStateOf(settings.barPosition) }
    val currentOnStack by rememberUpdatedState(onStack)

    fun show(pos: Int) {
        guide.style = pos
        if (!currentOnStack) {
            guide.dontShow = settings.gestureGuideHidden
            onOpen()
        }
    }

    LaunchedEffect(blocked) {
        val updated = !settings.gestureGuideHidden && settings.gestureGuideVersion < BuildConfig.VERSION_CODE
        if (!blocked && (settings.gestureGuideForced || updated)) {
            show(settings.barPosition.takeIf { it in GuidedStyles } ?: BAR_POS_BOTTOM)
        }
    }
    // 设置里手动点「手势指引」
    LaunchedEffect(settings.gestureGuideRequested) {
        if (!settings.gestureGuideRequested) return@LaunchedEffect
        settings.gestureGuideRequested = false
        if (!blocked) show(settings.barPosition.takeIf { it in GuidedStyles } ?: BAR_POS_BOTTOM)
    }
    LaunchedEffect(settings.barPosition, blocked) {
        val pos = settings.barPosition
        if (pos == lastPos) return@LaunchedEffect
        lastPos = pos
        if (!blocked && !settings.gestureGuideHidden) {
            if (pos in GuidedStyles) show(pos) else onClose()
        }
    }

    // 离栈（按钮 / 返回键 / 返回手势 / 快捷方式清栈）统一在这里记为已看过
    var wasOnStack by remember { mutableStateOf(false) }
    LaunchedEffect(onStack) {
        if (onStack) {
            wasOnStack = true
        } else if (wasOnStack) {
            wasOnStack = false
            settings.markGestureGuideSeen(BuildConfig.VERSION_CODE, guide.dontShow)
        }
    }
}

@Composable
internal fun NavGestureGuide(
    guide: GestureGuideState,
    blurEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    val style = guide.style
    val dontShow = guide.dontShow
    val colors = MiuixTheme.colorScheme
    val glass = rememberGlassActive(blurEnabled)
    val backdrop = rememberLayerBackdrop()
    val liquidBackdrop = rememberKyantBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val topScrolled = rememberTopBarScrolled(scrollBehavior)
    // 底部悬浮区的实测高度：内容末尾留出同样的空白，最后一张卡片能滚到按钮上方
    var floatingHeight by remember { mutableIntStateOf(0) }
    val sideInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)

    CompositionLocalProvider(LocalLiquidBackdrop provides if (glass) liquidBackdrop else null) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                PageGlassTopBar(
                    title = tr("手势指引"),
                    backdrop = backdrop,
                    glass = glass,
                    scrollBehavior = scrollBehavior,
                    onBack = { onDismiss() },
                    backButton = {
                        LiquidGlassBackButton(
                            backdrop = if (glass) liquidBackdrop else null,
                            surfaceVisible = topScrolled,
                            onClick = { onDismiss() },
                        )
                    },
                    bottomContent = {
                        Column {
                            GestureStyleTabs(
                                style = style,
                                onSelect = { guide.style = it },
                                backdrop = if (glass) backdrop else null,
                                modifier = Modifier
                                    .windowInsetsPadding(sideInsets)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                            LongPressHint(style, Modifier.windowInsetsPadding(sideInsets))
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                // 采样层在背景和滚动之前：顶栏渐进模糊与悬浮按钮都从这里取色
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .kyantLayerBackdrop(liquidBackdrop)
                        .background(colors.surface)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(sideInsets)
                        .padding(top = innerPadding.calculateTopPadding() + 8.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GestureCards(style)
                    Spacer(Modifier.height(with(LocalDensity.current) { floatingHeight.toDp() }))
                }
                // 悬浮操作区背后的渐进模糊带（自下而上由强到弱）；关闭模糊 / 不支持时不画
                if (glass && floatingHeight > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            // 比悬浮区高出 20dp，作为渐隐余量
                            .height(with(LocalDensity.current) { floatingHeight.toDp() } + 20.dp)
                            .progressiveTextureBlur(
                                backdrop = backdrop,
                                shape = RectangleShape,
                                gradient = ProgressiveBlur.Bottom.copy(curve = 0.5f),
                                blurRadius = GlassTopAppBarDefaults.ProgressiveBlurRadius.value,
                                colors = BlurDefaults.blurColors(
                                    blendColors = listOf(BlendColorEntry(color = colors.surface.copy(alpha = 0.3f))),
                                ),
                            ),
                    )
                }
                // 悬浮操作区：不铺底色，直接浮在内容上
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { floatingHeight = it.height }
                        .windowInsetsPadding(sideInsets)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                guide.dontShow = !guide.dontShow
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            state = if (dontShow) ToggleableState.On else ToggleableState.Off,
                            onClick = { guide.dontShow = !guide.dontShow },
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(text = tr("切换样式时不再显示"), fontSize = 14.sp, color = colors.onSurface)
                    }
                    AppDialogButton(
                        onClick = { onDismiss() },
                        modifier = Modifier.fillMaxWidth(),
                        role = GlassDialogButtonRole.Primary,
                    ) { Text(text = tr("知道了"), style = MiuixTheme.textStyles.button) }
                }
            }
        }
    }
}

/** 使用指南里的手势指引步骤：默认停在当前导航栏样式上，切标签只预览、不改设置 */
@Composable
internal fun GestureGuideStep(settings: AppSettings) {
    var style by rememberSaveable(settings.barPosition) {
        mutableIntStateOf(settings.barPosition.takeIf { it in GuidedStyles } ?: BAR_POS_BOTTOM)
    }
    // 在引导里看过了，引导结束后不必再弹一次
    LaunchedEffect(Unit) { settings.markGestureGuideSeen(BuildConfig.VERSION_CODE, settings.gestureGuideHidden) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GestureStyleTabs(style) { style = it }
        LongPressHint(style)
        GestureCards(style)
    }
}

@Composable
private fun GestureStyleTabs(
    style: Int,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    onSelect: (Int) -> Unit,
) {
    GlassTabRow(
        tabs = listOf(tr("顶部"), tr("底部"), tr("悬浮三段式"), tr("悬浮侧边")),
        selectedIndex = GuidedStyles.indexOf(style).coerceAtLeast(0),
        onSelect = { onSelect(GuidedStyles[it]) },
        backdrop = backdrop,
        modifier = modifier,
    )
}

/** 样式切换下方的长按提示；悬浮三段式没有标签页按钮 */
@Composable
private fun LongPressHint(style: Int, modifier: Modifier = Modifier) {
    Text(
        text = if (style == BAR_POS_SPLIT_BOTTOM) tr("长按地址栏打开自定义起始页")
        else if (style == BAR_POS_SIDE) tr("首页只在底部显示搜索胶囊")
        else tr("长按标签页按钮新建标签页，长按地址栏复制网址链接"),
        fontSize = 12.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun GestureCards(style: Int) {
    val top = style == BAR_POS_TOP
    when (style) {
        BAR_POS_SPLIT_BOTTOM -> {
            GestureCard(Gesture.HORIZONTAL, false, tr("左右滑动地址胶囊"), tr("切换标签页"), split = true)
            GestureCard(Gesture.UP, false, tr("上滑地址胶囊"), tr("打开标签页列表"), split = true)
            GestureCard(Gesture.DOWN, false, tr("下滑地址胶囊"), tr("隐藏导航栏，用返回手势呼出"), split = true)
            GestureCard(Gesture.LONG_PRESS, false, tr("长按地址胶囊"), tr("打开自定义起始页"), split = true)
        }
        BAR_POS_SIDE -> {
            GestureCard(Gesture.SIDE_TAP, false, tr("点击网站图标圆钮"), tr("展开搜索框并弹出键盘"))
            GestureCard(Gesture.SIDE_MOVE, false, tr("长按圆钮后上下拖动"), tr("调整侧边栏高度"))
            GestureCard(Gesture.SIDE_SWITCH, false, tr("朝屏幕对侧快速滑动圆钮"), tr("整组移到另一侧"))
            GestureCard(Gesture.SIDE_TUCK, false, tr("朝屏幕边缘滑动圆钮"), tr("收进屏幕边缘"))
            GestureCard(Gesture.SIDE_UNTUCK, false, tr("轻点边缘把手"), tr("重新弹出侧边栏"))
            GestureCard(Gesture.SIDE_TABS_HOLD, false, tr("长按标签页按钮"), tr("打开自定义起始页"))
        }
        else -> {
            GestureCard(Gesture.HORIZONTAL, top, tr("左右滑动导航栏"), tr("收起为最小化"))
            GestureCard(
                if (top) Gesture.UP else Gesture.DOWN, top,
                if (top) tr("上滑导航栏") else tr("下滑导航栏"),
                tr("隐藏导航栏，用返回手势呼出"),
            )
            GestureCard(
                if (top) Gesture.FAST_DOWN else Gesture.FAST_UP, top,
                if (top) tr("快速下滑") else tr("快速上滑"),
                if (top) tr("切换至「底部」") else tr("切换至「顶部」"),
            )
        }
    }
}

@Composable
private fun GestureCard(gesture: Gesture, barOnTop: Boolean, title: String, desc: String, split: Boolean = false) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceContainer)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GestureDemo(gesture, barOnTop, split)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(text = desc, fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
        }
    }
}

/** 0..1：t 在 [a, b] 内的缓动进度 */
private fun phase(t: Float, a: Float, b: Float): Float = FastOutSlowInEasing.transform(((t - a) / (b - a)).coerceIn(0f, 1f))

private class DemoColors(val screen: Color, val ink: Color, val bar: Color, val sheet: Color, val accent: Color)

/**
 * 手机示意动画：按下 → 拖动 → 松手 → 结果，和真实手势的反馈一致
 * （最小化 / 隐藏在拖动途中就触发；换边、切标签、开列表在松手后触发）。
 */
@Composable
private fun GestureDemo(gesture: Gesture, barOnTop: Boolean, split: Boolean) {
    val switching = split && gesture == Gesture.HORIZONTAL
    val progress = rememberInfiniteTransition(label = "gesture").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (switching) 5600 else 3000, easing = LinearEasing), RepeatMode.Restart),
        label = "gestureProgress",
    )
    val scheme = MiuixTheme.colorScheme
    val colors = DemoColors(
        screen = scheme.surface,
        ink = scheme.onSurface,
        bar = scheme.onSurface.copy(alpha = 0.22f),
        sheet = scheme.surfaceContainer,
        accent = scheme.primary,
    )
    Canvas(Modifier.size(width = 92.dp, height = 168.dp)) {
        // 切标签：前半段左滑到下一个，后半段右滑回来，首尾自然衔接
        val back = switching && progress.value >= 0.5f
        val t = if (switching) (progress.value * 2f) % 1f else progress.value
        val corner = CornerRadius(14.dp.toPx())
        val outline = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner)) }
        // 单向动画在结尾淡出、开头淡入，避免画面跳回
        val alpha = if (switching) 1f else phase(t, 0f, 0.07f) * (1f - phase(t, 0.92f, 1f))
        drawRoundRect(colors.screen, cornerRadius = corner)
        clipPath(outline) { drawScene(gesture, barOnTop, split, back, t, alpha, colors) }
        drawRoundRect(colors.ink.copy(alpha = 0.3f), cornerRadius = corner, style = Stroke(1.5.dp.toPx()))
    }
}

private fun DrawScope.drawScene(
    gesture: Gesture, barOnTop: Boolean, split: Boolean, back: Boolean,
    t: Float, alpha: Float, colors: DemoColors,
) {
    if (gesture.side) {
        drawSideScene(gesture, t, alpha, colors)
        return
    }
    fun d(v: Float) = v.dp.toPx()
    val w = size.width
    val h = size.height
    fun ink(a: Float) = colors.ink.copy(alpha = a * alpha)
    fun pill(color: Color, cx: Float, cy: Float, width: Float, height: Float) =
        drawRoundRect(color, Offset(cx - width / 2, cy - height / 2), Size(width, height), CornerRadius(minOf(width, height) / 2))

    val long = gesture == Gesture.LONG_PRESS
    val horizontal = gesture == Gesture.HORIZONTAL
    val fast = gesture == Gesture.FAST_UP || gesture == Gesture.FAST_DOWN
    val dragStart = 0.2f
    val dragEnd = if (fast) 0.28f else 0.46f
    val drag = if (long) 0f else phase(t, dragStart, dragEnd)
    val released = if (long) 0.56f else dragEnd
    // 结果进度：拖动途中触发的手势早于松手
    val result = when {
        long -> phase(t, 0.46f, 0.64f)
        !split && horizontal -> phase(t, 0.34f, 0.52f)
        !split && !fast -> phase(t, 0.36f, 0.58f)
        else -> phase(t, released, released + 0.22f)
    }

    // ---- 网页 ----
    fun page(dx: Float, second: Boolean) {
        val left = d(10f) + dx
        drawRoundRect(if (second) colors.accent.copy(alpha = 0.3f * alpha) else ink(0.14f), Offset(left, d(24f)), Size(w - d(20f), d(36f)), CornerRadius(d(6f)))
        repeat(6) { i ->
            val ratio = if ((i + if (second) 1 else 0) % 3 == 2) 0.55f else 1f
            drawRoundRect(ink(0.1f), Offset(left, d(70f + i * 11f)), Size((w - d(20f)) * ratio, d(5f)), CornerRadius(d(2.5f)))
        }
    }
    if (split && horizontal) {
        if (back) {
            page(w * result, true)
            page(w * result - w, false)
        } else {
            page(-w * result, false)
            page(w - w * result, true)
        }
    } else {
        page(0f, false)
    }
    pill(ink(0.3f), w / 2, d(8f), d(18f), d(4f)) // 听筒 / 状态栏

    // ---- 导航栏 ----
    val barH = d(18f)
    val homeY = if (barOnTop) d(27f) else h - d(17f)
    val otherY = if (barOnTop) h - d(17f) else d(27f)
    val edge = if (barOnTop) -1f else 1f // 朝屏幕边缘的方向
    val travel = d(if (horizontal) 30f else 34f)
    val dir = if (horizontal) (if (back) 1f else -1f) else 0f
    val vertical = when (gesture) {
        Gesture.UP, Gesture.FAST_UP -> -1f
        Gesture.DOWN, Gesture.FAST_DOWN -> 1f
        else -> 0f
    }
    val hides = (!split && !fast && vertical == edge) || (split && gesture == Gesture.DOWN)
    val follow = if (split) drag * (1f - phase(t, released, released + 0.08f)) * 0.35f else 0f
    var barY = homeY + if (hides) edge * d(40f) * result else 0f
    if (fast) barY = homeY + (otherY - homeY) * result
    val barColor = colors.bar.copy(alpha = colors.bar.alpha * alpha)
    val pressScale = if (long) 1f - 0.18f * phase(t, 0.32f, 0.46f) * (1f - result) else 1f

    if (split) {
        val px = w / 2 + dir * travel * follow
        val py = barY + if (gesture == Gesture.UP) -travel * follow else 0f
        val side = dir * travel * follow * 0.35f
        pill(barColor, d(14f) + side, barY, barH, barH)
        pill(barColor, w - d(14f) + side, barY, barH, barH)
        pill(barColor, px, py, d(42f) * pressScale, barH * pressScale)
        pill(ink(0.45f), px, py, d(22f) * pressScale, d(3f))
    } else {
        val m = if (horizontal) result else 0f // 收成搜索圆钮
        val width = d(76f) + (barH - d(76f)) * m
        pill(barColor, w / 2, barY, width, barH)
        val a = 0.45f * (1f - m)
        listOf(-30f, -20f, 20f, 30f).forEach { x -> drawCircle(ink(a), d(2f), Offset(w / 2 + d(x) * (1f - m), barY)) }
        pill(ink(a), w / 2, barY, d(24f) * (1f - m * 0.6f), d(3f))
        if (m > 0f) {
            drawCircle(ink(0.6f * m), d(3.5f), Offset(w / 2 - d(1f), barY - d(1f)), style = Stroke(d(1.3f)))
            drawLine(ink(0.6f * m), Offset(w / 2 + d(1.5f), barY + d(1.5f)), Offset(w / 2 + d(4f), barY + d(4f)), d(1.3f), StrokeCap.Round)
        }
    }

    // ---- 结果页面 ----
    if (gesture == Gesture.UP && split && result > 0f) { // 标签页列表从底部升起
        val top = h - h * 0.8f * result
        drawRoundRect(colors.sheet.copy(alpha = alpha), Offset(0f, top), Size(w, h), CornerRadius(d(12f)))
        pill(ink(0.3f), w / 2, top + d(7f), d(20f), d(3f))
        repeat(4) { i ->
            drawRoundRect(
                if (i == 0) colors.accent.copy(alpha = 0.45f * alpha) else ink(0.14f),
                Offset(d(8f) + (i % 2) * d(41f), top + d(15f) + (i / 2) * d(54f)),
                Size(d(35f), d(48f)), CornerRadius(d(6f)),
            )
        }
    }
    if (long && result > 0f) { // 起始页淡入
        drawRect(colors.sheet.copy(alpha = result * alpha))
        pill(ink(0.18f * result), w / 2, d(46f), d(64f), d(14f))
        repeat(8) { i ->
            val s = d(13f) * (0.6f + 0.4f * result)
            val cx = d(17f) + (i % 4) * d(19.5f)
            val cy = d(74f) + (i / 4) * d(24f)
            drawRoundRect(colors.accent.copy(alpha = 0.55f * result * alpha), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(d(4f)))
        }
    }

    // ---- 手指 ----
    val press = phase(t, 0.1f, 0.2f)
    val lift = phase(t, released, released + 0.1f)
    val fingerAlpha = press * (1f - lift) * alpha
    if (fingerAlpha <= 0f) return
    val startY = when {
        hides && !split -> homeY - edge * d(12f) // 朝边缘滑：起点靠内一点，终点不出屏
        else -> homeY
    }
    val start = Offset(w / 2 - dir * travel / 2, startY - if (hides && split) d(8f) else 0f)
    val reach = if (hides) d(18f) else travel
    val tip = start + Offset(dir * travel * drag, vertical * reach * drag)
    if (drag > 0f) {
        drawLine(colors.accent.copy(alpha = 0.3f * fingerAlpha), start, tip, d(if (fast) 11f else 7f), StrokeCap.Round)
    }
    if (long) {
        val hold = phase(t, 0.2f, 0.46f)
        drawArc(
            colors.accent.copy(alpha = fingerAlpha), -90f, 360f * hold, false,
            topLeft = tip - Offset(d(14f), d(14f)), size = Size(d(28f), d(28f)), style = Stroke(d(2.5f), cap = StrokeCap.Round),
        )
    }
    val r = d(10f) * (1.35f - 0.35f * press + 0.3f * lift)
    drawCircle(colors.accent.copy(alpha = 0.35f * fingerAlpha), r, tip)
    drawCircle(colors.accent.copy(alpha = 0.9f * fingerAlpha), r, tip, style = Stroke(d(1.5f)))
}

/** 悬浮侧边的示意动画：默认靠右偏下，与 [FloatingSideBar] 的真实反馈一致（上下拖动跟手，换边 / 收起在松手后触发） */
private fun DrawScope.drawSideScene(gesture: Gesture, t: Float, alpha: Float, colors: DemoColors) {
    fun d(v: Float) = v.dp.toPx()
    val w = size.width
    val h = size.height
    fun ink(a: Float) = colors.ink.copy(alpha = a * alpha)

    val longPress = gesture == Gesture.SIDE_MOVE || gesture == Gesture.SIDE_TABS_HOLD
    val tap = gesture == Gesture.SIDE_TAP || gesture == Gesture.SIDE_UNTUCK
    val released = when (gesture) {
        Gesture.SIDE_MOVE -> 0.74f
        Gesture.SIDE_TABS_HOLD -> 0.56f
        Gesture.SIDE_SWITCH -> 0.3f
        Gesture.SIDE_TUCK -> 0.36f
        else -> 0.28f
    }
    val drag = when (gesture) {
        Gesture.SIDE_MOVE -> phase(t, 0.44f, 0.7f)
        Gesture.SIDE_SWITCH -> phase(t, 0.2f, 0.3f)
        Gesture.SIDE_TUCK -> phase(t, 0.2f, 0.36f)
        else -> 0f
    }
    val result = when (gesture) {
        Gesture.SIDE_TABS_HOLD -> phase(t, 0.46f, 0.64f)
        else -> phase(t, released, released + 0.22f)
    }

    // ---- 网页 ----
    drawRoundRect(ink(0.14f), Offset(d(10f), d(24f)), Size(w - d(20f), d(36f)), CornerRadius(d(6f)))
    repeat(8) { i ->
        val ratio = if (i % 3 == 2) 0.55f else 1f
        drawRoundRect(ink(0.1f), Offset(d(10f), d(70f + i * 11f)), Size((w - d(20f)) * ratio, d(5f)), CornerRadius(d(2.5f)))
    }
    drawRoundRect(ink(0.3f), Offset(w / 2 - d(9f), d(6f)), Size(d(18f), d(4f)), CornerRadius(d(2f)))

    // ---- 侧边组合 ----
    val orbR = d(8f)
    val rightX = w - d(12f)
    val leftX = d(12f)
    val restY = d(104f)
    // 上下拖动：手指可以超过边界，整组停在边界上
    val fingerRise = d(78f) * drag
    val rise = if (gesture == Gesture.SIDE_MOVE) minOf(fingerRise, d(58f)) else 0f
    if (gesture == Gesture.SIDE_MOVE) {
        val guide = colors.accent.copy(alpha = 0.35f * alpha)
        listOf(restY - d(58f) - orbR - d(3f), restY + d(53f)).forEach { y ->
            drawLine(guide, Offset(w - d(28f), y), Offset(w - d(3f), y), d(1f), StrokeCap.Round)
        }
    }
    val cx = when (gesture) {
        // 跟手一小段，松手后滑到对侧
        Gesture.SIDE_SWITCH -> {
            val dragged = rightX - d(30f) * drag
            dragged + (leftX - dragged) * result
        }
        Gesture.SIDE_TUCK -> rightX + d(4f) * drag + d(20f) * result
        Gesture.SIDE_UNTUCK -> rightX + d(24f) * (1f - result)
        else -> rightX
    }
    val cy = restY - rise
    val lifted = if (gesture == Gesture.SIDE_MOVE) phase(t, 0.34f, 0.4f) * (1f - phase(t, released, released + 0.08f)) else 0f
    val scale = 1f + 0.12f * lifted
    val groupAlpha = if (gesture == Gesture.SIDE_TAP) 1f - result else 1f
    val glass = colors.bar.copy(alpha = colors.bar.alpha * alpha * groupAlpha)
    val icon = ink(0.55f * groupAlpha)

    drawCircle(glass, orbR * scale, Offset(cx, cy))
    drawRoundRect(colors.accent.copy(alpha = 0.8f * alpha * groupAlpha), Offset(cx - d(3.5f), cy - d(3.5f)), Size(d(7f), d(7f)), CornerRadius(d(2f)))
    val capTop = cy + orbR + d(3f)
    drawRoundRect(glass, Offset(cx - orbR * scale, capTop), Size(orbR * 2 * scale, d(40f) * scale), CornerRadius(orbR * scale))
    // 更多 / 标签页 / 后退
    val moreY = capTop + d(8f)
    val tabsY = capTop + d(20f)
    val backY = capTop + d(32f)
    listOf(-3.5f, 0f, 3.5f).forEach { x -> drawCircle(icon, d(1.1f), Offset(cx + d(x), moreY)) }
    drawRoundRect(icon, Offset(cx - d(3.5f), tabsY - d(3.5f)), Size(d(7f), d(7f)), CornerRadius(d(2f)), style = Stroke(d(1.2f)))
    drawLine(icon, Offset(cx + d(1.5f), backY - d(3f)), Offset(cx - d(1.5f), backY), d(1.3f), StrokeCap.Round)
    drawLine(icon, Offset(cx - d(1.5f), backY), Offset(cx + d(1.5f), backY + d(3f)), d(1.3f), StrokeCap.Round)

    // 收进边缘后的把手
    val handleAlpha = when (gesture) {
        Gesture.SIDE_TUCK -> result
        Gesture.SIDE_UNTUCK -> 1f - result
        else -> 0f
    }
    val handleY = restY + d(6f)
    if (handleAlpha > 0f) {
        drawRoundRect(ink(0.55f * handleAlpha), Offset(w - d(5f), handleY - d(11f)), Size(d(3f), d(22f)), CornerRadius(d(1.5f)))
    }

    // ---- 结果 ----
    if (gesture == Gesture.SIDE_TAP && result > 0f) { // 圆钮向中央展开成搜索框，键盘升起
        val kbTop = h - d(52f) * result
        drawRect(colors.sheet.copy(alpha = alpha), Offset(0f, kbTop), Size(w, h - kbTop))
        repeat(3) { row ->
            repeat(7) { col ->
                drawRoundRect(ink(0.18f), Offset(d(5f) + col * d(12f), kbTop + d(6f) + row * d(14f)), Size(d(9.5f), d(11f)), CornerRadius(d(2f)))
            }
        }
        val boxW = orbR * 2 + (w - d(16f) - orbR * 2) * result
        val boxX = rightX + (w / 2 - rightX) * result
        val boxY = restY + (h - d(64f) - restY) * result
        drawRoundRect(colors.bar.copy(alpha = 0.3f * alpha), Offset(boxX - boxW / 2, boxY - orbR), Size(boxW, orbR * 2), CornerRadius(orbR))
        drawLine(colors.accent.copy(alpha = result * alpha), Offset(boxX - boxW / 2 + d(10f), boxY - d(4f)), Offset(boxX - boxW / 2 + d(10f), boxY + d(4f)), d(1.5f))
    }
    if (gesture == Gesture.SIDE_TABS_HOLD && result > 0f) { // 起始页淡入
        drawRect(colors.sheet.copy(alpha = result * alpha))
        drawRoundRect(ink(0.18f * result), Offset(w / 2 - d(32f), d(39f)), Size(d(64f), d(14f)), CornerRadius(d(7f)))
        repeat(8) { i ->
            val s = d(13f) * (0.6f + 0.4f * result)
            val x = d(17f) + (i % 4) * d(19.5f)
            val y = d(74f) + (i / 4) * d(24f)
            drawRoundRect(colors.accent.copy(alpha = 0.55f * result * alpha), Offset(x - s / 2, y - s / 2), Size(s, s), CornerRadius(d(4f)))
        }
    }

    // ---- 手指 ----
    val press = phase(t, 0.1f, 0.2f)
    val lift = phase(t, released, released + 0.1f)
    val fingerAlpha = press * (1f - lift) * alpha
    if (fingerAlpha <= 0f) return
    val start = when (gesture) {
        Gesture.SIDE_TABS_HOLD -> Offset(rightX, restY + orbR + d(23f))
        Gesture.SIDE_UNTUCK -> Offset(w - d(6f), handleY)
        else -> Offset(rightX, restY)
    }
    val tip = start + when (gesture) {
        Gesture.SIDE_MOVE -> Offset(0f, -fingerRise)
        Gesture.SIDE_SWITCH -> Offset(-d(30f) * drag, 0f)
        Gesture.SIDE_TUCK -> Offset(d(8f) * drag, 0f)
        else -> Offset.Zero
    }
    if (!tap && drag > 0f) {
        drawLine(colors.accent.copy(alpha = 0.3f * fingerAlpha), start, tip, d(if (gesture == Gesture.SIDE_SWITCH) 11f else 7f), StrokeCap.Round)
    }
    if (longPress) {
        val hold = phase(t, 0.2f, if (gesture == Gesture.SIDE_MOVE) 0.38f else 0.46f)
        drawArc(
            colors.accent.copy(alpha = fingerAlpha), -90f, 360f * hold, false,
            topLeft = tip - Offset(d(13f), d(13f)), size = Size(d(26f), d(26f)), style = Stroke(d(2.5f), cap = StrokeCap.Round),
        )
    }
    val r = d(9f) * (1.35f - 0.35f * press + 0.3f * lift)
    drawCircle(colors.accent.copy(alpha = 0.35f * fingerAlpha), r, tip)
    drawCircle(colors.accent.copy(alpha = 0.9f * fingerAlpha), r, tip, style = Stroke(d(1.5f)))
}
