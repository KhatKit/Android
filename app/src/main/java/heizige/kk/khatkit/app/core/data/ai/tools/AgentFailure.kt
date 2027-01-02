package heizige.kk.khatkit.app.core.data.ai.tools

import kotlinx.serialization.json.*

internal enum class AgentSetup(val wire: String) {
    CAPABILITIES("open_assistant_capabilities"), FOLDER("select_folder"), WORKSPACE("configure_workspace"),
    PERMISSIONS("open_permissions"), MODEL("select_model"),
}

/** Only host-defined recovery hints. These values never execute a command or navigate on their own. */
internal fun agentSetup(code: String?): AgentSetup? = when (code) {
    "CAPABILITY_DISABLED", "RUNTIME_MISSING", "LUA_NOT_INSTALLED", "RUNTIME_INCOMPATIBLE" -> AgentSetup.CAPABILITIES
    "ACCESSIBILITY_DISCONNECTED", "PERMISSION_REQUIRED", "ROOT_CHECK_REQUIRED", "ROOT_APP_DISABLED",
    "SHIZUKU_UNAVAILABLE", "BACKEND_UNAVAILABLE", "SHARED_STORAGE_UNAVAILABLE" -> AgentSetup.PERMISSIONS
    "FOLDER_REQUIRED", "FOLDER_REVOKED" -> AgentSetup.FOLDER
    "WORKSPACE_REQUIRED", "TOOLCHAIN_MISSING" -> AgentSetup.WORKSPACE
    "MODEL_TOOL_UNSUPPORTED" -> AgentSetup.MODEL
    else -> null
}

internal fun deviceError(code: String, detail: String? = null): JsonObject {
    val action = agentSetup(code)?.wire
    val message = when (code) {
        "CAPABILITY_DISABLED" -> "当前助手未开放此能力。请用户通过 /capabilities 检查设置。"
        "FOLDER_REQUIRED" -> "请用户通过 /folder 选择授权目录。"
        "FOLDER_REVOKED" -> "原目录授权已不可用。请用户通过 /folder 重新选择目录。"
        "ROOT_APP_DISABLED" -> "KhatKit 的 Root 开关已关闭，无法复查。请用户检查应用权限设置。这不代表系统已拒绝 Root。"
        "FEATURE_UNAVAILABLE" -> "当前版本未开放这项能力。"
        "CARD_NOT_INSTALLED" -> "卡片尚未安装。搜索不会触发安装。"
        "APP_TARGET_CHANGED" -> "无法确认应用安装身份或启动入口已改变，未启动。请先核对目标。"
        "SHIZUKU_UNAVAILABLE" -> "Shizuku 服务或授权不可用。请用户检查服务与授权状态。"
        "BACKEND_UNAVAILABLE" -> "缺少可用的已授权设备后端。请先核对设备权限状态。"
        "RUNTIME_INCOMPATIBLE" -> "运行库与当前设备或应用版本不兼容。"
        "WORKSPACE_REQUIRED" -> "缺少可用工作区。请用户通过 /workspace 配置。"
        "TOOLCHAIN_MISSING" -> "工作区缺少 MoonBit 编译器。请打开工作区详情，在 MoonBit 区域手动选择编译器和标准库安装包。"
        "RUNTIME_MISSING", "LUA_NOT_INSTALLED" -> "缺少所需运行库，先检查运行环境。"
        "PERMISSION_REQUIRED" -> "需要用户在系统设置中检查应用权限。"
        "ACCESSIBILITY_DISCONNECTED" -> "无障碍服务未连接。请检查系统设置。"
        "PERMISSION_REVOKED", "USER_DENIED", "POLICY_DENIED" -> "操作已停止。不要重复请求或换用其他后端。"
        "ROOT_CHECK_REQUIRED" -> "Root 状态未确认；仅在用户同意后复查。"
        "EXECUTION_TIMEOUT" -> "执行超时。先核实已产生的影响，不要自动重试。"
        "APPROVAL_EXPIRED" -> "本次批准已失效，操作未开始。请用户核对当前任务后重新发起请求。"
        "VALIDATION_FAILED" -> "快照、源码或 ABI 校验失败，请核对最新构建。"
        "DEVICE_INPUT_MISMATCH" -> "本次确认的设备输入与 WASM 清单不一致，未读取设备信息。请先核对 wasm_validate 的字段列表。"
        "VERIFIED_TRIAL_REQUIRED" -> "未找到可保存的试运行记录。请核对名称、版本和用途，并先完成获批的纯计算脚本或通过断言的 WASM 试运行。"
        "TRIAL_OR_VERSION_CHANGED" -> "试运行记录、授权或工具版本已变化，未保存。请核对当前版本后重新审阅。"
        "ASSERTION_FAILED" -> "实际结果与预期不一致，功能未验证通过。"
        "COMPILE_FAILED" -> "工作区命令失败，请检查退出码和诊断记录。"
        "MODEL_TOOL_UNSUPPORTED" -> "当前模型不支持工具，请选择支持工具调用的模型。"
        "TEST_COUNT_UNCONFIRMED" -> "未确认有通过的测试用例，请核对完整日志。"
        else -> code
    }
    return buildJsonObject {
        put("ok", false)
        put("error", code) // old clients
        put("code", code)
        put("message", detail?.take(2048) ?: message)
        put("recoverable", action != null || code in setOf("INVALID_ARGUMENT", "COMPILE_FAILED",
            "VALIDATION_FAILED", "ASSERTION_FAILED", "TEST_COUNT_UNCONFIRMED", "MODEL_TOOL_UNSUPPORTED"))
        put("retry", false)
        if (action != null) put("next_action", action)
    }
}

/** Preserve command receipts and diagnostics. Do not interpret arbitrary user script JSON as host instructions. */
internal fun JsonObject.withAgentFailure(): JsonObject {
    val error = (get("error") as? JsonPrimitive)?.contentOrNull ?: return this
    return JsonObject(this + deviceError(error, (get("message") as? JsonPrimitive)?.contentOrNull))
}
