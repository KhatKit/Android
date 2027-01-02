package heizige.kk.khatkit.app.core.data.ai.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.core.ToolReview
import heizige.kk.khatkit.bridge.ApprovalGate
import heizige.kk.khatkit.bridge.SystemBridge
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.app.core.data.automation.ApprovalPolicy
import heizige.kk.khatkit.app.feature.automation.helper.AutomationManager
import heizige.kk.khatkit.bridge.impl.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal fun denied(category: ApprovalCategory) = AutomationManager.policyOf(category) == ApprovalPolicy.DENY

internal fun launchExceptionMatches(
    args: JsonObject, saved: String?, current: String?, policy: ApprovalPolicy, granted: Boolean,
): Boolean = granted && policy == ApprovalPolicy.ALLOW && saved != null && saved == current &&
    args.keys == setOf("action", "target") && args.string("action") == "launch" &&
    args.string("target") == saved.substringBefore(':')

/** Reprompt after a package update, reinstall, launcher or blocklist change. */
internal fun launchReview(args: JsonObject, identity: String?): JsonObject = buildJsonObject {
    put("action", "launch")
    put("target", args.string("target")?.trim())
    put("backend", "android_launcher")
    put("installation", identity?.encodeToByteArray()?.agentDigest())
}

internal fun launchApproved(args: JsonObject, current: String?, exception: Boolean) =
    current != null && (exception || args == launchReview(args, current))

/** The package supplied by a guest can differ from the card input. Ask about the actual action. */
internal class CardAppActions(
    private val delegate: SystemBridge,
    private val gate: ApprovalGate,
    private val allowed: (String) -> Boolean,
    private val identity: (String) -> String?,
    private val title: String,
) : SystemBridge by delegate {
    private fun confirm(method: String, target: String): Boolean =
        allowed(method) && gate.request(title, "$method: $target", ApprovalCategory.APP_MANAGE.id) && allowed(method)

    override fun launchApp(packageName: String, activity: String): Boolean {
        if (!allowed("system.launchApp") || activity.isNotBlank()) return false
        val before = identity(packageName) ?: return false
        if (!confirm("system.launchApp", packageName) || before != identity(packageName)) return false
        return delegate.launchApp(packageName)
    }

    override fun openUrl(url: String): Boolean {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        if (uri.scheme !in setOf("http", "https") || uri.host == null || uri.rawUserInfo != null) return false
        return confirm("system.openUrl", "${uri.scheme}://${uri.rawAuthority}") && delegate.openUrl(url)
    }

    override fun share(text: String, title: String): Boolean =
        confirm("system.share", "Android chooser (${text.length})") && delegate.share(text, title)
}

internal fun agentTool(
    name: String,
    description: String,
    properties: JsonObject = buildJsonObject {},
    required: List<String> = emptyList(),
    confirm: Boolean = false,
    execute: suspend (JsonObject) -> JsonElement,
) = Tool(
    name = name,
    description = description,
    parameters = { InputSchema.Obj(properties, required) },
    needsApproval = { confirm },
    execute = { input ->
        val result = withContext(Dispatchers.IO) {
            try {
                execute(input.jsonObject)
            } catch (_: IllegalArgumentException) {
                deviceError("INVALID_ARGUMENT")
            } catch (_: SecurityException) {
                deviceError("PERMISSION_REQUIRED")
            }
        }
        listOf(UIMessagePart.Text(result.toString()))
    },
)

internal val infoFields = setOf("battery", "storage", "network", "screen", "android")

/** Do not release a read across a grant change, even if the same grant is enabled again. */
internal class DeviceReadScope(private val revision: () -> String, private val allowed: () -> Boolean) {
    private val initial = revision()
    fun valid() = allowed() && revision() == initial
    fun read(block: () -> Any): Any {
        if (!valid()) return deviceError("PERMISSION_REVOKED")
        val result = block()
        return if (valid()) result else deviceError("PERMISSION_REVOKED")
    }

    suspend fun report(block: suspend () -> JsonObject): JsonObject {
        if (!valid()) return deviceError("PERMISSION_REVOKED")
        val result = block()
        return if (valid()) result else deviceError("PERMISSION_REVOKED")
    }
}

/** Keep a previously issued tool from returning a report after a policy change. */
internal fun runtimeStatusTool(
    revision: () -> String,
    allowed: () -> Boolean,
    inspect: suspend () -> JsonObject,
): Tool? {
    val scope = DeviceReadScope(revision, allowed)
    if (!scope.valid()) return null
    return agentTool("runtime_status", "Check JS, Lua, WASM, MoonBit and Linux workspace terminal (终端) status without installing anything.") {
        scope.report(inspect)
    }
}

