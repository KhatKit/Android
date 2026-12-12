package heizige.kk.khatkit.app.core.data.model

import heizige.kk.khatkit.ai.ui.UIMessagePart
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
data class ChatDraft(
    val text: String = "",
    val parts: List<UIMessagePart> = emptyList(),
    val editingMessageId: Uuid? = null,
    val editingParts: List<UIMessagePart>? = null,
    val quoteSender: String? = null,
    val quoteText: String? = null,
) {
    fun isEmpty(): Boolean =
        text.isBlank() && parts.isEmpty() && editingMessageId == null && quoteText.isNullOrBlank()

    fun ownedFileUrls(): Set<String> = parts.localFileUrls() - editingParts.orEmpty().localFileUrls()

    fun withoutEditing() = copy(
        parts = parts.filter { it !in editingParts.orEmpty() },
        editingMessageId = null,
        editingParts = null,
    )
}
