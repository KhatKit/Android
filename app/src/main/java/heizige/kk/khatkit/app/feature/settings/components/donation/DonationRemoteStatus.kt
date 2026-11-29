package heizige.kk.khatkit.app.feature.settings.components.donation

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.settings.data.DonationUiState
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows

@Composable
internal fun DonationRemoteStatus(state: DonationUiState, onRetry: () -> Unit) {
    if (state.loading) {
        MochiListSectionFooter(stringResource(R.string.sponsor_loading))
    } else if (state.failed) {
        MochiListSection {
            MochiListRow(
                title = stringResource(R.string.sponsor_load_failed),
                subtitle = stringResource(if (state.snapshot == null) R.string.sponsor_local_qr_available else R.string.sponsor_using_cache),
            )
            MochiListButton(stringResource(R.string.sponsor_retry), onClick = onRetry)
        }
    }
}

internal fun LazyListScope.donationSupporterRows(state: DonationUiState, title: String, onMore: () -> Unit) {
    if (state.supporters.isEmpty() && !state.wallLoaded && (state.loading || state.wallLoading)) {
        item("supporters-loading") {
            KkLoadingSkeleton(rows = 5, avatar = false)
        }
        return
    }
    mochiListSection(key = "supporters", header = title) {
        rows(state.supporters, key = { "supporter:${it.id}" }) { supporter ->
            MochiListRow(title = supporter.name, subtitle = supporter.message, value = supporter.amount)
        }
        if (state.wallLoaded && state.supporters.isEmpty()) {
            row("empty") {
                MochiEmptyState(title = stringResource(R.string.sponsor_wall_empty), message = stringResource(R.string.sponsor_wall_empty_hint))
            }
        }
        if (!state.loading && (!state.wallLoaded || state.nextOffset < state.total)) {
            row("more") {
                if (state.wallLoading) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(MochiListDefaults.RowPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KkSkeletonBlock(Modifier.fillMaxWidth(0.62f).height(16.dp))
                        KkSkeletonBlock(Modifier.fillMaxWidth(0.9f).height(12.dp))
                    }
                } else {
                    MochiListButton(stringResource(if (state.wallFailed) R.string.sponsor_retry else R.string.sponsor_load_more), onClick = onMore)
                }
            }
        }
        if (state.wallFailed) {
            row("error") { MochiListRow(title = stringResource(R.string.sponsor_wall_load_failed)) }
        }
    }
}
