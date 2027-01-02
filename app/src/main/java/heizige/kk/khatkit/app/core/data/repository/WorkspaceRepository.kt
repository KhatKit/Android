package heizige.kk.khatkit.app.core.data.repository

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.dao.WorkspaceDAO
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.workspace.RootfsInstallProgress
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.MoonBitPackage
import heizige.kk.khatkit.workspace.MoonBitStage
import heizige.kk.khatkit.workspace.WorkspaceMoonBit
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceFileEntry
import heizige.kk.khatkit.workspace.WorkspaceManager
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import heizige.kk.khatkit.workspace.WorkspaceStorageArea
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.uuid.Uuid

/** Scoped to a delegated tool invocation; never cached on the shared workspace or mutex. */
internal class WorkspaceCommandGuard(private val checkAccess: (WorkspaceEntity?) -> Unit) :
    AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<WorkspaceCommandGuard>
    fun verify(workspace: WorkspaceEntity?) = checkAccess(workspace)
}

class WorkspaceRepository(
    private val dao: WorkspaceDAO,
    private val manager: WorkspaceManager,
    private val rootfsInstaller: RootfsInstaller,
    private val settingsStore: SettingsRepository,
) {
    private val mutationLocks = ConcurrentHashMap<String, Mutex>()

    internal suspend fun <T> withCommandSnapshot(id: String, block: suspend (busy: Boolean) -> T): T =
        mutationLocks.getOrPut(id) { Mutex() }.withLock {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            block(manager.hasRunningCommands(workspace.root))
        }

    /**
     * Commands can change any project file. Serialize them with controlled edits across chats,
     * and refuse edits while a detached command is still running.
     */
    suspend fun <T> withProjectMutation(id: String, block: suspend () -> T): T =
        withCommandSnapshot(id) { busy ->
            check(!busy) {
                "workspace_busy: read or stop running commands before modifying this project"
            }
            block()
        }

    /** A project path must remain in the mounted files directory, including through symlinks. */
    suspend fun resolveProjectPath(id: String, path: String = "/workspace"): File =
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            val normalized = normalizeWorkspacePath(path, "/workspace")
            val root = manager.filesDir(workspace.root).canonicalFile
            check(root.isDirectory) { "Workspace directory is missing" }
            val requested = File(root, normalized.removePrefix("/workspace").trimStart('/')).absoluteFile
            val target = requested.canonicalFile
            require(requested == target) {
                "Symbolic project paths are unsupported; use the canonical project path and its instructions"
            }
            require(target == root || target.toPath().startsWith(root.toPath())) {
                "Path escapes workspace through a symbolic link"
            }
            target
        }

    suspend fun requireCodingEnvironment(id: String, cwd: String) {
        val workspace = getById(id) ?: error("Bound workspace is missing")
        check(workspace.shellStatus == WorkspaceShellStatus.READY.name && manager.hasRootfs(workspace.root)) {
            "Workspace Rootfs is not ready; install or repair it before starting a coding task"
        }
        check(resolveProjectPath(id, cwd).isDirectory) { "Project working directory is missing" }
    }

    fun listFlow(): Flow<List<WorkspaceEntity>> = dao.listFlow().onEach { workspaces ->
        workspaces.forEach(::bindWorkspaceDirectory)
    }

    suspend fun checkIntegrity() = withContext(Dispatchers.IO) {
        for (entry in dao.getAll()) {
            mutationLocks.getOrPut(entry.id) { Mutex() }.withLock {
                getById(entry.id)?.let { checkShellState(it) }
            }
        }
    }

    private suspend fun checkShellState(workspace: WorkspaceEntity) {
        val status = workspace.shellStatus
        val next = when {
            // Keep restored records and assistant bindings even when the files were not backed up.
            !manager.workspaceDir(workspace.root).isDirectory || !manager.filesDir(workspace.root).isDirectory ->
                WorkspaceShellStatus.BROKEN
            status != WorkspaceShellStatus.READY.name && status != WorkspaceShellStatus.INSTALLING.name -> return
            !manager.hasRootfs(workspace.root) -> WorkspaceShellStatus.DISABLED
            // Process death after extraction: require an explicit probe before exposing the shell.
            status == WorkspaceShellStatus.INSTALLING.name -> WorkspaceShellStatus.BROKEN
            else -> return
        }
        if (status != next.name) updateShellState(workspace, next.name)
    }

    suspend fun getById(id: String): WorkspaceEntity? =
        dao.getById(id)?.also(::bindWorkspaceDirectory)

    suspend fun create(name: String, directoryPath: String = ""): WorkspaceEntity {
        val id = Uuid.random().toString()
        val now = System.currentTimeMillis()
        val finalName = name.trim().ifBlank { "Workspace" }
        val selectedDirectory = directoryPath.trim().takeIf { it.isNotEmpty() }?.let { path ->
            File(path).canonicalFile.also { directory ->
                require(directory.isDirectory) { "Workspace directory does not exist: $path" }
                require(directory.canRead() && directory.canWrite()) {
                    "Workspace directory is not readable or writable: $path"
                }
            }
        }
        require(!isNameTaken(finalName, excludeId = null)) {
            "Workspace name already exists: $finalName"
        }
        require(
            selectedDirectory == null ||
                dao.getAll().none { existing ->
                    existing.directoryPath.isNotBlank() &&
                        runCatching { File(existing.directoryPath).canonicalPath }
                            .getOrNull() == selectedDirectory.canonicalPath
                },
        ) {
            "Workspace directory already exists"
        }
        val workspace = WorkspaceEntity(
            id = id,
            name = finalName,
            root = id,
            directoryPath = selectedDirectory?.path.orEmpty(),
            createdAt = now,
            updatedAt = now,
            lastAccessAt = null,
        )
        bindWorkspaceDirectory(workspace)
        manager.ensureWorkspace(workspace.root)
        dao.upsert(workspace)
        return workspace
    }

    suspend fun rename(id: String, name: String): Boolean {
        val workspace = dao.getById(id) ?: return false
        val finalName = name.trim().ifBlank { workspace.name }
        require(!isNameTaken(finalName, excludeId = id)) {
            "Workspace name already exists: $finalName"
        }
        dao.upsert(
            workspace.copy(
                name = finalName,
                updatedAt = System.currentTimeMillis(),
            )
        )
        return true
    }

    /** 名字是否已被其他 workspace 占用（trim 后精确匹配，排除 [excludeId] 自身） */
    suspend fun isNameTaken(name: String, excludeId: String?): Boolean {
        val target = name.trim()
        return dao.getAll().any { it.id != excludeId && it.name.trim() == target }
    }

    suspend fun setShellCompatibilityMode(id: String, enabled: Boolean) = mutationLocks.getOrPut(id) { Mutex() }.withLock {
        dao.setShellCompatibilityMode(id, enabled, System.currentTimeMillis())
    }

    suspend fun setToolApproval(id: String, toolName: String, needsApproval: Boolean): Boolean {
        val workspace = dao.getById(id) ?: return false
        val overrides = workspace.toolApprovalOverrides() + (toolName to needsApproval)
        dao.upsert(
            workspace.copy(
                toolApprovals = JsonInstant.encodeToString(overrides),
                updatedAt = System.currentTimeMillis(),
            )
        )
        return true
    }

    internal suspend fun prepareCliLinux(id: String) {
        val space = checkNotNull(getById(id))
        if (space.shellStatus == WorkspaceShellStatus.DISABLED.name) initializeLinux(space)
        requireCodingEnvironment(id, "/workspace")
    }

    /** Fresh installs only. A failed download may be retried, but never replace an existing Linux tree. */
    internal suspend fun initializeLinux(
        target: WorkspaceEntity,
        onProgress: (RootfsInstallProgress) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val image = checkNotNull(LinuxImage.forAbi(android.os.Build.SUPPORTED_ABIS.firstOrNull())) { "UNSUPPORTED_ABI" }
        withProjectMutation(target.id) {
            val current = getById(target.id)
            check(current == target && target.shellStatus in setOf(
                WorkspaceShellStatus.DISABLED.name, WorkspaceShellStatus.BROKEN.name,
            )) { "WORKSPACE_CHANGED" }
            check(manager.linuxDir(target.root).list()?.isEmpty() == true) { "ROOTFS_NOT_EMPTY" }
            check(manager.filesDir(target.root).isDirectory) { "PROJECT_MISSING" }
            installLocked(target, image.url, image.sha256, onProgress)
        }
    }

    /** Explicit recovery after a failed probe or process death. Never re-download or replace files. */
    internal suspend fun recheckLinux(target: WorkspaceEntity) = withContext(Dispatchers.IO) {
        withProjectMutation(target.id) {
            check(getById(target.id) == target && target.shellStatus in setOf(
                WorkspaceShellStatus.BROKEN.name, WorkspaceShellStatus.DISABLED.name,
            )) { "WORKSPACE_CHANGED" }
            runInterruptible { probeLinux(target) }
            check(getById(target.id) == target) { "WORKSPACE_CHANGED" }
            updateShellState(target, WorkspaceShellStatus.READY.name)
        }
    }

    private fun probeLinux(workspace: WorkspaceEntity) {
        check(manager.hasRootfs(workspace.root) && manager.executeCommand(
            workspace.root, LINUX_SETUP_PROBE, timeoutMillis = 15_000,
            shellCompatibilityMode = workspace.shellCompatibilityMode,
        ).passedLinuxProbe()) { "LINUX_PROBE_FAILED" }
    }

    internal suspend fun managedMoonBit(id: String) = withContext(Dispatchers.IO) {
        getById(id)?.let { WorkspaceMoonBit(manager.linuxDir(it.root)).installation() }
    }

    internal suspend fun manageMoonBit(
        target: WorkspaceEntity, expected: WorkspaceMoonBit.Installation?, operation: MoonBitOperation,
        packages: List<() -> InputStream>, progress: (MoonBitStage) -> Unit,
    ) = withContext(Dispatchers.IO) {
        withProjectMutation(target.id) {
            check(getById(target.id) == target) { "WORKSPACE_CHANGED" }
            requireCodingEnvironment(target.id, "/workspace")
            val toolchain = WorkspaceMoonBit(manager.linuxDir(target.root))
            check(toolchain.installation() == expected) { "WORKSPACE_CHANGED" }
            fun release() = checkNotNull(MoonBitPackage.entries.find { it.abi == android.os.Build.SUPPORTED_ABIS.firstOrNull() }) {
                "UNSUPPORTED_ABI"
            }
            fun verify(home: File) = verifyMoonInstallation(home, release(), progress) { command ->
                manager.executeCommand(target.root, command, timeoutMillis = 180_000,
                    shellCompatibilityMode = target.shellCompatibilityMode)
            }
            runInterruptible {
                when (operation) {
                    MoonBitOperation.INSTALL -> toolchain.install(release(), packages, rootfsInstaller, progress, ::verify)
                    MoonBitOperation.DISABLE -> toolchain.setEnabled(requireNotNull(expected), false, ::verify)
                    MoonBitOperation.ENABLE -> toolchain.setEnabled(requireNotNull(expected), true, ::verify)
                    MoonBitOperation.REMOVE -> toolchain.uninstall(requireNotNull(expected))
                }
            }
        }
    }

    internal suspend fun openCli(id: String, executable: String, args: List<String>, images: File?,
                                 claudeConfig: File? = null): Process =
        withProjectMutation(id) {
            requireCodingEnvironment(id, "/workspace")
            val space = checkNotNull(getById(id))
            manager.openCli(space.root, executable, args, space.shellCompatibilityMode, images, claudeConfig)
        }

    suspend fun installRootfs(
        id: String,
        url: String,
        onProgress: (RootfsInstallProgress) -> Unit = {},
    ): Boolean = withProjectMutation(id) {
        val workspace = getById(id) ?: return@withProjectMutation false
        installLocked(workspace, url, null, onProgress)
        true
    }

    private suspend fun installLocked(
        workspace: WorkspaceEntity,
        url: String,
        freshSha256: String?,
        onProgress: (RootfsInstallProgress) -> Unit,
    ) {
        updateShellState(workspace, WorkspaceShellStatus.INSTALLING.name)
        try {
            // runInterruptible 让协程取消转成线程中断, 打断 install 内阻塞的下载/解压循环
            runInterruptible(Dispatchers.IO) {
                rootfsInstaller.install(workspace.root, url, onProgress, freshSha256)
                if (freshSha256 != null) probeLinux(workspace)
            }
            updateShellState(workspace, WorkspaceShellStatus.READY.name)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                restoreShellState(workspace)
            }
            throw e
        } catch (e: InterruptedException) {
            withContext(NonCancellable) {
                restoreShellState(workspace)
            }
            throw CancellationException("Rootfs install cancelled").also { it.initCause(e) }
        } catch (e: Throwable) {
            Log.e(TAG, "installRootfs failed: workspace=${workspace.id}, root=${workspace.root}, url=$url", e)
            updateShellState(workspace, WorkspaceShellStatus.BROKEN.name)
            throw e
        }
    }

    suspend fun listFiles(
        id: String,
        area: WorkspaceStorageArea,
        path: String,
    ): List<WorkspaceFileEntry> = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: return@withContext emptyList()
        manager.ensureWorkspace(workspace.root)
        manager.listFiles(workspace.root, path, area)
    }

    suspend fun readText(
        id: String,
        path: String,
    ): String = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.ensureWorkspace(workspace.root)
        manager.readText(workspace.root, path)
    }

    suspend fun writeText(
        id: String,
        path: String,
        text: String,
        overwrite: Boolean,
    ): WorkspaceFileEntry = withProjectMutation(id) {
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            manager.ensureWorkspace(workspace.root)
            manager.writeText(workspace.root, path, text, overwrite)
        }
    }

    /**
     * 读取文本用于应用内预览/编辑, 支持两个存储区.
     * FILES 区走 [WorkspaceManager.readText] (自带大小保护); LINUX 区通过 exportFile 读入内存,
     * 因此这里对 LINUX 区显式做大小限制, 避免大文件撑爆内存.
     */
    suspend fun readTextForPreview(
        id: String,
        area: WorkspaceStorageArea,
        path: String,
    ): String = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.ensureWorkspace(workspace.root)
        when (area) {
            WorkspaceStorageArea.FILES -> manager.readText(workspace.root, path)
            WorkspaceStorageArea.LINUX -> {
                val size = manager.fileSize(workspace.root, path, area)
                require(size <= MAX_PREVIEW_BYTES) {
                    "文件过大, 无法预览 (${size} bytes)"
                }
                ByteArrayOutputStream().use { out ->
                    manager.exportFile(workspace.root, path, area, out)
                    out.toString(Charsets.UTF_8.name())
                }
            }
        }
    }

    suspend fun createDirectory(id: String, area: WorkspaceStorageArea, parent: String, name: String) =
        withProjectMutation(id) {
            withContext(Dispatchers.IO) {
                val workspace = getById(id) ?: error("Workspace not found: $id")
                manager.ensureWorkspace(workspace.root)
                manager.createDirectory(workspace.root, parent, area, name)
            }
        }

    suspend fun importFile(
        id: String,
        area: WorkspaceStorageArea,
        destinationPath: String,
        fileName: String,
        inputStream: InputStream,
    ): WorkspaceFileEntry = withProjectMutation(id) {
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            manager.ensureWorkspace(workspace.root)
            manager.importFile(workspace.root, destinationPath, area, fileName, inputStream)
        }
    }

    suspend fun fileSize(
        id: String,
        area: WorkspaceStorageArea,
        path: String,
    ): Long = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.fileSize(workspace.root, path, area)
    }

    suspend fun resolveFile(
        id: String,
        area: WorkspaceStorageArea,
        path: String,
    ) = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.ensureWorkspace(workspace.root)
        manager.resolveFile(workspace.root, path, area)
    }

    suspend fun exportFile(
        id: String,
        area: WorkspaceStorageArea,
        path: String,
        outputStream: OutputStream,
    ) = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.exportFile(workspace.root, path, area, outputStream)
    }

    /** 按 Rootfs 内绝对路径读取文件大小, 支持 /workspace、bind mount 与 Rootfs 内部路径 */
    suspend fun rootfsFileSize(
        id: String,
        path: String,
    ): Long = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.ensureWorkspace(workspace.root)
        manager.rootfsFileSize(workspace.root, path)
    }

    /** 按 Rootfs 内绝对路径导出文件内容, 支持 /workspace、bind mount 与 Rootfs 内部路径 */
    suspend fun exportRootfsFile(
        id: String,
        path: String,
        outputStream: OutputStream,
    ) = withContext(Dispatchers.IO) {
        val workspace = dao.getById(id) ?: error("Workspace not found: $id")
        manager.ensureWorkspace(workspace.root)
        manager.exportRootfsFile(workspace.root, path, outputStream)
    }

    suspend fun deleteFile(
        id: String,
        area: WorkspaceStorageArea,
        path: String,
        recursive: Boolean,
    ): Boolean = withProjectMutation(id) {
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: return@withContext false
            manager.deleteFile(workspace.root, path, recursive, area)
        }
    }

    suspend fun moveFile(
        id: String,
        source: String,
        target: String,
        overwrite: Boolean,
    ): WorkspaceFileEntry = withProjectMutation(id) {
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            manager.ensureWorkspace(workspace.root)
            manager.moveFile(workspace.root, source, target, overwrite)
        }
    }

    suspend fun executeCommand(
        id: String,
        command: String,
        cwd: String = "",
        timeoutMillis: Long = WorkspaceManager.DEFAULT_COMMAND_TIMEOUT_MS,
        stdin: ByteArray? = null,
    ): WorkspaceCommandResult = withProjectMutation(id) {
        val workspace = getById(id) ?: error("Workspace not found: $id")
        val guard = coroutineContext[WorkspaceCommandGuard]
        guard?.verify(workspace)
        // runInterruptible 让协程取消转化为线程中断，从而打断阻塞的 Process.waitFor 并杀掉进程
        runInterruptible(Dispatchers.IO) {
            manager.ensureWorkspace(workspace.root)
            guard?.verify(workspace)
            manager.executeCommand(
                workspace.root, command, cwd, timeoutMillis, stdin,
                shellCompatibilityMode = workspace.shellCompatibilityMode,
            )
        }
    }

    suspend fun startCommand(
        id: String,
        ownerId: String,
        command: String,
        cwd: String = "",
        timeoutMillis: Long = 600_000,
        background: Boolean = false,
        afterStart: suspend (WorkspaceCommandSession) -> Unit = {},
        beforeStart: suspend () -> Unit = {},
    ): WorkspaceCommandSession = withProjectMutation(id) {
        val workspace = getById(id) ?: error("Workspace not found: $id")
        val guard = coroutineContext[WorkspaceCommandGuard]
        guard?.verify(workspace)
        beforeStart()
        // Verification can take time; a workspace or approval may have changed during it.
        if (guard != null) guard.verify(getById(id))
        runInterruptible(Dispatchers.IO) {
            guard?.verify(workspace)
            manager.startCommand(
                workspace.root, ownerId, command, cwd, timeoutMillis,
                shellCompatibilityMode = workspace.shellCompatibilityMode,
                background = background,
            )
        }.also { afterStart(it) }
    }

    /** Called inside the same project lock as the input scan. Never executes project scripts. */
    internal suspend fun verificationEnvironment(id: String, cwd: String): WorkspaceCommandResult {
        val workspace = requireNotNull(getById(id))
        return runInterruptible(Dispatchers.IO) {
            manager.executeCommand(
                workspace.root,
                """
                    export GIT_OPTIONAL_LOCKS=0
                    git rev-parse HEAD 2>/dev/null || echo no-head
                    uname -m
                    if command -v moon >/dev/null 2>&1; then moon version --all || exit 1; fi
                    if command -v node >/dev/null 2>&1; then node --version || exit 1; fi
                    if command -v java >/dev/null 2>&1; then java -version 2>&1 || exit 1; fi
                """.trimIndent(),
                cwd.removePrefix("/workspace").trimStart('/'), 10_000,
                shellCompatibilityMode = workspace.shellCompatibilityMode,
            )
        }
    }

    suspend fun readCommand(
        id: String,
        ownerId: String,
        sessionId: String,
        stdoutOffset: Long = 0,
        stderrOffset: Long = 0,
        maxBytes: Int = 16 * 1024,
    ): WorkspaceCommandRead = withContext(Dispatchers.IO) {
        val workspace = getById(id) ?: error("Workspace not found: $id")
        manager.readCommand(workspace.root, ownerId, sessionId, stdoutOffset, stderrOffset, maxBytes)
    }

    suspend fun stopCommand(id: String, ownerId: String, sessionId: String): WorkspaceCommandSession =
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            manager.stopCommand(workspace.root, ownerId, sessionId)
        }

    suspend fun listCommands(id: String, ownerId: String): List<WorkspaceCommandSession> =
        withContext(Dispatchers.IO) {
            val workspace = getById(id) ?: error("Workspace not found: $id")
            manager.listCommands(workspace.root, ownerId)
        }

    suspend fun stopCommands(id: String, ownerId: String) = withContext(Dispatchers.IO) {
        val workspace = getById(id) ?: return@withContext
        manager.stopCommands(workspace.root, ownerId)
    }

    /** User-only retention action; model tools remain bound to their original task owner. */
    suspend fun clearFinishedCommands(id: String): Int =
        mutationLocks.getOrPut(id) { Mutex() }.withLock {
            withContext(Dispatchers.IO) {
                val workspace = getById(id) ?: error("Workspace not found: $id")
                manager.listWorkspaceCommands(workspace.root).count { session ->
                    session.state != heizige.kk.khatkit.workspace.WorkspaceCommandState.RUNNING &&
                        runCatching { manager.removeCommand(workspace.root, session.ownerId, session.id) }
                            .getOrDefault(false)
                }
            }
        }

    suspend fun deleteTaskCommands(id: String, ownerId: String) = withContext(Dispatchers.IO) {
        val workspace = getById(id) ?: return@withContext
        manager.stopCommands(workspace.root, ownerId)
        manager.listCommands(workspace.root, ownerId).forEach { session ->
            // A just-cancelled collector may still be draining. Keep its record rather than race it.
            runCatching { manager.removeCommand(workspace.root, ownerId, session.id) }
        }
    }

    suspend fun delete(id: String): Boolean = mutationLocks.getOrPut(id) { Mutex() }.withLock {
        val workspace = dao.getById(id) ?: return false
        dao.deleteById(id)
        withContext(Dispatchers.IO) {
            manager.deleteWorkspace(workspace.root)
        }
        manager.unbindWorkspaceDirectory(workspace.root)
        cleanupAssistantReferences(id)
        true
    }

    private fun bindWorkspaceDirectory(workspace: WorkspaceEntity) {
        manager.bindWorkspaceDirectory(workspace.root, workspace.directoryPath)
    }

    private suspend fun cleanupAssistantReferences(workspaceId: String) {
        settingsStore.update { settings ->
            settings.copy(
                assistants = settings.assistants.map { assistant ->
                    if (assistant.workspaceId?.toString() == workspaceId) {
                        assistant.copy(workspaceId = null)
                    } else {
                        assistant
                    }
                }
            )
        }
    }

    private suspend fun restoreShellState(workspace: WorkspaceEntity) {
        updateShellState(workspace.id, workspace.shellStatus)
    }

    private suspend fun updateShellState(
        workspace: WorkspaceEntity,
        shellStatus: String,
    ) = updateShellState(workspace.id, shellStatus)

    private suspend fun updateShellState(
        workspaceId: String,
        shellStatus: String,
    ) {
        dao.updateShellStatus(
            id = workspaceId,
            shellStatus = shellStatus,
            updatedAt = System.currentTimeMillis(),
        )
    }

    companion object {
        private const val TAG = "WorkspaceRepository"
        private const val MAX_PREVIEW_BYTES = 512L * 1024
    }
}
