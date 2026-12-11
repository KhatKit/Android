package heizige.kk.khatkit.app.feature.assistant.detail

import heizige.kk.khatkit.hub.LoadedCard

internal data class AssistantCardCapability(
    val card: LoadedCard,
    val missingBridges: Set<String>,
    val missingPackages: List<String>,
    val needsLua: Boolean,
    val checkFailed: Boolean,
)

internal fun selectedCardsAfterToggle(
    selection: Set<String>?, installedAiNames: Set<String>, name: String, enabled: Boolean,
): Set<String> {
    val current = selection ?: installedAiNames
    return if (enabled) current + name else current - name
}
