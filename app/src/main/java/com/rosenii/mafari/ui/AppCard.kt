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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 卡片玻璃的取样源。页面背景是静态的，所以不录制图层、不做实时模糊：
 * 无壁纸时是纯色（纯色模糊前后完全一样）；有全局壁纸时是提前模糊好的小图。
 * 折射、高光、材质色和描边仍由 miuix 玻璃绘制。
 */
private class CardBackdrop(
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

/** 二级页面的圆角卡片：参数对齐 miuix Card，开启高级材质时换成 miuix 玻璃。 */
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
        if (onClick == null) {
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
                stroke = GlassEdgeStrokes.forTheme(dark),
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
