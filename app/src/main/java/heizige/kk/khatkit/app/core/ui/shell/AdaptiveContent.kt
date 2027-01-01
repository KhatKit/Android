package heizige.kk.khatkit.app.core.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import ui.feice.mochi.theme.LocalMochiContentMaxWidth

@Composable
internal fun Modifier.horizontalSafePadding(): Modifier = windowInsetsPadding(
    WindowInsets.safeDrawing.union(WindowInsets.mandatorySystemGestures).only(WindowInsetsSides.Horizontal)
)

/** Keep the page canvas full bleed. Only the reading column consumes horizontal insets. */
@Composable
internal fun CenteredContent(
    modifier: Modifier = Modifier,
    maxWidth: Dp = LocalMochiContentMaxWidth.current,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().horizontalSafePadding(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidth).fillMaxWidth()) { content() }
    }
}

/** Measure the actual pane before applying the single-column reading limit. */
@Composable
internal fun AdaptiveColumns(content: @Composable (twoColumns: Boolean) -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().horizontalSafePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val twoColumns = LocalAppLayout.current.useTwoColumns(maxWidth)
        val limit = LocalMochiContentMaxWidth.current * (if (twoColumns) 2 else 1)
        Box(Modifier.widthIn(max = limit).fillMaxWidth()) { content(twoColumns) }
    }
}
