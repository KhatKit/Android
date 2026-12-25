package heizige.kk.khatkit.app.feature.orca.data

/** Actions here target an existing interactive CLI, not the global ChatPage provider. */
internal enum class CliControl {
    Mode, Compact, Stop,
}

internal val aiderModes = listOf("ask", "code", "architect", "context", "help")
internal val modelId = Regex("""[a-zA-Z0-9][a-zA-Z0-9/_.:+@\[\]-]{0,127}""")

internal data class CliInput(val text: String, val submit: Boolean = false)

/** Only fixed commands, or a single validated model/mode identifier. No user-supplied key sequences. */
internal fun OrcaCli.control(action: CliControl, value: String? = null): CliInput? = when (action) {
    CliControl.Mode -> when (this) {
        OrcaCli.OpenCode -> CliInput("\t")
        OrcaCli.Aider -> if (value in aiderModes) CliInput("/chat-mode $value", true) else null
        OrcaCli.Claude, OrcaCli.Codex, OrcaCli.Gemini -> CliInput("\u001b[Z")
    }
    CliControl.Compact -> when (this) {
        OrcaCli.Gemini -> CliInput("/compress", true)
        OrcaCli.Aider -> null
        else -> CliInput("/compact", true)
    }
    CliControl.Stop -> CliInput(if (this == OrcaCli.Aider) "\u0003" else "\u001b")
}
