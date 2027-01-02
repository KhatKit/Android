package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_LIST
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_READ
import heizige.kk.khatkit.app.core.data.ai.tools.DiscoveryTopic
import heizige.kk.khatkit.app.core.data.ai.tools.REQUEST_PROJECT_SETUP
import heizige.kk.khatkit.app.core.data.ai.tools.isProjectTool
import heizige.kk.khatkit.app.core.data.ai.tools.deviceError
import heizige.kk.khatkit.app.core.data.ai.tools.moonBitToolNames
import heizige.kk.khatkit.app.core.data.ai.tools.mustStopCardTask
import kotlinx.serialization.json.*

internal fun String.isAgentOperation() = startsWith("device_") || startsWith("local__") || startsWith("khatkit__") ||
    this == "save_as_tool" || this == "manage_local_tool" || this == "run_script" ||
    this == "verify_root_access" || this in moonBitToolNames

private fun UIMessagePart.Tool.deviceOrCardFailure(): String? {
    // Only the navigation path replaces guest output with a host receipt.
    if (!toolName.startsWith("device_") && !toolName.startsWith("khatkit__")) {
        if (toolName != "run_script" && toolName != "wasm_run") return null
        val args = runCatching { inputAsJson().jsonObject }.getOrNull() ?: return null
        if ("device_action" !in args) return null
    }
    val text = output.filterIsInstance<UIMessagePart.Text>().singleOrNull()?.text ?: return null
    if (text.length > 256 * 1024) return null
    val error = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
    if (error["ok"] != JsonPrimitive(false)) return null
    return (error["code"] as? JsonPrimitive)?.content
}

/** Nested denials must close later calls even when the next tool has a different name. */
internal fun UIMessagePart.Tool.stopsAgentBatch(): Boolean {
    val code = deviceOrCardFailure() ?: return false
    if (toolName == "device_file_batch" || code in setOf("RESTORE_REQUIRED", "COPIED_SOURCE_RETAINED")) return true
    return if (toolName.startsWith("khatkit__")) mustStopCardTask(code)
    else code in setOf("USER_DENIED", "POLICY_DENIED", "APPROVAL_EXPIRED", "EXECUTION_TIMEOUT",
        "PERMISSION_REVOKED", "ACCESSIBILITY_DISCONNECTED", "DEVICE_ACTION_REJECTED", "DEVICE_ACTION_MISMATCH")
}

internal fun UIMessagePart.Tool.needsCatalogueRefresh(): Boolean {
    if (toolName in setOf("verify_root_access", "device_capabilities", "runtime_status", "khatkit__install_card",
            "save_as_tool", "manage_local_tool")) return true
    return deviceOrCardFailure() in
        setOf("PERMISSION_REVOKED", "PERMISSION_REQUIRED", "CAPABILITY_DISABLED", "POLICY_DENIED", "FOLDER_REVOKED", "FOLDER_REQUIRED",
            "ACCESSIBILITY_DISCONNECTED", "ROOT_CHECK_REQUIRED", "SHIZUKU_UNAVAILABLE", "BACKEND_UNAVAILABLE")
}

internal object AgentToolPolicy {
    private val equivalents = mapOf(
        "vibe_file_read" to "workspace_read_file", "vibe_file_list" to "workspace_list_files",
        "vibe_code_search" to "workspace_search", "vibe_file_replace" to "workspace_edit_file",
        "vibe_file_write" to "workspace_write_file",
    )

    fun available(tool: Tool, names: Set<String>): Boolean =
        !tool.name.startsWith("khatkit__") || equivalents[tool.name.removePrefix("khatkit__")] !in names

    fun parallel(tool: Tool?, call: UIMessagePart.Tool): Boolean =
        tool?.parallelSafe == true && tool.prepareReview == null && call.approvalState is ToolApprovalState.Auto
}

