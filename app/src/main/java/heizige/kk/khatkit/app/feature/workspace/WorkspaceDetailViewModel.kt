package heizige.kk.khatkit.app.feature.workspace


import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import android.provider.OpenableColumns
import java.io.OutputStream
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.data.repository.MoonBitOperation
import heizige.kk.khatkit.workspace.MoonBitStage
import heizige.kk.khatkit.workspace.WorkspaceMoonBit
import heizige.kk.khatkit.workspace.RootfsInstallProgress
import heizige.kk.khatkit.workspace.RootfsInstallStage
import heizige.kk.khatkit.workspace.WorkspaceFileEntry
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.workspace.WorkspaceStorageArea
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionManager
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceDetailState
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalState
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalEntry

@HiltViewModel(assistedFactory = WorkspaceDetailViewModel.Factory::class)
class WorkspaceDetailViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val repository: WorkspaceRepository,
    private val terminalSessionManager: WorkspaceTerminalSessionManager,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: String): WorkspaceDetailViewModel
    }
    private val _state = MutableStateFlow(WorkspaceDetailState())
    val state = _state.asStateFlow()

    private var pendingExport: Pair<WorkspaceStorageArea, List<WorkspaceFileEntry>>? = null

    fun prepareBatchExport(entries: List<WorkspaceFileEntry>): Boolean {
        val files = entries.filterNot { it.isDirectory }
        if (pendingExport != null || state.value.exporting || files.isEmpty()) return false
        pendingExport = state.value.area to files
        return true
    }

    fun dismissExportResult() {
        _state.update { it.copy(exportResult = null) }
    }

    fun exportFilesToDirectory(treeUri: Uri?, resolver: ContentResolver) {
        val (area, entries) = pendingExport.also { pendingExport = null } ?: return
        if (treeUri == null) return
        _state.update { it.copy(exporting = true, exportCompleted = 0, exportTotal = entries.size, exportResult = null) }
        viewModelScope.launch {
            var succeeded = 0
            val failures = mutableListOf<String>()
            try {
                withContext(Dispatchers.IO) {
                    val parent = DocumentsContract.buildDocumentUriUsingTree(
                        treeUri, DocumentsContract.getTreeDocumentId(treeUri)
                    )
                    entries.forEachIndexed { index, entry ->
                        ensureActive()
                        var destination: Uri? = null
                        try {
                            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                                entry.name.substringAfterLast('.', "").lowercase()
                            ) ?: "application/octet-stream"
                            val document = DocumentsContract.createDocument(resolver, parent, mime, entry.name)
                                ?: error(context.getString(R.string.workspace_create_file_failed))
                            destination = document
                            val output = resolver.openOutputStream(document) ?: error(context.getString(R.string.workspace_open_file_failed))
                            output.use { repository.exportFile(id, area, entry.path, it) }
                            succeeded++
                            destination = null
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            failures += context.getString(R.string.workspace_export_file_failed_named, entry.name, error.message ?: context.getString(R.string.workspace_export_failed))
                        } finally {
                            // 只清理本次创建但未完整写入的文件。
                            destination?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                        }
                        _state.update { it.copy(exportCompleted = index + 1) }
                    }
                }
                _state.update {
                    it.copy(exportResult = buildString {
                        append(context.getString(R.string.workspace_export_progress, succeeded, entries.size))
                        if (failures.isNotEmpty()) append("\n\n" + failures.joinToString("\n"))
                    })
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(exportResult = context.getString(R.string.workspace_export_failed_detail, error.message ?: "")) }
            } finally {
                _state.update { it.copy(exporting = false) }
            }
        }
    }

    private val _terminalState = MutableStateFlow(WorkspaceTerminalState())
    val terminalState = _terminalState.asStateFlow()

    private val _installProgress = MutableStateFlow<RootfsInstallProgress?>(null)
    val installProgress = _installProgress.asStateFlow()

    private val _installError = MutableStateFlow<String?>(null)
    val installError = _installError.asStateFlow()

    private val _settingsError = MutableStateFlow<String?>(null)
    val settingsError = _settingsError.asStateFlow()

    fun dismissSettingsError() {
        _settingsError.value = null
    }

    init {
        loadWorkspace()
        refresh()
    }

    fun selectArea(area: WorkspaceStorageArea) {
        _state.update {
            it.copy(
                area = area,
                path = "",
                entries = emptyList(),
                error = null,
            )
        }
        refresh()
    }

    fun open(entry: WorkspaceFileEntry) {
        if (!entry.isDirectory) return
        _state.update { it.copy(path = entry.path, entries = emptyList(), error = null) }
        refresh()
    }

    fun goUp() {
        val path = state.value.path
        if (path.isBlank()) return
        _state.update {
            it.copy(
                path = path.substringBeforeLast('/', missingDelimiterValue = ""),
                entries = emptyList(),
                error = null,
            )
        }
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        val directory = state.value
        _state.update { it.copy(loading = true, error = null) }
        val result = runCatching {
            repository.listFiles(id = id, area = directory.area, path = directory.path)
        }
        _state.update { current ->
            // 下拉后可能已进入另一个目录，不用旧请求覆盖新目录。
            if (current.area != directory.area || current.path != directory.path) return@update current
            current.copy(
                entries = result.getOrDefault(current.entries),
                loading = false,
                error = result.exceptionOrNull()?.let { it.message ?: context.getString(R.string.workspace_load_files_failed) },
            )
        }
    }

    fun delete(entry: WorkspaceFileEntry) {
        viewModelScope.launch {
            runCatching {
                repository.deleteFile(
                    id = id,
                    area = state.value.area,
                    path = entry.path,
                    recursive = entry.isDirectory,
                )
            }.onSuccess {
                refresh()
            }.onFailure { error ->
                _state.update { it.copy(error = error.message ?: context.getString(R.string.workspace_delete_failed)) }
            }
        }
    }

    fun createDirectory(name: String) {
        val target = state.value
        viewModelScope.launch {
            try {
                repository.createDirectory(id, target.area, target.path, name.trim())
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(error = context.getString(R.string.workspace_folder_failed)) }
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val target = state.value
        viewModelScope.launch {
            val failures = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                uris.count { uri ->
                    ensureActive()
                    try {
                        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null }
                            ?: uri.lastPathSegment?.substringAfterLast('/') ?: "imported_file"
                        checkNotNull(resolver.openInputStream(uri)).use { input ->
                            repository.importFile(id, target.area, target.path, name, input)
                        }
                        false
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        true
                    }
                }
            }
            refresh().join()
            if (failures > 0) {
                val error = context.resources.getQuantityString(R.plurals.workspace_import_failures, failures, failures)
                _state.update { it.copy(error = error) }
            }
        }
    }

    fun exportFile(entry: WorkspaceFileEntry, outputStream: OutputStream) {
        viewModelScope.launch {
            runCatching {
                repository.exportFile(
                    id = id,
                    area = state.value.area,
                    path = entry.path,
                    outputStream = outputStream,
                )
            }.onFailure { error ->
                _state.update { it.copy(error = error.message ?: context.getString(R.string.workspace_export_file_failed)) }
            }
        }
    }

    suspend fun resolveImageFile(
        entry: WorkspaceFileEntry,
        area: WorkspaceStorageArea,
    ): File = repository.resolveFile(id, area, entry.path)

    /**
     * 把当前区域下的文件导出到 cacheDir 的临时文件, 完成后回调 [onReady].
     * 供分享 / 图片预览 / 交给系统应用打开等复用 (它们都需要一个 FileProvider 可访问的真实 File).
     */
    fun exportToCacheFile(entry: WorkspaceFileEntry, cacheDir: File, onReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val dir = File(cacheDir, "workspace_share").apply { mkdirs() }
                val file = File(dir, entry.name)
                file.outputStream().use { output ->
                    repository.exportFile(
                        id = id,
                        area = state.value.area,
                        path = entry.path,
                        outputStream = output,
                    )
                }
                file
            }.onSuccess(onReady).onFailure { error ->
                _state.update { it.copy(error = error.message ?: context.getString(R.string.workspace_export_file_failed)) }
            }
        }
    }

    fun setShellCompatibilityMode(enabled: Boolean) {
        viewModelScope.launch {
            try {
                repository.setShellCompatibilityMode(id, enabled)
                val workspace = repository.getById(id)
                _state.update { it.copy(workspace = workspace) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _settingsError.value = error.message.orEmpty()
            }
        }
    }

    fun setToolApproval(toolName: String, needsApproval: Boolean) {
        viewModelScope.launch {
            val workspace = state.value.workspace ?: return@launch
            repository.setToolApproval(workspace.id, toolName, needsApproval)
            loadWorkspace()
        }
    }

    private var setupJob: kotlinx.coroutines.Job? = null
    internal data class MoonState(
        val installation: WorkspaceMoonBit.Installation? = null,
        val stage: MoonBitStage? = null,
        val error: Int? = null,
    )
    private val _moon = MutableStateFlow(MoonState())
    internal val moon = _moon.asStateFlow()
    private var pickerTarget: WorkspaceEntity? = null

    internal fun prepareMoonPicker(workspace: WorkspaceEntity) {
        pickerTarget = workspace
    }

    internal fun pickedMoonPackages(uris: List<Uri>) {
        val target = pickerTarget.also { pickerTarget = null } ?: return
        if (uris.isEmpty()) return
        if (uris.distinct().size != 2 || uris.size != 2 || uris.any { it.scheme != "content" }) {
            _moon.update { it.copy(error = R.string.moon_setup_packages_error) }
            return
        }
        manageMoon(target, null, MoonBitOperation.INSTALL, uris)
    }

    internal fun manageMoon(
        workspace: WorkspaceEntity, expected: WorkspaceMoonBit.Installation?, operation: MoonBitOperation,
        uris: List<Uri> = emptyList(),
    ) {
        if (setupJob?.isCompleted == false || !heizige.kk.khatkit.app.BuildConfig.KHATKIT_AGENT_MOONBIT) return
        setupJob = viewModelScope.launch {
            _moon.value = MoonState(expected, MoonBitStage.CHECKSUM)
            try {
                repository.manageMoonBit(workspace, expected, operation, uris.map { uri ->
                    { requireNotNull(context.contentResolver.openInputStream(uri)) }
                }) { stage -> _moon.update { it.copy(stage = stage) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: UnsatisfiedLinkError) {
                _moon.update { it.copy(error = R.string.moon_setup_host_error) }
            } catch (e: Exception) {
                _moon.update {
                    it.copy(error = when {
                        e.message == "MOON_PACKAGE_MISMATCH" -> R.string.moon_setup_packages_error
                        e.message == "WORKSPACE_CHANGED" -> R.string.agent_setup_changed
                        e.message == "UNSUPPORTED_ABI" -> R.string.agent_linux_unsupported
                        it.stage == MoonBitStage.BUILD -> R.string.moon_setup_build_error
                        it.stage == MoonBitStage.VALIDATE -> R.string.moon_setup_host_error
                        else -> R.string.moon_setup_failed
                    })
                }
            } finally {
                _moon.update { it.copy(stage = null) }
                loadWorkspace()
            }
        }
    }

    fun cancelSetup() = setupJob?.cancel()

    fun installRootfs(url: String? = null, recheck: Boolean = false) {
        if (setupJob?.isCompleted == false) return
        setupJob = viewModelScope.launch {
            _installError.value = null
            val workspace = state.value.workspace ?: return@launch
            _installProgress.value = RootfsInstallProgress(
                stage = if (recheck) RootfsInstallStage.INSTALLED else RootfsInstallStage.DOWNLOADING)
            try {
                when {
                    recheck -> repository.recheckLinux(workspace)
                    url == null -> repository.initializeLinux(workspace) { _installProgress.value = it }
                    else -> {
                        terminalSessionManager.closeWorkspace(workspace.root)
                        repository.installRootfs(workspace.id, url) { _installProgress.value = it }
                    }
                }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (error: Throwable) {
                _installError.value = when {
                    recheck || error.message == "LINUX_PROBE_FAILED" -> context.getString(R.string.agent_linux_probe_failed)
                    error.message == "UNSUPPORTED_ABI" -> context.getString(R.string.agent_linux_unsupported)
                    error.message in setOf("ROOTFS_NOT_EMPTY", "PROJECT_MISSING") -> context.getString(R.string.agent_linux_existing)
                    else -> error.message ?: context.getString(R.string.workspace_rootfs_install_failed)
                }
            } finally {
                _installProgress.value = null
                loadWorkspace()
            }
        }
    }

    fun dismissInstallError() {
        _installError.value = null
    }

    fun executeTerminalCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isBlank()) return
        // 原子地完成「检查 running」与「置 running=true」, 避免两次快速提交并发启动两条命令
        val previous = _terminalState.getAndUpdate { state ->
            if (state.running) {
                state
            } else {
                state.copy(
                    running = true,
                    input = "",
                    history = state.history + WorkspaceTerminalEntry.Command(trimmed),
                )
            }
        }
        if (previous.running) return
        viewModelScope.launch {
            runCatching {
                repository.executeCommand(id, trimmed)
            }.onSuccess { result ->
                _terminalState.update {
                    it.copy(
                        running = false,
                        history = it.history + WorkspaceTerminalEntry.Result(result),
                    )
                }
            }.onFailure { error ->
                _terminalState.update {
                    it.copy(
                        running = false,
                        history = it.history + WorkspaceTerminalEntry.Error(error.message ?: context.getString(R.string.workspace_command_failed)),
                    )
                }
            }
        }
    }

    fun updateTerminalInput(input: String) {
        _terminalState.update { it.copy(input = input) }
    }

    fun clearTerminal() {
        _terminalState.update { it.copy(history = emptyList()) }
    }

    fun loadWorkspace() = viewModelScope.launch {
        val workspace = repository.getById(id)
        _state.update { it.copy(workspace = workspace) }
        if (heizige.kk.khatkit.app.BuildConfig.KHATKIT_AGENT_MOONBIT) {
            val selected = repository.managedMoonBit(id)
            _moon.update { it.copy(installation = selected) }
        }
    }
}
