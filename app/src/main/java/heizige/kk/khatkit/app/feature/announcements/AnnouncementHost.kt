package heizige.kk.khatkit.app.feature.announcements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun AnnouncementHost(
    enabled: Boolean,
    viewModel: AnnouncementViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val contentMaxHeight = (
        windowHeight - insets.calculateTopPadding() -
            insets.calculateBottomPadding() - 196.dp
        ).coerceAtLeast(1.dp)
    val paneTitle = stringResource(R.string.dialog_announcement_title)

    // Keep completed dialogs composed with visible=false so Mochi owns their exit animation.
    // Each announcement has its own hold/scroll state: a held finger cannot confirm the next one.
    state.announcements.forEachIndexed { index, announcement ->
        key(announcement.id) {
            val visible = enabled && index == state.confirmedCount
            val scroll = rememberScrollState()
            MochiDialog(
                visible = visible,
                onDismissRequest = { viewModel.confirm(announcement.id) },
                title = "",
                modifier = Modifier.semantics { this.paneTitle = paneTitle },
                icon = { MochiIonicon("megaphone-outline", size = 40.dp) },
                actions = persistentListOf(
                    MochiDialogAction(
                        label = stringResource(R.string.dialog_announcement_hold_to_confirm),
                        role = MochiDialogActionRole.Primary,
                        enabled = visible,
                        holdToConfirm = true,
                    ),
                ),
                dismissOnOutsideTap = false,
                dismissOnBack = false,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = contentMaxHeight)
                        .mochiScrollFadeMask(scroll)
                        .verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = announcement.title,
                        modifier = Modifier.semantics { heading() },
                        style = MochiTheme.textStyles.navTitle,
                        color = MochiTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = announcement.content,
                        style = MochiTheme.textStyles.body,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
