package heizige.kk.khatkit.app.feature.workspace.helper
import android.content.Context
import heizige.kk.khatkit.terminal.api.*
import kotlinx.coroutines.flow.MutableStateFlow
import heizige.kk.khatkit.workspace.WorkspaceBindMount
import heizige.kk.khatkit.workspace.activeDnsServers
import heizige.kk.khatkit.workspace.workspaceShellLaunch
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.workspace.RootfsPatchOptions
import heizige.kk.khatkit.workspace.RootfsPatcher
import heizige.kk.khatkit.workspace.WorkspaceManager
import java.io.File

internal class WorkspaceTerminalSessionClient(
    private val onTitleUpdated: (String?) -> Unit,
    private val onFinished: () -> Unit,
) : TerminalEvents {
    val screenChanges = MutableStateFlow(0L)
    override fun changed() { screenChanges.value++ }
    override fun title(value: String?) = onTitleUpdated(value)
    override fun finished() = onFinished()
}

internal fun TerminalRuntime.createWorkspaceTerminalSession(
    context: Context,
    workspaceManager: WorkspaceManager,
    root: String,
    client: TerminalEvents,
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
    return open(
        appContext, root,
        filesDir.absolutePath,
        launch.argv.toTypedArray(),
        launch.environment.map { (key, value) -> "$key=$value" }.toTypedArray(),
        client,
    )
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
