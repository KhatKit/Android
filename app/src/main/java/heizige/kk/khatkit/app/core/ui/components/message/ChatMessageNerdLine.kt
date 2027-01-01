@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package heizige.kk.khatkit.app.core.ui.components.message

import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.shape.drawG2RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import heizige.kk.khatkit.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import ui.feice.mochi.effect.glow.mochiPressIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.core.TokenUsage
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.files.downloadForOffline
import heizige.kk.khatkit.app.core.ui.icons.automation.schedule
import heizige.kk.khatkit.app.core.ui.icons.files.upload
import heizige.kk.khatkit.app.core.util.formatNumber
import heizige.kk.khatkit.app.core.util.toFixed
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import ui.feice.mochi.basic.rememberMochiSheetState
import java.time.Duration
import kotlinx.datetime.toJavaLocalDateTime

/** 上下文取最后一次请求；速度和明细取整条消息的累计用量。 */
@Composable
fun ChatMessageNerdLine(
    message: UIMessage,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
) {
    val settings = LocalSettings.current.displaySetting
    val usage = message.usage
    if (!settings.showTokenUsage || usage == null) return
    val details = rememberMochiSheetState()
    val detailsLabel = stringResource(R.string.stats_usage_details)
    val stats = remember(message) { message.nerdStats(usage) }

    ProvideTextStyle(MaterialTheme.typography.labelSmall.copy(color = color)) {
        CompositionLocalProvider(LocalContentColor provides color) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = modifier
                    .clip(MochiTheme.shapes.small)
                    .clickable(interactionSource = null, indication = mochiPressIndication(), onClickLabel = detailsLabel) { details.show() }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                stats.tps?.let { tps ->
                    StatsItem(icon = { StatsIcon(bolt, stringResource(R.string.stats_speed)) }) {
                        Text(stringResource(R.string.stats_speed_value, tps.toFixed(1)))
                    }
                }
                if (stats.durationMillis != null) {
                    StatsItem(icon = { StatsIcon(schedule, stringResource(R.string.stats_elapsed)) }) {
                        Text(stringResource(R.string.stats_elapsed_value, (stats.durationMillis / 1000f).toFixed(1)))
                    }
                }
                StatsItem(icon = { StatsIcon(upload, stringResource(R.string.stats_context)) }) {
                    Text(text = stringResource(R.string.stats_context_value, stats.contextTokens.formatNumber()))
                    val cached = stats.lastRequest.cachedTokens
                    if (cached > 0) {
                        Text(stringResource(R.string.stats_cached_value, cached.formatNumber()))
                    }
                }
            }
        }
    }

    PrimaryBottomSheet(
        state = details,
        imageVector = bolt,
        title = detailsLabel,
        onDismiss = {},
    ) {
        UsageDetails(stats)
    }
}

@Composable
private fun UsageDetails(stats: NerdStats) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        ContextUsageBar(usage = stats.lastRequest, modifier = Modifier.padding(bottom = 8.dp))
        UsageDetailRow(stringResource(R.string.stats_input), stats.usage.promptTokens.formatNumber())
        if (stats.usage.cachedTokens > 0) {
            UsageDetailRow(stringResource(R.string.stats_cached), stats.usage.cachedTokens.formatNumber())
        }
        UsageDetailRow(stringResource(R.string.stats_output), stats.usage.completionTokens.formatNumber())
        UsageDetailRow(stringResource(R.string.stats_total), stats.usage.totalTokens.formatNumber())
        stats.tps?.let { UsageDetailRow(stringResource(R.string.stats_speed), it.toFixed(1) + " tok/s") }
        stats.durationMillis?.let { UsageDetailRow(stringResource(R.string.stats_elapsed), (it / 1000f).toFixed(1) + "s") }
        Text(
            text = stringResource(R.string.stats_usage_note),
            style = MaterialTheme.typography.labelSmall,
            color = LocalContentColor.current.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** 上下文占用条：缓存命中 / 未命中输入 / 输出三段，剩余是窗口空余（窗口未知时按占用铺满）。 */
@Composable
private fun ContextUsageBar(usage: TokenUsage, modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    val scratch = remember { Path() }
    data class Segment(val label: String, val tokens: Int, val color: Color)
    val segments = listOf(
        Segment(stringResource(R.string.stats_cache), usage.cachedTokens, colorScheme.primary),
        Segment(stringResource(R.string.stats_input), (usage.promptTokens - usage.cachedTokens).coerceAtLeast(0), colorScheme.primary.copy(alpha = 0.45f)),
        Segment(stringResource(R.string.stats_output), usage.completionTokens, colorScheme.tertiary),
    ).filter { it.tokens > 0 }
    val contextTokens = usage.promptTokens + usage.completionTokens
    val capacity = contextTokens.coerceAtLeast(1)
    val trackColor = colorScheme.surfaceContainerHighest

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.stats_context_usage),
                color = LocalContentColor.current.copy(alpha = 0.7f),
                modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.stats_tokens_value, contextTokens.formatNumber()))
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
            val gap = 2.dp.toPx()
            val radius = size.height / 2
            val available = size.width - gap * (segments.size - 1).coerceAtLeast(0)
            var x = 0f
            segments.forEach { segment ->
                if (x >= size.width) return@forEach
                val width = (segment.tokens.toFloat() / capacity * available).coerceAtLeast(size.height)
                drawG2RoundRect(
                    scratch = scratch,
                    rect = Rect(Offset(x, 0f), Size(width.coerceAtMost(size.width - x), size.height)),
                    radius = radius,
                    color = segment.color,
                )
                x += width + gap
            }
            if (x < size.width) {
                drawG2RoundRect(
                    scratch = scratch,
                    rect = Rect(Offset(x, 0f), Size(size.width - x, size.height)),
                    radius = radius,
                    color = trackColor,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            segments.forEach { segment ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(modifier = Modifier.size(6.dp).background(segment.color, CircleShape))
                    Text(text = segment.label + " " + segment.tokens.formatNumber(), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun UsageDetailRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.Start),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = label, color = LocalContentColor.current.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
        Text(text = value)
    }
}

@Composable
private fun StatsIcon(imageVector: ImageVector, contentDescription: String) {
    Icon(imageVector = imageVector, contentDescription = contentDescription, modifier = Modifier.size(12.dp))
}

@Composable
fun StatsItem(icon: @Composable () -> Unit, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        icon()
        content()
    }
}

private data class NerdStats(
    val usage: TokenUsage,
    val lastRequest: TokenUsage,
    val durationMillis: Long?,
    val tps: Float?,
) {
    val contextTokens get() = lastRequest.promptTokens + lastRequest.completionTokens
}

private fun UIMessage.nerdStats(usage: TokenUsage): NerdStats {
    val durationMillis = finishedAt?.let {
        Duration.between(createdAt.toJavaLocalDateTime(), it.toJavaLocalDateTime()).toMillis().takeIf { ms -> ms > 0 }
    }
    val tps = durationMillis?.takeIf { it > 0 }?.let { ms -> usage.completionTokens.toFloat() / ms * 1000 }
    return NerdStats(
        usage = usage,
        lastRequest = lastRequestUsage() ?: usage,
        durationMillis = durationMillis,
        tps = tps,
    )
}
