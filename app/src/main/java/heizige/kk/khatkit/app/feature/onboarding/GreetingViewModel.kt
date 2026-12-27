package heizige.kk.khatkit.app.feature.onboarding

import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import javax.inject.Inject
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@HiltViewModel
internal class GreetingViewModel @Inject constructor(
    private val store: SettingsRepository,
    private val providers: ProviderManager,
) : ViewModel() {
    val settings = store.settingsFlow
    enum class Status { Loading, SaveFailed, DiscoveryFailed }
    val status = mutableStateMapOf<Uuid, Status>()

    fun setEnabled(id: Uuid, enabled: Boolean) {
        viewModelScope.launch {
            store.update { current ->
                current.copy(providers = current.providers.map {
                    if (it.id == id) it.copyProvider(enabled = enabled) else it
                })
            }
        }
    }

    fun save(draft: ProviderSetting.ApiKey) {
        if (status[draft.id] == Status.Loading) return
        val provider = draft.copyProvider(name = draft.name.trim()) as ProviderSetting.ApiKey
        status[provider.id] = Status.Loading
        viewModelScope.launch {
            var saved = false
            try {
                store.update { current ->
                    val updated = current.providers.toMutableList()
                    val index = updated.indexOfFirst { it.id == provider.id }
                    if (index < 0) updated.add(provider) else updated[index] = provider
                    current.copy(providers = updated)
                }
                saved = true
                if (!provider.enabled) {
                    status.remove(provider.id)
                    return@launch
                }
                val models = providers.getProviderByType(provider).listModels(provider)
                store.update { it.withGreetingModels(provider, models) }
                if (models.isEmpty()) status[provider.id] = Status.DiscoveryFailed
                else status.remove(provider.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status[provider.id] = if (saved) Status.DiscoveryFailed else Status.SaveFailed
            }
        }
    }
}

/** Keep local model IDs and defaults; a late response must not undo edits made in Settings. */
internal fun Settings.withGreetingModels(source: ProviderSetting.ApiKey, incoming: List<Model>): Settings {
    val current = providers.find { it.id == source.id } as? ProviderSetting.ApiKey ?: return this
    if (!current.enabled || current::class != source::class ||
        current.apiKey != source.apiKey || current.baseUrl != source.baseUrl
    ) return this

    val seen = current.models.mapTo(mutableSetOf()) { it.modelId }
    val models = current.models + incoming.filter { seen.add(it.modelId) }
    val default = models.firstOrNull { it.type == ModelType.CHAT }
    return copy(
        providers = providers.map { if (it.id == current.id) current.copyProvider(models = models) else it },
        chatModelId = findModelById(chatModelId)?.id ?: default?.id ?: chatModelId,
        fastModelId = findModelById(fastModelId)?.id ?: default?.id ?: fastModelId,
    )
}
