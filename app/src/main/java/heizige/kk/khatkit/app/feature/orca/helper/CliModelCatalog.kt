package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.CliAdapterRepository
import heizige.kk.khatkit.app.feature.orca.data.CliRelease
import heizige.kk.khatkit.app.feature.orca.data.modelId
import heizige.kk.khatkit.app.feature.orca.data.str
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.workspace.agentShellPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal data class CliModel(val id: String, val label: String, val provider: String, val efforts: List<String> = emptyList(), val imageInput: Boolean? = null)

/** Probe the configured CLI in this workspace, never KhatKit's assistant or the host account.
 * Only names, IDs and advertised variants cross the output pipe for OpenCode. Its raw verbose
 * listing is often larger than the workspace output limit and can include provider configuration. */
internal suspend fun WorkspaceRepository.cliModels(
    workspace: String, cli: OrcaCli, release: CliRelease?, adapters: CliAdapterRepository,
): List<CliModel> =
    withContext(Dispatchers.IO) {
        try {
            if (release?.manifest?.id != cli.executable || "catalog" !in release.manifest.capabilities)
                return@withContext emptyList()
            WasmScriptEngine.Parser(adapters.load(release)).use { parser ->
                val result = executeCommand(workspace, cliModelCommand(cli), timeoutMillis = 30_000)
                if (result.timedOut || result.failure != null || result.exitCode != 0 ||
                    result.truncated || adapters.isRevoked(release)) emptyList()
                else parseCliModels(result.stdout, parser::handle)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }

internal fun cliModelCommand(cli: OrcaCli): String {
    val command = when (cli) {
        OrcaCli.OpenCode -> """
            opencode models --verbose | node -e '
            const lines = require("readline").createInterface({input: process.stdin});
            let id, text = "";
            lines.on("line", line => {
              if (/^[a-z0-9_.-]+\/\S+$/i.test(line)) { id = line; text = ""; return }
              if (!id || text.length > 262144) return;
              text += line + "\n";
              if (line !== "}" && line !== "{}") return;
              try {
                const m = JSON.parse(text);
                console.log(JSON.stringify({id, name:m.name, variants:Object.keys(m.variants || {}), image:m.capabilities?.input?.image ?? m.modalities?.input?.includes("image")}));
              } catch {}
              id = null;
            });'
        """.trimIndent()
        OrcaCli.Claude -> """
            printf '%s\n' '{"type":"control_request","request_id":"khatkit-models","request":{"subtype":"list_models"}}' |
                claude -p --input-format stream-json --output-format stream-json --verbose --strict-mcp-config --no-session-persistence
        """.trimIndent()
        OrcaCli.Codex -> """
            node -e '
            const child = require("child_process").spawn("codex", ["app-server"], {stdio:["pipe","pipe","ignore"]});
            const send = data => child.stdin.write(JSON.stringify(data) + "\n");
            const list = cursor => send({id:2,method:"model/list",params:{limit:100,cursor}});
            const cursors = new Set();
            require("readline").createInterface({input:child.stdout}).on("line", line => {
              let msg; try { msg = JSON.parse(line) } catch { return }
              if (msg.error) { child.stdin.end(); return }
              if (msg.id === 1) {send({method:"initialized"}); list(null)}
              if (msg.id !== 2) return;
              for (const m of msg.result.data) if (!m.hidden) console.log(JSON.stringify({id:m.model || m.id, name:m.displayName,
                image:m.inputModalities?.includes("image"), variants:(m.supportedReasoningEfforts || []).map(v=>v.reasoningEffort)}));
              const next = msg.result.nextCursor;
              if (next && !cursors.has(next) && cursors.size < 32) {cursors.add(next); list(next)} else child.stdin.end();
            });
            send({id:1,method:"initialize",params:{clientInfo:{name:"khatkit",version:"1"}}});'
        """.trimIndent()
        OrcaCli.Gemini -> "gemini --list-models"
        OrcaCli.Aider -> "COLUMNS=500 aider --no-git --no-analytics --no-check-update --list-models /"
    }
    return "cd -- \"\$HOME\" || exit 1\n$agentShellPath\nset -o pipefail\n$command"
}

private val variantName = Regex("""[a-zA-Z0-9_-]{1,32}""")

/** Only validated identifiers may flow back into the terminal controls. */
internal fun parseCliModels(output: String, parse: (String) -> String): List<CliModel> = buildList {
    val lines = mutableListOf<JsonPrimitive>()
    var size = 0
    fun flush() {
        if (lines.isEmpty()) return
        val event = buildJsonObject { put("type", "catalog"); put("lines", JsonArray(lines)) }
        val reply = Json.parseToJsonElement(parse(event.toString())).jsonObject
        for (row in reply.getValue("models").jsonArray.filterIsInstance<JsonObject>()) {
            val id = row.str("id")?.takeIf(modelId::matches) ?: continue
            val label = row.str("name")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 128 && it.none(Char::isISOControl) }
                ?: id.substringAfter('/')
            val levels = (row["variants"] as? JsonArray).orEmpty().mapNotNull {
                (it as? JsonPrimitive)?.takeIf { v -> v.isString }?.content?.takeIf(variantName::matches)
            }.distinct()
            add(CliModel(id, label, id.substringBefore('/', ""), levels, (row["image"] as? JsonPrimitive)?.booleanOrNull))
        }
        lines.clear()
        size = 0
    }
    for (line in output.lineSequence()) {
        val value = JsonPrimitive(line)
        val bytes = value.toString().toByteArray().size
        if (bytes > 256 * 1024) continue
        if (size + bytes > 96 * 1024 || lines.size >= 256) flush()
        lines.add(value)
        size += bytes
    }
    flush()
}.distinctBy { it.id }.sortedBy { it.provider }
