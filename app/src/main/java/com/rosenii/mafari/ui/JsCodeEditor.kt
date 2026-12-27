/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

import com.rosenii.mafari.data.BLUR_OFF
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Close1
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
    private var repaintPending = false
    private val visible = android.graphics.Rect()
    private val repaint = Runnable { repaintPending = false; highlight() }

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
        // 滚动由外层 ScrollView 负责，这里按实际露出的区域算可见行
        if (!getLocalVisibleRect(visible)) return
        val first = (layout.getLineForVertical(visible.top - totalPaddingTop) - 40).coerceAtLeast(0)
        val last = (layout.getLineForVertical(visible.bottom - totalPaddingTop) + 40).coerceAtMost(layout.lineCount - 1)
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

    /** 节流而非防抖：惯性滑动途中也持续上色 */
    fun scheduleRepaint() {
        if (repaintPending) return
        repaintPending = true
        postDelayed(repaint, 48)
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
        repaintPending = false
        super.onDetachedFromWindow()
    }
}

/** 外层滚动容器：原生跟手与惯性滑动；光标定位时避开顶栏、底部导航条与悬浮按钮 */
private class EditorScrollView(context: Context) : ScrollView(context) {
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: android.graphics.Rect): Int {
        val top = scrollY + paddingTop
        val bottom = scrollY + height - paddingBottom
        return when {
            rect.top < top -> rect.top - top
            rect.bottom > bottom -> rect.bottom - bottom
            else -> 0
        }
    }
}

/** 从 [from] 起向后 / 向前查找（忽略大小写，到头后回绕）；找不到返回 -1 */
private fun findIn(text: String, query: String, from: Int, forward: Boolean): Int {
    if (query.isEmpty()) return -1
    return if (forward) {
        text.indexOf(query, from, ignoreCase = true).takeIf { it >= 0 } ?: text.indexOf(query, 0, ignoreCase = true)
    } else {
        val before = if (from >= 0) text.lastIndexOf(query, from, ignoreCase = true) else -1
        before.takeIf { it >= 0 } ?: text.lastIndexOf(query, ignoreCase = true)
    }
}

/** 全屏脚本编辑器：渐进模糊顶栏（取消 / 保存）+ 搜索悬浮按钮。[onSave] 把编辑结果交回调用方。 */
@Composable
internal fun JsEditorScreen(initial: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val dark = isAppDarkTheme()
    val textColor = MiuixTheme.colorScheme.onSurface.toArgb()
    val holder = remember { arrayOfNulls<JsEditText>(1) }
    val discardArmedAt = remember { longArrayOf(0L) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val blurMode = LocalBlurMode.current
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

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

    fun find(forward: Boolean) {
        val edit = holder[0] ?: return
        val body = edit.text?.toString().orEmpty()
        val from = if (forward) edit.selectionEnd.coerceAtLeast(0) else edit.selectionStart - 1
        val at = findIn(body, query, from, forward)
        if (at < 0) {
            Toast.makeText(context, tr("未找到「{0}」", query), Toast.LENGTH_SHORT).show()
            return
        }
        showSearch = false
        // 等对话框收起、焦点回到编辑页后再选中并滚动到位
        edit.postDelayed({
            edit.requestFocus()
            val end = (at + query.length).coerceAtMost(edit.length())
            edit.setSelection(at.coerceAtMost(end), end)
            edit.bringPointIntoView(at)
        }, 300)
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
        // 采样层只录页面内容，顶栏与悬浮按钮在录制层之外
        val backdrop = rememberLayerBackdrop()
        val liquidBackdrop = rememberKyantBackdrop()
        val glass = rememberGlassActive(blurMode != BLUR_OFF)
        val liquid = if (glass) liquidBackdrop else null
        val scrollBehavior = MiuixScrollBehavior()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CompositionLocalProvider(
            LocalLiquidBackdrop provides liquid,
            LocalPageGlassBackdrop provides if (glass) backdrop else null,
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    PageGlassTopBar(
                        title = "JavaScript",
                        backdrop = backdrop,
                        glass = glass,
                        scrollBehavior = scrollBehavior,
                        onBack = { cancel() },
                        expandable = false,
                        backButton = {
                            LiquidGlassButton(onClick = { cancel() }, backdrop = liquid, modifier = Modifier.padding(start = 8.dp)) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Close1.toImageVector(),
                                    contentDescription = tr("取消"),
                                    modifier = Modifier.size(22.dp),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        },
                        actions = {
                            LiquidGlassButton(
                                onClick = { onSave(holder[0]?.text?.toString() ?: initial) },
                                backdrop = liquid,
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Ok.toImageVector(),
                                    contentDescription = tr("保存"),
                                    modifier = Modifier.size(22.dp),
                                    tint = MiuixTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                },
                floatingActionButton = {
                    LiquidGlassFab(
                        onClick = { showSearch = true },
                        backdrop = liquid,
                        modifier = Modifier.navigationBarsPadding().imePadding(),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                            contentDescription = tr("搜索"),
                            modifier = Modifier.size(24.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            ) { innerPadding ->
                val density = LocalDensity.current
                val topPx = with(density) { innerPadding.calculateTopPadding().roundToPx() }
                val bottomPx = with(density) { (navBottom + 88.dp).roundToPx() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .kyantLayerBackdrop(liquidBackdrop)
                        .pageBackground(),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize().imePadding(),
                        factory = { ctx ->
                            val edit = JsEditText(ctx, dark).apply {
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
                                setText(initial)
                                setSelection(0)
                                postDelayed({
                                    requestFocus()
                                    (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                                        .showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                                }, 200)
                            }
                            EditorScrollView(ctx).apply {
                                isFillViewport = true
                                clipToPadding = false
                                addView(edit, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                                setOnScrollChangeListener { _, _, y, _, _ ->
                                    edit.scheduleRepaint()
                                    // 原生 View 的滚动不走 nestedScroll，手动告诉顶栏内容已滚到下面，渐进模糊才会显示
                                    scrollBehavior.state.contentOffset = -y.toFloat()
                                }
                                // 键盘弹出 / 收起后让光标仍可见
                                addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                                    if (bottom - top < oldBottom - oldTop) post { edit.bringPointIntoView(edit.selectionEnd) }
                                }
                            }
                        },
                        update = { it.setPadding(0, topPx, 0, bottomPx) },
                    )
                }
                CompositionLocalProvider(LocalDialogInScaffold provides true) { AppGlassDialog(
                    show = showSearch,
                    title = tr("搜索"),
                    backdrop = if (glass) backdrop else null,
                    onDismissRequest = { showSearch = false },
                ) {
                    Column {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            label = tr("查找内容"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { find(true) }),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AppDialogButton(onClick = { find(false) }, modifier = Modifier.weight(1f)) {
                                Text(tr("上一个"), style = MiuixTheme.textStyles.button)
                            }
                            AppDialogButton(onClick = { find(true) }, modifier = Modifier.weight(1f)) {
                                Text(tr("下一个"), style = MiuixTheme.textStyles.button)
                            }
                        }
                    }
                } }
            }
        }
    }
}
