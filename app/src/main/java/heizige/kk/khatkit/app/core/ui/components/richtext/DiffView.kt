package heizige.kk.khatkit.app.core.ui.components.richtext

import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import heizige.kk.khatkit.app.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach

internal val DiffAddedColor = Color(0xFF4CAF50)
internal val DiffRemovedColor = Color(0xFFEF5350)

/** unified diff 的增删行数统计 */
internal data class DiffStats(val additions: Int, val deletions: Int)

internal fun parseDiffStats(diff: String): DiffStats {
    var additions = 0
    var deletions = 0
    diff.lineSequence().forEach { line ->
        when {
            line.startsWith("+++") || line.startsWith("---") -> {}
            line.startsWith("+") -> additions++
            line.startsWith("-") -> deletions++
        }
    }
    return DiffStats(additions, deletions)
}

/**
 * 渲染 unified diff 文本, 按行前缀着色, 支持横向滚动; 纵向滚动由调用方容器提供
 *
 * @param maxLines 最多渲染的行数, 超出部分折叠为一行提示
 * @param showFileHeader 是否渲染开头的 `---`/`+++` 文件头
 */
@Composable
fun DiffView(
    diff: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    showFileHeader: Boolean = true,
) {
    val allLines = remember(diff, showFileHeader) {
        val lines = diff.lines()
        if (!showFileHeader && lines.size >= 2 &&
            lines[0].startsWith("---") && lines[1].startsWith("+++")
        ) {
            lines.drop(2)
        } else {
            lines
        }
    }
    val lines = remember(allLines, maxLines) { allLines.take(maxLines) }
    val truncated = allLines.size - lines.size
    val horizontalState = rememberScrollState()

    Column(
        modifier = modifier
            .clip(MochiTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .mochiScrollFadeMask(horizontalState, vertical = false)
            .horizontalScroll(horizontalState, flingBehavior = MochiScrollDefaults.flingBehavior())
            .width(IntrinsicSize.Max)
            .padding(vertical = 4.dp),
    ) {
        lines.fastForEach { line ->
            DiffLine(line)
        }
        if (truncated > 0) {
            Text(
                text = pluralStringResource(R.plurals.diff_hidden_lines, truncated, truncated),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                fontFamily = FontFamily.Monospace,
                fontSize = MochiTheme.textStyles.labelSmall.fontSize,
                lineHeight = MochiTheme.textStyles.labelSmall.lineHeight,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

// IntrinsicSize.Max 会用最长行测量宽度，超长行会超出 Compose Constraints 的范围。
internal fun diffPreviewEnd(line: String): Int = when {
    line.length <= 1000 -> line.length
    line[999].isHighSurrogate() -> 999
    else -> 1000
}

@Composable
private fun DiffLine(line: String) {
    val end = diffPreviewEnd(line)
    val omitted = remember(line) { line.codePointCount(end, line.length) }
    val (textColor, background) = when {
        line.startsWith("+++") || line.startsWith("---") ->
            MaterialTheme.colorScheme.onSurfaceVariant to Color.Transparent

        line.startsWith("@@") ->
            MaterialTheme.colorScheme.primary to Color.Transparent

        line.startsWith("+") ->
            DiffAddedColor to DiffAddedColor.copy(alpha = 0.12f)

        line.startsWith("-") ->
            DiffRemovedColor to DiffRemovedColor.copy(alpha = 0.12f)

        else ->
            MaterialTheme.colorScheme.onSurface to Color.Transparent
    }
    Text(
        text = if (omitted == 0) line.ifEmpty { " " } else {
            pluralStringResource(R.plurals.diff_hidden_characters, omitted, line.take(end), omitted)
        },
        color = textColor,
        fontFamily = FontFamily.Monospace,
        fontSize = MochiTheme.textStyles.labelSmall.fontSize,
        lineHeight = MochiTheme.textStyles.labelSmall.lineHeight,
        softWrap = false,
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(horizontal = 8.dp),
    )
}
