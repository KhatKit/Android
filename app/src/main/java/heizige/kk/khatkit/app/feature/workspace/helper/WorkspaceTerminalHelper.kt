package heizige.kk.khatkit.app.feature.workspace.helper
import android.content.Context
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import heizige.kk.khatkit.workspace.WorkspaceBindMount
import heizige.kk.khatkit.workspace.activeDnsServers
import heizige.kk.khatkit.workspace.workspaceShellLaunch
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.workspace.RootfsPatchOptions
import heizige.kk.khatkit.workspace.RootfsPatcher
import heizige.kk.khatkit.workspace.WorkspaceManager
import java.io.File

internal fun createWorkspaceTerminalSession(
    context: Context,
    workspaceManager: WorkspaceManager,
    root: String,
    client: TerminalSessionClient,
    shellCompatibilityMode: Boolean,
    agent: String? = null,
    agentArgs: List<String> = emptyList(),
    images: CliImageBridge? = null,
): TerminalSession {
    val appContext = context.applicationContext
    workspaceManager.ensureWorkspace(root)
    val filesDir = workspaceManager.filesDir(root)
    val linuxDir = workspaceManager.linuxDir(root)
    val tempDir = workspaceManager.tempDir(root)
    val skillsDir = File(appContext.filesDir, FileFolders.SKILLS).apply { mkdirs() }
    val builtinSkillsDir = File(appContext.filesDir, FileFolders.BUILTIN_SKILLS).apply { mkdirs() }
    val nativeLibraryDir = File(appContext.applicationInfo.nativeLibraryDir)
    val launch = workspaceShellLaunch(
        nativeLibraryDir, linuxDir, filesDir, tempDir,
        bindMounts = listOfNotNull(
            images?.let { WorkspaceBindMount(it.directory, CLI_IMAGE_MOUNT) },
            WorkspaceBindMount(skillsDir, SKILLS_DIR),
            WorkspaceBindMount(builtinSkillsDir, BUILTIN_SKILLS_DIR),
        ),
        compatibilityMode = shellCompatibilityMode,
        agent = agent,
        agentArgs = agentArgs,
    )
    return TerminalSession(
        launch.argv.first(),
        filesDir.absolutePath,
        launch.argv.toTypedArray(),
        launch.environment.map { (key, value) -> "$key=$value" }.toTypedArray(),
        2_000,
        client,
    ).apply {
        mSessionName = root
    }
}

internal fun prepareWorkspaceTerminalSession(
    context: Context,
    workspaceManager: WorkspaceManager,
    root: String,
) {
    val appContext = context.applicationContext
    workspaceManager.ensureWorkspace(root)
    val linuxDir = workspaceManager.linuxDir(root)
    File(appContext.filesDir, FileFolders.SKILLS).mkdirs()
    RootfsPatcher().patch(
        linuxDir,
        RootfsPatchOptions(nameservers = appContext.activeDnsServers())
    )
}

internal fun workspaceRootfsReady(workspaceManager: WorkspaceManager, root: String): Boolean {
    val linuxDir = workspaceManager.linuxDir(root)
    return linuxDir.isDirectory && File(linuxDir, "bin/sh").isFile
}
private const val SKILLS_DIR = "/skills"
private const val BUILTIN_SKILLS_DIR = "/builtin_skills"

// 一个 URL 最多还原跨越的软换行行数(向上/向下各算), 足够覆盖任意真实 URL
internal const val URL_MAX_WRAP_ROWS = 50
