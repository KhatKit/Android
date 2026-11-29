package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import ui.feice.mochi.basic.MochiProgressDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme

/** Legacy names remain source compatible; all loading visuals belong to Mochi. */
@Composable
fun AgentLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    color: Color = MochiProgressDefaults.activityColor(),
) {
    KkActivityIndicator(modifier = modifier, size = size, color = color)
}

@Composable
fun AgentLoadingIndicatorWithText(
    modifier: Modifier = Modifier,
    text: String? = null,
    color: Color = MochiTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KkActivityIndicator(size = 20.dp, color = color)
        Text(
            text = text ?: stringResource(R.string.agent_loading_thinking),
            style = MochiTheme.textStyles.body,
            color = color,
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun AgentLoadingDots(
    modifier: Modifier = Modifier,
    color: Color = MochiProgressDefaults.activityColor(),
    dotSize: Dp = 8.dp,
    spacing: Dp = 6.dp,
) {
    KkActivityIndicator(
        modifier = modifier,
        color = color,
        size = (dotSize * 2f).coerceAtLeast(16.dp),
    )
}

@Composable
fun AgentLoadingSpinner(
    modifier: Modifier = Modifier,
    color: Color = MochiProgressDefaults.activityColor(),
    size: Dp = 24.dp,
) {
    KkActivityIndicator(modifier = modifier, color = color, size = size)
}
