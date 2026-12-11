package heizige.kk.khatkit.app.feature.chat.components.ui

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.MochiListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.feature.chat.hooks.useThrottle
import heizige.kk.khatkit.app.feature.chat.ChatViewModel
import heizige.kk.khatkit.app.core.util.UpdateCheckResponse
import heizige.kk.khatkit.app.core.util.onError
import heizige.kk.khatkit.app.core.util.onSuccess
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.files.download
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet



@Composable
fun UpdateCard(vm: ChatViewModel) {
    val state by vm.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val updateCardDownloading = stringResource(R.string.update_card_downloading)

    state.onError {
        KkCard {
            Column(
                modifier = Modifier
                    .padding(8.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_card_check_failed),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = it.message ?: stringResource(R.string.update_card_unknown_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
    state.onSuccess { info ->
        var showDetail by remember { mutableStateOf(false) }
        var dismissed by remember { mutableStateOf(false) }
        if (info.hasUpdate && (!dismissed || info.forceUpdate)) {
            KkCard(
                onClick = {
                    showDetail = true
                }
            ) {
                Column(
                    modifier = Modifier
                        .padding(8.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.update_card_new_version_found, info.latestVersion),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        if (!info.forceUpdate) {
                            MochiIconButton(onClick = { dismissed = true }, shapes = IconButtonDefaults.shapes()) {
                                Icon(
                                    imageVector = close,
                                    contentDescription = stringResource(R.string.update_card_close),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    MarkdownBlock(
                        content = info.description,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.heightIn(max = 200.dp)
                    )
                }
            }
        }
        // U7b-2c：去 if 门控，显隐交给 MochiSheet 状态；下载回调提到门控外（每次组合注册，行为不变）。
        val downloadHandler = useThrottle<UpdateCheckResponse>(500) { item ->
            vm.updateChecker.downloadUpdate(context, item)
            showDetail = false
            Toast.show(updateCardDownloading, isError = false)
        }
        PrimaryBottomSheet(
                visible = showDetail,
                title = info.latestVersion,
                imageVector = download,
                dismissible = !info.forceUpdate,
                onDismiss = { showDetail = false },
                scrollable = false,
            ) { dismiss ->
                Column(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MarkdownBlock(
                        content = info.description,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    KkCard(
                        onClick = {
                            dismiss()
                            downloadHandler(info)
                        },
                    ) {
                        MochiListItem(
                            headlineContent = {
                                Text(
                                    text = "KhatKit-${info.latestVersion}.apk",
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = info.downloadUrl
                                )
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = download,
                                    contentDescription = null
                                )
                            }
                        )
                    }
                }
            }
    }
}
