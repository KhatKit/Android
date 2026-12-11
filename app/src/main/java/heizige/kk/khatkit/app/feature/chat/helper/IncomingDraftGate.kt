package heizige.kk.khatkit.app.feature.chat.helper

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Owned by the conversation ViewModel, so returning from configuration does not replay its intent. */
internal class IncomingDraftGate {
    private val imported = mutableSetOf<Pair<String?, List<String>>>()

    fun claim(text: String?, files: List<String>): Boolean = imported.add(text to files.toList())

    fun launchOnce(
        owner: CoroutineScope,
        text: String?,
        files: List<String>,
        onImport: suspend () -> Unit,
    ): Job? {
        if (!claim(text, files)) return null
        return owner.launch { onImport() }
    }
}
