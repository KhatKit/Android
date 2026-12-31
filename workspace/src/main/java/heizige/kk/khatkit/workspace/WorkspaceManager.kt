package heizige.kk.khatkit.workspace

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.concurrent.ConcurrentHashMap

class WorkspaceManager(
    private val baseDir: File,
    private val config: WorkspaceConfig = WorkspaceConfig(),
    private val shellRunner: WorkspaceShellRunner = HostShellRunner(),
    private val bindMounts: List<WorkspaceBindMount> = emptyList(),
) {
    private val fileSystem = WorkspaceFileSystem(config)
    private val externalFilesDirs = ConcurrentHashMap<String, File>()
    private val commandManagers = ConcurrentHashMap<String, WorkspaceCommandManager>()

    // 按 target 长度降序, 保证 /a/b 优先于 /a 匹配
    private val sortedBindMounts = bindMounts.sortedByDescending { it.target.trimEnd('/').length }

    init {
        baseDir.mkdirs()
    }

    /**
     * 将工作区的文件区绑定到设备上的真实目录。
     *
     * rootfs 和临时目录仍保存在应用私有目录，只有 `/workspace` 文件区切换到这里。
     * 空路径会解除绑定，兼容旧的应用私有工作区。
     */
    fun bindWorkspaceDirectory(root: String, directoryPath: String) {
        val path = directoryPath.trim()
        if (path.isEmpty()) {
            externalFilesDirs.remove(root)
        } else {
            externalFilesDirs[root] = File(path).canonicalFile
        }
    }

    fun unbindWorkspaceDirectory(root: String) {
        externalFilesDirs.remove(root)
    }

    fun ensureWorkspace(root: String): File {
        val dir = workspaceDir(root)
        filesDir(root).mkdirs()
        linuxDir(root).mkdirs()
        tempDir(root).mkdirs()
        return dir
    }

    fun workspaceDir(root: String): File {
        requireValidRoot(root)
        return File(baseDir, root)
    }

    fun filesDir(root: String): File =
        externalFilesDirs[root] ?: File(workspaceDir(root), FILES_DIR)

    fun linuxDir(root: String): File = File(workspaceDir(root), LINUX_DIR)

    fun tempDir(root: String): File = File(workspaceDir(root), TEMP_DIR)

    fun hasRootfs(root: String): Boolean = File(linuxDir(root), "bin/sh").isFile

    fun deleteWorkspace(root: String): Boolean {
        commandManagers.remove(root)?.close()
        val deleted = workspaceDir(root).deleteRecursivelyNoFollow()
        externalFilesDirs.remove(root)
        return deleted
    }

    fun listFiles(
        root: String,
        path: String = "",
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): List<WorkspaceFileEntry> =
        fileSystem.list(areaDir(root, area), path)

    fun readText(
        root: String,
        path: String,
        charset: Charset = StandardCharsets.UTF_8,
    ): String = fileSystem.readText(filesDir(root), path, charset)

    fun writeText(
        root: String,
        path: String,
        text: String,
        overwrite: Boolean = true,
        charset: Charset = StandardCharsets.UTF_8,
    ): WorkspaceFileEntry = fileSystem.writeText(filesDir(root), path, text, overwrite, charset)

    fun createDirectory(root: String, parent: String, area: WorkspaceStorageArea, name: String) {
        require(isValidEntryName(name)) { "Invalid directory name" }
        val directory = fileSystem.resolve(areaDir(root, area), parent)
        check(File(directory, name).mkdir()) { "Cannot create directory" }
    }

    fun importFile(
        root: String,
        destinationPath: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
        fileName: String,
        inputStream: InputStream,
    ): WorkspaceFileEntry {
        require(isValidEntryName(fileName)) { "Invalid file name" }
        val areaRoot = areaDir(root, area)
        val targetPath = if (destinationPath.isBlank()) fileName else "$destinationPath/$fileName"
        return fileSystem.importBytes(areaRoot, targetPath, inputStream)
    }

    fun fileSize(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): Long {
        val file = fileSystem.resolve(areaDir(root, area), path)
        require(file.exists()) { "File does not exist: $path" }
        require(file.isFile) { "Path is not a file: $path" }
        return file.length()
    }

    fun resolveFile(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): File {
        val file = fileSystem.resolve(areaDir(root, area), path)
        require(file.exists()) { "File does not exist: $path" }
        require(file.isFile) { "Path is not a file: $path" }
        return file
    }

    fun exportFile(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
        outputStream: OutputStream,
    ) {
        val file = fileSystem.resolve(areaDir(root, area), path)
        require(file.exists()) { "File does not exist: $path" }
        require(file.isFile) { "Path is not a file: $path" }
        outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    /**
     * 把 Rootfs 内的绝对路径映射到宿主机上的真实文件。
     *
     * bind mount 的 source 本身就是 Android 侧的普通目录, 因此 /skills 这类挂载路径
     * 可以直接用文件 IO 访问, 无需经过 PRoot; 只是 Rootfs 目录里对应位置是个空挂载点,
     * 按 [WorkspaceStorageArea.LINUX] 解析必然落空。
     */
    fun resolveRootfsPath(root: String, path: String): RootfsLocation {
        val trimmed = path.trim().trimEnd('/').ifBlank { "/" }
        require(trimmed.startsWith("/")) { "Rootfs path must be absolute: $path" }

        sortedBindMounts.forEach { mount ->
            val target = mount.target.trimEnd('/')
            if (trimmed == target) return RootfsLocation(mount.source, "")
            if (trimmed.startsWith("$target/")) {
                return RootfsLocation(mount.source, trimmed.removePrefix("$target/"))
            }
        }

        if (trimmed == ROOTFS_WORKSPACE_DIR || trimmed.startsWith("$ROOTFS_WORKSPACE_DIR/")) {
            return RootfsLocation(
                rootDir = filesDir(root),
                relativePath = trimmed.removePrefix(ROOTFS_WORKSPACE_DIR).trimStart('/'),
            )
        }

        // 内核伪文件系统: 显式拒绝, 而不是回落到一个必然读不到的物理路径
        KERNEL_FS_MOUNTS.firstOrNull { trimmed == it || trimmed.startsWith("$it/") }?.let {
            error("$it is a kernel filesystem and cannot be read as a file, use workspace_shell instead")
        }

        return RootfsLocation(linuxDir(root), trimmed.trimStart('/'))
    }

    fun rootfsFileSize(root: String, path: String): Long =
        resolveRootfsFile(root, path).also { it.requireReadableFile(path) }.length()

    fun exportRootfsFile(root: String, path: String, outputStream: OutputStream) {
        val file = resolveRootfsFile(root, path)
        file.requireReadableFile(path)
        outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    private fun resolveRootfsFile(root: String, path: String): File {
        val location = resolveRootfsPath(root, path)
        return fileSystem.resolve(location.rootDir, location.relativePath)
    }

    private fun File.requireReadableFile(path: String) {
        require(exists()) { "File does not exist: $path" }
        require(isFile) { "Path is not a file: $path" }
    }

    fun deleteFile(
        root: String,
        path: String,
        recursive: Boolean = false,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): Boolean =
        fileSystem.delete(areaDir(root, area), path, recursive)

    fun moveFile(root: String, source: String, target: String, overwrite: Boolean = false): WorkspaceFileEntry =
        fileSystem.move(filesDir(root), source, target, overwrite)

    fun glob(root: String, pattern: String, path: String = ""): List<WorkspaceFileEntry> =
        fileSystem.glob(filesDir(root), pattern, path)

    fun grep(
        root: String,
        query: String,
        path: String = "",
        regex: Boolean = false,
        ignoreCase: Boolean = true,
        includeGlob: String? = null,
    ): List<WorkspaceSearchMatch> =
        fileSystem.grep(filesDir(root), query, path, regex, ignoreCase, includeGlob)

    /** Caller owns all three streams and process lifetime. Never persist CLI protocol messages. */
    fun openCli(root: String, executable: String, args: List<String>, compatibility: Boolean, images: File?,
                claudeConfig: File? = null): Process {
        require(isAgentExecutable(executable) && args.all { it.matches(Regex("[A-Za-z0-9._:-]{1,160}")) })
        val config = claudeConfig?.let {
            require(executable == "claude" && it.isFile && it.canonicalFile == it && "--mcp-config" !in args)
            WorkspaceBindMount(it, "/kk-mcp.json")
        }
        return shellRunner.startProcess(WorkspaceShellContext(
            root = root, command = "", agent = executable,
            agentArgs = if (config == null) args else args + listOf("--strict-mcp-config", "--mcp-config", "/kk-mcp.json"),
            cwd = "", filesDir = filesDir(root), linuxDir = linuxDir(root),
            tempDir = tempDir(root), workingDir = filesDir(root), timeoutMillis = DEFAULT_COMMAND_TIMEOUT_MS,
            stdin = null, bindMounts = bindMounts + listOfNotNull(images?.let { WorkspaceBindMount(it, "/kk-images") }, config),
            shellCompatibilityMode = compatibility,
        ))
    }

    fun executeCommand(
        root: String,
        command: String,
        cwd: String = "",
        timeoutMillis: Long = DEFAULT_COMMAND_TIMEOUT_MS,
        stdin: ByteArray? = null,
        shellCompatibilityMode: Boolean = false,
    ): WorkspaceCommandResult {
        require(command.isNotBlank()) { "Command is required" }
        val workingDir = fileSystem.resolve(filesDir(root), cwd)
        require(workingDir.exists()) { "Working directory does not exist: $cwd" }
        require(workingDir.isDirectory) { "Working path is not a directory: $cwd" }

        return shellRunner.execute(
            WorkspaceShellContext(
                root = root,
                command = command,
                cwd = cwd,
                filesDir = filesDir(root),
                linuxDir = linuxDir(root),
                tempDir = tempDir(root),
                workingDir = workingDir,
                timeoutMillis = timeoutMillis,
                stdin = stdin,
                bindMounts = bindMounts,
                shellCompatibilityMode = shellCompatibilityMode,
            )
        )
    }

    fun startCommand(
        root: String,
        ownerId: String,
        command: String,
        cwd: String = "",
        timeoutMillis: Long = 600_000L,
        shellCompatibilityMode: Boolean = false,
        background: Boolean = false,
    ): WorkspaceCommandSession {
        ensureWorkspace(root)
        val supplied = cwd.replace('\\', '/').trim()
        val relative = when {
            supplied == ROOTFS_WORKSPACE_DIR -> ""
            supplied.startsWith("$ROOTFS_WORKSPACE_DIR/") -> supplied.removePrefix("$ROOTFS_WORKSPACE_DIR/")
            else -> {
                require(!supplied.startsWith("/")) { "Command directory must be inside /workspace" }
                supplied
            }
        }
        val workingDir = fileSystem.resolve(filesDir(root), relative)
        require(workingDir.isDirectory) { "Working directory does not exist: $cwd" }
        val normalized = filesDir(root).canonicalFile.toPath()
            .relativize(workingDir.canonicalFile.toPath()).toString().replace('\\', '/')
        return commandManager(root).start(
            ownerId,
            WorkspaceShellContext(
                root = root,
                command = command,
                cwd = normalized,
                filesDir = filesDir(root),
                linuxDir = linuxDir(root),
                tempDir = tempDir(root),
                workingDir = workingDir,
                timeoutMillis = timeoutMillis,
                bindMounts = bindMounts,
                shellCompatibilityMode = shellCompatibilityMode,
            ),
            background = background,
        )
    }

    fun readCommand(
        root: String,
        ownerId: String,
        sessionId: String,
        stdoutOffset: Long = 0,
        stderrOffset: Long = 0,
        maxBytes: Int = WorkspaceCommandManager.DEFAULT_READ_BYTES,
    ): WorkspaceCommandRead =
        commandManager(root).read(ownerId, sessionId, stdoutOffset, stderrOffset, maxBytes)

    fun stopCommand(root: String, ownerId: String, sessionId: String): WorkspaceCommandSession =
        commandManager(root).stop(ownerId, sessionId)

    fun stopCommands(root: String, ownerId: String) = commandManager(root).stopAll(ownerId)

    fun listCommands(root: String, ownerId: String): List<WorkspaceCommandSession> =
        commandManager(root).list(ownerId)

    fun listWorkspaceCommands(root: String): List<WorkspaceCommandSession> =
        commandManager(root).listAll()

    fun hasRunningCommands(root: String): Boolean = commandManager(root).hasRunningCommands()

    fun removeCommand(root: String, ownerId: String, sessionId: String): Boolean =
        commandManager(root).remove(ownerId, sessionId)

    private fun commandManager(root: String): WorkspaceCommandManager =
        commandManagers.computeIfAbsent(root) {
            WorkspaceCommandManager(root, File(workspaceDir(root), "command_sessions"), shellRunner)
        }

    private fun requireValidRoot(root: String) {
        require(root.matches(ROOT_NAME_REGEX)) {
            "Invalid workspace root name: $root"
        }
    }

    private fun areaDir(root: String, area: WorkspaceStorageArea): File = when (area) {
        WorkspaceStorageArea.FILES -> filesDir(root)
        WorkspaceStorageArea.LINUX -> linuxDir(root)
    }

    fun cleanupAllTempDirs() {
        val roots = baseDir.listFiles()?.filter { Files.isDirectory(it.toPath(), LinkOption.NOFOLLOW_LINKS) } ?: return
        for (dir in roots) {
            val root = dir.name
            if (!root.matches(ROOT_NAME_REGEX)) continue
            // PRoot temp files
            deleteTempDir(tempDir(root))
            // Rootfs /tmp and /var/tmp
            val linuxDir = linuxDir(root)
            if (!Files.isDirectory(linuxDir.toPath(), LinkOption.NOFOLLOW_LINKS)) continue
            deleteTempDir(File(linuxDir, "tmp"))
            // /var 本身是软链时, var/tmp 会落到 Rootfs 之外
            if (!Files.isSymbolicLink(File(linuxDir, "var").toPath())) {
                deleteTempDir(File(linuxDir, "var/tmp"))
            }
        }
    }

    /** 只清理真实目录: 临时目录本身是软链时 (如 /var/tmp -> /tmp) 保留链接, 不碰它指向的内容 */
    private fun deleteTempDir(dir: File) {
        if (Files.isDirectory(dir.toPath(), LinkOption.NOFOLLOW_LINKS)) dir.deleteRecursivelyNoFollow()
    }

    companion object {
        fun isValidEntryName(name: String): Boolean =
            name.isNotBlank() && name != "." && name != ".." && name.none { it == '/' || it == '\\' || it == '\u0000' }

        private const val FILES_DIR = "files"
        private const val LINUX_DIR = "linux"
        private const val TEMP_DIR = "tmp"
        const val DEFAULT_COMMAND_TIMEOUT_MS = 30_000L

        /** Rootfs 内工作区文件区的挂载点 */
        const val ROOTFS_WORKSPACE_DIR = "/workspace"

        /** 由宿主机透传的内核伪文件系统, 只能通过 shell 访问 */
        val KERNEL_FS_MOUNTS = listOf("/dev", "/proc", "/sys")

        private val ROOT_NAME_REGEX = Regex("[A-Za-z0-9._-]+")
    }
}

/** Rootfs 内绝对路径在宿主机上的落点 */
data class RootfsLocation(
    val rootDir: File,
    val relativePath: String,
)
