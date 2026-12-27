package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.feature.chat.data.ALL_TOOLS
import heizige.kk.khatkit.app.feature.chat.data.ALL_TOOLS_WIDGET
import heizige.kk.khatkit.app.feature.chat.data.ChatWelcomeState
import heizige.kk.khatkit.app.feature.chat.data.TERMINAL
import heizige.kk.khatkit.app.feature.chat.data.TERMINAL_WIDGET
import heizige.kk.khatkit.app.feature.chat.data.WelcomeWidget
import heizige.kk.khatkit.app.feature.chat.data.WidgetCells
import heizige.kk.khatkit.app.feature.chat.data.WidgetSizeLimits
import heizige.kk.khatkit.hub.CardIndexEntry
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Keeps completed widgets across recomposition/rotation; owns only foreground welcome runs.
 */
internal class ChatWelcomeManager(
    private val scope: CoroutineScope,
    private val provider: KhatKitToolProvider,
    private val seed: Int,
) {
    val catalogueRevision = provider.cardCatalogueRevision
    private var remote: List<CardIndexEntry>? = null
    private var suggestionJob: Job? = null
    private var page = 0
    private val _state = MutableStateFlow(ChatWelcomeState())
    val state = _state.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()
    private val runTokens = mutableMapOf<String, Long>()
    private var nextRunToken = 0L
    private var locales = emptyList<String>()
    private var revision = -1L

    suspend fun prepare(localeTags: List<String>, catalogueRevision: Long) {
        val terminalAvailable = provider.terminalPluginAvailable()
        if (locales != localeTags || revision != catalogueRevision || terminalAvailable != state.value.terminalAvailable) {
            val cards = provider.chatCards()
            val languageChanged = locales != localeTags
            if (languageChanged) remote = null
            val previous = if (!languageChanged) _state.value.widgets.associateBy { it.card.manifest.name } else emptyMap()
            locales = localeTags
            revision = catalogueRevision
            _state.value = ChatWelcomeState(
                order = provider.widgetOrder(),
                widgets = cards.mapNotNull { card -> card.manifest.widget?.let { card to it } }.map { (card, spec) ->
                    val limits = WidgetSizeLimits.of(spec.size)
                    val size = limits.clamp(
                        provider.widgetSize(card.manifest.name)?.let { (w, h) -> WidgetCells(w, h) } ?: limits.default,
                    )
                    val old = previous[card.manifest.name]?.takeIf { it.card.manifest.version == card.manifest.version }
                    old?.copy(card = card, enabled = provider.widgetEnabled(card), size = size, limits = limits)
                        ?: WelcomeWidget(card, provider.widgetEnabled(card), size, limits)
                },
                toolSize = provider.widgetSize(ALL_TOOLS_WIDGET)?.let { WidgetSizeLimits.ALL_TOOLS.clamp(WidgetCells(it.first, it.second)) }
                    ?: WidgetSizeLimits.ALL_TOOLS.default,
                terminalAvailable = terminalAvailable,
                terminalEnabled = terminalAvailable && provider.widgetEnabled(TERMINAL_WIDGET),
                terminalSize = provider.widgetSize(TERMINAL_WIDGET)?.let {
                    WidgetSizeLimits.TERMINAL.clamp(WidgetCells(it.first, it.second))
                } ?: WidgetSizeLimits.TERMINAL.default,
            )
        }
        updateSuggestions()
        if (remote == null) loadSuggestions()
        _state.value.widgets.filter { it.enabled && it.content == null && !it.failed }.forEach {
            refresh(it.card.manifest.name)
        }
    }

    private fun candidates(): List<CardIndexEntry> {
        val local = state.value.widgets.map { widget ->
            val manifest = widget.card.manifest
            CardIndexEntry(
                name = manifest.name, version = manifest.version, url = "",
                triggers = manifest.triggers, hasWidget = true,
            )
        }
        return (local + remote.orEmpty()).distinctBy { it.name }.filter { it.hasWidget && "user" in it.triggers }
    }

    private fun updateSuggestions() {
        val entries = recommendedTools(candidates(), seed, page)
        _state.update { it.copy(suggestions = entries, loadingSuggestions = remote == null) }
    }

    private fun loadSuggestions() {
        if (suggestionJob?.isActive == true) return
        _state.update { it.copy(loadingSuggestions = true) }
        suggestionJob = scope.launch {
            val entries = provider.searchCards("", limit = 50)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            remote = entries
            updateSuggestions()
        }
    }

    fun shuffle() {
        if (candidates().size > state.value.suggestions.size) {
            page++
            updateSuggestions()
        } else {
            loadSuggestions()
        }
    }

    fun setEnabled(name: String, enabled: Boolean) {
        if (!enabled) {
            runTokens.remove(name)
            jobs.remove(name)?.cancel()
        }
        update(name) { it.copy(enabled = enabled, loading = false, failed = false) }
        provider.setWidgetEnabled(name, enabled)
    }

    fun setTerminalEnabled(enabled: Boolean) {
        if (!_state.value.terminalAvailable) return
        _state.update { it.copy(terminalEnabled = enabled) }
        provider.setWidgetEnabled(TERMINAL_WIDGET, enabled)
    }

    fun refresh(name: String, action: String = "", values: Map<String, Any?> = emptyMap()) {
        if (jobs[name]?.isActive == true) return
        val widget = _state.value.widgets.firstOrNull { it.card.manifest.name == name && it.enabled } ?: return
        val token = ++nextRunToken
        runTokens[name] = token
        fun publish(transform: (WelcomeWidget) -> WelcomeWidget) {
            if (runTokens[name] == token) update(name, transform)
        }
        update(name) { it.copy(loading = true, failed = false) }
        jobs[name] = scope.launch {
            try {
                val content = withTimeout(30_000L) { provider.runChatWidget(widget.card, locales, action, values) }
                publish { it.copy(content = content, loading = false) }
            } catch (_: TimeoutCancellationException) {
                publish { it.copy(loading = false, failed = true) }
            } catch (cancelled: CancellationException) {
                publish { it.copy(loading = false) }
                throw cancelled
            } catch (_: Exception) {
                publish { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun setSize(name: String, size: WidgetCells) {
        val saved = state.value.limits(name).clamp(size)
        when (name) {
            TERMINAL_WIDGET -> _state.update { it.copy(terminalSize = saved) }
            ALL_TOOLS_WIDGET -> _state.update { it.copy(toolSize = saved) }
            else -> update(name) { it.copy(size = saved) }
        }
        provider.setWidgetSize(name, saved.width, saved.height)
    }

    fun moveItem(name: String, index: Int) {
        val names = state.value.names.toMutableList()
        val from = names.indexOf(name)
        if (from < 0 || index !in names.indices || from == index) return
        names.add(index, names.removeAt(from))
        _state.update { it.copy(order = names) }
    }

    fun persistOrder() = provider.setWidgetOrder(state.value.names)

    /** Auto-loading is read-only; only an explicit header click uses this action. */
    fun refreshFromHeader(name: String, values: Map<String, Any?>) {
        val widget = _state.value.widgets.firstOrNull { it.card.manifest.name == name && it.enabled } ?: return
        refresh(name, widget.refreshAction, values)
    }

    fun pause() {
        suggestionJob?.cancel()
        suggestionJob = null
        runTokens.clear()
        jobs.values.forEach(Job::cancel)
        jobs.clear()
        _state.update { state ->
            state.copy(widgets = state.widgets.map { it.copy(loading = false) })
        }
    }

    private fun update(name: String, transform: (WelcomeWidget) -> WelcomeWidget) {
        _state.update { state ->
            state.copy(widgets = state.widgets.map { if (it.card.manifest.name == name) transform(it) else it })
        }
    }
}

internal fun recommendedTools(cards: List<CardIndexEntry>, seed: Int, page: Int): List<CardIndexEntry> {
    val ordered = cards.shuffled(Random(seed))
    if (ordered.size <= 3) return ordered
    val start = (page.toLong() * 3).mod(ordered.size)
    return List(3) { ordered[(start + it) % ordered.size] }
}
