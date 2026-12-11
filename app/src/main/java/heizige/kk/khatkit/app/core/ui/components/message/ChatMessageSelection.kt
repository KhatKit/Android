package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import kotlinx.coroutines.yield
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Provided by the live chat only; sheets and other message consumers keep platform selection. */
val LocalChatMessageSelectionManager = staticCompositionLocalOf<ChatMessageSelectionManager?> { null }
private val LocalPlatformMessageTextToolbar = staticCompositionLocalOf<TextToolbar?> { null }
private val LocalPlatformMessageContextMenu = staticCompositionLocalOf<TextContextMenuProvider?> { null }

class ChatMessageSelectionManager {
    var menu by mutableStateOf<Menu?>(null)
        private set

    class Menu internal constructor(
        internal val owner: TextToolbar,
        val sender: String,
        val copy: (() -> Unit)?,
        val selectAll: (() -> Unit)?,
        val copySelectedText: suspend () -> String?,
    )

    fun hide() {
        menu = null
    }

    private class SelectionClipboard(private val delegate: Clipboard) : Clipboard by delegate {
        var copiedText: String? = null

        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            // Observe this selection's copy, never quote a stale, unrelated clipboard entry.
            copiedText = clipEntry?.clipData?.let { clip ->
                if (clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
            }
            delegate.setClipEntry(clipEntry)
        }
    }

    @Composable
    internal fun Selection(sender: String, content: @Composable () -> Unit) {
        val platformToolbar = LocalTextToolbar.current
        val platformContextMenu = LocalTextContextMenuToolbarProvider.current
        val clipboard = LocalClipboard.current
        val selectionClipboard = remember(clipboard) { SelectionClipboard(clipboard) }
        val toolbar = remember(sender, selectionClipboard) {
            object : TextToolbar {
                override val status: TextToolbarStatus
                    get() = if (menu?.owner === this) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

                override fun showMenu(
                    rect: Rect,
                    onCopyRequested: (() -> Unit)?,
                    onPasteRequested: (() -> Unit)?,
                    onCutRequested: (() -> Unit)?,
                    onSelectAllRequested: (() -> Unit)?,
                ) {
                    menu = Menu(
                        owner = this,
                        sender = sender,
                        copy = onCopyRequested,
                        selectAll = onSelectAllRequested,
                        copySelectedText = {
                            selectionClipboard.copiedText = null
                            onCopyRequested?.invoke()
                            // SelectionContainer dispatches its Clipboard write in a coroutine.
                            yield()
                            selectionClipboard.copiedText?.takeIf { it.isNotBlank() }
                        },
                    )
                }

                override fun hide() {
                    if (menu?.owner === this) this@ChatMessageSelectionManager.hide()
                }
            }
        }
        // Compose's newer selection implementation bypasses LocalTextToolbar. Bridge its
        // platform copy/select-all actions to the same scoped TextToolbar, without global flags.
        val contextMenu = remember(toolbar) {
            object : TextContextMenuProvider {
                override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
                    coroutineScope {
                        val closed = CompletableDeferred<Unit>()
                        val session = object : TextContextMenuSession {
                            override fun close() { closed.complete(Unit) }
                        }
                        val updates = launch {
                            snapshotFlow { dataProvider.data() }.collect { data ->
                                val items = data.components.filterIsInstance<TextContextMenuItem>()
                                fun action(key: Any): (() -> Unit)? =
                                    items.firstOrNull { it.key == key }?.let { item ->
                                        { item.onClick(session) }
                                    }
                                toolbar.showMenu(
                                    rect = Rect.Zero,
                                    onCopyRequested = action(TextContextMenuKeys.CopyKey),
                                    onSelectAllRequested = action(TextContextMenuKeys.SelectAllKey),
                                )
                            }
                        }
                        try {
                            closed.await()
                        } finally {
                            updates.cancel()
                            toolbar.hide()
                        }
                    }
                }
            }
        }
        DisposableEffect(toolbar) {
            onDispose { toolbar.hide() }
        }
        CompositionLocalProvider(
            LocalTextToolbar provides toolbar,
            LocalPlatformMessageTextToolbar provides platformToolbar,
            LocalPlatformMessageContextMenu provides platformContextMenu,
            LocalTextContextMenuToolbarProvider provides contextMenu,
            LocalClipboard provides selectionClipboard,
        ) {
            SelectionContainer(content = content)
        }
    }
}

@Composable
internal fun ChatMessageSelectionContainer(sender: String, content: @Composable () -> Unit) {
    val manager = LocalChatMessageSelectionManager.current
    if (manager == null) SelectionContainer(content = content)
    else manager.Selection(sender, content)
}

/** Nested code selections/previews keep their original platform toolbar. */
@Composable
internal fun PlatformMessageTextSelection(content: @Composable () -> Unit) {
    val platformToolbar = LocalPlatformMessageTextToolbar.current
    CompositionLocalProvider(
        LocalTextToolbar provides (platformToolbar ?: LocalTextToolbar.current),
        LocalTextContextMenuToolbarProvider provides
            (if (platformToolbar != null) LocalPlatformMessageContextMenu.current
            else LocalTextContextMenuToolbarProvider.current),
        content = content,
    )
}
