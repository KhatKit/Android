package heizige.kk.khatkit.app.feature.agents

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.uuid.Uuid

internal enum class Collaboration { Parallel, Serial, Debate }

/** Only finished answers cross participant boundaries. An interrupted chain never sends a partial answer. */
internal suspend fun runAgentPlan(
    mode: Collaboration,
    participants: List<Uuid>,
    task: String,
    handoff: String,
    review: String,
    submit: suspend (Uuid, String) -> String?,
) = coroutineScope {
    require(participants.isNotEmpty() && participants.distinct().size == participants.size && task.isNotBlank())
    require(mode != Collaboration.Debate || participants.size > 1)
    if (mode == Collaboration.Serial) {
        var prompt = task
        for (id in participants) {
            val answer = submit(id, prompt)?.takeIf(String::isNotBlank) ?: break
            prompt = "$task\n\n$handoff\n$answer"
        }
    } else {
        val drafts = participants.map { id -> async { id to submit(id, task) } }.awaitAll()
        if (mode == Collaboration.Debate && drafts.all { !it.second.isNullOrBlank() }) {
            participants.map { id -> async {
                val others = drafts.filterNot { it.first == id }.joinToString("\n\n") { it.second.orEmpty() }
                submit(id, "$task\n\n$review\n$others")
            } }.awaitAll()
        }
    }
    Unit
}
