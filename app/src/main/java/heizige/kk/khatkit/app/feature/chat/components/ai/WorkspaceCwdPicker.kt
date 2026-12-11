package heizige.kk.khatkit.app.feature.chat.components.ai

import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.basic.MochiSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.workspace.WorkspaceFileEntry
import heizige.kk.khatkit.workspace.WorkspaceStorageArea
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.icons.files.folder
import heizige.kk.khatkit.app.core.ui.icons.navigation.undo
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows

@Composable
fun WorkspaceCwdPickerSheet(
    sheetState: MochiSheetState,
    workspaceId: String,
    currentCwd: String?,
    onSelectCwd: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val workspaceRepository: WorkspaceRepository = rememberAppEntryPoint().workspaceRepository()

    var browsePath by remember { mutableStateOf(fromAbsolutePath(currentCwd)) }
    var entries by remember { mutableStateOf<List<WorkspaceFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(browsePath) {
        loading = true
        try {
            val result = withContext(Dispatchers.IO) { workspaceRepository.listFiles(workspaceId, WorkspaceStorageArea.FILES, browsePath) }
            entries = result.sortedWith(compareByDescending<WorkspaceFileEntry> { it.isDirectory }.thenBy { it.name })
            loading = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            entries = emptyList()
            loading = false
        }
    }

    // 状态仍由调用方持有，头部与正文安全区统一交给共享面板壳。
    val confirmSelection = {
        onSelectCwd(toAbsolutePath(browsePath))
        onDismiss()
    }
    PrimaryBottomSheet(
        state = sheetState,
        title = stringResource(R.string.workspace_cwd_select_directory),
        imageVector = folder,
        confirmText = stringResource(R.string.workspace_cwd_set),
        onConfirm = confirmSelection,
        onDismiss = onDismiss,
        scrollable = false,
    ) { _ ->
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MochiListSectionFooter(text = stringResource(R.string.workspace_cwd_select_desc))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MochiIconButton(
                    enabled = browsePath.isNotBlank(),
                    onClick = { browsePath = browsePath.substringBeforeLast('/', missingDelimiterValue = "") },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(undo, contentDescription = stringResource(R.string.back))
                }
                Text(
                    text = toAbsolutePath(browsePath),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), flingBehavior = MochiScrollDefaults.flingBehavior()) {
                val dirs = entries.filter { it.isDirectory }
                mochiListSection("directories") {
                    rows(dirs, key = { it.path }) { entry ->
                        MochiListRow(
                            title = entry.name,
                            onClick = { browsePath = entry.path },
                            leading = { Icon(folder, contentDescription = null) },
                            chevron = true,
                        )
                    }
                    if (loading) {
                        row { MochiListRow(title = stringResource(R.string.workspace_detail_loading), loading = true) }
                    } else if (dirs.isEmpty()) {
                        row { MochiListRow(title = stringResource(R.string.workspace_cwd_no_subdirectories)) }
                    }
                }
            }

            if (currentCwd != null) {
                MochiListSection {
                    MochiListRow(
                        title = stringResource(R.string.workspace_cwd_reset),
                        onClick = {
                            onSelectCwd(null)
                            sheetState.hide()
                        },
                    )
                }
            }
        }
    }
}

private const val WORKSPACE_PREFIX = "/workspace"

private fun toAbsolutePath(relativePath: String): String {
    return if (relativePath.isBlank()) WORKSPACE_PREFIX else "$WORKSPACE_PREFIX/$relativePath"
}

private fun fromAbsolutePath(absolutePath: String?): String {
    if (absolutePath.isNullOrBlank()) return ""
    return absolutePath.removePrefix("$WORKSPACE_PREFIX/").removePrefix(WORKSPACE_PREFIX)
}
