package heizige.kk.khatkit.uikit.mochi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiSkeleton
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** Mochi's content placeholder, with a static equivalent when motion is reduced. */
@Composable
fun KkSkeleton(
    loading: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = MochiCapsule,
    content: @Composable () -> Unit,
) {
    val semantics = if (loading) Modifier.clearAndSetSemantics { } else Modifier
    if (rememberKkReduceMotion()) {
        Box(modifier.then(semantics)) {
            Box(Modifier.graphicsLayer { alpha = if (loading) 0f else 1f }) { content() }
            if (loading) Spacer(Modifier.matchParentSize().background(MochiDefaults.fill(), shape))
        }
    } else {
        MochiSkeleton(loading = loading, modifier = modifier.then(semantics), shape = shape, content = content)
    }
}

/** A non-interactive placeholder. Reduced motion uses the same shape without the sweep. */
@Composable
fun KkSkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = MochiCapsule,
) {
    KkSkeleton(loading = true, modifier = modifier, shape = shape) {
        Spacer(Modifier)
    }
}

/** Shared Mochi list placeholder for initial loads and newly requested result pages. */
@Composable
fun KkLoadingSkeleton(
    modifier: Modifier = Modifier,
    rows: Int = 3,
    avatar: Boolean = true,
    card: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        Column {
            repeat(rows.coerceIn(1, 8)) { index ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MochiListDefaults.RowPadding, vertical = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (avatar) {
                        KkSkeletonBlock(Modifier.size(40.dp), MochiTheme.shapes.medium)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        KkSkeletonBlock(Modifier.fillMaxWidth(if (index % 2 == 0) 0.62f else 0.78f).height(16.dp))
                        KkSkeletonBlock(Modifier.fillMaxWidth(0.9f).height(12.dp))
                    }
                }
            }
        }
    }
    val loadingSemantics = modifier.clearAndSetSemantics {
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }
    if (card) {
        MochiListCard(modifier = loadingSemantics, showDividers = false, content = content)
    } else {
        Box(loadingSemantics) { content() }
    }
}
