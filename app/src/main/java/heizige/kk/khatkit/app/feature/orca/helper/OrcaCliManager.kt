package heizige.kk.khatkit.app.feature.orca.helper

import androidx.annotation.MainThread
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.orca.data.CliFailure
import heizige.kk.khatkit.app.feature.orca.data.CliInventory
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Owns installs across navigation. Only the selected workspace is probed, never the host. */
@Singleton
class OrcaCliManager internal constructor(
    private val scope: CoroutineScope,
    private val execute: suspend (String, String, Long) -> WorkspaceCommandResult,
) {
    @Inject constructor(scope: AppScope, repository: WorkspaceRepository) : this(scope, { id, command, timeout ->
        repository.requireCodingEnvironment(id, "/workspace")
        repository.executeCommand(id, command, timeoutMillis = timeout)
    })

    private val states = MutableStateFlow<Map<String, CliInventory>>(emptyMap())
    internal val inventories = states.asStateFlow()
    internal var lastWorkspaceId: String? = null
    private val jobs = mutableMapOf<String, Job>()

    @MainThread
    internal fun refresh(id: String, install: OrcaCli? = null, automatic: Boolean = false) {
        val old = states.value[id] ?: CliInventory()
        if (old.installing != null || (old.scanning && install == null)) return
        if (install != null && (old.programs == null || old.programs[install]?.versionFailed == false)) return
        // A user-requested install takes priority over the optional, slower --version pass.
        jobs[id]?.cancel()
        fun publish(state: CliInventory) { states.value += id to state }
        val pending = CliInventory(programs = old.programs, scanning = install == null, installing = install)
        publish(pending)
        jobs[id] = scope.launch {
            var failure: CliFailure? = null
            try {
                if (install != null) {
                    val result = execute(id, installCommand(install), 900_000)
                    failure = when {
                        result.timedOut -> CliFailure.Timeout
                        result.exitCode == 41 -> CliFailure.Dependencies
                        result.exitCode != 0 || result.failure != null -> CliFailure.Download
                        else -> null
                    }
                }
                // Publish executable hits immediately; a cold Node or Python startup can take seconds.
                val found = scan(id, versions = false)
                // Revisiting the panel should not start every installed runtime again. A manual
                // refresh always rechecks versions, even for updates under the same executable name.
                if (automatic && found.keys == old.programs?.keys) {
                    publish(old)
                    return@launch
                }
                if (install == null) {
                    publish(pending.copy(programs = found.mapValues { (cli, hit) -> old.programs?.get(cli) ?: hit }))
                }
                val programs = if (found.isEmpty()) found else scan(id, versions = true)
                if (install != null && programs[install]?.versionFailed != false && failure == null) {
                    failure = CliFailure.Verification
                }
                publish(CliInventory(programs, failedInstall = install?.takeIf { failure != null }, failure = failure))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val reason = when {
                    error.message?.startsWith("workspace_busy:") == true -> CliFailure.Busy
                    else -> failure ?: CliFailure.Probe
                }
                publish(CliInventory(failure = reason))
            }
        }
    }

    private suspend fun scan(id: String, versions: Boolean) =
        execute(id, probeCommand(versions), if (versions) 65_000 else 10_000).let { result ->
            check(result.exitCode == 0 && result.failure == null && !result.timedOut && !result.truncated)
            parseInventory(result.stdout)
        }
}
