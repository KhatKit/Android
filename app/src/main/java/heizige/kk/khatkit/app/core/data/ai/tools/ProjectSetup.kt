package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import kotlinx.serialization.json.buildJsonObject

internal const val REQUEST_PROJECT_SETUP = "request_project_setup"
private const val SETUP_REQUIRED = """{"status":"workspace_setup_required","executed":false}"""

/** A local pause marker. It cannot choose a project, install Linux, run a command or set a grant. */
internal fun projectSetupTool() = Tool(
    name = REQUEST_PROJECT_SETUP,
    description = "Pause for the user to bind or repair a Linux workspace. Call alone, only for requested " +
        "project work that requires unavailable workspace tools. Never use for device files, simple " +
        "calculations, Android root or questions about status. Do not retry after refusal.",
    parameters = { InputSchema.Obj(buildJsonObject {}, emptyList()) },
    execute = { listOf(UIMessagePart.Text(SETUP_REQUIRED)) },
)

internal fun UIMessagePart.Tool.requestsProjectSetup(): Boolean =
    toolName == REQUEST_PROJECT_SETUP &&
        (output.singleOrNull() as? UIMessagePart.Text)?.text == SETUP_REQUIRED
