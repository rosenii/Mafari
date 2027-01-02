/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.data.BLUR_OFF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 卡片玻璃的取样源。页面背景是静态的，所以不录制图层、不做实时模糊：
 * 无壁纸时是纯色（纯色模糊前后完全一样）；有全局壁纸时是提前模糊好的小图。
 * 折射、高光、材质色和描边仍由 miuix 玻璃绘制。
 */
internal class CardBackdrop(
    private val surface: Color,
    private val image: ImageBitmap?,
    private val scrim: Color?,
    private val overlay: Color?,
    private val page: CardPage?,
) : Backdrop {
    // 纯色与卡片位置无关，滑动 / 转场时玻璃不用重新录制
    override val isCoordinatesDependent: Boolean = image != null

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        // 铺得比录制区大一圈，盖住取样留白
        drawRect(surface, topLeft = Offset(-size.width, -size.height), size = Size(size.width * 3f, size.height * 3f))
        val bitmap = image ?: return
        val card = coordinates?.takeIf { it.isAttached } ?: return
        val root = page?.coordinates?.takeIf { it.isAttached } ?: card.findRootCoordinates()
        // 相对本页取位置，页面转场平移时画面保持不变
        val position = root.localPositionOf(card, Offset.Zero)
        val area = root.size
        val cover = max(area.width.toFloat() / bitmap.width, area.height.toFloat() / bitmap.height)
        val width = (bitmap.width * cover).roundToInt()
        val height = (bitmap.height * cover).roundToInt()
        val left = ((area.width - width) / 2f - position.x).roundToInt()
        val top = ((area.height - height) / 2f - position.y).roundToInt()
        val inverse = 1f / downscaleFactor.coerceAtLeast(1f)
        scale(inverse, inverse, pivot = Offset.Zero) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(width, height),
                filterQuality = FilterQuality.Low,
            )
            val topLeft = Offset(left.toFloat(), top.toFloat())
            val drawn = Size(width.toFloat(), height.toFloat())
            scrim?.let { drawRect(it, topLeft, drawn) }
            overlay?.let { drawRect(it, topLeft, drawn) }
        }
    }
}

/** 一屏内所有卡片共用的取样参数；[scrim] / [overlay] 与整页背景保持一致。 */
internal data class CardGlass(val surface: Color, val image: ImageBitmap?, val scrim: Boolean, val overlay: Color?)

/** null（高级材质选「纯色」/ 系统不支持 / 底图还没生成好 / sheet 与弹窗内）时卡片退回 miuix 原生 Card。 */
internal val LocalCardGlass = compositionLocalOf<CardGlass?> { null }

/**
 * 页面内容里的小控件（分组收起 / 展开按钮等）的取样参数，只跟随「高级材质」，与卡片开关无关。
 * 这些控件位于页面录制层内部，不能采样页面层（会采到自己），只能用静态底图。
 */
internal val LocalControlGlass = compositionLocalOf<CardGlass?> { null }

/** [LocalControlGlass] 对应的静态取样源；纯色模式 / 底图未就绪 / sheet 内为 null。 */
@Composable
internal fun rememberControlBackdrop(): Backdrop? {
    val glass = LocalControlGlass.current ?: return null
    val page = LocalCardPage.current
    val scrimColor = WallpaperBlurCache.scrimColor(isAppDarkTheme())
    return remember(glass, page, scrimColor) {
        CardBackdrop(
            surface = glass.surface,
            image = glass.image,
            scrim = scrimColor.takeIf { glass.scrim },
            overlay = glass.overlay,
            page = page,
        )
    }
}

/** sheet / 弹窗内为 true：卡片保持 miuix Card，不透出页面壁纸。 */
internal val LocalCardInOverlay = compositionLocalOf { false }

/** 卡片边缘高光选项，取值同 AppSettings.cardEdgeStroke。 */
internal val LocalCardEdge = compositionLocalOf { 0 }

/** 下标 1..6 对应的官方预设，顺序与设置项一致。 */
private val CardEdgePresets = listOf(
    GlassEdgeStrokes.BigLight,
    GlassEdgeStrokes.MiddleLight,
    GlassEdgeStrokes.SmallLight,
    GlassEdgeStrokes.BigDark,
    GlassEdgeStrokes.MiddleDark,
    GlassEdgeStrokes.SmallDark,
)

/** null 表示关闭。 */
@Composable
private fun cardEdgeStroke(): EdgeStroke? = when (val option = LocalCardEdge.current) {
    0 -> GlassEdgeStrokes.forTheme(isAppDarkTheme())
    else -> CardEdgePresets.getOrNull(option - 1)
}

/** miuix GlassCard 没有 stroke 参数，这里在卡片内容之上补画边缘高光（不采样背景）。 */
@Composable
private fun Modifier.cardEdge(stroke: EdgeStroke?): Modifier {
    val shape = rememberSquircleShape(GlassShape(CardDefaults.CornerRadius))
    if (stroke == null) return this
    return drawWithContent {
        drawContent()
        drawEdgeStroke(shape, stroke)
    }
}

