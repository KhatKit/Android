package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.message.ChatMessageSelectionManager
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassCapsule
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.mochiNavOccluder
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults

@Composable
internal fun ChatSelectionBar(manager: ChatMessageSelectionManager, input: ChatInputState) {
    val menu = manager.menu
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    MochiBlurVisibility(visible = menu != null) {
        Box(
            Modifier.fillMaxWidth().padding(MochiListDefaults.FooterGap).mochiNavOccluder(),
            contentAlignment = Alignment.Center,
        ) {
            MochiGlassCapsule(backdrop = LocalMochiBackdrop.current) {
                Row(
                    Modifier.mochiScrollFadeMask(scroll, vertical = false)
                        .horizontalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior()),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    MochiButton(
                        enabled = menu?.copy != null && !input.isEditing(),
                        style = MochiButtonStyle.Text,
                        onClick = {
                            val selected = menu ?: return@MochiButton
                            scope.launch {
                                selected.copySelectedText()?.let { input.setQuote(selected.sender, it) }
                                manager.hide()
                            }
                        },
                    ) { Text(stringResource(R.string.chat_input_quote)) }
                    MochiButton(
                        enabled = menu?.copy != null,
                        style = MochiButtonStyle.Text,
                        onClick = { menu?.copy?.invoke(); manager.hide() },
                    ) { Text(stringResource(R.string.copy)) }
                    MochiButton(
                        enabled = menu?.selectAll != null,
                        style = MochiButtonStyle.Text,
                        onClick = { menu?.selectAll?.invoke() },
                    ) { Text(stringResource(R.string.a11y_select_all)) }
                }
            }
        }
    }
}
