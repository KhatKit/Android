package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeHolder
import kotlinx.serialization.json.JsonObject

/** Fixed public topics only. Queries never reach a card store, command runner, or network. */
internal enum class DiscoveryTopic(val tool: String) {
    LUA("run_script"), JS("run_script"), NAVIGATION("device_action"), ROOT_CHECK("verify_root_access"),
    FOLDER("device_file_write"), APPS("device_apps");

    companion object {
        private val rootWord = Regex("(?<![a-z])root(?![a-z])")
        private val luaWord = Regex("(?<![a-z])lua(?![a-z])")
        fun from(query: String): DiscoveryTopic? = when {
            query.startsWith("local__") || query.startsWith("khatkit__") || query.startsWith("mcp__") -> null
            "超级用户" in query || rootWord.containsMatchIn(query) -> ROOT_CHECK
            luaWord.containsMatchIn(query) && "javascript" !in query -> LUA
            "javascript" in query && "lua" !in query || query == "js" -> JS
            "返回桌面" in query || "无障碍" in query || "操作手机" in query -> NAVIGATION
            query == "device_apps" || "启动应用" in query || "打开应用" in query -> APPS
            else -> null
        }
    }
}

/** Read only the requested local state, after the corresponding assistant permission. */
internal fun AgentEnvironment.discoveryIssue(topic: DiscoveryTopic): JsonObject? {
    if (!active()) return deviceError("CAPABILITY_DISABLED")
    val enabled = grants()
    val disabled = "CAPABILITY_DISABLED"
    return when (topic) {
        DiscoveryTopic.LUA -> when {
            !BuildConfig.KHATKIT_AGENT_SCRIPTS || DeviceGrant.LUA !in enabled ->
                deviceError(disabled, "当前助手未开启 Lua 即时脚本。请用户通过 /capabilities 检查。")
            else -> luaDiscoveryIssue(lua.status())
        }
        DiscoveryTopic.JS -> if (!javascript) deviceError(disabled, "当前助手未开启 JavaScript。请用户通过 /capabilities 检查。") else null
        DiscoveryTopic.NAVIGATION -> when {
            DeviceGrant.ACCESSIBILITY !in enabled -> deviceError(disabled, "当前助手未获无障碍操作权限。请用户通过 /capabilities 检查。")
            denied(ApprovalCategory.UI_ACTION) -> deviceError("POLICY_DENIED")
            AccessibilityBridgeHolder.current() == null -> deviceError("ACCESSIBILITY_DISCONNECTED")
            else -> null
        }
        DiscoveryTopic.ROOT_CHECK -> when {
            DeviceGrant.AWARENESS !in enabled -> deviceError(disabled, "当前助手未开启环境感知，无法复查 Root。")
            !BuildConfig.KHATKIT_AGENT_DEVICE -> deviceError("FEATURE_UNAVAILABLE")
            !provider.enableRoot -> deviceError("ROOT_APP_DISABLED")
            denied(ApprovalCategory.SHELL_ROOT) -> deviceError("POLICY_DENIED")
            else -> null
        }
        DiscoveryTopic.APPS -> when {
            DeviceGrant.APPS !in enabled -> deviceError(disabled)
            denied(ApprovalCategory.APP_MANAGE) -> deviceError("POLICY_DENIED")
            else -> null
        }
        DiscoveryTopic.FOLDER -> when {
            !BuildConfig.KHATKIT_AGENT_DEVICE -> deviceError("FEATURE_UNAVAILABLE")
            hasFolderSelection() -> deviceError("FOLDER_REVOKED")
            else -> deviceError("FOLDER_REQUIRED")
        }
    }
}

internal fun luaDiscoveryIssue(status: String) = when (status) {
    "ready", "cached_verified", "cached_unverified" -> null
    "not_installed" -> deviceError("LUA_NOT_INSTALLED", "Lua 已启用但运行库未安装。首次执行需要用户同意下载，搜索不会下载。")
    "abi_unsupported", "api_mismatch" -> deviceError("RUNTIME_INCOMPATIBLE")
    else -> deviceError("RUNTIME_MISSING", "Lua 运行库缓存不可用，请先检查运行时状态。")
}