internal class DeviceActionManager(private val context: Context, private val env: AgentEnvironment) {
    private val system = SystemBridgeImpl(context)
    private val blocked = AppOperationBlocklistRepository(context)

    private fun navigation(): ScriptNavigation? {
        if (!BuildConfig.KHATKIT_AGENT_DEVICE || !BuildConfig.KHATKIT_AGENT_SCRIPTS) return null
        val bridge = AccessibilityBridgeHolder.current() ?: return null
        val revision = env.policy.revision()
        fun issue(): String? {
            val grants = env.grants()
            return when {
                !env.active() || env.policy.revision() != revision ||
                    DeviceGrant.ACCESSIBILITY !in grants || DeviceGrant.SCRIPT_NAVIGATION !in grants -> "PERMISSION_REVOKED"
                denied(ApprovalCategory.UI_ACTION) -> "POLICY_DENIED"
                AccessibilityBridgeHolder.current() !== bridge -> "ACCESSIBILITY_DISCONNECTED"
                else -> null
            }
        }
        return if (issue() == null) ScriptNavigation(::issue, bridge::globalAction) else null
    }

    fun wasmInputs(): WasmDeviceInputs? {
        fun allowed() = env.grants().let { DeviceGrant.SCRIPT_DEVICE in it && DeviceGrant.INFO in it }
        val navigation = navigation()
        if (!BuildConfig.KHATKIT_AGENT_SCRIPTS || (!allowed() && navigation == null)) return null
        return WasmDeviceInputs(env.policy::revision, ::allowed, navigation, ::info)
    }

    private fun info(field: String): Any = DeviceReadScope(env.policy::revision) {
        DeviceGrant.INFO in env.grants()
    }.read {
        when (field) {
            "battery" -> system.battery()
            "storage" -> system.storage()
            "network" -> system.connectivity()
            "screen" -> system.screenState()
            "android" -> mapOf("release" to Build.VERSION.RELEASE, "sdk" to Build.VERSION.SDK_INT)
            else -> deviceError("INVALID_FIELD")
        }
    }

