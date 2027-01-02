package heizige.kk.khatkit.app.core.data.ai.tools

import android.content.Context
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.bridge.impl.*
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.exec.CommandRunner
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.hub.LoadedCard
import kotlinx.serialization.json.Json
import kotlin.uuid.Uuid

enum class DeviceGrant(val title: Int) {
    AWARENESS(R.string.agent_awareness),
    INFO(R.string.agent_device_info),
    APPS(R.string.agent_apps),
    ACCESSIBILITY(R.string.greeting_permission_accessibility_title),
    SHIZUKU(R.string.greeting_permission_shizuku_title),
    ROOT(R.string.greeting_permission_root_title),
    LUA(R.string.agent_lua),
    SCRIPT_DEVICE(R.string.agent_script_device),
}

/** Local creation path, not a property of the downloadable or shareable assistant. */
internal enum class AgentOrigin { PERSONAL, BUILTIN, RESTRICTED, UNKNOWN, RESTORED, RETIRED }

/** Device-local only. Never accept grants from serialized Assistant, model tools or imported roles. */
class AgentDevicePolicy(context: Context, id: Uuid) {
    private val folder = AgentFolder(context, id)
    private val key = id.toString()
    private val store = context.getSharedPreferences("agent_device_policy", Context.MODE_PRIVATE)
    private val revisionKey = "revision:$key"
    private val launchKey = "android_launch:$key"
    private val ownerKey = "local_owner:$key"
    private val originKey = "origin:$key"
    internal fun origin(): AgentOrigin {
        val value = store.getString(originKey, null)
        return AgentOrigin.entries.firstOrNull { it.name == value } ?: AgentOrigin.UNKNOWN
    }
    // Preserve existing installations until the role is deleted or restored. A reused assistant
    // UUID alone must never reopen prior tools, trial receipts or paged output.
    internal fun localOwner() = store.getString(ownerKey, null)?.let { "$key-${Uuid.parse(it)}" } ?: key
    internal fun revision() = store.getString(revisionKey, null).orEmpty()
    private fun update() = store.edit().putString(revisionKey, java.util.UUID.randomUUID().toString())
    val configured get() = store.contains(key)
    fun read(): Set<DeviceGrant> {
        val flags = store.getStringSet(key, emptySet()).orEmpty()
        return DeviceGrant.entries.filterTo(mutableSetOf()) { it.name in flags }
    }
    fun save(grants: Set<DeviceGrant>) = synchronized(writeLock) {
        val editor = update().putStringSet(key, grants.mapTo(mutableSetOf()) { it.name })
        if (DeviceGrant.APPS !in grants) editor.remove(launchKey)
        editor.apply()
    }

    internal fun launchException() = store.getString(launchKey, null)

    internal fun allowLaunch(identity: String) {
        require(DeviceGrant.APPS in read())
        update().putString(launchKey, identity).apply()
    }

    internal fun revokeLaunch() = update().remove(launchKey).apply()
    internal fun initialize(origin: AgentOrigin) {
        require(origin == AgentOrigin.PERSONAL || origin == AgentOrigin.BUILTIN || origin == AgentOrigin.RESTRICTED)
        configureOnce(origin, origin != AgentOrigin.RESTRICTED)
    }

    internal fun decideLegacyAwareness(allow: Boolean) = configureOnce(AgentOrigin.UNKNOWN, allow)

    private fun configureOnce(origin: AgentOrigin, awareness: Boolean) = synchronized(writeLock) {
        // Do not let a delayed prompt or a duplicate creation event rewrite an explicit choice.
        if (configured) return@synchronized
        val grants = if (awareness) PERSONAL_DEFAULTS else emptySet()
        update().putString(originKey, origin.name).remove(launchKey)
            .putStringSet(key, grants.mapTo(mutableSetOf()) { it.name }).apply()
    }
    // Separate from device grants: switching workspace must not carry command consent along.
    private val projectKey = "project:$key"
    fun projectEnabled(workspace: WorkspaceEntity): Boolean =
        store.getString(projectKey, null) == workspace.projectIdentity()

