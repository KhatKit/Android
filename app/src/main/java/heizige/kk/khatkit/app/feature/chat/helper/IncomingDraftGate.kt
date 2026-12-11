package heizige.kk.khatkit.app.feature.chat.helper

/** Owned by the conversation ViewModel, so returning from configuration does not replay its intent. */
internal class IncomingDraftGate {
    private val imported = mutableSetOf<Pair<String?, List<String>>>()

    fun claim(text: String?, files: List<String>): Boolean = imported.add(text to files.toList())
}
