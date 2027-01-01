package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.UiState
import heizige.kk.khatkit.app.core.util.UpdateCheckResponse
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.theme.MochiTheme
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 侧栏和关于页共享检查状态。整行是一个操作，行尾仅标明动作。 */
@Composable
internal fun UpdateCheckCard(
    state: UiState<UpdateCheckResponse>,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDetail: () -> Unit = {},
) {
    MochiBlurCrossfade(state, modifier) { shown ->
        UpdateStatus(shown, onCheck, onOpenDetail)
    }
}

@Composable
private fun UpdateStatus(
    state: UiState<UpdateCheckResponse>,
    onCheck: () -> Unit,
    onOpenDetail: () -> Unit,
) {
    val update = (state as? UiState.Success)?.data?.takeIf { it.hasUpdate }
    val checking = state == UiState.Loading
    val failed = state is UiState.Error
    val title = when (state) {
        UiState.Idle -> stringResource(R.string.setting_about_check_updates)
        UiState.Loading -> stringResource(R.string.setting_about_checking_updates)
        is UiState.Error -> stringResource(R.string.setting_about_update_failed)
        is UiState.Success -> if (update != null) {
            stringResource(R.string.setting_about_version_available, update.latestVersion)
        } else stringResource(R.string.setting_about_up_to_date)
    }
    val subtitle = when (state) {
        UiState.Idle -> stringResource(R.string.setting_about_update_check_desc)
        UiState.Loading -> stringResource(R.string.setting_about_update_fetching)
        is UiState.Error -> stringResource(when (state.error) {
            is UnknownHostException, is ConnectException -> R.string.update_check_offline
            is SocketTimeoutException -> R.string.update_check_timeout
            else -> R.string.update_check_unavailable
        })
        is UiState.Success -> if (update != null) {
            update.description.lineSequence().firstOrNull { it.isNotBlank() }?.take(80)
                ?: stringResource(R.string.setting_about_update_details)
        } else stringResource(R.string.setting_about_latest_desc)
    }
    val action = when {
        failed -> R.string.setting_about_retry_action
        update != null -> R.string.setting_about_update_action
        state == UiState.Idle -> R.string.setting_about_check_action
        else -> null
    }
    val icon = when {
        failed -> "triangle-alert"
        update != null -> "download"
        state is UiState.Success -> "circle-check"
        else -> "refresh-cw"
    }
    MochiListCard {
        MochiListRow(
            title = title,
            subtitle = subtitle,
            leading = {
                val colors = MochiTheme.colorScheme
                MochiLucideIcon(icon, tint = if (failed) colors.error else colors.primary)
            },
            loading = checking,
            trailing = if (action == null) null else ({ MochiListStatusChip(text = stringResource(action)) }),
            onClick = when {
                checking -> null
                update != null -> onOpenDetail
                else -> onCheck
            },
        )
    }
}
