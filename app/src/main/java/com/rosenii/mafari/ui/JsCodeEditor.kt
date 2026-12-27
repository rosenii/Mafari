/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantBackdrop

private class SyntaxSpan(color: Int) : ForegroundColorSpan(color)

private val scanner = java.util.concurrent.Executors.newSingleThreadExecutor()

/**
 * 原生 EditText：长脚本下比 Compose 文本框流畅。
 * 语法上色只挂在可见行上，span 数量不随脚本长度增长。
 */
private class JsEditText(context: Context, private val dark: Boolean) : EditText(context) {
    private var tokens: List<JsSyntax.Token> = emptyList()
    private var version = 0
    private var scanned = -1
    private var scanning = -1
    private var indenting = false
    private val rescan = Runnable { scan() }
    private val repaint = Runnable { highlight() }

    init {
        addTextChangedListener(object : TextWatcher {
            private var newlineAt = -1
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                newlineAt = if (!indenting && before == 0 && count == 1 && s[start] == '\n') start else -1
            }

            override fun afterTextChanged(s: Editable) {
                version++
                val at = newlineAt
                newlineAt = -1
                if (at >= 0) {
                    var lineStart = at
                    while (lineStart > 0 && s[lineStart - 1] != '\n') lineStart--
                    val indent = JsSyntax.indentFor(s.subSequence(lineStart, at))
                    if (indent.isNotEmpty()) {
                        indenting = true
                        s.insert(at + 1, indent)
                        indenting = false
                    }
                }
                removeCallbacks(rescan)
                postDelayed(rescan, 150)
            }
        })
    }

    private fun color(kind: JsSyntax.Kind): Int = when (kind) {
        JsSyntax.Kind.Comment -> if (dark) 0xFF7F8C98 else 0xFF6A737D
        JsSyntax.Kind.Str -> if (dark) 0xFF98C379 else 0xFF22863A
        JsSyntax.Kind.Number -> if (dark) 0xFFD19A66 else 0xFFB35C00
        JsSyntax.Kind.Keyword -> if (dark) 0xFFC678DD else 0xFF8E24AA
        JsSyntax.Kind.Literal -> if (dark) 0xFF56B6C2 else 0xFF005CC5
        JsSyntax.Kind.Function -> if (dark) 0xFF61AFEF else 0xFF1565C0
        JsSyntax.Kind.Regex -> if (dark) 0xFFE06C75 else 0xFFC62828
    }.toInt()

    private fun highlight() {
        val layout = layout ?: return
        val editable = text ?: return
        if (height == 0) return
        if (scanned != version) {
            // 旧结果的位置已经对不上：已有的颜色会随编辑自己移动，等新结果回来再重画
            scan()
            return
        }
        // 可见行上下各多染 20 行，小幅滚动时不露白
        val first = (layout.getLineForVertical(scrollY) - 20).coerceAtLeast(0)
        val last = (layout.getLineForVertical(scrollY + height) + 20).coerceAtMost(layout.lineCount - 1)
        val from = layout.getLineStart(first)
        val to = layout.getLineEnd(last).coerceAtMost(editable.length)
        editable.getSpans(0, editable.length, SyntaxSpan::class.java).forEach(editable::removeSpan)
        // 二分找到第一个结束位置进入可见区的记号
        var lo = 0
        var hi = tokens.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (tokens[mid].end <= from) lo = mid + 1 else hi = mid
        }
        while (lo < tokens.size && tokens[lo].start < to) {
            val t = tokens[lo++]
            if (t.end <= editable.length) {
                editable.setSpan(SyntaxSpan(color(t.kind)), t.start, t.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    /** 整篇扫描放到后台线程；回来时内容又变了就丢弃（新的扫描已经排上） */
    private fun scan() {
        val target = version
        if (scanning == target) return
        scanning = target
        val snapshot = text?.toString().orEmpty()
        scanner.execute {
            val result = JsSyntax.tokenize(snapshot)
            post {
                if (target == version) {
                    tokens = result
                    scanned = target
                    highlight()
                }
            }
        }
    }

    private fun scheduleRepaint() {
        removeCallbacks(repaint)
        postDelayed(repaint, 32)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        scheduleRepaint()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        scheduleRepaint()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(rescan)
        removeCallbacks(repaint)
        super.onDetachedFromWindow()
    }
}

/** 全屏脚本编辑器：顶部「取消」/「保存」。[onSave] 把编辑结果交回调用方。 */
@Composable
internal fun JsEditorScreen(initial: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val dark = isAppDarkTheme()
    val surface = MiuixTheme.colorScheme.surface
    val textColor = MiuixTheme.colorScheme.onSurface.toArgb()
    val holder = remember { arrayOfNulls<JsEditText>(1) }
    val discardArmedAt = remember { longArrayOf(0L) }
    val context = androidx.compose.ui.platform.LocalContext.current

    // 改过内容时，2 秒内点两次（或返回两次）才放弃，防止误触丢稿
    fun cancel() {
        val changed = holder[0]?.text?.toString()?.let { it != initial } == true
        val now = android.os.SystemClock.elapsedRealtime()
        if (changed && now - discardArmedAt[0] > 2_000L) {
            discardArmedAt[0] = now
            Toast.makeText(context, tr("再操作一次放弃修改"), Toast.LENGTH_SHORT).show()
        } else {
            onCancel()
        }
    }

    Dialog(
        onDismissRequest = { cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        // 弹窗是独立窗口：按钮的玻璃材质就地采样编辑页自己的底色
        val backdrop = rememberLayerBackdrop()
        val liquid = rememberKyantBackdrop()
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop).kyantLayerBackdrop(liquid).background(surface))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                CompositionLocalProvider(
                    LocalPageGlassBackdrop provides backdrop,
                    LocalLiquidBackdrop provides liquid,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LiquidGlassPillButton(text = tr("取消"), onClick = { cancel() }, backdrop = liquid)
                        Text("JavaScript", fontSize = 16.sp, color = MiuixTheme.colorScheme.onSurface)
                        LiquidGlassPillButton(
                            text = tr("保存"),
                            onClick = { onSave(holder[0]?.text?.toString() ?: initial) },
                            backdrop = liquid,
                            role = LiquidRole.Primary,
                        )
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { ctx ->
                        JsEditText(ctx, dark).apply {
                            holder[0] = this
                            // 长文本不进实例状态，避免超出 Binder 上限
                            isSaveEnabled = false
                            typeface = Typeface.MONOSPACE
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                            setTextColor(textColor)
                            background = null
                            gravity = Gravity.TOP or Gravity.START
                            val pad = (12 * resources.displayMetrics.density).toInt()
                            setPadding(pad, pad / 2, pad, pad)
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
                            isVerticalScrollBarEnabled = true
                            setText(initial)
                            setSelection(0)
                            postDelayed({
                                requestFocus()
                                (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                                    .showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                            }, 200)
                        }
                    },
                )
            }
        }
    }
}
