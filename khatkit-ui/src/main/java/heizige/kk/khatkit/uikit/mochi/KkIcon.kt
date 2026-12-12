package heizige.kk.khatkit.uikit.mochi

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import ui.feice.mochi.icons.LocalMochiIconStyle
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.rememberMochiLucideIcon

/** ImageVector 槽位的兼容入口；图形、光学尺寸、样式和字重都交给 Mochi。 */
@Composable
fun rememberKkIcon(
    name: String,
    style: MochiIconStyle = LocalMochiIconStyle.current,
): ImageVector =
    rememberMochiLucideIcon(name, style)
        ?: checkNotNull(
            rememberMochiLucideIcon("circle-question-mark", style),
        ) { "Mochi fallback icon is unavailable" }
