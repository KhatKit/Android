package heizige.kk.khatkit.app.core.data.ai.tools

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.core.data.ai.mcp.McpManager
import heizige.kk.khatkit.app.core.data.ai.mcp.McpStatus
import heizige.kk.khatkit.app.feature.automation.KhatKitAccessibilityService
import heizige.kk.khatkit.ssh.api.SshEngineProvider
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.core.data.ai.tools.local.LocalToolOption
import heizige.kk.khatkit.app.core.data.ai.transformers.InputMessageTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.TransformerContext
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.bridge.impl.*
import heizige.kk.khatkit.engine.LuaRuntimeManager
import heizige.kk.khatkit.engine.RustScriptEngine
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal fun rootReport(enabled: Boolean, check: RootCheck, allowed: Boolean): JsonObject = buildJsonObject {
    put("app_enabled", enabled)
    put("verification", if (enabled) check.status.name.lowercase() else "disabled")
    if (enabled) check.checkedAt?.let { put("last_check_ms", it) }
    if (enabled) check.expiredResult?.let { put("expired_result", it.name.lowercase()) }
    put("assistant_enabled", allowed)
    put("approval_required", true)
}

internal fun serviceReport(online: Boolean, authorization: String, assistantEnabled: Boolean) = buildJsonObject {
    put("connected", online)
    put("authorization", authorization)
    put("assistant_enabled", assistantEnabled)
    put("approval_required", true)
    put("status", when {
        !online -> "unavailable"
        authorization == "granted" -> "ready"
        authorization == "not_granted" -> "not_granted"
        else -> "unknown"
    })
}

/** Match the exact persisted status required by createWorkspaceToolsIfReady. */
internal fun workspaceState(bound: Boolean, workspace: WorkspaceEntity?): String = when {
    !bound -> "unbound"
    workspace == null -> "missing"
    else -> WorkspaceShellStatus.entries.firstOrNull { it.name == workspace.shellStatus }?.name?.lowercase() ?: "unknown"
}

internal data class AgentLibraries(val nativeEngine: String, val lua: String)

/** Local inspection only. Never install a runtime or execute guest code here. */
internal fun inspectLibraries(lua: LuaRuntimeManager, verifyCache: Boolean): AgentLibraries {
    val nativeEngine = when (passiveStatus { RustScriptEngine.isAvailable }) {
        true -> "available"
        false -> "unavailable"
        null -> "unknown"
    }
    return AgentLibraries(nativeEngine, passiveStatus { lua.status(verifyCache) } ?: "unknown")
}

