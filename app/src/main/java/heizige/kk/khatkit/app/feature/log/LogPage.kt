package heizige.kk.khatkit.app.feature.log

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.uikit.mochi.KkCard
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import heizige.kk.khatkit.app.core.ui.components.ui.MochiPageLargeTopBar
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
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
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiFormDivider
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet



@Composable
fun LogPage() {
    var logs by remember { mutableStateOf(Logging.getRecentLogs()) }
    var requestLoggingEnabled by remember { mutableStateOf(Logging.isRequestLoggingEnabled()) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    MochiSettingsPageScaffold(
        title = stringResource(R.string.log_page_title),
        scrollBehavior = scrollBehavior,
        actions = {
            MochiIconButton(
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
    logs: List<LogEntry>,
    requestLoggingEnabled: Boolean,
    onRequestLoggingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
) {
    var selectedLog by remember { mutableStateOf<LogEntry.RequestLog?>(null) }
    val sortedLogs = remember(logs) { logs.sortedByDescending { it.timestamp } }

    LazyColumn(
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
            .clickable(onClick = onClick),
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
    val scope = rememberCoroutineScope()

    SelectionContainer {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item {
                DetailSection(stringResource(R.string.log_page_time), dateFormat.format(Date(log.timestamp)))
            }

            item {
                DetailSection(stringResource(R.string.log_page_url), log.url)
            }

            item {
                DetailSection(stringResource(R.string.log_page_method), log.method)
            }

            log.responseCode?.let { code ->
                item {
                    DetailSection(stringResource(R.string.log_page_status_code), code.toString())
                }
            }

            log.durationMs?.let { duration ->
                item {
                    DetailSection(stringResource(R.string.log_page_duration), "${duration}ms")
                }
            }

            log.error?.let { error ->
                item {
                    DetailSection(stringResource(R.string.log_page_error), error)
                }
            }

            if (log.requestHeaders.isNotEmpty()) {
                item {
                    MochiFormDivider()
                    Text(
                        text = stringResource(R.string.log_page_request_headers),
                        style = MochiTheme.textStyles.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                log.requestHeaders.forEach { (key, value) ->
                    item {
                        HeaderItem(key, value)
                    }
                }
            }

            log.requestBody?.let { body ->
                item {
                    MochiFormDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.log_page_request_body),
                            style = MochiTheme.textStyles.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        MochiIconButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        clipboard.setClipEntry(
                                            ClipEntry(ClipData.newPlainText("Request Body", body))
                                        )
                                    } catch (e: RuntimeException) {
                                        // 内容过大时 Binder 会抛出 TransactionTooLargeException (被包装为 RuntimeException)
                                        KhromiaToast.show(
                                            copyTooLargeMessage,
                                            isError = true,
                                        )
                                    }
                                }
                            },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                imageVector = contentCopy,
                                contentDescription = stringResource(R.string.copy)
                            )
                        }
                    }
                    val jsonElement = remember(body) {
                        runCatching { JsonInstantPretty.parseToJsonElement(body) }.getOrNull()
                    }
                    if (jsonElement != null) {
                        JsonTree(
                            json = jsonElement,
                            modifier = Modifier.padding(top = 4.dp),
                            initialExpandLevel = 2
                        )
                    } else {
                        Text(
                            text = body,
                            fontFamily = JetbrainsMono,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            if (log.responseHeaders.isNotEmpty()) {
                item {
                    MochiFormDivider()
                    Text(
                        text = stringResource(R.string.log_page_response_headers),
                        style = MochiTheme.textStyles.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                log.responseHeaders.forEach { (key, value) ->
                    item {
                        HeaderItem(key, value)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSection(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color = MochiTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MochiTheme.textStyles.body,
            fontFamily = JetbrainsMono
        )
    }
}

@Composable
private fun HeaderItem(key: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = key,
            style = MochiTheme.textStyles.labelSmall,
            color = MochiTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = MochiTheme.textStyles.body,
            fontFamily = JetbrainsMono
        )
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
