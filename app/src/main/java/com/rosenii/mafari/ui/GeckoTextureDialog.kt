package com.rosenii.mafari.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rosenii.mafari.engine.gecko.GeckoDebug
import com.rosenii.mafari.i18n.tr
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Gecko 内核下选了非纯色高级材质时，询问是否把网页渲染方式改为 TextureView，并列出优缺点。 */
@Composable
internal fun GeckoTextureDialog(show: Boolean, backdrop: Backdrop?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AppGlassDialog(
        show = show,
        title = tr("切换至 TextureView？"),
        backdrop = backdrop,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                ProsConsBlock(
                    heading = tr("优点"),
                    color = MiuixTheme.colorScheme.primary,
                    lines = listOf(
                        tr("底栏 / 弹窗可以采样网页，显示毛玻璃效果"),
                        tr("界面动画更自然，减少网页错位"),
                    ),
                )
                ProsConsBlock(
                    heading = tr("缺点"),
                    color = MiuixTheme.colorScheme.error,
                    lines = listOf(
                        tr("更耗电，延迟略高，滑动跟手性变差"),
                        tr("切回前台时可能短暂黑屏"),
                        tr("「请求高刷新率」不再起作用"),
                    ),
                )
                Text(
                    text = tr("只对新打开的标签页生效。之后可在「设置 → 高级 → Gecko 调试 → 渲染方式」中修改。"),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppDialogButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(text = tr("暂不切换"), style = MiuixTheme.textStyles.button)
                }
                AppDialogButton(
                    onClick = {
                        GeckoDebug.updateRenderBackend(GeckoDebug.RENDER_TEXTURE)
                        Toast.makeText(context, tr("已切换，新打开的标签页生效"), Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(text = tr("切换"), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun ProsConsBlock(heading: String, color: Color, lines: List<String>) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(text = heading, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
        lines.forEach {
            Text(
                text = "• $it",
                fontSize = 15.sp,
                lineHeight = 21.sp,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