    fun tools() = buildList {
        val grants = env.grants()
        if (DeviceGrant.AWARENESS in grants) {
            add(agentTool("device_capabilities", "查询手机权限、授权、Root、Shizuku、无障碍和运行环境。Read-only summary by default. Use field=all for details; never prompts for root.", buildJsonObject {
                putJsonObject("field") {
                    put("type", "string")
                    put("enum", JsonArray((capabilityFields.keys + "all").map(::JsonPrimitive)))
                }
            }) { args ->
                env.snapshot(true, args.string("field") ?: "summary")
            })
            if (BuildConfig.KHATKIT_AGENT_DEVICE && env.provider.enableRoot) add(agentTool("verify_root_access", "Recheck KhatKit Root UID after explicit confirmation. May prompt for system permission. Does not grant this assistant root actions.", confirm = true) {
                if (denied(ApprovalCategory.SHELL_ROOT)) return@agentTool deviceError("POLICY_DENIED")
                val access = DeviceReadScope(env.policy::revision) {
                    env.provider.enableRoot && DeviceGrant.AWARENESS in env.grants() && !denied(ApprovalCategory.SHELL_ROOT)
                }
                access.report {
                    RootBridgeImpl.verify(access::valid)
                    if (access.valid()) env.snapshot(true) else deviceError("PERMISSION_REVOKED")
                }
            })
        }
        runtimeStatusTool(env.policy::revision, allowed = {
            env.active() && (env.javascript || env.assistant.workspaceId != null ||
                env.grants().any { it == DeviceGrant.AWARENESS || it == DeviceGrant.LUA })
        }) { env.runtime(verifyCache = true) }?.let { add(it) }
        if (DeviceGrant.INFO in grants) {
            add(agentTool("device_info", "Query phone 电量/存储/网络/屏幕/系统版本; use one field.", buildJsonObject {
                put("field", workspaceStringProperty(infoFields.joinToString()))
            }, listOf("field")) { args -> toElement(info(args.string("field").orEmpty())) })
        }
        if (DeviceGrant.APPS in grants) {
            val launch = env.policy.launchException()
            val revision = env.policy.revision()
            fun exception(args: JsonObject, identity: String?) = env.policy.revision() == revision &&
                launchExceptionMatches(args, launch, identity, AutomationManager.policyOf(ApprovalCategory.APP_MANAGE),
                    DeviceGrant.APPS in env.grants())
            add(agentTool("device_apps", "查询或打开应用。Find visible launcher apps, check package visibility, or launch an exact package. No installation or settings changes.", buildJsonObject {
                put("action", workspaceStringProperty("find, check or launch"))
                put("target", workspaceStringProperty("Non-empty app label or package query; launch requires exact package name"))
            }, listOf("action", "target"), confirm = true) { args ->
                if (denied(ApprovalCategory.APP_MANAGE)) return@agentTool deviceError("POLICY_DENIED")
                if (DeviceGrant.APPS !in env.grants()) return@agentTool deviceError("PERMISSION_REVOKED")
                val access = DeviceReadScope(env.policy::revision) {
                    DeviceGrant.APPS in env.grants() && !denied(ApprovalCategory.APP_MANAGE)
                }
                val target = args.string("target")?.trim().orEmpty()
                require(target.length in 1..256)
                if (blocked.isBlocked(target)) return@agentTool deviceError("APP_BLOCKED")
                val result = when (args.string("action")) {
                    "check" -> buildJsonObject {
                        put("package", target)
                        put("status", try {
                            context.packageManager.getApplicationInfo(target, 0)
                            "installed"
                        } catch (_: PackageManager.NameNotFoundException) {
                            "missing_or_not_visible"
                        })
                    }
                    "launch" -> {
                        val identity = context.launchIdentity(target)
                        if (!launchApproved(args, identity, exception(args, identity))) {
                            return@agentTool deviceError("APP_TARGET_CHANGED")
                        }
                        if (!access.valid()) return@agentTool deviceError("PERMISSION_REVOKED")
                        return@agentTool buildJsonObject { put("launch_requested", system.launchApp(target)) }
                    }
                    "find" -> {
                        val pm = context.packageManager
                        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        val matches = pm.queryIntentActivities(query, 0).asSequence()
                            .distinctBy { it.activityInfo.packageName }
                            .filterNot { blocked.isBlocked(it.activityInfo.packageName) }
                            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                            .filter { (pkg, label) -> pkg.contains(target, true) || label.contains(target, true) }
                            .take(30).map { (pkg, label) -> mapOf("package" to pkg, "label" to label) }.toList()
                        toElement(mapOf("visible_matches" to matches))
                    }
                    else -> deviceError("INVALID_ACTION")
                }
                if (access.valid()) result else deviceError("PERMISSION_REVOKED")
            }.copy(prepareReview = { input ->
                val args = input.jsonObject
                if (args.string("action") != "launch") ToolReview(args, true)
                else {
                    val current = withContext(Dispatchers.IO) {
                        if (DeviceGrant.APPS in env.grants() && !denied(ApprovalCategory.APP_MANAGE))
                            context.launchIdentity(args.string("target")?.trim().orEmpty()) else null
                    }
                    if (exception(args, current)) ToolReview(args, false)
                    else ToolReview(launchReview(args, current), true)
                }
            }, needsApproval = { input ->
                val args = input as? JsonObject
                val target = (args?.get("target") as? JsonPrimitive)?.content
                launch == null || args == null || target != launch.substringBefore(':') ||
                    !exception(args, context.launchIdentity(target))
            }))
        }
        val actions = buildList {
            if (DeviceGrant.INFO in grants) add("screen_state")
            if (DeviceGrant.ACCESSIBILITY in grants && AccessibilityBridgeHolder.current() != null && !denied(ApprovalCategory.UI_ACTION))
                addAll(listOf("back", "home", "recents", "notifications"))
        }
        if (actions.isNotEmpty()) {
            add(agentTool("device_action", "手机操作: ${actions.joinToString()}. Navigation requires accessibility and confirmation.", buildJsonObject {
                putJsonObject("action") {
                    put("type", "string")
                    put("enum", JsonArray(actions.map(::JsonPrimitive)))
                }
            }, listOf("action"), confirm = true) { args ->
                val action = args.string("action").orEmpty()
                if (action !in actions) return@agentTool deviceError("INVALID_ACTION")
                if (action == "screen_state") return@agentTool toElement(info("screen"))
                if (denied(ApprovalCategory.UI_ACTION)) return@agentTool deviceError("POLICY_DENIED")
                if (DeviceGrant.ACCESSIBILITY !in env.grants()) return@agentTool deviceError("PERMISSION_REVOKED")
                val bridge = AccessibilityBridgeHolder.current() ?: return@agentTool deviceError("ACCESSIBILITY_DISCONNECTED")
                buildJsonObject { put("accepted", bridge.globalAction(action)) }
            })
        }
        if (BuildConfig.KHATKIT_AGENT_SCRIPTS && (env.javascript || DeviceGrant.LUA in grants))
            add(scriptTool(env, grants, ::info, navigation = navigation()))
    }
}
