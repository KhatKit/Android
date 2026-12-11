package heizige.kk.khatkit.app.core.data.ai

/** Retry a rejected prompt once after compression, never a command or a partial tool effect. */
internal fun Throwable.isContextBudgetFailure(): Boolean {
    val messages = generateSequence(this) { it.cause }.take(5)
        .joinToString("\n") { it.message.orEmpty() }.lowercase()
    return listOf(
        "context_length_exceeded", "maximum context length", "context window exceeded",
        "exceeds the context window", "prompt is too long", "input is too long",
        "too many input tokens", "prompt token count exceeds",
    ).any(messages::contains)
}
