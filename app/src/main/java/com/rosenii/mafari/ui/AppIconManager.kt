/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import com.rosenii.mafari.i18n.tr

import com.rosenii.mafari.R
import com.rosenii.mafari.appContainer
import com.rosenii.mafari.data.AppSettings
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes

/** 桌面图标组件。下标与 [AppIconManager.ICONS] 对应，alias 名与 AndroidManifest 里的 activity-alias 一致。 */
data class AppIconOption(
    val label: String,
    val alias: String,
    @DrawableRes val preview: Int,
)

object AppIconManager {

    /**
     * 全部桌面图标组件。前 [CHOICE_COUNT] 个是设置里可选的；其中默认 / 多彩 / 极简的入口自带深浅两套资源，
     * 系统切换深浅色时组件不变。中间三个是旧版本的深色入口（只为升级后能停用它们），最后三个是固定浅色入口。
     */
    val ICONS = listOf(
        AppIconOption(tr("默认"), "IconDefaultV3", R.drawable.icon_preview_default),
        AppIconOption(tr("多彩"), "IconColorfulV2", R.drawable.icon_preview_colorful),
        AppIconOption(tr("极简"), "IconMinimalV2", R.drawable.icon_preview_minimal),
        AppIconOption(tr("经典"), "IconClassicV3", R.drawable.icon_preview_classic),
        AppIconOption(tr("深蓝"), "IconDeepBlueV3", R.drawable.icon_preview_deepblue),
        AppIconOption(tr("深色"), "IconDarkV2", R.drawable.icon_preview_dark),
        AppIconOption(tr("极暗"), "IconUltraDarkV2", R.drawable.icon_preview_ultradark),
        AppIconOption(tr("默认"), "IconDefaultLight", R.drawable.icon_preview_default),
        AppIconOption(tr("多彩"), "IconColorfulLight", R.drawable.icon_preview_colorful),
        AppIconOption(tr("极简"), "IconMinimalLight", R.drawable.icon_preview_minimal),
    )

    private const val DEFAULT = 0
    private const val CLASSIC = 3

    /** 固定浅色入口相对可选图标下标的偏移 */
    private const val LIGHT_OFFSET = 7

    /** 设置里可选的图标个数（ICONS 的前几个） */
    const val CHOICE_COUNT = 4

    /** 设置里展示的可选图标 */
    val CHOICES: List<AppIconOption> get() = ICONS.take(CHOICE_COUNT)

    /** 应启用的入口。只取决于用户的设置，与当前深浅色无关；经典没有深色版，始终用同一个。 */
    fun effective(choice: Int, follow: Boolean): Int {
        val c = choice.coerceIn(0, CHOICE_COUNT - 1)
        return if (follow || c == CLASSIC) c else c + LIGHT_OFFSET
    }

    /** 用户刚在设置里改过图标、还没应用到桌面：主界面下次退到后台时应用 */
    @Volatile var pendingUserChange = false

    /** 按设置把桌面入口同步到应该启用的那个（已一致则不动）。 */
    fun sync(context: Context, settings: AppSettings = context.appContainer.settings) {
        val wanted = effective(settings.appIcon, settings.appIconFollowTheme)
        if (current(context) != wanted) apply(context, wanted)
    }

    /** 启用选中的 alias、停用其余的。DONT_KILL_APP 避免系统直接杀进程。 */
    fun apply(context: Context, index: Int) {
        val pm = context.packageManager
        val target = index.coerceIn(0, ICONS.lastIndex)
        // 先启用目标再停用其他，保证任何时刻桌面上至少有一个入口
        ICONS.forEachIndexed { i, icon ->
            if (i == target) setState(pm, context, icon.alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        }
        ICONS.forEachIndexed { i, icon ->
            if (i != target) setState(pm, context, icon.alias, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
    }

    /** 实际生效的是哪一个（以系统组件状态为准）；没有任何显式启用时为默认。 */
    fun current(context: Context): Int {
        val pm = context.packageManager
        val idx = ICONS.indexOfFirst { icon ->
            pm.getComponentEnabledSetting(component(context, icon.alias)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        return if (idx >= 0) idx else DEFAULT
    }

    // alias 在清单里以 ".Xxx" 声明，相对 namespace（与 applicationId 相同）
    private fun component(context: Context, alias: String) =
        ComponentName(context.packageName, "com.rosenii.mafari.$alias")

    private fun setState(pm: PackageManager, context: Context, alias: String, state: Int) {
        runCatching {
            pm.setComponentEnabledSetting(component(context, alias), state, PackageManager.DONT_KILL_APP)
        }
    }
}