    fun authorizeProject(workspace: WorkspaceEntity) {
        update().putString(projectKey, workspace.projectIdentity()).apply()
    }
    fun revokeProject() = update().remove(projectKey).apply()
    internal suspend fun revoke() = reset(AgentOrigin.RETIRED)
    private suspend fun reset(origin: AgentOrigin) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        folder.revoke()
        synchronized(writeLock) {
            check(update().remove(projectKey).remove(launchKey).putStringSet(key, emptySet())
                .putString(originKey, origin.name).putString(ownerKey, Uuid.random().toString())
                .commit()) { "agent_grant_reset_failed" }
        }
    }

    companion object {
        private val writeLock = Any()
        val PERSONAL_DEFAULTS = setOf(DeviceGrant.AWARENESS, DeviceGrant.INFO)

        internal suspend fun resetForRestore(context: Context, incoming: Set<Uuid>) {
            // Restoring replaces the entire assistant list, including roles absent from the backup.
            val known = context.getSharedPreferences("agent_device_policy", Context.MODE_PRIVATE).all.keys
                .mapNotNull { key -> Uuid.parseOrNull(key.substringAfter(':').substringBefore(':')) }
            for (id in incoming + known) AgentDevicePolicy(context, id).reset(
                if (id in incoming) AgentOrigin.RESTORED else AgentOrigin.RETIRED
            )
        }
    }
}

