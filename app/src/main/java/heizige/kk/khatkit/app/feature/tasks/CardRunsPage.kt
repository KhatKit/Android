package heizige.kk.khatkit.app.feature.tasks

import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.feature.tasks.helper.fileOrNull
import heizige.kk.khatkit.app.feature.tasks.helper.isAvailable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import heizige.kk.khatkit.app.core.data.db.entity.CardArtifactEntity
import heizige.kk.khatkit.app.core.data.db.entity.CardRunEntity
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.feature.tasks.data.savedInputs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun CardRunsPage(vm: CardRunsViewModel = hiltViewModel()) {
    val runs by vm.runs.collectAsStateWithLifecycle()
    val artifacts by vm.artifacts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val nav = LocalNavController.current
    val sourceMissing = stringResource(R.string.card_runs_source_missing)
    // 文案在组合期解析（LocalContext.getString 不是配置感知的，lint 会报）。
    val artifactOpenFailed = stringResource(R.string.card_runs_artifact_open_failed)
    val rerunStarted = stringResource(R.string.card_runs_rerun_started)
    val rerunFailed = stringResource(R.string.card_runs_rerun_failed)
    val scope = rememberCoroutineScope()
    var pendingRerun by remember { mutableStateOf<CardRunEntity?>(null) }
    var historyCard by remember { mutableStateOf<String?>(null) }
    var pendingText by remember { mutableStateOf<CardArtifactEntity?>(null) }
    val barListState = rememberLazyListState()
    MochiSettingsPageScaffold(scrollEdgeProgress = MochiScrollEdgeDefaults.progress(barListState), title = stringResource(R.string.card_runs_title)) { padding ->
            LazyColumn(
                state = barListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding + PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                item {
                    MochiListSection {
                        MochiListRow(
                            title = stringResource(R.string.download_center_title),
                            onClick = { nav.navigate(Screen.DownloadCenter) }, chevron = true,
                        )
                    }
                }
                if (runs.isEmpty()) item { Text(stringResource(R.string.card_runs_empty)) }
                items(runs, key = { it.id }) { run ->
                    CardRunRow(
                        run = run,
                        artifacts = artifacts.filter { it.runId == run.id },
                        onOpenArtifact = { artifact ->
                            if (artifact.kind == CardArtifactEntity.TEXT) {
                                pendingText = artifact
                            } else {
                                scope.launch {
                                    runCatching { openArtifact(context, artifact) }
                                        .onFailure { Toast.show(artifactOpenFailed, true) }
                                }
                            }
                        },
                        onShareArtifact = { artifact ->
                            scope.launch {
                                runCatching { shareArtifact(context, artifact) }
                                    .onFailure { Toast.show(artifactOpenFailed, true) }
                            }
                        },
                        onRerun = { pendingRerun = run },
                        onViewInputHistory = { historyCard = run.cardName },
                        onSourceConversation = {
                            scope.launch {
                                val id = vm.sourceConversation(run)
                                if (id != null) nav.navigate(Screen.Chat(id.toString()))
                                else Toast.show(sourceMissing, true)
                            }
                        },
                    )
                }
            }
    }
    historyCard?.let { cardName ->
        val historyFlow = remember(vm, cardName) { vm.observeInputHistory(cardName) }
        val history by historyFlow.collectAsStateWithLifecycle(initialValue = null)
        CardInputHistoryDialog(
            cardName = cardName,
            history = history,
            onDismiss = { historyCard = null },
            onReuse = { run ->
                historyCard = null
                pendingRerun = run
            },
        )
    }
    pendingRerun?.let { run ->
        val inputs = remember(run) { run.savedInputs() }
        AppDialog(
            onDismissRequest = { pendingRerun = null },
            title = { Text(stringResource(R.string.card_runs_rerun_confirm_title)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.card_runs_rerun_confirm_message, run.cardName))
                    if (inputs.isNotEmpty()) CardInputValues(inputs)
                }
            },
            confirmButton = {
                MochiTextButton(onClick = {
                    pendingRerun = null
                    vm.rerun(run) { result ->
                        Toast.show(
                            result.message.ifBlank { if (result.ok) rerunStarted else rerunFailed },
                            !result.ok,
                        )
                    }
                }) { Text(stringResource(R.string.card_runs_rerun)) }
            },
            dismissButton = {
                MochiTextButton(onClick = { pendingRerun = null }) {
                    Text(stringResource(R.string.card_runs_cancel))
                }
            },
        )
    }
    pendingText?.let { artifact ->
        AppDialog(
            onDismissRequest = { pendingText = null },
            title = { Text(artifact.displayName) },
            text = {
                Text(
                    artifact.textContent.orEmpty(),
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                )
            },
            confirmButton = {
                MochiTextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(artifact.displayName, artifact.textContent))
                    pendingText = null
                }) { Text(stringResource(R.string.card_runs_artifact_copy)) }
            },
            dismissButton = {
                MochiTextButton(onClick = { pendingText = null }) {
                    Text(stringResource(R.string.card_runs_cancel))
                }
            },
        )
    }
}

