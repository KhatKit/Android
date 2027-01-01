package heizige.kk.khatkit.app.feature.chat.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import ui.feice.mochi.effect.glow.mochiPressIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.db.entity.CardRunEntity
import heizige.kk.khatkit.app.core.ui.components.ui.FeedbackSurface
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.ChatViewModel
import heizige.kk.khatkit.app.feature.tasks.cardRunStatusLabel
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/** null 表示仍在运行，0 表示本次进入前已结束或已过期。 */
internal fun CardRunEntity.noticeRemainingMillis(openedAt: Long, now: Long): Long? {
    when (status) {
        CardRunEntity.SUCCEEDED, CardRunEntity.FAILED, CardRunEntity.CANCELLED, CardRunEntity.INTERRUPTED -> Unit
        else -> return null
    }
    val finishedAt = endedAt ?: updatedAt
    if (finishedAt <= openedAt || finishedAt > now) return 0L
    return (5_000L - (now - finishedAt)).coerceAtLeast(0L)
}

@Composable
internal fun ChatCardRunStatus(vm: ChatViewModel) {
    // Mochi 会保留栈顶下方的页面。离开栈顶就结束这次订阅，返回时重新划定时间边界。
    val route = LocalPageRoute.current
    if (route != null && LocalKkNavController.current?.currentRoute != route) return
    key(vm) {
        val openedAt = remember { System.currentTimeMillis() }
        val runs by vm.cardRuns.collectAsStateWithLifecycle(initialValue = emptyList())
        CardRunNotice(runs, openedAt)
    }
}

@Composable
private fun CardRunNotice(runs: List<CardRunEntity>, openedAt: Long) {
    val latest = runs.firstOrNull() ?: return
    val nav = LocalNavController.current
    val remaining = remember(latest.id, latest.status, latest.endedAt ?: latest.updatedAt, openedAt) {
        latest.noticeRemainingMillis(openedAt, System.currentTimeMillis())
    }
    var dismissed by remember(latest.id) { mutableStateOf(false) }
    if (!dismissed && remaining != null && remaining > 0L) {
        LaunchedEffect(latest.id, remaining) {
            delay(remaining)
            dismissed = true
        }
    }
    val scheme = MochiTheme.colorScheme
    val tone = when (latest.status) {
        CardRunEntity.FAILED, CardRunEntity.INTERRUPTED -> scheme.error
        CardRunEntity.WAITING_USER -> scheme.tertiary
        CardRunEntity.SUCCEEDED -> scheme.primary
        else -> scheme.secondary
    }

    MochiBlurVisibility(visible = !dismissed && remaining != 0L) {
        FeedbackSurface(
            accent = tone,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .wrapContentWidth()
                .widthIn(max = 440.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = null, indication = mochiPressIndication()) { nav.navigate(Screen.CardRuns) }
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(32.dp).background(tone.copy(alpha = 0.14f), MochiTheme.shapes.full),
                ) {
                    MochiIonicon(
                        when (latest.status) {
                            CardRunEntity.FAILED, CardRunEntity.INTERRUPTED -> "alert-circle"
                            CardRunEntity.SUCCEEDED -> "checkmark-circle"
                            else -> "ellipsis-horizontal-circle"
                        },
                        tint = tone,
                        size = 22.dp,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = latest.cardName,
                        style = MochiTheme.textStyles.labelLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detail = latest.errorMessage ?: latest.outputSummary
                    if (detail.isNotBlank()) {
                        Text(
                            text = detail,
                            style = MochiTheme.textStyles.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = cardRunStatusLabel(latest.status),
                    style = MochiTheme.textStyles.labelSmall,
                    color = tone,
                    maxLines = 1,
                )
                MochiIconButton(
                    onClick = { dismissed = true },
                    size = 44.dp,
                ) {
                    MochiIonicon(
                        "close",
                        contentDescription = stringResource(R.string.card_runs_close),
                        tint = scheme.onSurface,
                        size = 18.dp,
                    )
                }
            }
        }
    }
}