/** Bind a single launcher package to its installed instance. Updates require a new explicit choice. */
internal fun Context.launchIdentity(target: String): String? {
    if (!target.matches(Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+""")) || target.length > 255) return null
    return runCatching {
        @Suppress("DEPRECATION")
        val info = packageManager.getPackageInfo(target, 0)
        val component = packageManager.getLaunchIntentForPackage(target)?.component ?: return null
        if (component.packageName != target || AppOperationBlocklistRepository(this).isBlocked(target)) return null
        "$target:${info.firstInstallTime}:${info.lastUpdateTime}:${component.className}"
    }.getOrNull()
}

internal val protectedBridges = setOf("root", "shizuku", "accessibility")

internal fun Set<DeviceGrant>.allowsBridge(name: String) = when (name) {
    "root" -> DeviceGrant.ROOT in this
    "shizuku" -> DeviceGrant.SHIZUKU in this
    "accessibility" -> DeviceGrant.ACCESSIBILITY in this
    else -> true
}

internal fun CardManifest.needsDeviceReview() = isCommand || privilege == "elevated" ||
    requiredBridges.any { it in protectedBridges || it == "system" || it == "tool" }

/** A flow's continue_on_error never overrides consent, cancellation, or an uncertain timeout. */
internal fun EngineResult.flowFailure(): EngineResult.Err? = when (this) {
    is EngineResult.Err -> this
    is EngineResult.Ok -> when {
        value["ui_pending"] != null -> EngineResult.Err("UI_CONTEXT_EXPIRED", "Interaction expired")
        value["ok"] == false || value["error"]?.toString()?.isNotBlank() == true ->
            EngineResult.Err(value["code"] as? String ?: "CARD_FAILED", value["error"]?.toString().orEmpty())
        else -> null
    }
}

internal fun mustStopFlow(code: String) = mustStopCardTask(code) || code in setOf(
    "USE_DIRECT_TOOL_FOR_APPROVAL", "EXTENSION_NOT_ENABLED", "CARD_CALL_CAPABILITIES",
    "CARD_CALL_NOT_DECLARED", "CARD_CALL_NOT_EXPORTED", "WORKSPACE_REQUIRED", "ROOT_CHECK_REQUIRED",
)

internal fun mustStopCardTask(code: String): Boolean {
    return code.endsWith("_DENIED") || code.endsWith("_TIMEOUT") || code.endsWith("_CANCELLED") ||
        code.endsWith("_DISABLED") || code in setOf(
            "UI_CONTEXT_EXPIRED", "CARD_QUOTA", "FLOW_STEP", "TIMEOUT", "CANCELLED",
            "PERMISSION_REVOKED", "PERMISSION_REQUIRED", "APPROVAL_EXPIRED",
            "ACCESSIBILITY_DISCONNECTED", "SHIZUKU_UNAVAILABLE", "BACKEND_UNAVAILABLE")
}

/** Scope captured by the host, never from card arguments. Never switch backend after selection. */
internal class DeviceCardScope(
    private val grants: () -> Set<DeviceGrant>,
    private val ready: (String) -> Boolean,
    private val deniedByPolicy: (ApprovalCategory) -> Boolean = ::denied,
) {
    private val initial = grants()
    private fun bridgeIssue(name: String): String? {
        if (name !in protectedBridges) return null
        val category = if (name == "accessibility") ApprovalCategory.UI_ACTION else ApprovalCategory.SHELL_ROOT
        return when {
            !initial.allowsBridge(name) -> "CAPABILITY_DISABLED"
            !grants().allowsBridge(name) -> "PERMISSION_REVOKED"
            deniedByPolicy(category) -> "POLICY_DENIED"
            ready(name) -> null
            name == "root" -> "ROOT_CHECK_REQUIRED"
            name == "accessibility" -> "ACCESSIBILITY_DISCONNECTED"
            else -> "SHIZUKU_UNAVAILABLE"
        }
    }
    fun allowed(name: String) = bridgeIssue(name) == null
    val backend = listOf("shizuku", "root").firstOrNull(::allowed)
    fun has(grant: DeviceGrant) = grant in initial && grant in grants()
    fun hostActions(session: Boolean): Set<String> = buildSet {
        if (has(DeviceGrant.INFO)) add("screen_state")
        if (deniedByPolicy(ApprovalCategory.UI_ACTION)) return@buildSet
        if (session && has(DeviceGrant.ACCESSIBILITY)) {
            add("overlay_show")
            add("overlay_hide")
        }
        if (backend?.let(::allowed) == true) {
            add("unlock")
            if (has(DeviceGrant.APPS) && !deniedByPolicy(ApprovalCategory.APP_MANAGE) && allowed("accessibility")) {
                add("background_start")
                add("background_stop")
                add("background_status")
            }
        }
    }
    fun issue(manifest: CardManifest): String? {
        manifest.requiredBridges.firstNotNullOfOrNull(::bridgeIssue)?.let { return it }
        if (!manifest.isCommand && manifest.privilege != "elevated") return null
        if (backend != null) return bridgeIssue(backend)
        return when {
            !initial.allowsBridge("shizuku") && !initial.allowsBridge("root") -> "CAPABILITY_DISABLED"
            deniedByPolicy(ApprovalCategory.SHELL_ROOT) -> "POLICY_DENIED"
            else -> "BACKEND_UNAVAILABLE"
        }
    }
    fun accepts(manifest: CardManifest) = issue(manifest) == null

    fun methodAllowed(key: String): Boolean = when (key) {
        "system.launchApp", "system.openUrl", "system.share" ->
            has(DeviceGrant.APPS) && !deniedByPolicy(ApprovalCategory.APP_MANAGE)
        "system.screenState", "system.battery", "system.storage", "system.connectivity" -> has(DeviceGrant.INFO)
        "host.health", "host.capabilities" -> has(DeviceGrant.AWARENESS)
        "tool.wakeScreen" -> allowed("accessibility")
        else -> allowed(key.substringBefore('.'))
    }

    private fun commandBackend(manifest: CardManifest) =
        manifest.requiredBridges.singleOrNull { it == "root" || it == "shizuku" } ?: backend

    /** Catalogue snapshots can differ when chat resumes. Bind exactly what this snapshot will run. */
    fun cardTarget(card: LoadedCard): String {
        val manifest = card.manifest
        val selected = when {
            manifest.isCommand -> commandBackend(manifest)
            manifest.privilege == "elevated" -> backend
            else -> null
        }
        return Json.encodeToString(listOf(
            Json.encodeToString(manifest), card.engineKind.name, selected,
            card.scriptText.encodeToByteArray().agentDigest(), card.wasmBytes?.agentDigest(),
            card.wasmManifestJson?.encodeToByteArray()?.agentDigest(),
            card.bridgeSubset?.let { Json.encodeToString(it.sorted()) }, card.widgetExecution.toString(),
        )).encodeToByteArray().agentDigest()
    }

    fun command(manifest: CardManifest): CommandRunner? {
        if (!manifest.isCommand) return null
        val selected = commandBackend(manifest)
        return CommandRunner { input ->
            check(selected != null && allowed(selected)) { "CAPABILITY_DISABLED" }
            if (selected == "shizuku") ShizukuBridgeImpl().runCommand(input)
            else RootBridgeImpl { allowed("root") }.shell(input)
        }
    }
}
