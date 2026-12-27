package heizige.kk.khatkit.workspace

import java.io.File

data class WorkspaceBindMount(
    val source: File,
    val target: String,
) {
    init {
        require(target.startsWith("/")) { "Bind mount target must be absolute: $target" }
    }
}

class ProotShellRunner(
    private val nativeLibraryDir: File,
    private val patcher: RootfsPatcher = RootfsPatcher(),
    private val nameservers: () -> List<String> = { emptyList() },
) : WorkspaceShellRunner {
    override fun execute(context: WorkspaceShellContext): WorkspaceCommandResult {
        val process = try {
            startProcess(context)
        } catch (error: WorkspaceProcessStartException) {
            return WorkspaceCommandResult(
                exitCode = 127,
                stdout = "",
                stderr = error.message.orEmpty(),
                failure = error.failure,
            )
        }
        return process.readResult(context.timeoutMillis, context.stdin)
    }

    override fun startProcess(context: WorkspaceShellContext): Process {
        if (!context.linuxDir.hasUsableRootfs()) {
            throw WorkspaceProcessStartException(
                WorkspaceCommandFailure.ROOTFS_MISSING,
                "Rootfs is not installed",
            )
        }

        context.tempDir.mkdirs()
        val launch = workspaceShellLaunch(
            nativeLibraryDir, context.linuxDir, context.filesDir, context.tempDir,
            context.bindMounts, context.shellCompatibilityMode,
            cwd = context.prootCwd(), command = context.command.takeIf { context.agent == null },
            agent = context.agent, agentArgs = context.agentArgs,
        )
        patcher.patch(context.linuxDir, RootfsPatchOptions(nameservers = nameservers()))
        return ProcessBuilder(isolatedWorkspaceCommand(launch.argv))
            .directory(context.filesDir)
            .redirectErrorStream(false)
            .apply {
                environment().keys.removeAll { it.startsWith("PROOT_") }
                environment().putAll(launch.environment)
            }
            .start()
    }

    private fun WorkspaceShellContext.prootCwd(): String {
        val normalized = cwd.trim().trim('/')
        return if (normalized.isBlank()) {
            WORKSPACE_DIR
        } else {
            "$WORKSPACE_DIR/$normalized"
        }
    }

    private fun File.hasUsableRootfs(): Boolean =
        isDirectory && File(this, "bin/sh").isFile

    private companion object {
        private val WORKSPACE_DIR = WorkspaceManager.ROOTFS_WORKSPACE_DIR
    }
}