internal class AgentEnvironment(
    private val context: Context,
    val assistant: Assistant,
    private val workspaces: WorkspaceRepository,
    val provider: KhatKitToolProvider,
    private val mcp: McpManager,
    private val stillActive: () -> Boolean,
) : InputMessageTransformer {
    val policy = AgentDevicePolicy(context, assistant.id)
    val localOwner = policy.localOwner()
    val lua = LuaRuntimeManager(context, { provider.hubBaseUrl })
    val javascript = LocalToolOption.JavascriptEngine in assistant.localTools
    fun grants() = if (active()) policy.read().filterTo(mutableSetOf()) {
        when (it) {
            DeviceGrant.AWARENESS -> BuildConfig.KHATKIT_AGENT_ENVIRONMENT
            DeviceGrant.LUA -> BuildConfig.KHATKIT_AGENT_SCRIPTS || BuildConfig.KHATKIT_AGENT_PRIVATE_TOOLS
            else -> BuildConfig.KHATKIT_AGENT_DEVICE
        }
    } else emptySet()
    fun active() = stillActive() && policy.localOwner() == localOwner
    fun hasFolderSelection() = AgentFolder(context, assistant.id).grant() != null

    suspend fun runtime(verifyCache: Boolean = false): JsonObject = withContext(Dispatchers.IO) {
        val lookup = assistant.workspaceId?.let { id -> passiveStatus { Result.success(workspaces.getById(id.toString())) } }
        val workspace = lookup?.getOrNull()
        val status = if (assistant.workspaceId != null && lookup == null) "unknown"
            else workspaceState(assistant.workspaceId != null, workspace)
        val libraries = inspectLibraries(lua, verifyCache)
        buildJsonObject {
            put("eval_javascript_enabled", javascript)
            put("lua", libraries.lua)
            put("lua_enabled", DeviceGrant.LUA in grants())
            put("wasm_engine", libraries.nativeEngine)
            put("moonbit_compiler", "unknown")
            if (status == "ready" && BuildConfig.KHATKIT_AGENT_MOONBIT) put("moonbit_check_tool", "moonbit_status")
            put("instant_scripts_enabled", BuildConfig.KHATKIT_AGENT_SCRIPTS &&
                (javascript || DeviceGrant.LUA in grants()))
            put("js_engine", libraries.nativeEngine)
            put("linux_workspace", status)
            put("project_autonomy", status == "ready" && workspace != null && active() && policy.projectEnabled(workspace))
            if (status != "ready") put("workspace_next", when (status) {
                "unbound", "missing" -> "bind_workspace_in_assistant_basic_settings"
                "installing" -> "wait_for_rootfs"
                "disabled" -> "enable_shell_in_workspace"
                else -> "check_rootfs_in_workspace"
            })
        }
    }

    suspend fun snapshot(toolCalling: Boolean, field: String = "all"): JsonObject {
        val revision = policy.revision()
        val allowed = grants()
        if (DeviceGrant.AWARENESS !in allowed) return deviceError("CAPABILITY_DISABLED")
        if (field != "all" && field !in capabilityFields) return deviceError("INVALID_FIELD")
        fun include(name: String) = field == "all" || name in capabilityFields.getValue(field)
        val report = buildJsonObject {
            put("platform", "Android")
            put("tool_calling", toolCalling)
            if (include("root")) put("root", passiveStatus {
                val enabled = provider.enableRoot
                rootReport(enabled, RootBridgeImpl.passive(enabled), DeviceGrant.ROOT in allowed)
            } ?: buildJsonObject { put("verification", "unknown") })
            if (include("shizuku_detail")) {
                val shizuku = ShizukuPermission.authorization()
                val online = ShizukuPermission.isAvailable()
                put("shizuku", when {
                    !online -> "offline"
                    shizuku == "granted" -> "authorized"
                    else -> shizuku
                })
                put("shizuku_detail", serviceReport(online, shizuku, DeviceGrant.SHIZUKU in allowed))
            }
            if (include("accessibility_detail")) {
                val connected = AccessibilityBridgeHolder.current() != null
                put("accessibility_connected", connected)
                put("accessibility_detail", serviceReport(connected, when (passiveStatus { KhatKitAccessibilityService.isEnabled(context) }) {
                    true -> "granted"
                    false -> "not_granted"
                    else -> "unknown"
                }, DeviceGrant.ACCESSIBILITY in allowed))
            }
            if (include("selected_folder")) put("selected_folder", passiveStatus {
                val folder = AgentFolder(context, assistant.id)
                when {
                    folder.grant() == null -> "not_selected"
                    folder.persisted() == null -> "revoked"
                    else -> "read_write_granted"
                }
            } ?: "unknown")
            if (include("clipboard_read")) {
                put("clipboard_read", passiveStatus {
                    when {
                        !ClipboardAccess.isEnabled(context) -> "disabled"
                        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> "focus_required_unverified"
                        else -> "background_restricted"
                    }
                } ?: "unknown")
                put("overlay", passiveStatus { Settings.canDrawOverlays(context) })
                put("notifications", passiveStatus { context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() })
            }
            if (include("mcp_tools_enabled")) {
                val extensions = passiveStatus { mcp.getAllAvailableTools(assistant.mcpServers) }
                put("mcp_tools_enabled", extensions?.size)
                put("mcp_servers_connected", passiveStatus {
                    val state = mcp.syncingStatus.value
                    extensions?.map { it.first }?.distinct()?.count { state[it] == McpStatus.Connected }
                })
                put("ssh_plugin_loaded", passiveStatus { SshEngineProvider.engine() != null })
            }
            if (include("all_files")) put("all_files", passiveStatus { AllFilesAccess.isGranted() })
            if (include("assistant_enabled")) put("assistant_enabled", JsonArray(allowed.map { JsonPrimitive(it.name.lowercase()) }))
            if (include("runtime")) put("runtime", passiveStatus { runtime() } ?: buildJsonObject { put("status", "unknown") })
        }
        if (DeviceGrant.AWARENESS !in grants() || policy.revision() != revision) return deviceError("PERMISSION_REVOKED")
        return report.capabilityDetail(field)
    }

    override suspend fun transform(ctx: TransformerContext, messages: List<UIMessage>): List<UIMessage> {
        if (ctx.assistant.id != assistant.id || DeviceGrant.AWARENESS !in grants()) return messages
        val supported = ModelAbility.TOOL in ctx.model.abilities
        val state = try {
            snapshot(supported, "summary")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            buildJsonObject { put("status", "unknown") }
        }
        if (DeviceGrant.AWARENESS !in grants()) return messages
        val prompt = environmentPrompt(state, supported, BuildConfig.KHATKIT_AGENT_DEVICE)
        val first = messages.firstOrNull()
        if (first?.role != MessageRole.SYSTEM || !first.isSynthetic) return listOf(UIMessage.system(prompt).copy(isSynthetic = true)) + messages
        return listOf(UIMessage.system(first.toText() + "\n\n" + prompt).copy(isSynthetic = true)) + messages.drop(1)
    }
}
