package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.orca.data.*
import heizige.kk.khatkit.workspace.agentShellPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext

private suspend fun WorkspaceRepository.probeCli(workspace: String, cli: CliDescriptor) =
    executeCommand(workspace, """
        cd -- "${'$'}HOME" || exit 1
        $agentShellPath
        type -P ${cli.id} >/dev/null || { echo kh-cli-missing; exit 45; }
        exec ${cli.id} --version 2>&1
    """.trimIndent(), timeoutMillis = 30000)

private fun heizige.kk.khatkit.workspace.WorkspaceCommandResult.matchesCli(cli: CliDescriptor) =
    installFailure() == null && !truncated &&
        Regex("""\b\d+\.\d+\.\d+(?:[-+][\w.-]+)?\b""").find(stdout)?.value == cli.install.version

internal suspend fun WorkspaceRepository.matchesCli(workspace: String, cli: CliDescriptor) =
    probeCli(workspace, cli).matchesCli(cli)

internal data class CliInstallation(val release: CliRelease, val failure: CliFailure? = null, val running: Boolean = true)

@Singleton
class CliInstallManager @Inject constructor(
    private val scope: AppScope,
    private val workspaces: WorkspaceRepository,
    internal val adapters: CliAdapterRepository,
    @ApplicationContext context: Context,
) {
    private val installed = context.getSharedPreferences("cli-installations", Context.MODE_PRIVATE)
    internal val jobs = MutableStateFlow<Map<String, CliInstallation>>(emptyMap())
    internal val ready = MutableStateFlow<Set<Pair<String, String>>>(emptySet())

    internal fun restore(id: String, releases: List<CliRelease>) {
        val known = releases.filter { installed.getString("$id:${it.manifest.id}", null) == it.sha256 }
        ready.update { it + known.map { r -> id to r.sha256 } }
    }

    internal suspend fun preparePty(id: String, release: CliRelease): ByteArray? {
        val bytes = adapters.load(release)
        if (workspaces.matchesCli(id, release.manifest) && !adapters.isRevoked(release)) return bytes
        ready.update { it - (id to release.sha256) }
        installed.edit().remove("$id:${release.manifest.id}").apply()
        jobs.update { it + (id to CliInstallation(release, CliFailure.Verification, running = false)) }
        return null
    }

    internal fun install(id: String, release: CliRelease) {
        if (jobs.value[id]?.running == true) return
        jobs.update { it + (id to CliInstallation(release)) }
        scope.launch {
            var failure: CliFailure? = null
            try {
                adapters.load(release)
                workspaces.prepareCliLinux(id)
                val m = release.manifest
                val existing = workspaces.probeCli(id, m)
                val result = if (existing.exitCode == 45 && existing.stdout.trim() == "kh-cli-missing" &&
                    !existing.truncated && !existing.timedOut && existing.failure == null) {
                    val install = workspaces.executeCommand(id, installCommand(m), timeoutMillis = 900_000)
                    failure = install.installFailure()
                    check(failure == null)
                    workspaces.probeCli(id, m)
                } else existing
                // A different version may be a user-managed installation. Never overwrite it.
                if (!result.matchesCli(m) || adapters.isRevoked(release)) {
                    failure = CliFailure.Verification
                } else {
                    installed.edit().putString("$id:${m.id}", release.sha256).apply()
                    ready.update { it + (id to release.sha256) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = failure ?: CliFailure.Download
            } finally {
                jobs.update { it + (id to CliInstallation(release, failure, running = false)) }
            }
        }
    }
}
