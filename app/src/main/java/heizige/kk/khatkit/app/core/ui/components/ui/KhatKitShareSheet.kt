package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.collect
import ui.feice.mochi.basic.MochiShareAction
import ui.feice.mochi.basic.MochiSharePreview
import ui.feice.mochi.basic.MochiShareSheet
import ui.feice.mochi.basic.MochiShareTarget
import ui.feice.mochi.basic.rememberMochiSheetState

/**
 * Keeps existing Boolean-owned entry points in sync with Mochi's state-owned share sheet.
 * The library owns presentation, dragging, back navigation, materials and action rows.
 */
@Composable
fun KhatKitShareSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    preview: MochiSharePreview,
    actions: ImmutableList<MochiShareAction>,
    targets: ImmutableList<MochiShareTarget> = persistentListOf(),
) {
    val state = rememberMochiSheetState()
    val currentVisible by rememberUpdatedState(visible)
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentContent = ShareSheetContent(preview, actions, targets)
    var retainedContent by remember { mutableStateOf(currentContent) }
    // Dismissal can clear the caller's selection before Mochi finishes animating out.
    // Keep the last committed presentation while leaving, without delaying dismissal.
    SideEffect {
        if (visible) retainedContent = currentContent
    }
    val content = if (visible) currentContent else retainedContent

    LaunchedEffect(visible) {
        if (visible) state.show() else state.hide()
    }
    LaunchedEffect(state) {
        var opened = false
        snapshotFlow { state.isVisible }.collect { isVisible ->
            if (isVisible) {
                opened = true
            } else if (opened && currentVisible) {
                currentOnDismiss()
            }
        }
    }

    MochiShareSheet(
        state = state,
        preview = content.preview,
        targets = content.targets,
        actions = content.actions,
    )
}

private data class ShareSheetContent(
    val preview: MochiSharePreview,
    val actions: ImmutableList<MochiShareAction>,
    val targets: ImmutableList<MochiShareTarget>,
)
