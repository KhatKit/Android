package heizige.kk.khatkit.app.feature.announcements

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.app.feature.announcements.data.AnnouncementRepository
import heizige.kk.khatkit.app.feature.announcements.data.AppAnnouncement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class AnnouncementUiState(
    val announcements: List<AppAnnouncement> = emptyList(),
    val confirmedCount: Int = 0,
)

/** Activity-owned: returning from the background or rotating must not replay "always" notices. */
@HiltViewModel
class AnnouncementViewModel @Inject constructor(
    private val repository: AnnouncementRepository,
) : ViewModel() {
    private val base = repository.baseUrl()
    private val _state = MutableStateFlow(AnnouncementUiState())
    internal val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                _state.value = AnnouncementUiState(repository.pending(base))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Startup stays usable offline, on older hubs (404), and on malformed responses.
                Log.w("Announcements", "Unable to load app announcements", error)
            }
        }
    }

    internal fun confirm(id: UInt) {
        val current = _state.value
        val announcement = current.announcements.getOrNull(current.confirmedCount) ?: return
        // An outgoing dialog's callback must never confirm the next announcement.
        if (announcement.id != id) return
        repository.confirm(base, announcement)
        _state.value = current.copy(confirmedCount = current.confirmedCount + 1)
    }
}
