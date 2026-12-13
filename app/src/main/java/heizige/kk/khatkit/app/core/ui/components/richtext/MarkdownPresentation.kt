package heizige.kk.khatkit.app.core.ui.components.richtext

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import ui.feice.mochi.theme.MochiTextStyles
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.uikit.mochi.LocalKkContentSizeOwner
import heizige.kk.khatkit.uikit.mochi.MochiHorizontalDivider
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import heizige.kk.khatkit.app.core.ui.components.table.DataTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

internal fun markdownHeadingStyle(styles: MochiTextStyles, level: Int, fontSizeRatio: Float): TextStyle {
    val style = when (level) {
        1 -> styles.headlineSmall
        2 -> styles.titleLarge
        3 -> styles.navTitle
        4 -> styles.titleMedium
        5 -> styles.subhead
        else -> styles.footnote
    }
    return style.copy(
        fontStyle = FontStyle.Normal,
        fontWeight = FontWeight.SemiBold,
        fontSize = style.fontSize * fontSizeRatio,
        lineHeight = style.lineHeight * fontSizeRatio,
    )
}

/** Reuse the chat bubble's height owner; geometry and interactions stay in Mochi. */
@Composable
internal fun MarkdownCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val ownsHeight = !LocalKkContentSizeOwner.current
    val reduceMotion = rememberKkReduceMotion()
    MochiListCard(
        modifier = modifier,
        showDividers = false,
        animateHeight = ownsHeight && !reduceMotion,
    ) {
        CompositionLocalProvider(LocalKkContentSizeOwner provides true, content = content)
    }
}

@Composable
internal fun MarkdownToolbar(label: String, actions: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .padding(start = MochiListDefaults.RowPadding, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MochiBlurText(
            text = label,
            style = MochiTheme.textStyles.footnote.copy(fontWeight = FontWeight.SemiBold),
            color = MochiTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
    MochiHorizontalDivider(Modifier.padding(horizontal = MochiListDefaults.RowPadding))
}

/** Both Markdown parsers use the same quote surface and keep the author's text upright. */
@Composable
internal fun MarkdownQuote(content: @Composable () -> Unit) {
    MarkdownCard(modifier = Modifier.padding(vertical = 8.dp)) {
        val color = MochiTheme.colorScheme.onSurfaceVariant
        CompositionLocalProvider(LocalContentColor provides color) {
            ProvideTextStyle(LocalTextStyle.current.copy(color = color)) {
                Column(Modifier.padding(MochiListDefaults.RowPadding), content = { content() })
            }
        }
    }
}

/** Table geometry remains in DataTable; its surface, controls and exports are shared. */
@Composable
internal fun MarkdownTable(
    headers: List<@Composable () -> Unit>,
    rows: List<List<@Composable () -> Unit>>,
    headerCells: List<String>,
    cellValues: List<List<String>>,
    copyText: String,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val csv = remember(headerCells, cellValues) { buildTableCsv(headerCells, cellValues) }
    val saveDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }.onFailure { it.printStackTrace() }
            }
        }
    }
    val shape = MochiRoundedRectangle(MochiListDefaults.SectionCorner)
    MarkdownCard(modifier = modifier.padding(vertical = 8.dp).clip(shape)) {
        Column {
            MarkdownToolbar(stringResource(R.string.markdown_table)) {
                MochiIconButton(
                    onClick = {
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("table", copyText)))
                        }
                    },
                    style = MochiButtonStyle.Text,
                    size = MochiButtonDefaults.BarItemSize,
                ) {
                    MochiLucideIcon("copy", contentDescription = stringResource(R.string.markdown_copy))
                }
                MochiIconButton(
                    onClick = { saveDocument.launch("table_${System.currentTimeMillis()}.csv") },
                    style = MochiButtonStyle.Text,
                    size = MochiButtonDefaults.BarItemSize,
                ) {
                    MochiLucideIcon("download", contentDescription = stringResource(R.string.markdown_download))
                }
            }
            // The message-wide SelectionContainer otherwise competes with horizontal table drags.
            // Tables already expose copy/export actions, so their cells do not need text selection.
            DisableSelection {
                DataTable(
                    headers = headers.map { header ->
                        @Composable {
                            ProvideTextStyle(LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold)) {
                                header()
                            }
                        }
                    },
                    rows = rows,
                    cellPadding = 12.dp,
                    cellBorder = BorderStroke(0.5.dp, MochiTheme.colorScheme.outlineVariant),
                    headerBackground = MochiDefaults.fill(),
                    columnMinWidths = List(headers.size) { 80.dp },
                    columnMaxWidths = List(headers.size) { 240.dp },
                    outerBorder = null,
                    shape = RectangleShape,
                )
            }
        }
    }
}

internal fun buildTableCsv(headerCells: List<String>, rows: List<List<String>>): String {
    fun escape(field: String): String = if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"${field.replace("\"", "\"\"")}\""
    } else {
        field
    }
    return buildString {
        appendLine(headerCells.joinToString(",", transform = ::escape))
        rows.forEach { row -> appendLine(row.joinToString(",", transform = ::escape)) }
    }
}