/** Per generation. The host's complete, permission-filtered catalogue never goes on the wire. */
internal class AgentToolRegistry(
    tools: List<Tool>,
    private val personal: Boolean = false,
    private val issue: (DiscoveryTopic) -> JsonObject? = { null },
) {
    private val core = setOf(
        "tool_search", "read_tool_result", "agent_update_plan", "coding_update_plan", "coding_task_status",
        "workspace_read_file", "workspace_list_files", "workspace_search", "workspace_edit_file", "workspace_write_file",
        DEVICE_FILE_LIST, DEVICE_FILE_READ,
        "device_capabilities", "device_info", "runtime_status", "eval_javascript", "workspace_shell", REQUEST_PROJECT_SETUP,
        "workspace_start_command", "workspace_read_command", "workspace_list_commands", "workspace_stop_command",
        "khatkit__vibe_apply_patch",
        "khatkit__search_cloud_cards", "memory_search", "web_search", "ask_user", "draft_file",
    )
    private val loaded = linkedSetOf<String>()
    private val search = Tool(
        name = "tool_search",
        description = "Your initial tool list is partial. Search enabled tools by exact name, purpose or keywords before reporting a capability missing. Matching schemas become available next step. Search cloud cards separately with khatkit__search_cloud_cards if enabled.",
        parameters = { InputSchema.Obj(buildJsonObject { putJsonObject("query") { put("type", "string") } }, listOf("query")) },
        execute = { input ->
            val key = input.jsonObject.getValue("query").jsonPrimitive.content.trim().lowercase().take(256)
            val terms = key.split(Regex("""[\s_]+""")).filter { it.isNotEmpty() }.take(8)
            val topic = if (personal) DiscoveryTopic.from(key) else null
            val unavailable = topic?.let(issue)
            val needsInstall = unavailable?.get("code") == JsonPrimitive("LUA_NOT_INSTALLED")
            val matches = catalogue.values.mapNotNull { tool ->
                val name = tool.name.lowercase()
                if (unavailable != null && !needsInstall && name == topic?.tool) return@mapNotNull null
                val score = when {
                    key.isEmpty() -> 0
                    name == key || name == "khatkit__$key" -> 100
                    name == topic?.tool -> 65
                    aliases[name]?.any { it in key } == true -> 60
                    key in name -> 50
                    key in tool.description.lowercase() -> 40
                    key in schemaKeywords.getValue(tool.name) -> 15
                    else -> terms.count { it in name || tool.description.contains(it, true) }
                }
                if (score > 0) tool to score else null
            }.sortedByDescending { it.second }.take(8).map { it.first }
            val hint = unavailable ?: if (personal && matches.none { it.name == key }) configurationHint(key) else null
            val returned = matches.take(if (hint == null) 8 else 7)
            returned.reversed().forEach { loaded.remove(it.name); loaded.add(it.name) }
            listOf(UIMessagePart.Text(buildJsonArray {
                returned.forEach { tool -> addJsonObject {
                    put("name", tool.name)
                    put("description", tool.description.take(240))
                    put("status", if (needsInstall && tool.name == topic?.tool) "installation_requires_approval" else "enabled")
                } }
                if (hint != null) add(hint)
            }.toString()))
        },
    )
    private val aliases = mapOf(
        "device_capabilities" to listOf("权限", "授权", "root", "shizuku", "无障碍"),
        "verify_root_access" to listOf("root", "超级用户"),
        "device_info" to listOf("电量", "网络", "存储", "手机信息"),
        "device_apps" to listOf("应用", "软件", "启动"),
        "device_action" to listOf("操作手机", "返回桌面", "无障碍"),
        "runtime_status" to listOf("环境", "运行时", "编译", "终端"),
        "moonbit_status" to listOf("moonbit", "编译器"),
        "moonbit_project_create" to listOf("moonbit", "新建卡片工程"),
        "moonbit_check" to listOf("moonbit", "类型检查"),
        "moonbit_test" to listOf("moonbit", "卡片测试"),
        "moonbit_build" to listOf("moonbit", "编译卡片"),
        "wasm_validate" to listOf("moonbit", "wasm", "校验卡片"),
        "wasm_run" to listOf("moonbit", "wasm", "试运行卡片"),
        "run_script" to listOf("运行代码", "脚本", "lua", "javascript"),
        "save_as_tool" to listOf("保存成工具", "保存为工具", "保存脚本", "保存卡片"),
        "manage_local_tool" to listOf("卸载工具", "回退工具", "本地工具", "撤销工具"),
        "eval_javascript" to listOf("计算", "统计", "数据处理", "处理数据"),
        "workspace_shell" to listOf("命令", "终端"),
        REQUEST_PROJECT_SETUP to listOf("绑定工作区", "启用终端", "设置工作区"),
        "workspace_write_file" to listOf("新建文件", "写入文件"),
        "workspace_start_command" to listOf("构建", "跑测试", "长命令"),
        "workspace_read_command" to listOf("命令结果", "构建日志"),
        "workspace_stop_command" to listOf("停止命令", "取消构建"),
        DEVICE_FILE_LIST to listOf("文件夹", "目录"),
        DEVICE_FILE_READ to listOf("读取文件", "文件内容"),
        "device_file_list" to listOf("当前目录", "当前路径", "本次路径", "列出文件", "目录下", "有哪些文件", "有什么文件", "已选目录"),
        "device_file_read" to listOf("读取文件", "打开文件", "读取手机文件"),
        "device_file_search" to listOf("搜索文件", "查找文件", "整理文件"),
        "device_file_write" to listOf("写入文件", "新建文件", "覆盖文件"),
        "device_file_move" to listOf("整理文件", "复制文件", "移动文件", "重命名"),
        "device_file_delete" to listOf("删除文件", "回收文件"),
        "device_file_restore" to listOf("恢复文件", "撤销覆盖", "还原文件", "恢复备份"),
        "device_file_batch" to listOf("批量修改", "批量整理", "批量移动", "批量删除"),
    )
    private val catalogue: Map<String, Tool> = tools.mapTo(hashSetOf()) { it.name }.let { names ->
        tools.filter { AgentToolPolicy.available(it, names) && it.name != search.name }
            .distinctBy { it.name }.associateBy { it.name }
    }
    val all = if (catalogue.isEmpty()) emptyList() else listOf(search) + catalogue.values
    private val schemaKeywords by lazy {
        catalogue.mapValues { (_, tool) ->
            val properties = runCatching { (tool.parameters() as? InputSchema.Obj)?.properties }.getOrNull().orEmpty()
            properties.flatMap { (key, value) ->
                listOfNotNull(key.lowercase(), ((value as? JsonObject)?.get("type") as? JsonPrimitive)?.content)
            }.toSet()
        }
    }

    /** Static, public capability names only. Never enumerate disabled cards or private external tools. */
    private fun configurationHint(query: String): JsonObject? {
        fun missing(name: String) = name !in catalogue &&
            (query == name || aliases[name].orEmpty().any { it in query })
        return when {
            REQUEST_PROJECT_SETUP in catalogue && (missing("workspace_shell") || moonBitToolNames.keys.any(::missing)) ->
                deviceError("WORKSPACE_REQUIRED")
            listOf("device_file_write", "device_file_move", "device_file_search", "device_file_delete", "device_file_restore", "device_file_batch").any(::missing) ->
                issue(DiscoveryTopic.FOLDER) ?: deviceError("FOLDER_REQUIRED")
            listOf("device_capabilities", "device_info", "device_apps", "run_script", "device_action",
                "eval_javascript").any(::missing) -> deviceError("CAPABILITY_DISABLED")
            else -> null
        }
    }

    fun needsProject(calls: List<UIMessagePart.Tool>): Boolean = calls.any {
        if (it.isExecuted || it.toolName !in catalogue || !it.toolName.isProjectTool()) return@any false
        // The same read tool also opens chat attachments and skill instructions outside the project.
        if (it.toolName != "workspace_read_file") return@any true
        val path = runCatching { it.inputAsJson().jsonObject["path"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        path == null || ".." in path.split('/') ||
            !(path.startsWith("/upload/") || path.startsWith("/skills/") || path.startsWith("/builtin_skills/"))
    }

    fun rebind(tools: List<Tool>): AgentToolRegistry = AgentToolRegistry(tools, personal, issue).also { next ->
        next.loaded.addAll(loaded.filter { it in next.catalogue })
    }

    fun visibleFor(model: Model) = if (ModelAbility.TOOL in model.abilities) visible() else emptyList()

    fun visible(): List<Tool> = all.filter {
        it.name in core && !(it.name == "agent_update_plan" && "coding_update_plan" in catalogue)
    } +
        loaded.toList().asReversed().filterNot { it in core }.take(12).mapNotNull(catalogue::get)
}
