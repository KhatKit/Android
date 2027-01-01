package heizige.kk.khatkit.app.feature.workspace

import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTab
import heizige.kk.khatkit.terminal.api.TerminalDisplay
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.mochiNavOccluder
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.roundToInt

private enum class Panel { None, Pad, Keys }

@Composable
internal fun TerminalControls(tab: WorkspaceTerminalTab, display: TerminalDisplay?, terminal: @Composable (Modifier) -> Unit) {
    val context = LocalContext.current
    val session = tab.session
    val speech = remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM) }
    var voiceAvailable by remember { mutableStateOf(speech.resolveActivity(context.packageManager) != null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && !tab.finished) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
                session.emulator?.paste(it)
            }
        }
    }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    SideEffect { display?.controlDown = ctrl; display?.altDown = alt }
    TerminalExtraKeysBar(
        ctrl, alt, { ctrl = !ctrl }, { alt = !alt }, session::write,
        agent = tab.agent, finished = tab.finished, terminal = terminal,
        onPaste = {
            val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).coerceToText(context)?.let { session.emulator?.paste(it.toString()) }
            }
        },
        onVoice = if (!voiceAvailable) null else ({
            try { launcher.launch(speech) } catch (_: android.content.ActivityNotFoundException) { voiceAvailable = false }
        }),
        onKeyboard = { display?.keyboard(it) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TerminalExtraKeysBar(
    controlDown: Boolean, altDown: Boolean, onControlToggle: () -> Unit, onAltToggle: () -> Unit,
    onSendText: (String) -> Unit, agent: String? = null, finished: Boolean = false,
    terminal: @Composable (Modifier) -> Unit = {}, onPaste: () -> Unit = {},
    onVoice: (() -> Unit)? = null, onKeyboard: (Boolean) -> Unit = {},
) {
    var panel by rememberSaveable { mutableStateOf(Panel.None) }
    val ime = WindowInsets.isImeVisible
    fun toggle(next: Panel) {
        panel = if (panel == next) Panel.None else next
        if (panel == Panel.Keys || (panel == Panel.Pad && ime)) onKeyboard(false)
    }
    SearchBackInterceptor(panel != Panel.None) { panel = Panel.None }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val bounds = constraints
            val height = minOf(maxHeight * 0.7f, 460.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                terminal(Modifier.weight(1f).fillMaxWidth())
                if (!finished && panel == Panel.Keys) {
                    TerminalShortcuts(agent, altDown, onAltToggle, onSendText,
                        Modifier.padding(horizontal = 12.dp).padding(top = 6.dp).widthIn(max = 640.dp).heightIn(max = height))
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) {
                MochiBlurVisibility(visible = !finished && panel == Panel.Pad) {
                    DirectionPad(bounds.maxWidth, bounds.maxHeight, onSendText)
                }
            }
        }
        if (finished) {
            Text(stringResource(R.string.workspace_terminal_exited), Modifier.padding(12.dp))
            return@Column
        }
        val scroll = rememberScrollState()
        MochiGlassSurface(Modifier.mochiNavOccluder().padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 640.dp).fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp)) {
                val slot = (maxWidth / 8).coerceAtLeast(44.dp)
                Row(Modifier.mochiScrollFadeMask(scroll, vertical = false)
                    .horizontalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior()),
                    verticalAlignment = Alignment.CenterVertically) {
                    @Composable
                    fun key(label: Int, icon: String? = null, active: Boolean? = null,
                            enabled: Boolean = true, click: () -> Unit) {
                        val text = stringResource(label)
                        MochiButton(
                            onClick = click, enabled = enabled, minHeight = 44.dp,
                            modifier = Modifier.widthIn(min = slot).semantics { if (active != null) selected = active },
                            style = if (active == true) MochiButtonStyle.Tonal else MochiButtonStyle.Text,
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            if (icon != null) MochiLucideIcon(icon, contentDescription = text)
                            else Text(text, style = MochiTheme.textStyles.subhead.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                    key(R.string.terminal_key_ctrl, active = controlDown, click = onControlToggle)
                    key(R.string.terminal_key_esc) { onSendText("\u001b") }
                    key(R.string.terminal_key_tab) { onSendText("\t") }
                    key(R.string.terminal_pad, "move", panel == Panel.Pad) { toggle(Panel.Pad) }
                    key(R.string.terminal_shortcuts, "list-tree", panel == Panel.Keys) { toggle(Panel.Keys) }
                    key(R.string.translator_page_paste_text, "clipboard", click = onPaste)
                    key(R.string.permission_microphone, "mic", enabled = onVoice != null) { onVoice?.invoke() }
                    key(R.string.terminal_keyboard, "keyboard", ime) {
                        panel = Panel.None
                        onKeyboard(!ime)
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionPad(width: Int, height: Int, send: (String) -> Unit) {
    var locked by rememberSaveable { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    fun bound(offset: Offset): Offset {
        val x = ((width - size.width) / 2f).coerceAtLeast(0f)
        return Offset(offset.x.coerceIn(-x, x), offset.y.coerceIn((size.height - height).coerceAtMost(0).toFloat(), 0f))
    }
    val radius = MochiListDefaults.SectionCorner / 2
    @Composable
    fun pad(icon: String, label: Int, sequence: String) {
        MochiButton(onClick = { send(sequence) }, modifier = Modifier.size(44.dp),
            minHeight = 44.dp, cornerRadius = radius, style = MochiButtonStyle.Glass,
            contentPadding = PaddingValues(0.dp)) {
            MochiLucideIcon(icon, contentDescription = stringResource(label))
        }
    }
    Column(
        Modifier.onSizeChanged { size = it }.absoluteOffset {
            val p = bound(drag)
            IntOffset(p.x.roundToInt(), p.y.roundToInt())
        }.mochiNavOccluder().padding(bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(88.dp, 44.dp).pointerInput(locked, size, width, height) {
                if (!locked) detectDragGestures { change, amount ->
                    change.consume()
                    drag = bound(bound(drag) + amount)
                }
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(38.dp, 5.dp).background(MochiTheme.colorScheme.onSurfaceVariant, MochiCapsule))
            }
            MochiButton(onClick = { locked = !locked }, modifier = Modifier.size(44.dp).semantics { selected = locked },
                minHeight = 44.dp, contentPadding = PaddingValues(0.dp), style = MochiButtonStyle.Text) {
                MochiBlurCrossfade(locked) { fixed ->
                    MochiLucideIcon(if (fixed) "lock" else "lock-open", contentDescription = stringResource(R.string.terminal_lock_pad))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            pad("delete", R.string.terminal_backspace, "\u007f")
            pad("chevron-up", R.string.terminal_up, "\u001b[A")
            pad("brush-cleaning", R.string.terminal_clear, "\u000c")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            pad("chevron-left", R.string.terminal_left, "\u001b[D")
            pad("corner-down-left", R.string.terminal_enter, "\r")
            pad("chevron-right", R.string.terminal_right, "\u001b[C")
        }
        pad("chevron-down", R.string.terminal_down, "\u001b[B")
    }
}
