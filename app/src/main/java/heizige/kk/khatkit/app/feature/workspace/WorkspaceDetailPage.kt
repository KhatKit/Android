package heizige.kk.khatkit.app.feature.workspace

import heizige.kk.khatkit.workspace.WorkspaceManager
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import heizige.kk.khatkit.app.LocalPageRoute
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.Md3Checkbox
import heizige.kk.khatkit.uikit.mochi.MochiButton
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.uikit.mochi.KkCard
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import ui.feice.mochi.effect.content.MochiCounterText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPages
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPageReselectHandler
import heizige.kk.khatkit.app.core.ui.shell.rememberMochiNavPagesState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicatorType
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.resolveWorkspaceToolApproval
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.app.core.ui.components.ui.ImagePreviewDialog
import heizige.kk.khatkit.app.core.ui.components.ui.RikkaConfirmDialog
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.workspace.RootfsInstallProgress
import heizige.kk.khatkit.workspace.RootfsInstallStage
import heizige.kk.khatkit.workspace.WorkspaceFileEntry
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import heizige.kk.khatkit.workspace.WorkspaceStorageArea
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import java.io.File
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.files.folder
import heizige.kk.khatkit.app.core.ui.icons.files.insertDriveFile
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.uikit.mochi.MochiPullToRefreshBox
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.icons.MochiLucideIcon
import heizige.kk.khatkit.app.core.ui.icons.settings.settings
import heizige.kk.khatkit.app.core.ui.icons.social.share
import heizige.kk.khatkit.app.core.ui.icons.utility.terminal
import heizige.kk.khatkit.app.core.ui.icons.navigation.undo
import heizige.kk.khatkit.app.core.ui.icons.files.uploadFile
import heizige.kk.khatkit.app.core.ui.shell.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.shell.LocalKkPageContentPadding
import heizige.kk.khatkit.app.core.ui.shell.MochiNavBottomBar
import heizige.kk.khatkit.app.core.ui.shell.MochiNavTab
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.MochiDefaults
import heizige.kk.khatkit.uikit.mochi.KkSingleChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.KkMultiChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceFileType
import heizige.kk.khatkit.app.feature.workspace.helper.detectFileType
import androidx.compose.runtime.DisposableEffect
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceDetailState

