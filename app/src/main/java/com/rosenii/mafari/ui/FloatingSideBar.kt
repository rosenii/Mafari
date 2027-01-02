/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rosenii.mafari.browser.BrowserTab
import com.rosenii.mafari.browser.FaviconLoader
import com.rosenii.mafari.browser.rememberFavicon
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.i18n.tr
import com.rosenii.mafari.util.hostOf
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val OrbSize = 52.dp
private val PillButton = 48.dp
private val PillHeight = PillButton * 3 + 8.dp
private val GroupGap = 10.dp
private val GroupHeight = OrbSize + GroupGap + PillHeight
private val EdgeMargin = 10.dp
/** 胶囊里每个状态图标占的高度 */
private val StatusCell = 40.dp

private enum class OrbGesture { Tap, Swipe, Cancel }

/**
 * 「悬浮侧边」导航栏：排版像字母 i —— 上方玻璃圆钮（网站图标），下方胶囊（状态图标 / 更多 / 标签页 / 返回）。
 *
 * - 点圆钮：展开成搜索框（进度 [expand] 由外层驱动，首页下拉呼出也走同一个值）；
 * - 长按圆钮拖动：整组上下移动（有上下边界）；
 * - 圆钮朝对侧快滑：整组换边；朝屏幕边缘滑：收进边缘，点边缘把手弹出；
 * - 首页：整组顺时针放倒、平放在底部居中 —— 左侧胶囊（返回 / 标签页 / 更多），右侧搜索圆钮（点开展开成搜索框）。
 */
