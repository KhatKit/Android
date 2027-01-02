package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.app.feature.chat.data.testCount
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal val moonBitToolNames = linkedMapOf(
    "moonbit_status" to "检查 MoonBit 编译器、架构、空间与离线标准库，不安装。Version alone is not build evidence.",
    "moonbit_project_create" to "新建离线文本统计工程。Create ABI v1 card template in a new child directory.",
    "moonbit_check" to "检查 MoonBit 工程类型。Offline moon check for the generated project.",
    "moonbit_test" to "运行 MoonBit 测试。Zero or unconfirmed test counts are not a pass.",
    "moonbit_build" to "编译 MoonBit 为 WASM。Fresh offline release build; use snapshot with wasm_validate.",
    "wasm_validate" to "校验 WASM 入口和限制。Validate the current task's pure ABI v1 build before wasm_run.",
    "wasm_run" to "试运行 WASM。Compare actual JSON object with expected. Example input {text:'中文'}, expected {count:2}.",
)

internal class MoonBitTools(
    private val workspace: String,
    private val cwd: String,
    private val runId: String?,
    private val repo: WorkspaceRepository,
    private val changes: CodingChangeRepository,
    private val cache: () -> File,
    private val device: WasmDeviceInputs? = null,
) {
    fun tools() = moonBitToolNames.map { (name, description) ->
        val schema = buildJsonObject {
            if (name != "moonbit_status") {
                put("project", workspaceStringProperty("Child folder name under $cwd; ASCII letters, digits, _ or -"))
                putInstructionVersions()
            }
            if (name.startsWith("wasm_")) put("snapshot", workspaceStringProperty("Ticket from moonbit_build"))
            if (name == "wasm_run") {
                putJsonObject("input") { put("type", "object") }
                putJsonObject("expected") { put("type", "object") }
                if (device?.navigation != null) putScriptAction()
                if (device?.canRead == true) putJsonObject("device_inputs") {
                    put("type", "array")
                    put("description", "Only for manifests declaring matching device_inputs. Approved fields arrive in payload.device, not as host imports.")
                    putJsonObject("items") {
                        put("type", "string")
                        put("enum", JsonArray(infoFields.map(::JsonPrimitive)))
                    }
                }
            }
        }
        val required = schema.keys.filterNot { it in setOf("instruction_versions", "device_inputs", "device_action") }
        agentTool(name, description, schema, required, confirm = true) {
            try {
                execute(name, it, requireNotNull(runId)).jsonObject.withAgentFailure()
            } catch (_: IOException) {
                deviceError("PROJECT_OR_SNAPSHOT_UNAVAILABLE")
            } catch (_: UnsatisfiedLinkError) {
                deviceError("RUNTIME_MISSING")
            }
        }
    }

    private suspend fun execute(name: String, args: JsonObject, owner: String): JsonElement {
        repo.requireCodingEnvironment(workspace, cwd)
        if (name == "moonbit_status") return status(owner)
        val project = args.requiredString("project")
        require(project.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}")))
        val path = "${cwd.trimEnd('/')}/$project"
        val root = repo.resolveProjectPath(workspace, path)
        val rules = repo.loadWorkspaceInstructions(workspace, cwd, "$path/card/stats.mbt")
        instructionsReviewResponse(rules, args)?.let { return Json.parseToJsonElement(it.text) }
        if (name == "moonbit_project_create") {
            val ids = changes.createTemplate(workspace, owner, path, MoonBitTemplate.files)
                ?: return deviceError(if (root.exists()) "PROJECT_EXISTS" else "PROJECT_CREATE_FAILED")
            return buildJsonObject {
                put("path", path)
                putJsonArray("change_ids") { ids.forEach { add(it) } }
                put("status", "created_not_compiled")
            }
        }
        val snapshots = MoonBitSnapshot(cache(), workspace, owner)
        if (name.startsWith("wasm_")) {
            return host(name, args, snapshots, repo.withProjectMutation(workspace) { moonSources(root) })
        }
        return compile(name.removePrefix("moonbit_"), owner, path, root, snapshots)
    }

    private suspend fun host(
        name: String, args: JsonObject, snapshots: MoonBitSnapshot, sources: Map<String, ByteArray>,
    ): JsonObject {
        val ref = args.requiredString("snapshot")
        val validate = name == "wasm_validate"
        val (bytes, manifest) = try {
            snapshots.load(ref, sources, validate)
        } catch (_: IllegalArgumentException) {
            return deviceError("VALIDATION_FAILED")
        }
        if (validate) return buildJsonObject {
            put("snapshot", ref)
            put("status", "abi_validated_not_run")
            val (fields, action) = wasmDeclaration(manifest)
            if (fields.isNotEmpty()) put("device_inputs", JsonArray(fields.map(::JsonPrimitive)))
            if (action != null) put("device_action", action)
        }
        val expected = args.getValue("expected").jsonObject
        require(expected.isNotEmpty())
        currentCoroutineContext().ensureActive()
        val result = withWasmInputs(manifest, args, device) { input ->
            evaluate(ref, bytes, input, expected)
        }
        if (args.scriptAction() == null || result["status"] != JsonPrimitive("assertion_passed")) return result
        val receipt = requireNotNull(device?.navigation).dispatch("wasm_run", args, result.getValue("actual").jsonObject)
        return JsonObject(receipt + ("snapshot" to JsonPrimitive(ref)))
    }

    private fun evaluate(ref: String, bytes: ByteArray, input: JsonObject, expected: JsonObject): JsonObject {
        require(input.toString().encodeToByteArray().size <= 256 * 1024)
        val engine = WasmScriptEngine.create(bytes, MoonBitTemplate.manifest)
        val result = try {
            engine.eval("", jsonToMap(input))
        } finally {
            engine.close()
        }
        return buildJsonObject {
            put("snapshot", ref)
            when (result) {
                is EngineResult.Err -> {
                    put("error", result.code)
                    put("message", result.message.take(2048))
                }
                is EngineResult.Ok -> {
                    val actual = toElement(result.value)
                    put("actual", actual)
                    if (actual == expected) put("status", "assertion_passed")
                    else put("error", "ASSERTION_FAILED")
                }
            }
        }
    }

    private suspend fun command(
        owner: String, path: String, command: String, before: suspend () -> Unit = {},
    ): WorkspaceCommandRead {
        val session = repo.startCommand(workspace, owner, command,
            path.removePrefix("/workspace").trimStart('/'), timeoutMillis = 120_000, beforeStart = before)
        try {
            while (true) {
                val result = repo.readCommand(workspace, owner, session.id)
                if (result.session.state != WorkspaceCommandState.RUNNING) return result
                delay(250)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { repo.stopCommand(workspace, owner, session.id) }
            throw e
        }
    }

    private suspend fun status(owner: String): JsonObject {
        val managed = repo.managedMoonBit(workspace)
        val result = command(owner, cwd, """
            uname -m
            df -k .
            command -v moon >/dev/null || exit 127
            moon version --all || exit 1
            moon build --help | grep -qw wasm || exit 2
            test -d "${'$'}{MOON_HOME:-${'$'}HOME/.moon}/lib/core" || exit 3
        """.trimIndent())
        return buildJsonObject {
            result.session.commandJson().forEach { (k, v) -> put(k, v) }
            put("diagnostics", result.stdout + "\n" + result.stderr)
            put("automatic_install", "blocked_unverified_android_rootfs")
            put("manual_install", "workspace_details_offline_archives")
            put("managed_selection", when (managed?.enabled) {
                true -> "enabled"
                false -> "disabled"
                null -> "none"
            })
            put("offline_project", "not_checked")
            val state = if (result.session.state != WorkspaceCommandState.EXITED) "unknown" else when (result.session.exitCode) {
                0 -> if (result.stdout.lineSequence().any { it.startsWith("moon ") }) "version_checked" else "unknown"
                127 -> "missing"
                2 -> "wasm_target_unconfirmed"
                3 -> "core_cache_unconfirmed"
                else -> "unknown"
            }
            put("compiler", state)
            if (state == "missing") put("error", "TOOLCHAIN_MISSING")
        }
    }

    private suspend fun compile(
        phase: String, owner: String, path: String, root: File, snapshots: MoonBitSnapshot,
    ): JsonObject {
        require(phase in setOf("check", "test", "build"))
        val target = "_build/agent-${UUID.randomUUID()}"
        val flags = "--target wasm --frozen --target-dir $target" + if (phase == "build") " --release" else ""
        val command = if (phase == "build") "moon version --all && moon build $flags" else "moon $phase $flags"
        lateinit var sources: Map<String, ByteArray>
        val result = command(owner, path, command) {
            sources = moonSources(root)
            require(!root.resolve(target).exists())
        }
        return buildJsonObject {
            result.session.commandJson().forEach { (k, v) -> put(k, v) }
            put("stdout", result.stdout)
            put("stderr", result.stderr)
            put("has_more", result.hasMore)
            put("source_sha256", sources.sourceDigest())
            val session = result.session
            if (session.state != WorkspaceCommandState.EXITED || session.exitCode != 0) {
                put("error", when {
                    session.state == WorkspaceCommandState.TIMED_OUT -> "EXECUTION_TIMEOUT"
                    session.exitCode == 127 -> "TOOLCHAIN_MISSING"
                    else -> "COMPILE_FAILED"
                })
                return@buildJsonObject
            }
            if (!repo.withProjectMutation(workspace) { sources.sourceDigest() == moonSources(root).sourceDigest() }) {
                put("error", "SOURCE_CHANGED")
                return@buildJsonObject
            }
            when (phase) {
                "check" -> put("status", "checked")
                "test" -> {
                    val count = result.testCount(null)?.takeUnless { result.hasMore || session.truncated }
                    if (count == null) put("error", "TEST_COUNT_UNCONFIRMED") else put("tests_passed", count)
                }
                "build" -> {
                    val compiler = result.stdout.lineSequence().filter {
                        it.startsWith("moon ") || it.startsWith("moonc ") || it.startsWith("moonrun ")
                    }.joinToString("\n")
                    if (!compiler.startsWith("moon ")) {
                        put("error", "TOOLCHAIN_UNCONFIRMED")
                        return@buildJsonObject
                    }
                    val bytes = repo.withProjectMutation(workspace) {
                        root.resolve("$target/wasm/release/build/card/card.wasm").moonBytes(8 * 1024 * 1024)
                    }
                    snapshots.store(sources, bytes, compiler).forEach { (key, value) -> put(key, value) }
                    put("status", "built_not_validated")
                }
            }
        }
    }
}