@Composable
fun WorkspaceDetailPage(id: String) {
    val navController = LocalNavController.current
    val vm: WorkspaceDetailViewModel = hiltViewModel<WorkspaceDetailViewModel, WorkspaceDetailViewModel.Factory>(
        key = "workspace-$id",
        creationCallback = { it.create(id) },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val installProgress by vm.installProgress.collectAsStateWithLifecycle()
    val moon by vm.moon.collectAsStateWithLifecycle()
    val moonPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::pickedMoonPackages)
    val installError by vm.installError.collectAsStateWithLifecycle()
    val settingsError by vm.settingsError.collectAsStateWithLifecycle()
    val navPages = rememberMochiNavPagesState(2)
    var deleteTarget by remember { mutableStateOf<WorkspaceFileEntry?>(null) }
    var showInstallDialog by remember { mutableStateOf(false) }
    var quickSetup by remember(state.workspace) { mutableStateOf(false) }
    var previewImageUri by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var creatingFolder by rememberSaveable(id) { mutableStateOf(false) }
    var folderName by rememberSaveable(id) { mutableStateOf("") }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::importFiles)
    var exportTarget by remember { mutableStateOf<WorkspaceFileEntry?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val entry = exportTarget.also { exportTarget = null } ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        val outputStream = context.contentResolver.openOutputStream(uri) ?: return@rememberLauncherForActivityResult
        vm.exportFile(entry, outputStream)
    }
    val directoryExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        vm.exportFilesToDirectory(uri, context.contentResolver)
    }

    // U7a-6：文件浏览在子目录时返回先回上级目录（登记到 PageBackInterceptor）。
    // 登记时带上所在页：只拦本页的返回，压在下面的页里还开着的浮层不会吞掉栈顶页的返回
    val upBackTokenRoute = LocalPageRoute.current
    val upBackToken = remember { Any() }
    val upBackEnabled = navPages.currentPage == 1 && state.path.isNotBlank()
    DisposableEffect(upBackEnabled) {
        if (upBackEnabled) {
            PageBackInterceptor.push(upBackToken, upBackTokenRoute) {
                vm.goUp()
                true
            }
        } else {
            PageBackInterceptor.pop(upBackToken)
        }
        onDispose { PageBackInterceptor.pop(upBackToken) }
    }

    MochiSettingsPageScaffold(
        title = state.workspace?.name ?: stringResource(R.string.workspace_detail_title),
        scrollEdgeProgress = navPages::scrollEdgeProgress,
        actions = {
            if (navPages.currentPage == 1) {
                MochiBarGroup(navId = "actions") {
                    MochiBarGroupItem(
                        navId = "workspace.createFolder", contentKey = "folder-plus",
                        onClick = { folderName = ""; creatingFolder = true },
                    ) {
                        MochiLucideIcon("folder-plus", contentDescription = stringResource(R.string.chat_page_create_folder))
                    }
                    MochiBarGroupItem(
                        navId = "workspace.import", contentKey = uploadFile.name,
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                    ) {
                        Icon(uploadFile, contentDescription = stringResource(R.string.workspace_detail_import_file))
                    }
                }
            }
        },
        rail = {
            MochiNavBottomBar(
                items = listOf(
                    MochiNavTab(
                        selected = navPages.currentPage == 0,
                        icon = settings,
                        label = stringResource(R.string.workspace_detail_tab_basic),
                        onClick = { navPages.select(0) },
                    ),
                    MochiNavTab(
                        selected = navPages.currentPage == 1,
                        icon = insertDriveFile,
                        label = stringResource(R.string.workspace_detail_tab_files),
                        onClick = { navPages.select(1) },
                    ),
                ),
            )
        },
    ) { _ ->
        // 底栏浮在正文上：两页的列表自己按 contentBottomPadding() 在底部留白
        MochiNavPages(
            state = navPages,
            background = MochiDefaults.groupedBackground(),
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                0 -> WorkspaceBasicPage(
                    workspace = state.workspace,
                    onRefresh = { vm.loadWorkspace().join() },
                    installProgress = installProgress,
                    moon = moon,
                    moonPanel = { workspace ->
                        WorkspaceMoonBitPanel(workspace, moon, vm, onPick = {
                            vm.prepareMoonPicker(workspace)
                            moonPicker.launch(arrayOf("*/*"))
                        })
                    },
                    onInstallRootfs = { showInstallDialog = true },
                    onQuickSetup = { quickSetup = true },
                    onCancelSetup = { vm.cancelSetup() },
                    onToolApprovalChange = vm::setToolApproval,
                    onShellCompatibilityModeChange = vm::setShellCompatibilityMode,
                )

                1 -> WorkspaceFilesPage(
                    state = state,
                    isActive = navPages.currentPage == 1,
                    onRefresh = { vm.refresh().join() },
                    onSelectArea = vm::selectArea,
                    onGoUp = vm::goUp,
                    onResolveImage = { entry, area -> vm.resolveImageFile(entry, area) },
                    onOpen = { entry ->
                        when {
                            entry.isDirectory -> vm.open(entry)

                            entry.name.substringAfterLast('.').equals("svg", ignoreCase = true) ->
                                navController.navigate(
                                    Screen.WorkspaceFileEditor(id, state.area.name, entry.path)
                                )

                            else -> when (entry.detectFileType()) {
                                WorkspaceFileType.TEXT -> navController.navigate(
                                    Screen.WorkspaceFileEditor(id, state.area.name, entry.path)
                                )

                                WorkspaceFileType.IMAGE -> vm.exportToCacheFile(entry, context.cacheDir) { file ->
                                    // 传绝对路径 (而非 content:// URI): Coil 可直接加载,
                                    // 预览弹窗的保存按钮 saveMessageImage 只认 "/" 开头路径, content URI 会报错
                                    previewImageUri = file.absolutePath
                                }

                                WorkspaceFileType.OTHER -> vm.exportToCacheFile(entry, context.cacheDir) { file ->
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file,
                                    )
                                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                                        file.extension.lowercase()
                                    ) ?: "*/*"
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, mime)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, null))
                                    }
                                }
                            }
                        }
                    },
                    onDelete = { deleteTarget = it },
                    onBatchExport = { entries ->
                        if (vm.prepareBatchExport(entries)) directoryExportLauncher.launch(null)
                    },
                    onExport = { entry ->
                        exportTarget = entry
                        exportLauncher.launch(entry.name)
                    },
                    onShare = { entry ->
                        vm.exportToCacheFile(entry, context.cacheDir) { file ->
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file,
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, null))
                        }
                    },
                )
            }
        }
    }

    MochiDialog(
        visible = creatingFolder,
        title = stringResource(R.string.chat_page_create_folder),
        onDismissRequest = { creatingFolder = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(
                label = stringResource(R.string.chat_page_create_folder),
                role = MochiDialogActionRole.Primary,
                enabled = WorkspaceManager.isValidEntryName(folderName.trim()),
                onClick = { creatingFolder = false; vm.createDirectory(folderName) },
            ),
        ),
    ) {
        MochiTextField(
            value = folderName, onValueChange = { folderName = it }, singleLine = true,
            placeholder = stringResource(R.string.chat_page_folder_name), modifier = Modifier.fillMaxWidth(),
        )
    }

    state.exportResult?.let { result ->
        AppDialog(
            onDismissRequest = vm::dismissExportResult,
            title = { Text(stringResource(R.string.workspace_export_result)) },
            text = { Text(result, modifier = Modifier.verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior())) },
            confirmButton = {
                MochiTextButton(onClick = vm::dismissExportResult, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.common_confirm)) }
            },
        )
    }

    state.workspace?.let { workspace ->
        MochiDialog(
            visible = quickSetup,
            onDismissRequest = { quickSetup = false },
            title = stringResource(R.string.agent_linux_setup),
            message = stringResource(R.string.agent_linux_install, workspace.name),
            actions = persistentListOf(
                MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel) { quickSetup = false },
                MochiDialogAction(stringResource(R.string.agent_linux_recheck)) {
                    quickSetup = false
                    vm.installRootfs(recheck = true)
                },
                MochiDialogAction(stringResource(R.string.common_install)) {
                    quickSetup = false
                    vm.installRootfs()
                },
            ),
        )
        if (showInstallDialog) {
            InstallRootfsDialog(
                workspace = workspace,
                onDismiss = { showInstallDialog = false },
                onConfirm = { url ->
                    vm.installRootfs(url)
                    showInstallDialog = false
                },
            )
        }
    }

    installError?.let { message ->
        AppDialog(
            onDismissRequest = vm::dismissInstallError,
            title = { Text(stringResource(R.string.workspace_detail_rootfs_install_failed)) },
            text = { Text(message) },
            confirmButton = {
                MochiTextButton(onClick = vm::dismissInstallError, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
        )
    }

    settingsError?.let { message ->
        AppDialog(
            onDismissRequest = vm::dismissSettingsError,
            title = { Text(stringResource(R.string.workspace_detail_settings_save_failed)) },
            text = { Text(message.ifBlank { stringResource(R.string.workspace_detail_settings_save_failed) }) },
            confirmButton = {
                MochiTextButton(onClick = vm::dismissSettingsError, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
        )
    }

    previewImageUri?.let { uri ->
        ImagePreviewDialog(
            images = listOf(uri),
            onDismissRequest = { previewImageUri = null },
        )
    }

    deleteTarget?.let { entry ->
        RikkaConfirmDialog(
            show = true,
            title = if (entry.isDirectory) stringResource(R.string.workspace_detail_delete_directory) else stringResource(R.string.workspace_detail_delete_file),
            confirmText = stringResource(R.string.common_delete),
            dismissText = stringResource(R.string.common_cancel),
            onConfirm = {
                vm.delete(entry)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        ) {
            Text(stringResource(R.string.workspace_detail_will_delete, entry.path))
        }
    }
}

@Composable
private fun WorkspaceList(
    onRefresh: suspend () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    MochiNavPageReselectHandler(MochiScrollEdgeDefaults.progress(listState)) {
        listState.animateScrollToItem(0)
    }
    val top = LocalKkPageContentPadding.current.calculateTopPadding()
    MochiPullToRefreshBox(
        onRefresh = onRefresh,
        listState = listState,
        indicatorPadding = PaddingValues(top = top),
    ) { overscroll, hold ->
        val padding = MochiDefaults.PageHorizontalPadding
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().then(hold),
            overscrollEffect = overscroll,
            contentPadding = PaddingValues(
                start = padding, end = padding,
                top = top + padding,
                bottom = padding + MochiTabScaffoldDefaults.contentBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            content = content,
        )
    }
}

@Composable
private fun WorkspaceBasicPage(
    workspace: WorkspaceEntity?,
    onRefresh: suspend () -> Unit,
    installProgress: RootfsInstallProgress?,
    moon: WorkspaceDetailViewModel.MoonState,
    moonPanel: @Composable (WorkspaceEntity) -> Unit,
    onInstallRootfs: () -> Unit,
    onQuickSetup: () -> Unit,
    onCancelSetup: () -> Unit,
    onToolApprovalChange: (String, Boolean) -> Unit,
    onShellCompatibilityModeChange: (Boolean) -> Unit,
) {
    val shellStatus = workspace?.shellStatus
    val installing = installProgress != null || shellStatus == WorkspaceShellStatus.INSTALLING.name
    val rootfsReady = shellStatus == WorkspaceShellStatus.READY.name
    val installButtonText = when {
        installing -> stringResource(R.string.workspace_detail_installing)
        rootfsReady -> stringResource(R.string.workspace_detail_reinstall_rootfs)
        else -> stringResource(R.string.workspace_detail_install_rootfs)
    }

    WorkspaceList(onRefresh) {
        item(key = "workspace-info") {
            if (workspace == null) {
                KkLoadingSkeleton(rows = 2, avatar = false)
                return@item
            }
            CardGroup(
                title = { Text(stringResource(R.string.workspace_detail_workspace_info)) },
            ) {
                item(
                    headlineContent = { Text(stringResource(R.string.workspace_detail_name)) },
                    supportingContent = {
                        Text(workspace?.name ?: stringResource(R.string.workspace_detail_loading))
                    },
                )
                item(
                    headlineContent = { Text(stringResource(R.string.workspace_detail_shell_status)) },
                    supportingContent = { Text(shellStatus?.toShellStatusLabel() ?: "-") },
                )
            }
        }

        item {
            CardGroup(
                title = { Text(stringResource(R.string.workspace_detail_enable_shell)) },
            ) {
                item(
                    headlineContent = {
                        Text(stringResource(R.string.workspace_detail_enable_shell_desc))
                    },
                    supportingContent = {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (!rootfsReady && !installing) {
                                MochiButton(onClick = onQuickSetup, enabled = workspace != null, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.agent_linux_setup))
                                }
                            }
                            MochiButton(
                                onClick = onInstallRootfs,
                                enabled = workspace != null && !installing && moon.stage == null,
                                modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Icon(terminal, contentDescription = null)
                                Text(
                                    text = installButtonText,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            installProgress?.let {
                                RootfsProgress(it)
                                MochiTextButton(onClick = onCancelSetup) { Text(stringResource(R.string.agent_linux_cancel)) }
                            }
                        }
                    },
                )
            }
        }

        if (workspace != null && rootfsReady && !installing && heizige.kk.khatkit.app.BuildConfig.KHATKIT_AGENT_MOONBIT) {
            item(key = "workspace-moonbit") { moonPanel(workspace) }
        }
        item {
            CardGroup(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.workspace_detail_compatibility_mode))
                        Text(
                            text = stringResource(R.string.workspace_detail_compatibility_mode_desc),
                            style = MochiTheme.textStyles.body,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            ) {
                item(
                    headlineContent = { Text(stringResource(R.string.workspace_detail_compatibility_mode)) },
                    trailingContent = {
                        KkSwitch(
                            checked = workspace?.shellCompatibilityMode ?: false,
                            onCheckedChange = onShellCompatibilityModeChange,
                            enabled = workspace != null && !installing && moon.stage == null,
                        )
                    },
                )
            }
        }

        item {
            WorkspaceToolApprovalCard(
                workspace = workspace,
                onToolApprovalChange = onToolApprovalChange,
            )
        }
    }
}

@Composable
private fun WorkspaceToolApprovalCard(
    workspace: WorkspaceEntity?,
    onToolApprovalChange: (String, Boolean) -> Unit,
) {
    val overrides = workspace?.toolApprovalOverrides().orEmpty()
    val tools = workspaceToolApprovalItems()

    CardGroup(
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.workspace_detail_tool_approval))
                Text(
                    text = stringResource(R.string.workspace_detail_tool_approval_desc),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        tools.forEach { (toolName, label) ->
            item(
                headlineContent = { Text(label) },
                supportingContent = {
                    Text(
                        text = toolName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingContent = {
                    KkSwitch(
                        checked = resolveWorkspaceToolApproval(toolName, overrides),
                        onCheckedChange = { onToolApprovalChange(toolName, it) },
                        enabled = workspace != null,
                    )
                },
            )
        }
    }
}

@Composable
private fun workspaceToolApprovalItems() = listOf(
    "workspace_read_file" to stringResource(R.string.workspace_detail_tool_read_file),
    "workspace_write_file" to stringResource(R.string.workspace_detail_tool_write_file),
    "workspace_edit_file" to stringResource(R.string.workspace_detail_tool_edit_file),
    "workspace_shell" to stringResource(R.string.workspace_detail_tool_shell),
)

@Composable
private fun RootfsProgress(progress: RootfsInstallProgress) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val fraction = progress.totalBytes?.takeIf { it > 0 }?.let {
            (progress.bytesRead.toFloat() / it).coerceIn(0f, 1f)
        }
        if (fraction != null && progress.stage == RootfsInstallStage.DOWNLOADING) {
            KkProgressIndicator(type = KkProgressIndicatorType.Linear,
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            KkProgressIndicator(type = KkProgressIndicatorType.Linear, modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = when (progress.stage) {
                RootfsInstallStage.DOWNLOADING -> {
                    val total = progress.totalBytes?.let { " / ${it.fileSizeToString()}" }.orEmpty()
                    stringResource(R.string.workspace_detail_downloading, progress.bytesRead.fileSizeToString(), total)
                }

                RootfsInstallStage.EXTRACTING -> {
                    val entry = progress.currentEntry?.let { " · $it" }.orEmpty()
                    stringResource(R.string.workspace_detail_extracting, progress.entriesExtracted, entry)
                }

                RootfsInstallStage.INSTALLED -> stringResource(R.string.agent_linux_check)
            },
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InstallRootfsDialog(
    workspace: WorkspaceEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var url by rememberSaveable(workspace.id) { mutableStateOf(DEFAULT_ROOTFS_URL) }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_detail_install_rootfs)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.workspace_detail_install_rootfs_desc, workspace.name),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
                Md3OutlinedTextFieldWithSlots(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.workspace_detail_download_url)) },
                    maxLines = 5,
                    shape = MochiTheme.shapes.large
                )
            }
        },
        confirmButton = {
            MochiTextButton(
                onClick = { onConfirm(url.trim()) },
                enabled = url.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.common_install))
            }
        },
        dismissButton = {
            MochiTextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun WorkspaceFilesPage(
    state: WorkspaceDetailState,
    isActive: Boolean,
    onRefresh: suspend () -> Unit,
    onSelectArea: (WorkspaceStorageArea) -> Unit,
    onGoUp: () -> Unit,
    onResolveImage: suspend (WorkspaceFileEntry, WorkspaceStorageArea) -> File?,
    onOpen: (WorkspaceFileEntry) -> Unit,
    onDelete: (WorkspaceFileEntry) -> Unit,
    onExport: (WorkspaceFileEntry) -> Unit,
    onBatchExport: (List<WorkspaceFileEntry>) -> Unit,
    onShare: (WorkspaceFileEntry) -> Unit,
) {
    var selecting by remember(state.area, state.path) { mutableStateOf(false) }
    var selectedPaths by remember(state.area, state.path) { mutableStateOf(emptySet<String>()) }
    val files = state.entries.filterNot { it.isDirectory }
    val selectedFiles = files.filter { it.path in selectedPaths }
    fun toggleSelection(entry: WorkspaceFileEntry) {
        selectedPaths = if (entry.path in selectedPaths) selectedPaths - entry.path else selectedPaths + entry.path
    }
    // 登记时带上所在页：只拦本页的返回，压在下面的页里还开着的浮层不会吞掉栈顶页的返回
    val pickBackTokenRoute = LocalPageRoute.current
    val pickBackToken = remember { Any() }
    val pickBackEnabled = selecting && isActive
    DisposableEffect(pickBackEnabled) {
        if (pickBackEnabled) {
            PageBackInterceptor.push(pickBackToken, pickBackTokenRoute) {
                selecting = false
                selectedPaths = emptySet()
                true
            }
        } else {
            PageBackInterceptor.pop(pickBackToken)
        }
        onDispose { PageBackInterceptor.pop(pickBackToken) }
    }
    WorkspaceList(onRefresh) {
        item {
            WorkspaceAreaSelector(
                selected = state.area,
                onSelected = onSelectArea,
            )
        }

        item {
            WorkspacePathBar(
                path = state.path,
                canGoUp = state.path.isNotBlank(),
                onGoUp = onGoUp,
            )
        }

        if (selecting || state.exporting) item {
            Column {
                if (selecting) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MochiTextButton(
                        onClick = {
                            selecting = false
                            selectedPaths = emptySet()
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.workspace_cancel_selection)) }
                    MochiTextButton(onClick = {
                        selectedPaths = if (selectedFiles.size == files.size) emptySet() else files.map { it.path }.toSet()
                    },
                         shapes = ButtonDefaults.shapes(),) { Text(if (files.isNotEmpty() && selectedFiles.size == files.size) stringResource(R.string.workspace_deselect_all) else stringResource(R.string.workspace_select_all)) }
                    MochiTextButton(
                        onClick = { onBatchExport(selectedFiles) },
                        enabled = selectedFiles.isNotEmpty() && !state.exporting,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        MochiCounterText(
                            text = stringResource(R.string.workspace_export_selected, selectedFiles.size),
                            direction = 0,
                            style = MochiTheme.textStyles.body,
                        )
                    }
                }
                if (state.exporting) {
                    KkProgressIndicator(
                        type = KkProgressIndicatorType.Linear,
                        progress = {
                            (state.exportCompleted.toFloat() / state.exportTotal.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MochiCounterText(
                        text = stringResource(R.string.workspace_exporting, state.exportCompleted, state.exportTotal),
                        direction = 1,
                        style = MochiTheme.textStyles.body,
                    )
                }
            }
        }

        state.error?.let { error ->
            item {
                ErrorCard(error)
            }
        }

        if (state.loading && state.entries.isEmpty()) {
            item(key = "directory-loading") {
                KkLoadingSkeleton(rows = 5)
            }
        }

        if (!state.loading && state.entries.isEmpty() && state.error == null) {
            item {
                MochiEmptyState(
                    title = stringResource(R.string.workspace_detail_empty_directory),
                    icon = { MochiLucideIcon("folder") },
                )
            }
        }

        items(state.entries, key = { "${state.area.name}:${it.path}" }) { entry ->
            WorkspaceFileCard(
                entry = entry,
                area = state.area,
                onResolveImage = { onResolveImage(entry, state.area) },
                selecting = selecting,
                selected = entry.path in selectedPaths,
                onToggleSelection = { toggleSelection(entry) },
                onLongClick = {
                    selecting = true
                    selectedPaths = selectedPaths + entry.path
                },
                onOpen = {
                    if (selecting && !entry.isDirectory) toggleSelection(entry) else onOpen(entry)
                },
                onDelete = { onDelete(entry) },
                onExport = { onExport(entry) },
                onShare = { onShare(entry) },
            )
        }
    }
}

@Composable
private fun WorkspaceAreaSelector(
    selected: WorkspaceStorageArea,
    onSelected: (WorkspaceStorageArea) -> Unit,
) {
    val areas = listOf(
        WorkspaceStorageArea.FILES to stringResource(R.string.workspace_detail_area_files),
        WorkspaceStorageArea.LINUX to stringResource(R.string.workspace_detail_area_rootfs),
    )
    KkSingleChoiceSegmentedRow(
        modifier = Modifier.fillMaxWidth(),
        items = areas.map { (area, label) ->
            SegmentedItem(
                label = label,
                selected = selected == area,
                onClick = { onSelected(area) },
            )
        },
    )
}

@Composable
private fun WorkspacePathBar(
    path: String,
    canGoUp: Boolean,
    onGoUp: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MochiIconButton(
            enabled = canGoUp,
            onClick = onGoUp,
            shapes = IconButtonDefaults.shapes(),
        ) {
            Icon(undo, contentDescription = null)
        }
        Text(
            text = path.ifBlank { "/" },
            modifier = Modifier.weight(1f),
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WorkspaceFileCard(
    entry: WorkspaceFileEntry,
    area: WorkspaceStorageArea,
    onResolveImage: suspend () -> File?,
    selecting: Boolean,
    selected: Boolean,
    onToggleSelection: () -> Unit,
    onLongClick: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isImage = !entry.isDirectory && entry.detectFileType() == WorkspaceFileType.IMAGE
    var resolvingImage by remember(area, entry.path, entry.updatedAt, entry.sizeBytes) {
        mutableStateOf(isImage)
    }
    val imageFile by produceState<File?>(
        initialValue = null,
        key1 = if (isImage) area else null,
        key2 = if (isImage) entry.path else null,
        key3 = if (isImage) "${entry.updatedAt}:${entry.sizeBytes}" else null,
    ) {
        if (isImage) {
            value = try {
                onResolveImage()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            } finally {
                resolvingImage = false
            }
        }
    }

    KkCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpen,
                onLongClick = if (entry.isDirectory) null else onLongClick,
                onLongClickLabel = if (entry.isDirectory) null else stringResource(R.string.workspace_select_file),
            ),
        colors = CustomColors.cardColorsOnSurfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting && !entry.isDirectory) {
                Md3Checkbox(checked = selected, onCheckedChange = { onToggleSelection() })
            }
            if (isImage) {
                val context = LocalContext.current
                val imageRequest = remember(imageFile, entry.updatedAt, entry.sizeBytes) {
                    imageFile?.let {
                        ImageRequest.Builder(context)
                            .data(it)
                            .memoryCacheKey("workspace:${it.absolutePath}:${entry.updatedAt}:${entry.sizeBytes}")
                            .build()
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MochiTheme.shapes.small)
                        .background(MochiTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = insertDriveFile,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                    imageRequest?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    if (resolvingImage) {
                        KkSkeletonBlock(Modifier.fillMaxSize(), shape = MochiTheme.shapes.small)
                    }
                }
            } else {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (entry.isDirectory) folder else insertDriveFile,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (entry.isDirectory) {
                            MochiTheme.colorScheme.primary
                        } else {
                            MochiTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = entry.name,
                    style = MochiTheme.textStyles.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.path,
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!entry.isDirectory) {
                Text(
                    text = entry.sizeBytes.fileSizeToString(),
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!selecting) Box {
                val menuItems = buildList {
                    if (!entry.isDirectory) {
                        add(MochiItem(
                            label = stringResource(R.string.common_export),
                            icon = { color -> Icon(uploadFile, contentDescription = null, tint = color) },
                        ))
                        add(MochiItem(
                            label = stringResource(R.string.common_share),
                            icon = { color -> Icon(share, contentDescription = null, tint = color) },
                        ))
                    }
                    add(MochiItem(
                        label = stringResource(R.string.common_delete),
                        destructive = true,
                        icon = { color -> Icon(delete, contentDescription = null, tint = color) },
                    ))
                }
                MochiDropdown(
                    expanded = menuExpanded,
                    onExpandedChange = { menuExpanded = it },
                    items = kotlinx.collections.immutable.persistentListOf(*menuItems.toTypedArray()),
                    onItemClick = { index ->
                        menuExpanded = false
                        val deleteIndex = menuItems.lastIndex
                        when {
                            index == deleteIndex -> onDelete()
                            index == 0 -> onExport()
                            else -> onShare()
                        }
                    },
                    onClick = { menuExpanded = !menuExpanded },
                    buttonContent = { Icon(moreVert, contentDescription = null) },
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    KkCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CustomColors.cardColorsOnSurfaceContainer,
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp),
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun String.toShellStatusLabel(): String = when (this) {
    WorkspaceShellStatus.DISABLED.name -> stringResource(R.string.workspace_detail_shell_disabled)
    WorkspaceShellStatus.INSTALLING.name -> stringResource(R.string.workspace_detail_shell_installing)
    WorkspaceShellStatus.READY.name -> stringResource(R.string.workspace_detail_shell_ready)
    WorkspaceShellStatus.BROKEN.name -> stringResource(R.string.workspace_detail_shell_broken)
    else -> lowercase()
}

private const val DEFAULT_ROOTFS_URL =
    "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-arm64.tar.gz"
