/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rosenii.mafari.browser.HOME_QUICK_ROWS_MAX
import com.rosenii.mafari.data.AppSettings
import com.rosenii.mafari.data.HOME_DOWNLOADS
import com.rosenii.mafari.data.HOME_FAV_ROWS_MAX
import com.rosenii.mafari.data.HOME_GROUP_ROWS_MAX
import com.rosenii.mafari.data.HOME_PRIVACY
import com.rosenii.mafari.data.HOME_RECENT
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 一级项：标题 + 当前值；子菜单列出全部选项。 */
private fun choice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) = DropdownItem(
    text = title,
    summary = options.getOrNull(selected),
    children = options.mapIndexed { i, label ->
        DropdownItem(text = label, selected = i == selected, onClick = { onSelect(i) })
    },
)

/** 「显示 1..max 行 / 不显示」；rows = 0 表示不显示。 */
private fun rowsChoice(title: String, rows: Int, max: Int, update: (Int) -> Unit) = choice(
    title = title,
    options = (1..max).map { tr("显示{0}行", it) } + tr("不显示"),
    selected = if (rows == 0) max else rows - 1,
    onSelect = { update(if (it >= max) 0 else it + 1) },
)

/** 首页编辑态左上角的「+」：与「定制主页」弹窗同一组选项，做成 miuix 级联菜单。 */
@Composable
internal fun HomeCustomizeButton(
    settings: AppSettings,
    liquid: com.kyant.backdrop.Backdrop?,
    backdrop: Backdrop?,
) {
    val showHide = listOf(tr("显示"), tr("隐藏"))
    val entries = listOf(
        DropdownEntry(
            listOfNotNull(
                choice(tr("主页样式"), listOf(tr("现代"), tr("经典")), if (settings.homeClassic) 1 else 0) {
                    settings.updateHomeClassic(it == 1)
                },
                choice(tr("LOGO 标识"), showHide, if (settings.homeShowLogo) 0 else 1) {
                    settings.updateHomeShowLogo(it == 0)
                },
                rowsChoice(tr("快捷菜单"), settings.homeQuickRows, HOME_QUICK_ROWS_MAX, settings::updateHomeQuickRows).takeIf { !settings.homeClassic },
                rowsChoice(tr("个人收藏"), settings.homeFavRows, HOME_FAV_ROWS_MAX, settings::updateHomeFavRows),
                rowsChoice(tr("书签分组"), settings.homeGroupRows, HOME_GROUP_ROWS_MAX, settings::updateHomeGroupRows).takeIf { !settings.homeClassic },
            ),
        ),
        DropdownEntry(
            listOf(
                HOME_PRIVACY to tr("隐私报告"),
                HOME_RECENT to tr("最近浏览"),
                HOME_DOWNLOADS to tr("下载项"),
            ).map { (kind, label) ->
                choice(label, showHide, if (settings.isHomeShown(kind)) 0 else 1) {
                    settings.updateHomeShow(kind, it == 0)
                }
            },
        ),
    )
    // 按钮在网页内容层里面：采样源只能用旁路的壁纸层（没有壁纸就是实色底），不能继承页面层，否则递归采样
    CompositionLocalProvider(LocalPageGlassBackdrop provides backdrop) {
        AppIconCascadingMenu(
            entries = entries,
            liquid = liquid,
            backdrop = backdrop,
            size = 40.dp,
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Add.toImageVector(),
                contentDescription = tr("定制主页"),
                modifier = Modifier.size(22.dp),
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
    }
}
