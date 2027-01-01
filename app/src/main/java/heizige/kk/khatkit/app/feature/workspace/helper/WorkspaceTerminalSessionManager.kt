package heizige.kk.khatkit.app.feature.workspace.helper

import android.content.Context
import android.util.Log
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.CliRelease
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryModule
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.resumeArguments
import heizige.kk.khatkit.app.feature.orca.helper.CliChatSession
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryRepository
import heizige.kk.khatkit.workspace.WorkspaceManager
import heizige.kk.khatkit.workspace.terminateTerminalTree
import java.util.concurrent.atomic.AtomicLong
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTab
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTabsState


/**
 * Owns workspace terminal sessions independently from the terminal page lifecycle.
 *
 * A page only attaches a plugin view to the selected tab. Navigating away
 * therefore keeps every shell and its screen buffer alive; a session is finished only when its
 * tab is explicitly closed (or the shell exits by itself).
 */
class WorkspaceTerminalSessionManager internal constructor(
    context: Context,
    private val appScope: AppScope,
    private val workspaceManager: WorkspaceManager,
    private val cliSessions: heizige.kk.khatkit.app.feature.orca.helper.CliSessionManager? = null,
) {
    private val appContext = context.applicationContext
    private val history = cliSessions?.let { CliHistoryRepository(workspaceManager, it.adapters) }
    private val workspaceStates = MutableStateFlow<Map<String, WorkspaceTerminalTabsState>>(emptyMap())
    internal val allSessions = workspaceStates.asStateFlow()
    private val nextTabId = AtomicLong(1)
    init {
        if (cliSessions != null) appScope.launch {
            cliSessions.adapters.revocations.collect {
                for ((root, tabs) in workspaceStates.value) {
                    tabs.tabs.filter { tab -> tab.release?.let(cliSessions.adapters::isRevoked) == true }
                        .forEach { tab -> closeTab(root, tab.id) }
                }
            }
        }
    }
    private val creationJobs = mutableMapOf<String, Job>()
    private val closingJobs = mutableMapOf<String, MutableSet<Job>>()

    internal fun observeWorkspace(root: String): Flow<WorkspaceTerminalTabsState> =
        workspaceStates
            .map { states -> states[root] ?: WorkspaceTerminalTabsState() }
            .distinctUntilChanged()

    internal fun ensureSession(root: String, shellCompatibilityMode: Boolean) {
        launchCreateTab(root = root, onlyIfEmpty = true, shellCompatibilityMode = shellCompatibilityMode)
    }

    internal fun createTab(root: String, shellCompatibilityMode: Boolean) {
        launchCreateTab(root = root, onlyIfEmpty = false, shellCompatibilityMode = shellCompatibilityMode)
    }

    internal fun startAgent(root: String, shellCompatibilityMode: Boolean, executable: String,
                            parser: ByteArray? = null, release: CliRelease? = null): Uuid? {
        if (root in creationJobs) return null
        val id = Uuid.random()
        launchCreateTab(root, onlyIfEmpty = false, shellCompatibilityMode, agent = executable, chatId = id,
            parser = parser, release = release)
        return id
    }

    internal suspend fun handoff(source: CliChatSession, compatibility: Boolean): Boolean =
        withContext(Dispatchers.Main.immediate) {
            val manager = cliSessions ?: return@withContext false
            // Do not transfer ownership away from a live CLI without a usable PTY runtime.
            if (TerminalPluginLoader.runtime(appContext) == null) return@withContext false
            val root = source.root
            val native = source.state.value.session ?: return@withContext false
            val cli = OrcaCli.entries.find { it.executable == source.agent } ?: return@withContext false
            val entry = history?.read(root, cli, sessionId = native, limit = 1)?.singleOrNull()
                ?: return@withContext false
            if (entry.resumeArguments() == null || entry.id != native || "profile" !in source.release.manifest.capabilities)
                return@withContext false
            val parser = manager.adapters.load(source.release)
            if (root in creationJobs || currentState(root).tabs.any {
                !it.finished && it.agent == source.agent && it.chat?.sessionId?.value == native
            }) return@withContext false
            val id = Uuid.random()
            val result = kotlinx.coroutines.CompletableDeferred<Boolean>()
            lateinit var job: Job
            job = appScope.launch(start = CoroutineStart.LAZY) {
                var transferred = false
                try {
                    transferred = manager.transfer(source, entry, id)
                    if (transferred) createTab(root, false, compatibility, source.agent, id, parser, source.release, entry)
                } finally {
                    val started = currentState(root).tabs.any { it.chat?.conversationId == id }
                    if (transferred && !started) manager.writers.release(id)
                    creationJobs.remove(root, job)
                    result.complete(started)
                }
            }
            creationJobs[root] = job
            job.start()
            result.await()
        }

    internal fun selectTab(root: String, tabId: Long) {
        updateState(root) { it.select(tabId) }
    }

    internal fun isChatSelected(root: String, tabId: Long): Boolean = currentState(root).isChatSelected(tabId)

    internal fun closeTab(root: String, tabId: Long) {
        var closedTab: WorkspaceTerminalTab? = null
        updateState(root) { state ->
            val closedIndex = state.tabs.indexOfFirst { it.id == tabId }
            if (closedIndex < 0) return@updateState state

            closedTab = state.tabs[closedIndex]
            val remainingTabs = state.tabs.filterNot { it.id == tabId }
            val selectedTabId = if (state.selectedTabId == tabId) {
                remainingTabs.getOrNull(closedIndex)?.id
                    ?: remainingTabs.getOrNull(closedIndex - 1)?.id
            } else {
                state.selectedTabId
            }
            state.copy(
                tabs = remainingTabs,
                selectedTabId = selectedTabId,
            )
        }

        // Remove it from observable state before finishing so the finish callback cannot put it
        // back into the UI while the selected TerminalView is being disposed.
        closedTab?.let { stopTab(root, it) }
    }

    private fun stopTab(root: String, tab: WorkspaceTerminalTab) {
        tab.chat?.stopSync()
        tab.chat?.images?.directory?.let { dir ->
            appScope.launch(Dispatchers.IO) {
                // Do not recursively follow directories a CLI may have created inside its mount.
                dir.listFiles()?.forEach { it.delete() }
                dir.delete()
            }
        }
        tab.session.detach(null)
        val session = tab.session
        val pid = session.pid
        fun release() { tab.chat?.let { cliSessions?.writers?.release(it.conversationId) } }
        // Termux reports isRunning even before the first resize (pid 0).
        if (pid <= 1 || tab.finished) {
            release()
            return
        }
        val pending = closingJobs.getOrPut(root) { mutableSetOf() }
        lateinit var job: Job
        job = appScope.launch(start = CoroutineStart.LAZY) {
            try {
                val stopped = withContext(Dispatchers.IO) {
                    terminateTerminalTree(pid) { session.isRunning && session.pid == pid }
                }
                if (!stopped && session.pid == pid) session.finishIfRunning()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not finish the terminal process tree", error)
                if (session.pid == pid) session.finishIfRunning()
            } finally {
                if (!session.isRunning || session.pid != pid) release()
                pending.remove(job)
                if (pending.isEmpty()) closingJobs.remove(root, pending)
            }
        }
        pending.add(job)
        job.start()
    }

    /**
     * Stops all sessions owned by [root] before its rootfs is replaced or the workspace is deleted.
     */
    internal suspend fun closeWorkspace(root: String) = withContext(Dispatchers.Main.immediate) {
        cliSessions?.closeWorkspace(root)
        // Wait for rootfs preparation to leave its IO section before callers delete or replace the
        // same files. CancellationException is deliberately rethrown by createTab().
        creationJobs[root]?.cancelAndJoin()

        val state = workspaceStates.getAndUpdate { states -> states - root }[root]
        state?.tabs?.forEach { stopTab(root, it) }
        // A tab removed just before this workspace was closed can still be stopping.
        closingJobs[root]?.toList()?.joinAll()
        Unit
    }

    private fun launchCreateTab(
        root: String, onlyIfEmpty: Boolean, shellCompatibilityMode: Boolean,
        agent: String? = null, chatId: Uuid = Uuid.random(),
        parser: ByteArray? = null, release: CliRelease? = null,
    ) {
        if (root in creationJobs) return

        lateinit var job: Job
        job = appScope.launch(start = CoroutineStart.LAZY) {
            try {
                createTab(root, onlyIfEmpty, shellCompatibilityMode, agent, chatId, parser, release)
            } finally {
                creationJobs.remove(root, job)
            }
        }
        creationJobs[root] = job
        job.start()
    }

    private suspend fun createTab(
        root: String, onlyIfEmpty: Boolean, shellCompatibilityMode: Boolean,
        agent: String?, chatId: Uuid, parser: ByteArray?, release: CliRelease?,
        restored: CliHistoryEntry? = null,
    ) = withContext(Dispatchers.Main.immediate) {
        val initialState = currentState(root)
        if (initialState.isCreating || (onlyIfEmpty && initialState.tabs.isNotEmpty())) {
            return@withContext
        }
        updateState(root) { it.copy(isCreating = true) }
        val runtime = TerminalPluginLoader.runtime(appContext)
        if (runtime == null) {
            updateState(root) { it.copy(isCreating = false, readiness = WorkspaceTerminalReadiness.PluginMissing) }
            return@withContext
        }

        val prepared = if (initialState.readiness == WorkspaceTerminalReadiness.Ready) {
            true
        } else {
            try {
                withContext(Dispatchers.IO) {
                    if (!workspaceRootfsReady(workspaceManager, root)) {
                        false
                    } else {
                        prepareWorkspaceTerminalSession(appContext, workspaceManager, root)
                        true
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to prepare terminal for workspace $root", error)
                false
            }
        }

        if (!prepared) {
            updateState(root) {
                it.copy(
                    readiness = WorkspaceTerminalReadiness.NotInstalled,
                    isCreating = false,
                )
            }
            return@withContext
        }

        val profile = if (parser == null || "profile" !in release?.manifest?.capabilities.orEmpty()) null else try {
            withContext(Dispatchers.Default) {
                WasmScriptEngine.Parser(parser).use { TerminalProfile(it.handle("""{"type":"profile"}""")) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (parser != null && (profile == null || release == null || release.manifest.id != agent ||
                release !in cliSessions?.adapters?.releases?.value.orEmpty())) {
            updateState(root) { it.copy(isCreating = false, readiness = WorkspaceTerminalReadiness.Failed) }
            return@withContext
        }
        val tabId = nextTabId.getAndIncrement()
        val tabNumber = currentState(root).nextTabNumber
        val client = WorkspaceTerminalSessionClient(
            onTitleUpdated = { title -> updateTitle(root, tabId, title) },
            onFinished = {
                if (restored != null) cliSessions?.writers?.release(chatId)
                markFinished(root = root, tabId = tabId)
            },
        )
        val cli = OrcaCli.entries.find { parser != null && it.executable == agent }
        val images = if (cli == null) null else withContext(Dispatchers.IO) {
            val directory = appContext.cacheDir.resolve("cli-images/$chatId")
            if (directory.mkdirs()) CliImageBridge(appContext.filesDir.resolve(FileFolders.UPLOAD), directory) else null
        }
        val startedAt = System.currentTimeMillis()
        val session = runCatching {
            runtime.createWorkspaceTerminalSession(
                context = appContext,
                workspaceManager = workspaceManager,
                root = root,
                client = client,
                shellCompatibilityMode = shellCompatibilityMode,
                agent = agent,
                agentArgs = if (restored != null) requireNotNull(restored.resumeArguments()) else
                    release?.manifest?.transport?.takeIf { it.primary == "pty" }?.args.orEmpty(),
                images = images,
            ).also {
                // Termux starts the child on its first resize. Agents must run even before
                // a TerminalView is attached, including when the user stays on the panel.
                if (agent != null) it.updateSize(80, 24)
            }
        }.onFailure { error ->
            Log.e(TAG, "Failed to create terminal for workspace $root", error)
        }.getOrNull()

        if (session == null) {
            images?.directory?.delete()
            updateState(root) { it.copy(isCreating = false, readiness = WorkspaceTerminalReadiness.Failed) }
            return@withContext
        }

        if (restored != null && release !in cliSessions?.adapters?.releases?.value.orEmpty()) {
            session.finishIfRunning()
            updateState(root) { it.copy(isCreating = false, readiness = WorkspaceTerminalReadiness.Failed) }
            return@withContext
        }

        // Never put a natural-language composer in front of an arbitrary shell.
        val chat = if (parser != null && profile != null && release != null && release in cliSessions?.adapters?.releases?.value.orEmpty()) {
            val active = CliHistoryModule(release, parser)
            TerminalChatSession(session, cli, chatId, images, profile).apply {
                restored?.let(::restore)
                startSync(appScope, client.screenChanges, wasm = parser,
                    readHistory = cli?.let { tool -> { id ->
                        history?.read(root, tool, since = if (id == null) startedAt else 0L,
                            limit = if (id == null) 8 else 1, sessionId = id, active = active).orEmpty()
                    } },
                    available = { entry ->
                        currentState(root).tabs.none { other ->
                            val peer = other.chat
                            peer != null && peer !== this && other.agent == agent && !other.finished &&
                                (peer.sessionId.value == entry.id ||
                                    peer.sessionId.value == null && entry.matchesQuestions(peer.questions()))
                        }
                    })
            }
        } else null
        val tab = WorkspaceTerminalTab(
            id = tabId,
            number = tabNumber,
            session = session,
            agent = agent,
            title = agent,
            chat = chat,
            release = release,
            client = client,
        )
        updateState(root) { state ->
            state.copy(
                tabs = state.tabs + tab,
                selectedTabId = tab.id,
                readiness = WorkspaceTerminalReadiness.Ready,
                isCreating = false,
                nextTabNumber = tabNumber + 1,
            )
        }
    }

    private fun updateTitle(root: String, tabId: Long, title: String?) {
        val normalizedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        workspaceStates.update { states ->
            val state = states[root] ?: return@update states
            if (state.tabs.none { it.id == tabId }) return@update states

            states + (root to state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(title = normalizedTitle) else tab
                },
            ))
        }
    }

    private fun markFinished(root: String, tabId: Long) {
        currentState(root).tabs.find { it.id == tabId }?.chat?.let {
            cliSessions?.writers?.release(it.conversationId)
            it.stopSync()
            it.refresh()
        }
        workspaceStates.update { states ->
            val state = states[root] ?: return@update states
            if (state.tabs.none { it.id == tabId }) return@update states

            states + (root to state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(finished = true) else tab
                },
            ))
        }
    }

    private fun currentState(root: String): WorkspaceTerminalTabsState =
        workspaceStates.value[root] ?: WorkspaceTerminalTabsState()

    private inline fun updateState(
        root: String,
        transform: (WorkspaceTerminalTabsState) -> WorkspaceTerminalTabsState,
    ) {
        workspaceStates.update { states ->
            states + (root to transform(states[root] ?: WorkspaceTerminalTabsState()))
        }
    }

    private companion object {
        const val TAG = "WorkspaceTerminalManager"
    }
}
