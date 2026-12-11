package heizige.kk.khatkit.app.feature.workspace

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import heizige.kk.khatkit.uikit.mochi.KkGroupedColumn
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed as lazyItemsIndexed
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.RikkaConfirmDialog
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import heizige.kk.khatkit.app.core.util.plus
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.files.insertDriveFile
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.components.ui.MochiFab
import heizige.kk.khatkit.app.core.ui.components.khatkit.TreeUriPaths
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import heizige.kk.khatkit.app.core.ui.components.ui.MochiFabDefaults
import heizige.kk.khatkit.app.core.ui.shell.MochiSettingsPageScaffold
import ui.feice.mochi.theme.MochiTheme
import java.io.File

@Composable
fun WorkspacePage(vm: WorkspaceViewModel = hiltViewModel()) {
    val navController = LocalNavController.current
    val workspaces by vm.workspaces.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var selectedDirectory by rememberSaveable { mutableStateOf<String?>(null) }
    var editTarget by remember { mutableStateOf<WorkspaceEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkspaceEntity?>(null) }
    val context = LocalContext.current
    val directoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val path = uri?.let { TreeUriPaths.fromTreeUri(context, it) } ?: return@rememberLauncherForActivityResult
        selectedDirectory = path
        showAddDialog = true
    }

    MochiSettingsPageScaffold(
        title = stringResource(R.string.workspace_page_title),
        scrollBehavior = scrollBehavior,
        floatingActionButton = {
            MochiFab(
                icon = add,
                contentDescription = stringResource(R.string.workspace_page_create),
                onClick = { directoryLauncher.launch(null) },
                modifier = Modifier.navigationBarsPadding().padding(16.dp),
            )
        },
    ) { innerPadding ->
        // 与助手/提供商列表同一套分组：整列看着是一张卡片，圆角按 index/count 逐项算
        // （首项只圆上边、末项只圆下边、中间项直角），项间距取全局列表卡片样式。
        // 不用 CardGroup —— 那会把所有项收进一个 Column，丢掉「每项一个 lazy item」
        // 与稳定 key。
        val cards = listCardStyle()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(
                start = 16.dp,
                top = 16.dp,
                end = 16.dp,
                bottom = MochiFabDefaults.stackHeight() + 16.dp,
            ) + WindowInsets.navigationBars.asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(cards.gap),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            if (workspaces.isEmpty()) {
                item {
                    EmptyWorkspaceState()
                }
            }

            lazyItemsIndexed(workspaces, key = { _, workspace -> workspace.id }) { index, workspace ->
                KkGroupedColumn(
                    shape = cards.indexedShape(index, workspaces.size),
                    containerColor = MochiListDefaults.colors().container,
                    topDivider = index > 0 && cards.gap == 0.dp,
                ) {
                    WorkspaceItem(
                        workspace = workspace,
                        shape = cards.indexedShape(index, workspaces.size),
                        onRename = { editTarget = workspace },
                        onDelete = { deleteTarget = workspace },
                        onOpen = { navController.navigate(Screen.WorkspaceDetail(workspace.id)) },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        val directory = selectedDirectory
        EditWorkspaceDialog(
            title = stringResource(R.string.workspace_page_create),
            initialName = directory?.let(::File)?.name.orEmpty(),
            existingNames = workspaces.map { it.name.trim() }.toSet(),
            directoryPath = directory,
            onDismiss = {
                showAddDialog = false
                selectedDirectory = null
            },
            onConfirm = { name ->
                vm.create(name, directory.orEmpty())
                showAddDialog = false
                selectedDirectory = null
            },
        )
    }

    editTarget?.let { workspace ->
        EditWorkspaceDialog(
            title = stringResource(R.string.workspace_page_rename),
            initialName = workspace.name,
            existingNames = workspaces.filter { it.id != workspace.id }.map { it.name.trim() }.toSet(),
            onDismiss = { editTarget = null },
            onConfirm = { name ->
                vm.rename(workspace, name)
                editTarget = null
            },
        )
    }

    RikkaConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(R.string.workspace_page_delete),
        confirmText = stringResource(R.string.common_delete),
        dismissText = stringResource(R.string.common_cancel),
        onConfirm = {
            deleteTarget?.let { vm.delete(it) }
            deleteTarget = null
        },
        onDismiss = { deleteTarget = null },
    ) {
        Text(stringResource(R.string.workspace_page_delete_confirm))
    }
}

@Composable
private fun EmptyWorkspaceState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = insertDriveFile,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.workspace_page_empty),
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.workspace_page_empty_desc),
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WorkspaceItem(
    workspace: WorkspaceEntity,
    shape: Shape,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    // 行内容全部走 MochiOptionItem 槽位，双风格分流在组件内部（见 MochiOptionItem.kt），
    // 调用点不再写风格分支、也不再自己上 cardColors。
    MochiOptionItem(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        leadingContent = {
            Icon(
                imageVector = insertDriveFile,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MochiTheme.colorScheme.primary,
            )
        },
        titleContent = {
            Text(
                text = workspace.name,
                style = MochiTheme.textStyles.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = workspace.shellStatus.toShellStatusLabel(),
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Box {
                MochiDropdown(
                    expanded = menuExpanded,
                    onExpandedChange = { menuExpanded = it },
                    items = kotlinx.collections.immutable.persistentListOf(
                        MochiItem(
                            label = stringResource(R.string.common_rename),
                            icon = { color -> Icon(edit, contentDescription = null, tint = color) },
                        ),
                        MochiItem(
                            label = stringResource(R.string.common_delete),
                            destructive = true,
                            icon = { color -> Icon(delete, contentDescription = null, tint = color) },
                        ),
                    ),
                    onItemClick = { index ->
                        menuExpanded = false
                        when (index) {
                            0 -> onRename()
                            1 -> onDelete()
                        }
                    },
                    onClick = { menuExpanded = !menuExpanded },
                    buttonContent = { Icon(moreVert, contentDescription = null) },
                )
            }
        },
    )
}

@Composable
internal fun EditWorkspaceDialog(
    title: String,
    initialName: String,
    existingNames: Set<String>,
    directoryPath: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    val trimmedName = name.trim()
    val isDuplicate = trimmedName.isNotEmpty() && trimmedName in existingNames

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Md3OutlinedTextFieldWithSlots(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.workspace_page_name)) },
                    singleLine = true,
                    isError = isDuplicate,
                    supportingText = {
                        if (isDuplicate) Text(stringResource(R.string.workspace_page_name_duplicate))
                    },
                    shape = MochiTheme.shapes.large
                )
                directoryPath?.takeIf { it.isNotBlank() }?.let { path ->
                    Text(
                        text = path,
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            MochiTextButton(
                onClick = { onConfirm(trimmedName) },
                enabled = name.isNotBlank() && !isDuplicate,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            MochiTextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