@Composable
internal fun FloatingSideBar(
    settings: AppSettings,
    tab: BrowserTab,
    haptic: HapticFeedback,
    editing: Boolean,
    searchShown: Boolean,
    expand: () -> Float,
    hide: () -> Float,
    barVisible: () -> Boolean,
    backdrop: LayerBackdrop,
    liquid: com.kyant.backdrop.Backdrop?,
    textureBlurEnabled: Boolean,
    tabCount: Int,
    address: String,
    onStartEdit: () -> Unit,
    onChange: (String) -> Unit,
    onGo: () -> Unit,
    onFocusLost: () -> Unit,
    onEngineClick: (androidx.compose.ui.geometry.Rect) -> Unit,
    onMore: () -> Unit,
    onTabs: () -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
    /** 搜索框（含快捷输入）占用的高度，全屏搜索页按它让位 */
    onSearchHeight: (Int) -> Unit,
    quickChips: @Composable () -> Unit,
    /** 网页里胶囊「更多」按钮上方的状态图标，从上到下 */
    statusIcons: List<AddressIcon>,
    statusIcon: @Composable (AddressIcon) -> Unit,
) {
    val atHome = tab.url.isEmpty()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        fun Dp.px() = with(density) { toPx() }
        val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        val cutout = WindowInsets.displayCutout
        val cutLeft = cutout.getLeft(density, direction).toFloat()
        val cutRight = cutout.getRight(density, direction).toFloat()
        val ime = WindowInsets.ime
        val orb = OrbSize.px()
        val margin = EdgeMargin.px()

        // 上下边界：不允许贴到顶部 / 底部；矮屏（横屏）按高度比例收窄留白
        val minY = statusTop + minOf(96.dp.px(), h * 0.12f)
        val maxY = max(minY, h - navBottom - GroupHeight.px() - minOf(48.dp.px(), h * 0.06f))

        val left = settings.sideBarLeft
        val tucked = settings.sideBarTucked && !editing
        // 朝屏幕中间为正
        val inward = if (left) 1f else -1f
        val restX = if (left) margin + cutLeft else w - margin - cutRight - orb

        var fraction by remember { mutableFloatStateOf(settings.sideBarY) }
        LaunchedEffect(settings.sideBarY) { fraction = settings.sideBarY }
        val x = remember { Animatable(restX) }
        var dragging by remember { mutableStateOf(false) }
        LaunchedEffect(restX) {
            if (!dragging) x.animateTo(restX, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
        }
        val tuck by animateFloatAsState(
            targetValue = if (tucked) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
            label = "sideTuck",
        )
        var lifted by remember { mutableStateOf(false) }
        val liftScale by animateFloatAsState(if (lifted) 1.08f else 1f, label = "sideLift")
        val scope = rememberCoroutineScope()

        // 状态图标让胶囊向上长高，下面三个按钮的位置保持不动
        val statusHeight by animateDpAsState(StatusCell * statusIcons.size, label = "sideStatus")

        fun groupY(): Float {
            val base = minY + (maxY - minY) * fraction
            // 网页里的输入框唤起键盘时，整组让到键盘上方
            val imePx = ime.getBottom(density)
            val y = if (imePx > 0) minOf(base, max(statusTop, h - imePx - GroupHeight.px() - margin)) else base
            return max(statusTop, y - statusHeight.px())
        }

        @Composable
        fun Modifier.glass(corner: Dp): Modifier = glassBar(
            backdrop = backdrop,
            corner = corner,
            blurEnabled = settings.blurEnabled,
            textureBlurEnabled = textureBlurEnabled,
            liquid = liquid,
        )

        // ---- 侧边组合：圆钮 + 胶囊 ----
        if (!atHome && barVisible()) {
            val latestLeft by rememberUpdatedState(left)
            val latestRestX by rememberUpdatedState(restX)
            val latestMinY by rememberUpdatedState(minY)
            val latestMaxY by rememberUpdatedState(maxY)
            val latestWidth by rememberUpdatedState(w)
            val latestTap by rememberUpdatedState(onStartEdit)
            Column(
                modifier = Modifier
                    .offset {
                        // 收进边缘时整组移出屏幕（位移放在布局里，屏幕外不接触摸）
                        val out = if (left) -(x.value + orb + margin) else w - x.value + margin
                        IntOffset((x.value + out * tuck).roundToInt(), groupY().roundToInt())
                    }
                    .graphicsLayer {
                        val gone = hide()
                        translationX = -inward * gone * (orb + margin * 3)
                        alpha = (1f - gone) * (1f - expand().coerceIn(0f, 1f))
                        scaleX = liftScale
                        scaleY = liftScale
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                verticalArrangement = Arrangement.spacedBy(GroupGap),
            ) {
                Box(
                    modifier = Modifier
                        .size(OrbSize)
                        .semantics {
                            contentDescription = tr("搜索或输入网址")
                            onClick { latestTap(); true }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val tracker = VelocityTracker()
                                var total = Offset.Zero
                                tracker.addPosition(down.uptimeMillis, total)
                                // null = 按住超过长按时长且没怎么动
                                val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    var result: OrbGesture? = null
                                    while (result == null) {
                                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                        if (c == null) {
                                            result = OrbGesture.Cancel
                                        } else if (!c.pressed) {
                                            c.consume()
                                            result = OrbGesture.Tap
                                        } else {
                                            total += c.positionChange()
                                            tracker.addPosition(c.uptimeMillis, total)
                                            c.consume()
                                            if (total.getDistance() > viewConfiguration.touchSlop) result = OrbGesture.Swipe
                                        }
                                    }
                                    result
                                }
                                if (first == OrbGesture.Tap) latestTap()
                                if (first == OrbGesture.Tap || first == OrbGesture.Cancel) return@awaitEachGesture
                                val vertical = first == null
                                if (vertical) {
                                    lifted = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                dragging = true
                                var released = false
                                try {
                                    while (true) {
                                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (!c.pressed) {
                                            c.consume()
                                            released = true
                                            break
                                        }
                                        val d = c.positionChange()
                                        total += d
                                        tracker.addPosition(c.uptimeMillis, total)
                                        c.consume()
                                        val range = latestMaxY - latestMinY
                                        if (vertical) {
                                            if (range > 0f) fraction = (fraction + d.y / range).coerceIn(0f, 1f)
                                        } else {
                                            scope.launch { x.snapTo(latestRestX + total.x) }
                                        }
                                    }
                                } finally {
                                    dragging = false
                                    lifted = false
                                    if (vertical) settings.updateSideBarY(fraction)
                                }
                                if (vertical) return@awaitEachGesture
                                val sign = if (latestLeft) 1f else -1f
                                val dist = total.x * sign
                                val velocity = tracker.calculateVelocity().x * sign
                                val switchSide = released &&
                                    ((dist > 24.dp.toPx() && velocity > 800.dp.toPx()) || dist > latestWidth * 0.4f)
                                val tuckAway = released && dist < -6.dp.toPx() &&
                                    (dist < -24.dp.toPx() || velocity < -600.dp.toPx())
                                when {
                                    switchSide -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        settings.updateSideBarLeft(!latestLeft)
                                    }
                                    else -> {
                                        if (tuckAway) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            settings.updateSideBarTucked(true)
                                        }
                                        scope.launch { x.animateTo(latestRestX) }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.matchParentSize().glass(OrbSize / 2))
                    SideSiteIcon(tab, 26.dp)
                }
                // 拖拽形变与悬浮三段式的胶囊一致（按下放大、跟手拉伸、按下处高光）
                val pillHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
                Box(
                    modifier = Modifier
                        .width(OrbSize)
                        .height(PillHeight + statusHeight)
                        .graphicsLayer { applyLiquidDeform(pillHighlight) }
                        .then(pillHighlight.gestureModifier),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(Modifier.matchParentSize().glass(OrbSize / 2))
                    Box(Modifier.matchParentSize().clip(RoundedCornerShape(OrbSize / 2)).then(pillHighlight.modifier))
                    Column(Modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        statusIcons.forEach { icon ->
                            key(icon) {
                                Box(Modifier.size(PillButton, StatusCell), contentAlignment = Alignment.Center) {
                                    // 地址栏图标是 24dp，放大到与胶囊按钮协调（点击区域随之放大）
                                    Box(Modifier.graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }) { statusIcon(icon) }
                                }
                            }
                        }
                        PressIcon(
                            icon = MiuixIcons.Symbol.More.toImageVector(),
                            description = tr("更多"),
                            buttonSize = PillButton,
                            onClick = onMore,
                        )
                        TabIcon(count = tabCount, onClick = onTabs, onLongClick = onHome, buttonSize = PillButton, iconSize = 26.dp)
                        PressIcon(
                            icon = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            description = tr("后退"),
                            enabled = tab.canGoBack || tab.readerActive,
                            buttonSize = PillButton,
                            onClick = onBack,
                        )
                    }
                }
            }

            // ---- 收进边缘后的把手 ----
            if (tucked) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                if (left) cutLeft.roundToInt() else (w - cutRight - 24.dp.toPx()).roundToInt(),
                                groupY().roundToInt(),
                            )
                        }
                        .size(width = 24.dp, height = 72.dp)
                        .graphicsLayer { alpha = 1f - hide() }
                        .systemGestureExclusion()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            settings.updateSideBarTucked(false)
                        }
                        .semantics { contentDescription = tr("展开侧边栏") },
                    contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Box(
                        Modifier
                            .size(width = 6.dp, height = 56.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)),
                    )
                }
            }
        }

        // ---- 首页：平放在底部的胶囊 + 搜索圆钮（圆钮就是下面收起状态的搜索框） ----
        val pillW = PillHeight.px() // 胶囊放倒后，原来的高就是现在的宽
        val homeX = (w - (pillW + GroupGap.px() + orb)) / 2
        val homeOrbX = homeX + pillW + GroupGap.px()
        val homeY = h - navBottom - orb - 16.dp.px()
        if (atHome && barVisible()) {
            val homeScope = rememberCoroutineScope()
            val homeHighlight = remember(homeScope) { InteractiveHighlight(animationScope = homeScope) }
            Box(
                modifier = Modifier
                    .offset { IntOffset(homeX.roundToInt(), homeY.roundToInt()) }
                    // 搜索框完全展开后不再摆放：看不见的按钮也就点不到
                    .layout { measurable, c ->
                        val placeable = measurable.measure(c)
                        layout(placeable.width, placeable.height) {
                            if (expand() < 0.99f) placeable.place(0, 0)
                        }
                    }
                    .width(PillHeight)
                    .height(OrbSize)
                    .graphicsLayer {
                        alpha = 1f - expand().coerceIn(0f, 1f)
                        applyLiquidDeform(homeHighlight)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .then(homeHighlight.gestureModifier),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.matchParentSize().glass(OrbSize / 2))
                Box(Modifier.matchParentSize().clip(RoundedCornerShape(OrbSize / 2)).then(homeHighlight.modifier))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PressIcon(
                        icon = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                        description = tr("后退"),
                        enabled = tab.canGoBack || tab.readerActive,
                        buttonSize = PillButton,
                        onClick = onBack,
                    )
                    TabIcon(count = tabCount, onClick = onTabs, onLongClick = onHome, buttonSize = PillButton, iconSize = 26.dp)
                    PressIcon(
                        icon = MiuixIcons.Symbol.More.toImageVector(),
                        description = tr("更多"),
                        buttonSize = PillButton,
                        onClick = onMore,
                    )
                }
            }
        }

        // ---- 搜索框：首页从右侧搜索圆钮向中央展开；网页里从侧边圆钮展开 ----
        if (searchShown || (atHome && barVisible())) {
            val boxH = OrbSize.px()
            val targetW = minOf(w - cutLeft - cutRight - 24.dp.px(), 560.dp.px())

            fun boxY(e: Float): Float {
                val from = if (atHome) homeY else groupY()
                val to = h - max(ime.getBottom(density).toFloat(), navBottom) - boxH - 8.dp.px()
                return from + (to - from) * e
            }

            Box(
                modifier = Modifier
                    .layout { measurable, c ->
                        val e = expand().coerceIn(0f, 1f)
                        val fromX = if (atHome) homeOrbX else restX
                        val bw = orb + (targetW - orb) * e
                        val bx = fromX + ((w - targetW) / 2 - fromX) * e
                        val placeable = measurable.measure(Constraints.fixed(bw.roundToInt(), boxH.roundToInt()))
                        layout(c.maxWidth, c.maxHeight) { placeable.place(bx.roundToInt(), boxY(e).roundToInt()) }
                    }
                    .then(
                        if (editing) Modifier else Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onStartEdit,
                        ),
                    ),
            ) {
                Box(Modifier.matchParentSize().glass(OrbSize / 2))
                // 首页收起状态：圆钮里只有搜索图标，展开时淡出、换成下面的输入行
                if (atHome && !editing) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp)
                            .graphicsLayer { alpha = 1f - expand().coerceIn(0f, 1f) },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { alpha = expand().coerceIn(0f, 1f) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val engine = settings.allSearchEngines.getOrNull(settings.searchIndex)
                    if (editing && engine != null) {
                        AddressEngineButton(engine = engine, onClick = onEngineClick)
                    } else {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (editing) {
                        AddressField(
                            value = address,
                            onChange = onChange,
                            onGo = onGo,
                            onFocusLost = onFocusLost,
                            modifier = Modifier.weight(1f),
                        )
                        // 与其他地址栏同款：输入框最右侧的「搜索建议」开关
                        Spacer(Modifier.width(6.dp))
                        AddressSuggestButton()
                    } else {
                        Text(
                            text = tr("搜索或输入网址"),
                            fontSize = 15.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            // 右侧让出图标 + 间距的宽度（20 + 8dp），文字相对整个胶囊居中
                            modifier = Modifier.weight(1f).padding(end = 28.dp),
                        )
                    }
                }
            }

            // 快捷输入胶囊贴在搜索框上方
            Box(
                Modifier.layout { measurable, c ->
                    val e = expand().coerceIn(0f, 1f)
                    val placeable = measurable.measure(Constraints(maxWidth = targetW.roundToInt()))
                    onSearchHeight(boxH.roundToInt() + placeable.height)
                    layout(c.maxWidth, c.maxHeight) {
                        if (e > 0.5f) {
                            placeable.place(((w - targetW) / 2).roundToInt(), boxY(e).roundToInt() - placeable.height)
                        }
                    }
                },
            ) { quickChips() }
        }
    }
}

/** 圆钮里的网站图标；无痕标签只用内存里已有的图标，不为它联网或写缓存 */
@Composable
private fun SideSiteIcon(tab: BrowserTab, size: Dp) {
    val icon = if (tab.incognito) {
        FaviconLoader.peek(FaviconLoader.normalize(hostOf(tab.url)))
    } else {
        rememberFavicon(tab.url)
    }
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(6.dp)))
    } else {
        Icon(
            imageVector = MiuixIcons.Symbol.Search.toImageVector(),
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}
