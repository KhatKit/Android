package heizige.kk.khatkit.app.feature.orca.data

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.model.MessageNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal class CliCapabilities(private val descriptor: CliDescriptor) {
    operator fun contains(name: String) = descriptor.abiVersion == 2 && name in descriptor.capabilities
}

internal fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

internal data class CliFileDiff(val path: String, val diff: String, val kind: String?) {
    private val lines get() = diff.lineSequence().filter { it.isNotEmpty() }
    private val raw get() = !diff.startsWith("@@") && !diff.startsWith("diff ") && !diff.startsWith("--- ")
    val added get() = if (raw && kind == "add") diff.lines().size - (if (diff.endsWith('\n')) 1 else 0)
        else lines.count { it.startsWith('+') && !it.startsWith("+++ ") }
    val removed get() = if (raw && kind == "delete") diff.lines().size - (if (diff.endsWith('\n')) 1 else 0)
        else lines.count { it.startsWith('-') && !it.startsWith("--- ") }
}

@Serializable
internal data class CliSessionEvent(
    val id: String, val kind: String, val detail: JsonObject, val startedAt: Long,
    val finishedAt: Long? = null, val progress: String = "",
) {
    val elapsed get() = detail.string("durationMs")?.toLongOrNull() ?: finishedAt?.let { (it - startedAt).coerceAtLeast(0) }
    val files get() = (detail["changes"] as? JsonArray).orEmpty().mapNotNull {
        val change = it as? JsonObject ?: return@mapNotNull null
        CliFileDiff(change.string("path") ?: return@mapNotNull null, change.string("diff") ?: return@mapNotNull null,
            (change["kind"] as? JsonObject)?.string("type") ?: change.string("kind"))
    }
}

/** Stored as display data on the requesting message. Never deserialize grants or writable RPC frames. */
@Serializable
internal data class CliTimeline(
    val events: List<CliSessionEvent> = emptyList(),
    val plan: List<JsonObject> = emptyList(),
    val status: String? = null,
    val failure: String? = null,
) {
    fun reduce(frame: JsonObject, now: Long): CliTimeline {
        (frame["event"] as? JsonObject)?.let { event ->
            val id = event.string("id") ?: return this
            val old = events.find { it.id == id }
            if (old?.finishedAt != null) return this
            val detail = event["detail"] as? JsonObject ?: return this
            val next = CliSessionEvent(id, old?.kind ?: event.string("kind") ?: return this,
                JsonObject(old?.detail.orEmpty() + detail), old?.startedAt ?: now,
                if (event.string("finished") == "true") now else null, old?.progress.orEmpty())
            return copy(events = if (old == null) events + next else events.map { if (it == old) next else it })
        }
        (frame["progress"] as? JsonObject)?.let { progress ->
            val text = progress.string("text") ?: return this
            return copy(events = events.map {
                if (it.id == progress.string("id") && it.finishedAt == null)
                    it.copy(progress = it.progress + text) else it
            })
        }
        (frame["plan"] as? JsonArray)?.let { return copy(plan = it.filterIsInstance<JsonObject>()) }
        return if ("status" in frame) copy(status = frame.string("status"), failure = frame.string("failure")) else this
    }
}

private const val TIMELINE = "khatkit.cli.timeline"
internal fun MessageNode.timeline(): CliTimeline? =
    currentMessage.parts.firstOrNull()?.metadata?.get(TIMELINE)?.let { Json.decodeFromJsonElement<CliTimeline>(it) }

internal fun MessageNode.withTimeline(timeline: CliTimeline): MessageNode {
    val message = currentMessage
    val text = message.parts.firstOrNull() as? UIMessagePart.Text ?: UIMessagePart.Text("")
    val updated = text.copy(metadata = JsonObject(text.metadata.orEmpty() + (TIMELINE to Json.encodeToJsonElement(timeline))))
    val rest = if (message.parts.firstOrNull() is UIMessagePart.Text) message.parts.drop(1) else message.parts
    return copy(messages = listOf(message.copy(parts = listOf(updated) + rest)), selectIndex = 0)
}