@Composable
private fun CardRunRow(
    run: CardRunEntity,
    artifacts: List<CardArtifactEntity>,
    onOpenArtifact: (CardArtifactEntity) -> Unit,
    onShareArtifact: (CardArtifactEntity) -> Unit,
    onRerun: () -> Unit,
    onViewInputHistory: () -> Unit,
    onSourceConversation: () -> Unit,
) {
    var expanded by remember(run.id) { mutableStateOf(false) }
    MochiOptionItem(
        modifier = Modifier.fillMaxWidth(),
        onClick = { expanded = !expanded },
        titleContent = { Text(run.cardName, maxLines = 1) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(cardRunStatusLabel(run.status))
                Text(stringResource(
                    R.string.card_run_trigger_time,
                    run.trigger,
                    DateFormat.getDateTimeInstance().format(Date(run.startedAt)),
                ))
                if (run.conversationId != null) {
                    MochiTextButton(onClick = onSourceConversation) {
                        Text(stringResource(R.string.card_runs_source_conversation))
                    }
                }
                if (expanded) {
                    Text(stringResource(R.string.card_runs_record_id, run.id))
                    run.parentRunId?.let { Text(stringResource(R.string.card_runs_parent_id, it)) }
                    if (run.argsSummary.isNotBlank()) Text(run.argsSummary)
                    if (run.outputSummary.isNotBlank()) Text(run.outputSummary)
                    run.errorCode?.let { Text(it) }
                }
                if (run.trigger == CardRunEntity.USER_TRIGGER) {
                    MochiTextButton(onClick = onViewInputHistory) {
                        Text(stringResource(R.string.card_runs_input_history))
                    }
                }
                if (artifacts.isNotEmpty()) {
                    Text(stringResource(R.string.card_runs_artifacts, artifacts.size))
                    artifacts.forEach { artifact ->
                        val available = artifact.isAvailable()
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (available) artifact.displayName
                                else stringResource(R.string.card_runs_artifact_missing, artifact.displayName),
                                color = if (available) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                            if (artifact.kind == CardArtifactEntity.TEXT) {
                                Text(artifact.textContent.orEmpty(), maxLines = 2)
                            }
                            if (artifact.kind == CardArtifactEntity.FILE) {
                                val context = LocalContext.current
                                val details = listOfNotNull(
                                    artifact.mimeType,
                                    artifact.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
                                )
                                if (details.isNotEmpty()) Text(details.joinToString(" · "), maxLines = 1)
                            }
                            if (available) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MochiTextButton(onClick = { onOpenArtifact(artifact) }) {
                                        Text(stringResource(R.string.card_runs_artifact_open))
                                    }
                                    MochiTextButton(onClick = { onShareArtifact(artifact) }) {
                                        Text(stringResource(R.string.card_runs_artifact_share))
                                    }
                                }
                            }
                        }
                    }
                }
                run.errorMessage?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, maxLines = 2)
                }
            }
        },
        trailingContent = {
            if (run.canRerun()) {
                MochiTextButton(onClick = onRerun) { Text(stringResource(R.string.card_runs_rerun)) }
            }
        },
    )
}

@Composable
internal fun cardRunStatusLabel(status: String): String = stringResource(
    when (status) {
        CardRunEntity.QUEUED -> R.string.card_runs_status_queued
        CardRunEntity.PREPARING -> R.string.card_runs_status_preparing
        CardRunEntity.RUNNING -> R.string.card_runs_status_running
        CardRunEntity.WAITING_USER -> R.string.card_runs_status_waiting
        CardRunEntity.SUCCEEDED -> R.string.card_runs_status_succeeded
        CardRunEntity.FAILED -> R.string.card_runs_status_failed
        CardRunEntity.CANCELLED -> R.string.card_runs_status_cancelled
        else -> R.string.card_runs_status_interrupted
    },
)
private suspend fun openArtifact(context: Context, artifact: CardArtifactEntity) {
    require(artifact.isAvailable()) { "Artifact is unavailable" }
    val intent = if (artifact.kind == CardArtifactEntity.LINK) {
        Intent(Intent.ACTION_VIEW, Uri.parse(artifact.uri))
    } else {
        val uri = artifactFileUri(context, artifact)
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, artifact.mimeType ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(artifact.displayName.substringAfterLast('.', "").lowercase())
                ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    context.startActivity(intent)
}

private suspend fun shareArtifact(context: Context, artifact: CardArtifactEntity) {
    require(artifact.isAvailable()) { "Artifact is unavailable" }
    val intent = Intent(Intent.ACTION_SEND).apply {
        if (artifact.kind == CardArtifactEntity.TEXT || artifact.kind == CardArtifactEntity.LINK) {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, if (artifact.kind == CardArtifactEntity.TEXT) artifact.textContent else artifact.uri)
        } else {
            val uri = artifactFileUri(context, artifact)
            type = artifact.mimeType ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.card_runs_artifact_share)))
}

private suspend fun artifactFileUri(context: Context, artifact: CardArtifactEntity): Uri {
    val file = artifact.fileOrNull() ?: error("Artifact file is unavailable")
    val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
    return runCatching { FileProvider.getUriForFile(context, authority, file) }
        .getOrElse {
            val cached = withContext(Dispatchers.IO) {
                require(file.length() <= 64L * 1024 * 1024) { "Artifact is too large to share" }
                val directory = File(context.cacheDir, "card_artifacts").apply { mkdirs() }
                File(directory, "${artifact.id}-${file.name}").also { file.copyTo(it, overwrite = true) }
            }
            FileProvider.getUriForFile(context, authority, cached)
        }
}
