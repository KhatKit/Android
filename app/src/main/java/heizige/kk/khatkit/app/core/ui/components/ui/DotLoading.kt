package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import ui.feice.mochi.basic.MochiProgressDefaults

/** Compatibility entry point; loading appearance and reduced motion are shared with the app. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DotLoading(
    modifier: Modifier = Modifier,
    color: Color = MochiProgressDefaults.activityColor(),
    animationDuration: Int = 600,
    size: Dp = 16.dp,
) {
    KkActivityIndicator(modifier = modifier, color = color, size = size)
}
