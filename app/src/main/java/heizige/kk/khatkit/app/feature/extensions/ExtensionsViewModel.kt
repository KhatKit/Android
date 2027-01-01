package heizige.kk.khatkit.app.feature.extensions

import heizige.kk.khatkit.app.R
import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.core.data.plugin.NativePlugin
import heizige.kk.khatkit.app.core.data.plugin.NativePluginRepository
import heizige.kk.khatkit.app.core.data.ssh.SshPluginInstaller
import heizige.kk.khatkit.app.core.data.ssh.SshPluginLoader
import heizige.kk.khatkit.app.core.data.ssh.SshPluginRecord
import heizige.kk.khatkit.app.core.data.ssh.SshPluginRepository
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginInstaller
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginLoader
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginRecord
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginRepository
import heizige.kk.khatkit.hub.LoadedCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** 扩展页的远程插件状态中枢。插件包由 Hub 下载，安装记录由各自的 Store 持久化。 */
@HiltViewModel
class ExtensionsViewModel @Inject constructor(
    private val appContext: Application,
    private val provider: KhatKitToolProvider,
) : ViewModel() {

    private val _sshPlugin = MutableStateFlow<SshPluginRecord?>(null)
    val sshPlugin: StateFlow<SshPluginRecord?> = _sshPlugin.asStateFlow()

    private val _terminalPlugin = MutableStateFlow<TerminalPluginRecord?>(null)
    val terminalPlugin: StateFlow<TerminalPluginRecord?> = _terminalPlugin.asStateFlow()

    private val _cards = MutableStateFlow<List<LoadedCard>>(emptyList())
    val cards: StateFlow<List<LoadedCard>> = _cards.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refresh()
    }

    /** 重读安装状态；扩展页回到前台时调用（插件页里可能刚卸载）。 */
    fun refresh() = viewModelScope.launch(Dispatchers.IO) {
        val record = SshPluginRepository(appContext).read()
        SshPluginLoader.updateRecord(record)
        _sshPlugin.value = record
        _terminalPlugin.value = TerminalPluginRepository(appContext).read()
            ?.takeIf { TerminalPluginLoader.isLoadable(appContext, it) }
        _cards.value = provider.chatCards()
    }

    fun install() {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                NativePluginRepository(appContext, provider.hubBaseUrl).install(NativePlugin.Ssh)
            }
            _busy.value = false
            result.fold(
                onSuccess = { version ->
                    _sshPlugin.value = SshPluginRepository(appContext).read()
                    _message.value = appContext.getString(R.string.extensions_installed_version, version)
                },
                onFailure = { error ->
                    _message.value = appContext.getString(R.string.extensions_install_failed, error.message ?: error.javaClass.simpleName)
                },
            )
        }
    }

    fun uninstall() {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { SshPluginInstaller.uninstall(appContext) }
            _busy.value = false
            if (ok) {
                SshPluginLoader.updateRecord(null)
                _sshPlugin.value = null
                _message.value = appContext.getString(R.string.extensions_plugin_uninstalled)
            } else {
                _message.value = appContext.getString(R.string.extensions_uninstall_failed_dir)
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun uninstallCard(name: String) {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            val ok = provider.uninstallCard(name)
            _cards.value = provider.chatCards()
            _busy.value = false
            _message.value = if (ok) appContext.getString(R.string.explore_market_toast_uninstalled_named, name)
                else appContext.getString(R.string.explore_market_toast_uninstall_failed)
        }
    }

    fun installTerminal() {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                NativePluginRepository(appContext, provider.hubBaseUrl).install(NativePlugin.Terminal)
            }
            _busy.value = false
            result.fold(
                onSuccess = { version ->
                    _terminalPlugin.value = TerminalPluginRepository(appContext).read()
                    _message.value = appContext.getString(R.string.extensions_terminal_installed, version)
                },
                onFailure = { error -> _message.value = appContext.getString(R.string.extensions_terminal_install_failed, error.message ?: error.javaClass.simpleName) },
            )
        }
    }

    fun uninstallTerminal() {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { TerminalPluginInstaller.uninstall(appContext) }
            _busy.value = false
            if (ok) {
                _terminalPlugin.value = null
                _message.value = appContext.getString(R.string.extensions_terminal_uninstalled)
            } else {
                _message.value = appContext.getString(R.string.extensions_terminal_uninstall_failed)
            }
        }
    }
}