/** 当前二级页面的根布局（不是快照状态：只在绘制时读）。 */
internal class CardPage {
    var coordinates: LayoutCoordinates? = null
}

internal val LocalCardPage = compositionLocalOf<CardPage?> { null }

/**
 * [enabled] 跟随「高级材质」选项。有全局壁纸时：开了壁纸模糊就直接复用缓存图，
 * 否则按当前材质的模糊半径在后台模糊一张小图。
 */
@Composable
internal fun rememberCardGlass(enabled: Boolean, wallpaper: GlobalWallpaper?, preBlurred: Boolean): CardGlass? {
    val surface = MiuixTheme.colorScheme.surface
    val dark = isAppDarkTheme()
    val radiusDp = GlassLook.material(dark)?.blurRadius?.value
        ?: (GlassLook.style(dark).blur.small / GlassDefaults.SourceDensity)
    val source = wallpaper?.bitmap?.takeIf { enabled }
    val image by produceState<ImageBitmap?>(null, source, preBlurred, radiusDp) {
        value = when {
            source == null -> null
            preBlurred -> source
            else -> withContext(Dispatchers.Default) {
                runCatching { WallpaperBlurCache.blur(source.asAndroidBitmap(), radiusDp).asImageBitmap() }.getOrNull()
            }
        }
    }
    if (!enabled) return null
    if (wallpaper == null) return CardGlass(surface, null, false, null)
    val ready = image ?: return null
    return CardGlass(surface, ready, wallpaper.scrim, wallpaper.overlay)
}

/**
 * 二级页面的圆角卡片，参数对齐 miuix Card：
 * - 有 [LocalCardGlass]（开启卡片高级材质）：自绘玻璃卡片；
 * - 没有，非纯色模式且设置了全局壁纸：miuix 原生 GlassCard（半透明填充，不采样背景）；
 * - 其余：miuix Card。
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = CardDefaults.InsideMargin,
    showIndication: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardGlass = LocalCardGlass.current
    if (cardGlass == null) {
        // 纯色模式（系统低于 Android 13 时 blurMode 也恒为 BLUR_OFF）一律用 miuix Card
        val useGlassCard = LocalBlurMode.current != BLUR_OFF &&
            LocalGlobalWallpaper.current != null &&
            !LocalCardInOverlay.current
        if (useGlassCard) {
            // GlassCard 默认底色很淡（深色主题约 8%），壁纸没模糊时几乎看不见，文字也读不清
            val wallpaper = LocalGlobalWallpaper.current
            val surface = MiuixTheme.colorScheme.surfaceContainer
            val glassColors = when {
                // 壁纸原样显示（未开壁纸模糊）时接近不透明，避免太透
                wallpaper?.blurred == false -> GlassCardDefaults.colors(color = surface.copy(alpha = 0.95f))
                LocalWallpaperPreBlurred.current || wallpaper?.scrim == true -> GlassCardDefaults.colors()
                else -> GlassCardDefaults.colors(color = surface.copy(alpha = 0.75f))
            }
            val edged = modifier.cardEdge(cardEdgeStroke())
            if (onClick == null) {
                GlassCard(
                    modifier = edged,
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = insideMargin,
                    colors = glassColors,
                    content = content,
                )
            } else {
                GlassCard(
                    modifier = edged,
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = insideMargin,
                    colors = glassColors,
                    showIndication = showIndication,
                    onClick = onClick,
                    content = content,
                )
            }
        } else if (onClick == null) {
            Card(modifier = modifier, insideMargin = insideMargin, content = content)
        } else {
            Card(
                modifier = modifier,
                insideMargin = insideMargin,
                showIndication = showIndication,
                onClick = onClick,
                content = content,
            )
        }
        return
    }
    val dark = isAppDarkTheme()
    val radius = CardDefaults.CornerRadius
    val page = LocalCardPage.current
    val scrimColor = WallpaperBlurCache.scrimColor(dark)
    val backdrop = remember(cardGlass, page, scrimColor) {
        CardBackdrop(
            surface = cardGlass.surface,
            image = cardGlass.image,
            scrim = scrimColor.takeIf { cardGlass.scrim },
            overlay = cardGlass.overlay,
            page = page,
        )
    }
    // 取样源本身已经是纯色 / 模糊图，玻璃里的实时模糊半径归零，省掉整套降采样与模糊 pass
    val baseStyle = GlassLook.style(dark)
    val style = remember(baseStyle) { baseStyle.copy(blur = baseStyle.blur.copy(small = 0f)) }
    val baseMaterial = GlassLook.material(dark)
    val material = remember(baseMaterial) { baseMaterial?.copy(blurRadius = 0.dp) }
    val interaction = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    Column(
        modifier = modifier
            .glassPanel(
                backdrop = backdrop,
                shape = GlassShape(radius),
                style = style,
                material = material,
                stroke = cardEdgeStroke(),
                // 长列表里卡片紧挨滚动容器边缘，不画投影，避免圆角处被裁出灰角
                shadow = null,
                shading = GlassLook.shading(),
            )
            .squircleClip(radius)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = if (showIndication) indication else null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(insideMargin),
        content = content,
    )
}
