package heizige.kk.khatkit.ai.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart

data class ToolReview(val input: JsonElement, val requiresApproval: Boolean)

@Serializable
data class Tool(
    val name: String,
    val description: String,
    val parameters: () -> InputSchema? = { null },
    val systemPrompt: (model: Model, messages: List<UIMessage>) -> String = { _, _ -> "" },
    val needsApproval: (JsonElement) -> Boolean = { false },
    /** Only explicitly read-only tools may share an execution batch. */
    val parallelSafe: Boolean = false,
    /** Bind state-dependent approval to the exact input persisted before execution. */
    @Transient val prepareReview: (suspend (JsonElement) -> ToolReview)? = null,
    /** Host-only execution identity. Never part of the model schema or guest arguments. */
    @Transient val approvalTarget: ((JsonElement) -> String)? = null,
    val execute: suspend (JsonElement) -> List<UIMessagePart>
)

@Serializable
sealed class InputSchema {
    @Serializable
    @SerialName("object")
    data class Obj(
        val properties: JsonObject,
        val required: List<String>? = null,
    ) : InputSchema()
}
