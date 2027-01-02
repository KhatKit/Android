package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.core.ToolReview
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.RustScriptEngine
import heizige.kk.khatkit.engine.WasmScriptEngine
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal data class LocalTrial(val tool: UIMessagePart.Tool, val run: String?, val task: String)

internal class GeneratedCardSave(
    private val assistantName: String,
    private val assistantId: String,
    private val permitted: (String) -> Boolean,
    private val repository: GeneratedCardRepository,
    private val latest: (String?) -> LocalTrial?,
    private val wasm: suspend (LocalTrial) -> LocalProgram,
) {
    private suspend fun review(args: JsonObject): Pair<JsonObject, LocalProgram> {
        val trial = requireNotNull(latest(args.string("trial_id")))
        val request = trial.tool.inputAsJson().jsonObject
        require("device_action" !in request)
        val program = if (trial.tool.toolName == "wasm_run") {
            require("device_inputs" !in request)
            wasm(trial)
        } else {
            val script = scriptRequest(request)
            require(script.fields.isEmpty())
            LocalProgram(script.language, script.code)
        }
        require(permitted(program.language))
        val name = args.requiredString("name")
        val version = LocalVersion(name, args.requiredString("version"), args.requiredString("purpose"),
            program.language, program.digest)
        version.validate()
        val installation = repository.get(name)
        require(installation?.enabled != false)
        val current = installation?.current
        val result = trial.tool.output.filterIsInstance<UIMessagePart.Text>().single().text
        val reviewed = buildJsonObject {
            put("name", name)
            put("version", version.version)
            put("purpose", version.purpose)
            put("assistant", assistantName)
            put("assistant_id", assistantId)
            put("scope", "Private to this assistant. Pure computation. No device, files, network or triggers.")
            put("language", program.language)
            put("trial_id", trial.tool.toolCallId)
            put("task", trial.task)
            put("test", if (program.wasm == null) "ran_without_engine_error" else "assertion_passed")
            put("input_fields", JsonArray(request["input"]?.jsonObject.orEmpty().keys.map(::JsonPrimitive)))
            put("result_preview", result.take(1024))
            put("digest", program.digest)
            current?.let { put("replaces", it.revision); put("previous_version", it.version) }
            put("source", program.source)
        }
        require(reviewed.toString().encodeToByteArray().size <= 128 * 1024)
        return reviewed to program
    }

    private suspend fun reviewed(input: JsonElement) = try {
        review(input.jsonObject)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun tool() = agentTool(
        "save_as_tool", "保存成工具。Save a previously approved, successful pure run_script or asserted wasm_run " +
            "for this assistant only. Review source first. Never include personal inputs in metadata.",
        buildJsonObject {
            put("name", workspaceStringProperty("Lowercase slug starting with a letter; up to 40 letters, digits or underscores"))
            put("version", workspaceStringProperty("Fresh numeric x.y.z version"))
            put("purpose", workspaceStringProperty("Purpose and expected input fields, up to 240 characters"))
            put("trial_id", workspaceStringProperty("Optional tool call ID; defaults to the latest trial on this branch"))
        }, listOf("name", "version", "purpose"), confirm = true,
    ) { args ->
        if (args.string("error") == "VERIFIED_TRIAL_REQUIRED") return@agentTool deviceError("VERIFIED_TRIAL_REQUIRED")
        val (bound, program) = reviewed(args) ?: return@agentTool deviceError("TRIAL_OR_VERSION_CHANGED")
        if (args != bound) return@agentTool deviceError("TRIAL_OR_VERSION_CHANGED")
        val version = LocalVersion(args.requiredString("name"), args.requiredString("version"),
            args.requiredString("purpose"), program.language, program.digest)
        try {
            repository.install(version, args.string("replaces"), program)
        } catch (_: IllegalArgumentException) {
            return@agentTool deviceError("TRIAL_OR_VERSION_CHANGED")
        }
        buildJsonObject { put("installed", "local__${version.name}"); put("version", version.version) }
    }.copy(prepareReview = { input ->
        withContext(Dispatchers.IO) {
            val result = reviewed(input)
            ToolReview(result?.first ?: deviceError("VERIFIED_TRIAL_REQUIRED"), result != null)
        }
    }, needsApproval = { it.jsonObject["source"] != null })
}

internal class GeneratedCardTools(
    private val env: AgentEnvironment,
    private val repository: GeneratedCardRepository,
    private val latest: (String?) -> LocalTrial?,
    private val wasm: suspend (LocalTrial) -> LocalProgram,
) {
    private fun permitted(language: String) = env.active() && when (language) {
        "javascript" -> env.javascript
        "lua" -> DeviceGrant.LUA in env.grants()
        "wasm" -> true
        else -> false
    }

    private fun manageTool() = agentTool(
        "manage_local_tool", "List, roll back or uninstall this assistant's private tools. Uninstall revokes all versions.",
        buildJsonObject {
            put("action", workspaceStringProperty("list, revert or uninstall"))
            put("name", workspaceStringProperty("Slug without local__ for revert or uninstall"))
        }, listOf("action"),
    ) { args ->
        if (!env.active()) return@agentTool deviceError("CAPABILITY_DISABLED")
        if (args.string("action") == "list") return@agentTool Json.encodeToJsonElement(repository.list().filter { it.enabled })
        val state = requireNotNull(repository.get(args.requiredString("name"))?.takeIf { it.enabled })
        if (args["review"] != Json.encodeToJsonElement(state)) return@agentTool deviceError("VERSION_CHANGED")
        when (args.string("action")) {
            "revert" -> repository.revert(state)
            "uninstall" -> repository.uninstall(state.current)
            else -> return@agentTool deviceError("INVALID_ACTION")
        }
        buildJsonObject { put("ok", true) }
    }.copy(
        needsApproval = { it.jsonObject.string("action") != "list" },
        prepareReview = { input ->
            val args = input.jsonObject
            if (args.string("action") == "list") ToolReview(args, false)
            else {
                val state = runCatching { repository.get(args.requiredString("name")) }.getOrNull()?.takeIf { it.enabled }
                ToolReview(JsonObject(args + ("review" to Json.encodeToJsonElement(state))), true)
            }
        },
    )

    private fun runTool(version: LocalVersion) = agentTool(
        "local__${version.name}", "Private pure ${version.language} ${version.version}. ${version.purpose}",
        buildJsonObject { putJsonObject("input") { put("type", "object") } }, listOf("input"), confirm = true,
    ) { args ->
        if (args.string("revision") != version.revision || !permitted(version.language) ||
            repository.get(version.name)?.takeIf { it.enabled }?.current != version) {
            return@agentTool deviceError("CAPABILITY_DISABLED")
        }
        val input = args.getValue("input").jsonObject
        require(input.toString().encodeToByteArray().size <= 256 * 1024)
        if (version.language == "lua") env.lua.ensure(allowDownload = false)?.let { return@agentTool deviceError(it.code) }
        val result = withTimeoutOrNull(10_000) {
            env.provider.runManager.runTransient {
                if (!permitted(version.language)) return@runTransient EngineResult.Err("CAPABILITY_DISABLED", "Revoked")
                val program = repository.resolve(version)
                val engine = when (version.language) {
                    "javascript" -> RustScriptEngine.create(RustScriptEngine.KIND_JS)
                    "lua" -> RustScriptEngine.create(RustScriptEngine.KIND_LUA)
                    else -> WasmScriptEngine.create(requireNotNull(program.wasm), MoonBitTemplate.manifest)
                }
                try {
                    engine.eval(if (program.wasm == null) program.source else "", jsonToMap(input))
                } finally {
                    engine.close()
                }
            }
        } ?: return@agentTool deviceError("EXECUTION_TIMEOUT")
        when (result) {
            is EngineResult.Err -> deviceError(result.code, result.message)
            is EngineResult.Ok -> toElement(result.value)
        }
    }.copy(prepareReview = { input ->
        ToolReview(buildJsonObject {
            put("input", input.jsonObject["input"] ?: JsonNull)
            put("revision", version.revision)
            put("version", version.version)
            put("purpose", version.purpose)
            put("scope", "Pure computation only")
        }, true)
    })

    fun tools(): List<Tool> = buildList {
        if (!env.active()) return@buildList
        add(GeneratedCardSave(env.assistant.name, env.assistant.id.toString(), ::permitted, repository, latest, wasm).tool())
        add(manageTool())
        repository.list().filter { it.enabled }.map { it.current }.filter { permitted(it.language) }.forEach { add(runTool(it)) }
    }
}
