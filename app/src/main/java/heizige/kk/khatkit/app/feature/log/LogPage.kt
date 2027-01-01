package heizige.kk.khatkit.app.feature.log

import ui.feice.mochi.basic.MochiBarIconButton

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.uikit.mochi.KkCard
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.foundation.clickable
import ui.feice.mochi.effect.glow.mochiPressIndication
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import heizige.kk.khatkit.uikit.mochi.Toast as KhromiaToast
import heizige.kk.khatkit.common.android.LogEntry
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import heizige.kk.khatkit.common.android.Logging
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.log.components.ui.JsonTree
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.core.ui.theme.JetbrainsMono
import heizige.kk.khatkit.app.core.util.JsonInstantPretty
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import heizige.kk.khatkit.app.core.ui.icons.utility.bugReport
import heizige.kk.khatkit.app.core.ui.icons.utility.contentCopy
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.util.plus
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.runtime.CompositionLocalProvider
import ui.feice.mochi.list.LocalMochiListItemSpacing
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows

@Composable
fun LogPage() {
    val listState = rememberLazyListState()
    var logs by remember { mutableStateOf(Logging.getRecentLogs()) }
    var requestLoggingEnabled by remember { mutableStateOf(Logging.isRequestLoggingEnabled()) }

    MochiSettingsPageScaffold(
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
        title = stringResource(R.string.log_page_title),
        actions = {
            MochiBarIconButton(
                navId = "log.clear",
                contentKey = delete.name,
                onClick = {
                    Logging.clear()
                    logs = Logging.getRecentLogs()
                },
            ) {
                Icon(delete, null)
            }
        },
    ) { contentPadding ->
        UnifiedLogList(
            listState = listState,
            logs = logs,
            requestLoggingEnabled = requestLoggingEnabled,
            onRequestLoggingChange = {
                requestLoggingEnabled = it
                Logging.setRequestLoggingEnabled(it)
            },
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(16.dp),
        )
    }
}

@Composable
private fun UnifiedLogList(
    listState: LazyListState,
    logs: List<LogEntry>,
    requestLoggingEnabled: Boolean,
    onRequestLoggingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
) {
    var selectedLog by remember { mutableStateOf<LogEntry.RequestLog?>(null) }
    val sortedLogs = remember(logs) { logs.sortedByDescending { it.timestamp } }

    LazyColumn(
        state = listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = contentPadding,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item {
            RequestLoggingSwitchCard(
                enabled = requestLoggingEnabled,
                onEnabledChange = onRequestLoggingChange
            )
        }

        items(sortedLogs, key = { it.id }, contentType = { it.javaClass.simpleName }) { log ->
            when (log) {
                is LogEntry.RequestLog -> RequestLogCard(
                    log = log,
                    onClick = { selectedLog = log }
                )

                is LogEntry.TextLog -> TextLogCard(log = log)
            }
        }
    }

    selectedLog?.let { log ->
        PrimaryBottomSheet(
            visible = true,
            title = stringResource(R.string.log_page_request_details),
            imageVector = bugReport,
            onDismiss = { selectedLog = null },
            scrollable = false,
        ) { _ ->
            RequestLogDetail(log)
        }
    }
}

