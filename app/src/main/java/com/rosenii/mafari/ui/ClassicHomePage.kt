/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rosenii.mafari.data.Favorite
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val COLUMNS = 5
private val ICON_CIRCLE = 48.dp
private val CELL_HEIGHT = 76.dp

/** 经典主页：居中 LOGO + 空白胶囊搜索框 + 圆形图标收藏。 */
@Composable
internal fun ClassicHomePage(
    scrollState: ScrollState,
    wallpaper: ImageBitmap?,
    wallpaperBackdrop: LayerBackdrop?,
    liquidBackdrop: com.kyant.backdrop.Backdrop?,
    blurEnabled: Boolean,
    showLogo: Boolean,
    favorites: List<Favorite>,
    favRows: Int,
    bottomPadding: Dp,
    editing: Boolean,
    onToggleEdit: () -> Unit,
    onSearch: () -> Unit,
    onPullProgress: (Float) -> Unit,
    onPullCancel: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenBookmarks: () -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onEdit: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    val editingNow by rememberUpdatedState(editing)
    val toggle by rememberUpdatedState(onToggleEdit)
    val guard: (() -> Unit) -> (() -> Unit) = { it }
    val pullSearch = rememberHomePullSearch(
        scrollState = scrollState,
        blocked = { editingNow },
        onPullDown = onSearch,
        onPullProgress = onPullProgress,
        onPullCancel = onPullCancel,
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(pullSearch.connection)
            // 吸收空白处点击，避免穿透到下层网页；编辑态下顺便退出编辑
            .pointerInput(Unit) { detectTapGestures { if (editingNow) toggle() } },
    ) {
        val topSpace = maxHeight * 0.24f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(pullSearch.shift)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = topSpace, bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showLogo) {
                GlassLogoText("Mafari", fontSize = 48, wallpaper = wallpaper)
                Spacer(Modifier.height(20.dp))
            }
            // 搜索框与首页卡片用同一套材质：跟随「高级材质」（液态玻璃 / 模糊 / 纯色）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .homeGlass(wallpaperBackdrop, blurEnabled, wallpaper != null, liquidBackdrop, radius = 23)
                    .clip(CircleShape)
                    .clickable(onClick = onSearch),
            ) {
                HomeOutlineOverlay(hasWallpaper = wallpaper != null, radius = 23.dp)
            }
            if (favRows > 0) {
                Spacer(Modifier.height(24.dp))
                val capacity = favRows * COLUMNS
                val overflow = favorites.size > capacity
                ReorderTileGrid(
                    items = if (overflow) favorites.take(capacity - 1) else favorites,
                    columns = COLUMNS,
                    gap = 8.dp,
                    cellHeight = { CELL_HEIGHT },
                    editing = editing,
                    guard = guard,
                    onTap = { index, favorite, isEditing -> if (isEditing) onEdit(index) else onOpen(favorite.url) },
                    onToggleEdit = onToggleEdit,
                    onMove = onMove,
                    onPress = { _, favorite -> com.rosenii.mafari.engine.webview.WebViewSpeculative.onLikelyNavigation(favorite.url) },
                    hasTrailing = overflow || editing,
                    trailing = { mod ->
                        ClassicCell(
                            label = if (overflow) tr("更多") else tr("添加"),
                            modifier = mod.clickable { if (overflow) onOpenBookmarks() else onAdd() },
                        ) {
                            Text(if (overflow) "…" else "+", fontSize = 22.sp, color = Color.Black.copy(alpha = 0.75f))
                        }
                    },
                ) { favorite, index, mod ->
                    Box(modifier = mod) {
                        ClassicCell(label = favorite.name, modifier = Modifier.fillMaxWidth()) {
                            FaviconBadge(url = favorite.url, size = 34.dp, corner = 17.dp)
                        }
                        if (editing) TileRemoveBadge(onClick = { onRemove(index) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicCell(label: String, modifier: Modifier, icon: @Composable () -> Unit) {
    Column(
        modifier = modifier.height(CELL_HEIGHT),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(ICON_CIRCLE)
                .clip(CircleShape)
                // 深浅色下都用白底圆，配一圈很淡的描边，和截图一致
                .background(Color.White)
                .border(0.5.dp, Color.Black.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Text(
            text = label,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
