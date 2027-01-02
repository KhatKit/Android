package heizige.kk.khatkit.app.core.data.ai.tools

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

internal val scriptActions = setOf("back", "home", "recents", "notifications")

internal fun JsonObject.scriptAction(): String? {
    val field = get("device_action") ?: return null
    require(field is JsonPrimitive && field.isString && field.content in scriptActions)
    return field.content
}

internal fun JsonObjectBuilder.putScriptAction() = putJsonObject("device_action") {
    put("type", "string")
    put("enum", JsonArray(scriptActions.map(::JsonPrimitive)))
    put("description", "Optional single navigation after approval. Return exactly {device_action: <same action>}. " +
        "WASM must also declare it in manifest and expected. Omit for computation.")
}

/** Created only after consumption of the chat review. Guest values cannot create or reuse it. */
internal class ScriptActionApproval(private val tool: String, private val input: JsonObject) :
    AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<ScriptActionApproval>
    private val consumed = AtomicBoolean()
    fun consume(name: String, args: JsonObject) =
        name == tool && args == input && consumed.compareAndSet(false, true)
}

/** Guest code never receives the accessibility bridge. Dispatch only after the engine has stopped. */
internal class ScriptNavigation(
    private val issue: () -> String?,
    private val perform: (String) -> Boolean,
) {
    suspend fun dispatch(tool: String, args: JsonObject, output: JsonObject): JsonObject {
        val requested = requireNotNull(args.scriptAction())
        val expected = buildJsonObject { put("device_action", requested) }
        val context = currentCoroutineContext()
        context.ensureActive()
        if (context[ScriptActionApproval]?.consume(tool, args) != true) return deviceError("APPROVAL_EXPIRED")
        if (output != expected) return deviceError("DEVICE_ACTION_MISMATCH")
        issue()?.let { return deviceError(it) }
        if (!perform(requested)) return deviceError("DEVICE_ACTION_REJECTED")
        return buildJsonObject {
            put("ok", true)
            put("device_action", requested)
            put("accepted", true)
            put("backend", "accessibility")
            put("status", "accepted_not_verified")
        }
    }
}