@Composable
private fun RequestLoggingSwitchCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit
) {
    // 照 Mochi（iOS）：开关行本身不可点、不高亮，只有开关能拨。
    // 这是偏好行，不是日志条目，所以随其它选项行一起走 OptionItem；上下两条日志卡
    // 仍是内容卡（带可点详情 / 选择容器），不动。
    MochiOptionItem(
        onClick = null,
        modifier = Modifier.fillMaxWidth(),
        shape = listCardStyle().indexedShape(0, 1),
        titleContent = {
            Text(
                text = stringResource(R.string.log_page_record_requests),
                style = MochiTheme.textStyles.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        supportingContent = {
            Text(
                text = stringResource(R.string.log_page_record_requests_desc),
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = {
            KkSwitch(
                checked = enabled,
                onCheckedChange = onEnabledChange
            )
        },
    )
}

@Composable
private fun RequestLogCard(log: LogEntry.RequestLog, onClick: () -> Unit) {
    val dateFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    KkCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = mochiPressIndication(), onClick = onClick),
        colors = CustomColors.cardColorsOnSurfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = log.method,
                    style = MochiTheme.textStyles.body,
                    fontWeight = FontWeight.Bold,
                    color = MochiTheme.colorScheme.primary
                )
                Text(
                    text = dateFormat.format(Date(log.timestamp)),
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = log.url,
                style = MochiTheme.textStyles.body,
                fontFamily = JetbrainsMono,
                maxLines = 2
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                log.responseCode?.let { code ->
                    Text(
                        text = stringResource(R.string.log_page_status, code),
                        style = MochiTheme.textStyles.labelSmall,
                        color = if (code in 200..299) {
                            MochiTheme.colorScheme.primary
                        } else {
                            MochiTheme.colorScheme.error
                        }
                    )
                }
                log.durationMs?.let { duration ->
                    Text(
                        text = "${duration}ms",
                        style = MochiTheme.textStyles.labelSmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            log.error?.let { error ->
                Text(
                    text = stringResource(R.string.log_page_error_value, error),
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun RequestLogDetail(log: LogEntry.RequestLog) {
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()) }
    val clipboard = LocalClipboard.current
    val copyTooLargeMessage = stringResource(R.string.log_page_copy_too_large)
    val requestHeadersTitle = stringResource(R.string.log_page_request_headers)
    val responseHeadersTitle = stringResource(R.string.log_page_response_headers)
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalMochiListItemSpacing provides MochiListDefaults.SectionSpacing) {
        SelectionContainer {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                item {
                    MochiListSection {
                        MochiListRow(title = stringResource(R.string.log_page_time), subtitle = dateFormat.format(Date(log.timestamp)))
                        MochiListRow(title = stringResource(R.string.log_page_url), subtitle = log.url)
                        MochiListRow(title = stringResource(R.string.log_page_method), value = log.method)
                        log.responseCode?.let { code ->
                            MochiListRow(title = stringResource(R.string.log_page_status_code), value = code.toString())
                        }
                        log.durationMs?.let { duration ->
                            MochiListRow(title = stringResource(R.string.log_page_duration), value = "${duration}ms")
                        }
                        log.error?.let { error ->
                            MochiListRow(title = stringResource(R.string.log_page_error), subtitle = error, destructive = true)
                        }
                    }
                }

                if (log.requestHeaders.isNotEmpty()) {
                    mochiListSection("request-headers", header = requestHeadersTitle) {
                        rows(log.requestHeaders.entries.toList(), key = { it.key }) { (name, value) ->
                            MochiListRow(title = name, subtitle = value)
                        }
                    }
                }

                log.requestBody?.let { body ->
                    item {
                        MochiListSection(header = stringResource(R.string.log_page_request_body)) {
                            MochiListRow(
                                title = stringResource(R.string.copy),
                                leading = { Icon(contentCopy, contentDescription = null) },
                                onClick = {
                                    scope.launch {
                                        try {
                                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Request Body", body)))
                                        } catch (e: RuntimeException) {
                                            // 内容过大时 Binder 会抛出 TransactionTooLargeException (被包装为 RuntimeException)
                                            KhromiaToast.show(copyTooLargeMessage, isError = true)
                                        }
                                    }
                                },
                            )
                            Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                                val jsonElement = remember(body) { runCatching { JsonInstantPretty.parseToJsonElement(body) }.getOrNull() }
                                if (jsonElement != null) {
                                    JsonTree(json = jsonElement, initialExpandLevel = 2)
                                } else {
                                    Text(text = body, fontFamily = JetbrainsMono)
                                }
                            }
                        }
                    }
                }

                if (log.responseHeaders.isNotEmpty()) {
                    mochiListSection("response-headers", header = responseHeadersTitle) {
                        rows(log.responseHeaders.entries.toList(), key = { it.key }) { (name, value) ->
                            MochiListRow(title = name, subtitle = value)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextLogCard(log: LogEntry.TextLog) {
    val dateFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    KkCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CustomColors.cardColorsOnSurfaceContainer,
    ) {
        SelectionContainer {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = log.tag,
                        style = MochiTheme.textStyles.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MochiTheme.colorScheme.primary
                    )
                    Text(
                        text = dateFormat.format(Date(log.timestamp)),
                        style = MochiTheme.textStyles.labelSmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = log.message,
                    style = MochiTheme.textStyles.body,
                    fontFamily = JetbrainsMono
                )
            }
        }
    }
}
