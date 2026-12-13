@file:Suppress("unused")

package heizige.kk.khatkit.app.core.ui.components.table

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiOverscrollSpec
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.overscroll.mochiContainedScroll
import ui.feice.mochi.effect.overscroll.rememberMochiOverscrollEffect
import ui.feice.mochi.shape.mochiBorder
import kotlin.math.max

/**
 * DataTable（自定义布局 + 横向滚动 + 行内等高）
 * - 使用 SubcomposeLayout 两阶段测量，避免 Lookahead 下的重复测量异常
 * - 高度自适应内容（不提供纵向滚动）
 * - 以整列为 LazyRow 的一项，表头和正文共享横向位置
 */
@Composable
fun DataTable(
    headers: List<@Composable () -> Unit>,
    rows: List<List<@Composable () -> Unit>>,
    modifier: Modifier = Modifier,
    cellPadding: Dp = 4.dp,
    cellBorder: BorderStroke? = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    headerBackground: Color = MaterialTheme.colorScheme.surfaceVariant,
    zebraStriping: Boolean = false,
    columnMinWidths: List<Dp> = emptyList(),
    columnMaxWidths: List<Dp> = emptyList(),
    cellAlignment: Alignment = Alignment.CenterStart,
    outerBorder: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape: Shape = MaterialTheme.shapes.small,
    stretchToFillWidth: Boolean = true,
) {
    val scroll = rememberLazyListState()
    val reduceMotion = rememberKkReduceMotion()
    val overscroll = rememberMochiOverscrollEffect(MochiOverscrollSpec(rubberBand = 0.12f))
    val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer
    val cells = listOf(headers) + rows

    SubcomposeLayout(
        modifier = modifier
            .clip(shape)
            .then(
                if (outerBorder != null) {
                    val color = (outerBorder.brush as? androidx.compose.ui.graphics.SolidColor)?.value
                    if (color != null) Modifier.mochiBorder(outerBorder.width, color, shape)
                    else Modifier.border(outerBorder, shape)
                } else Modifier
            )
    ) { constraints ->
        // 捕获滚动视口的可用宽度，用于在内容较窄时把列宽拉伸铺满
        val viewportMaxWidth = constraints.maxWidth

        val columnCount = cells.maxOf { it.size }
        if (columnCount == 0) return@SubcomposeLayout layout(constraints.minWidth, constraints.minHeight) {}

        // 第 0 行是表头。先算全表行高，避免横滑到含多行文字的列时撑高消息。
        val rowHeights = IntArray(cells.size)
        val colWidths = IntArray(columnCount)
        for (c in 0 until columnCount) {
            val maxWidth = columnMaxWidths.getOrNull(c)?.roundToPx() ?: Constraints.Infinity
            val cellConstraints = Constraints(maxWidth = maxWidth)
            colWidths[c] = (columnMinWidths.getOrNull(c)?.roundToPx() ?: 0).coerceAtMost(maxWidth)
            for (r in rowHeights.indices) {
                val cell = subcompose(r to c) {
                    CellBox(cellPadding, cellBorder, Color.Transparent, cellAlignment) {
                        cells[r].getOrNull(c)?.invoke()
                    }
                }.single().measure(cellConstraints)
                colWidths[c] = max(colWidths[c], cell.width)
                rowHeights[r] = max(rowHeights[r], cell.height)
            }
        }

        val naturalWidth = colWidths.sum()
        if (stretchToFillWidth && constraints.hasBoundedWidth && naturalWidth in 1 until viewportMaxWidth) {
            val extra = viewportMaxWidth - naturalWidth
            var distributed = 0
            for (c in colWidths.indices) {
                val add = if (c == columnCount - 1) {
                    extra - distributed
                } else {
                    (extra.toLong() * colWidths[c] / naturalWidth).toInt()
                }
                colWidths[c] += add
                distributed += add
            }
        }

        // 只摆放视口附近的列，不再让整张超宽表共用一个平移图层。
        val viewportWidth = constraints.constrainWidth(colWidths.sum())
        val widths = colWidths.map { it.toDp() }
        val heights = rowHeights.map { it.toDp() }
        val viewport = subcompose("viewport") {
            LazyRow(
                modifier = Modifier
                    .mochiContainedScroll(overscroll)
                    .mochiScrollFadeMask(scroll, vertical = false),
                state = scroll,
                userScrollEnabled = naturalWidth > viewportMaxWidth,
                overscrollEffect = if (reduceMotion) null else overscroll,
                flingBehavior = MochiScrollDefaults.flingBehavior(decelerationRate = 0.9f),
            ) {
                items(columnCount) { c ->
                    Column {
                        for (r in cells.indices) {
                            val background = when {
                                r == 0 -> headerBackground
                                zebraStriping && r % 2 == 0 -> surfaceContainer
                                else -> Color.Transparent
                            }
                            CellBox(
                                cellPadding, cellBorder, background, cellAlignment,
                                modifier = Modifier.size(widths[c], heights[r]),
                            ) {
                                cells[r].getOrNull(c)?.invoke()
                            }
                        }
                    }
                }
            }
        }.single().measure(constraints.copy(maxWidth = viewportWidth))
        layout(viewport.width, viewport.height) { viewport.placeRelative(0, 0) }
    }
}

@Composable
private fun CellBox(
    padding: Dp,
    border: BorderStroke?,
    background: Color,
    alignment: Alignment,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .then(if (background != Color.Transparent) Modifier.background(background) else Modifier)
            .then(if (border != null) Modifier.border(border) else Modifier)
            .padding(padding),
        contentAlignment = alignment,
    ) {
        content()
    }
}

// -------------------- 示例 --------------------
@Preview(showBackground = true)
@Composable
private fun DataTablePreview() {
    CompositionLocalProvider(LocalSettings provides Settings()) {
        Surface {
            val headers = listOf<@Composable () -> Unit>(
                { Text("Semester", style = MaterialTheme.typography.bodyMedium) },
                { Text("Attendance", style = MaterialTheme.typography.bodyMedium) },
                { Text("Notes / Example", style = MaterialTheme.typography.bodyMedium) },
            )

            val rows = listOf<List<@Composable () -> Unit>>(
                listOf<@Composable () -> Unit>(
                    { Text("Fall 2024") },
                    { Text("Excellent", style = MaterialTheme.typography.bodyMedium) },
                    { Text("x² + y² = 1") },
                ),
                listOf(
                    { Text("Fall 2024") },
                    { Text("Good", style = MaterialTheme.typography.bodyMedium) },
                    { Text("∑ k = n(n+1)/2", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                ),
                listOf(
                    { Text("Fall 2024") },
                    { Text("Fair", style = MaterialTheme.typography.bodyMedium) },
                    { MarkdownBlock("这行更高会把整行拉齐! 这是一个很长的文本用来测试换行功能!  \n>haha") },
                ),
            )

            DataTable(
                headers = headers,
                rows = rows,
                columnMinWidths = listOf(60.dp, 100.dp, 80.dp),
                columnMaxWidths = listOf(120.dp, 100.dp, 200.dp),
                zebraStriping = false,
            )
        }
    }
}
