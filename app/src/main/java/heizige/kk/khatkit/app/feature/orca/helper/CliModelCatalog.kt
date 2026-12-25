package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.flag
import heizige.kk.khatkit.app.feature.orca.data.historyJson
import heizige.kk.khatkit.app.feature.orca.data.modelId
import heizige.kk.khatkit.app.feature.orca.data.obj
import heizige.kk.khatkit.app.feature.orca.data.str
import heizige.kk.khatkit.workspace.agentShellPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal data class CliModel(val id: String, val label: String, val provider: String, val efforts: List<String> = emptyList(), val imageInput: Boolean? = null)

/** Probe the configured CLI in this workspace, never KhatKit's assistant or the host account.
 * Only names, IDs and advertised variants cross the output pipe for OpenCode. Its raw verbose
 * listing is often larger than the workspace output limit and can include provider configuration. */
internal suspend fun WorkspaceRepository.cliModels(workspace: String, cli: OrcaCli): List<CliModel> =
    withContext(Dispatchers.IO) {
        try {
            val result = executeCommand(workspace, cliModelCommand(cli), timeoutMillis = 30_000)
            if (result.timedOut || result.failure != null || result.exitCode != 0 || result.truncated) emptyList()
            else parseCliModels(cli, result.stdout)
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

private val geminiRow = Regex("""^(auto|gemini-[\w.-]+)\s+\(([^()]+)\)$""")
private val variantName = Regex("""[a-zA-Z0-9_-]{1,32}""")

/** Strictly typed catalog records only. No terminal rows, key legends or menu captions. */
internal fun parseCliModels(cli: OrcaCli, output: String): List<CliModel> = buildList {
    fun entry(id: String?, name: String?, variants: JsonArray? = null, image: Boolean? = null) {
        if (id == null || !modelId.matches(id)) return
        val group = id.substringBefore('/', "")
        if (cli == OrcaCli.OpenCode && (group.isEmpty() || !name.isNullOrBlank() && name.length > 128)) return
        val label = name?.trim()?.takeIf { it.isNotEmpty() && it.length <= 128 && it.none(Char::isISOControl) }
            ?: id.substringAfter('/')
        val levels = variants.orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.takeIf(variantName::matches) }.distinct()
        add(CliModel(id, label, group, levels, image))
    }
    for (line in output.lineSequence()) {
        when (cli) {
            OrcaCli.OpenCode, OrcaCli.Codex -> {
                val row = line.historyJson() ?: continue
                if (row["variants"] !is JsonArray) continue
                entry(row.str("id"), row.str("name"), row["variants"] as JsonArray, (row["image"] as? JsonPrimitive)?.booleanOrNull)
            }
            OrcaCli.Claude -> {
                val reply = line.historyJson()?.takeIf { it.str("type") == "control_response" }?.obj("response") ?: continue
                if (reply.str("subtype") != "success") continue
                val models = reply.obj("response")?.get("models") as? JsonArray ?: continue
                for (model in models.filterIsInstance<JsonObject>()) {
                    if (model.flag("disabled")) continue
                    entry(model.str("value"), model.str("displayName"),
                        if (model.flag("supportsEffort")) model["supportedEffortLevels"] as? JsonArray else null,
                        (model["supportsImages"] as? JsonPrimitive)?.booleanOrNull)
                }
            }
            OrcaCli.Gemini -> geminiRow.matchEntire(line)?.let { entry(it.groupValues[1], it.groupValues[2]) }
            OrcaCli.Aider -> if (line.startsWith("- ") && '/' in line) entry(line.drop(2).trim(), null)
        }
    }
}.distinctBy { it.id }.sortedBy { it.provider }
