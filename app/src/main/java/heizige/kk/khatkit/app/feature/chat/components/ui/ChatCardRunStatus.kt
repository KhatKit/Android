package heizige.kk.khatkit.app.feature.chat.components.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.ChatViewModel
import heizige.kk.khatkit.app.feature.tasks.cardRunStatusLabel
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip

/** Compact source-linked status; actual ordered tool calls and expandable responses stay in messages. */
@Composable
internal fun ChatCardRunStatus(vm: ChatViewModel) {
    val runs by vm.cardRuns.collectAsStateWithLifecycle()
    val latest = runs.firstOrNull() ?: return
    val nav = LocalNavController.current
    MochiListCard(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        MochiListRow(
            title = latest.cardName,
            subtitle = latest.errorMessage ?: latest.outputSummary,
            status = { MochiListStatusChip(text = cardRunStatusLabel(latest.status)) },
            onClick = { nav.navigate(Screen.CardRuns) },
            chevron = true,
        )
    }
}
