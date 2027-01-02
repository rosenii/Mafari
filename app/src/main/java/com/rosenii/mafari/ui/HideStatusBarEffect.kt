package com.rosenii.mafari.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 「隐藏状态栏」沉浸模式。视频全屏期间不插手（由全屏逻辑管理系统栏）；
 * 退出全屏会把系统栏整个显示出来，这里随后重新隐藏。只撤销自己做过的隐藏。
 */
@Composable
internal fun HideStatusBarEffect(hide: Boolean, videoFullscreen: Boolean) {
    val view = LocalView.current
    val window = view.context.activity()?.window ?: return
    val windowInfo = LocalWindowInfo.current
    val hiddenHere = remember(window) { booleanArrayOf(false) }
    LaunchedEffect(window, hide, videoFullscreen) {
        if (videoFullscreen) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (hide) {
            // 弹窗 / 切后台回来后个别系统会把状态栏放出来：窗口重新获得焦点时再隐藏一次
            snapshotFlow { windowInfo.isWindowFocused }.collect { focused ->
                if (!focused) return@collect
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.statusBars())
                hiddenHere[0] = true
            }
        } else if (hiddenHere[0]) {
            controller.show(WindowInsetsCompat.Type.statusBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            hiddenHere[0] = false
        }
    }
}
