package heizige.kk.khatkit.app.feature.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.core.data.db.dao.CardRunDAO
import heizige.kk.khatkit.app.core.data.db.dao.CardArtifactDAO
import heizige.kk.khatkit.app.core.data.db.entity.CardArtifactEntity
import heizige.kk.khatkit.app.core.data.db.entity.CardRunEntity
import heizige.kk.khatkit.app.feature.tasks.data.savedInputs
import heizige.kk.khatkit.uikit.CardRunResult
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CardRunsViewModel @Inject constructor(
    private val dao: CardRunDAO,
    private val artifactDao: CardArtifactDAO,
    private val provider: KhatKitToolProvider,
    private val appScope: AppScope,
    private val conversationDao: heizige.kk.khatkit.app.core.data.db.dao.ConversationDAO,
) : ViewModel() {
    val runs: StateFlow<List<CardRunEntity>> = dao.observeRecent(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artifacts: StateFlow<List<CardArtifactEntity>> = artifactDao.observeForRecentRuns(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observeInputHistory(cardName: String) = dao.observeInputHistory(cardName, CardRunEntity.USER_TRIGGER, 30)

    suspend fun sourceConversation(run: CardRunEntity): kotlin.uuid.Uuid? {
        val id = run.conversationId?.let { runCatching { kotlin.uuid.Uuid.parse(it) }.getOrNull() } ?: return null
        return id.takeIf { conversationDao.existsById(it.toString()) }
    }

    fun rerun(run: CardRunEntity, onResult: (CardRunResult) -> Unit = {}) {
        if (!run.canRerun()) return
        val args = run.savedInputs()
        appScope.launch {
            onResult(provider.runCard(
                run.cardName,
                args,
                parentRunId = run.id,
                expectedVersion = run.cardVersion.takeIf { args.isNotEmpty() },
            ))
        }
    }
}
