package heizige.kk.khatkit.app.feature.workspace

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.theme.MochiTheme

internal fun shortcutSequence(label: String): String? {
    val key = label.lowercase()
    return when {
        key == "shift+tab" -> "\u001b[Z"
        key.matches(Regex("ctrl\\+[a-z]")) -> (key.last() - 'a' + 1).toChar().toString()
        key.matches(Regex("alt\\+[a-z0-9]")) -> "\u001b${key.last()}"
        key.matches(Regex("f[1-4]")) -> "\u001bO${'P' + (key.last() - '1')}"
        key.matches(Regex("f([5-9]|1[0-2])")) ->
            "\u001b[${listOf(15, 17, 18, 19, 20, 21, 23, 24)[key.drop(1).toInt() - 5]}~"
        else -> null
    }
}

private val shortcuts = listOf(
    R.string.terminal_interrupt to 'C', R.string.terminal_clear to 'L',
    R.string.terminal_history to 'R', R.string.terminal_eof to 'D',
    R.string.terminal_suspend to 'Z', R.string.terminal_word to 'W',
)

@Composable
internal fun TerminalShortcuts(
    agent: String?, alt: Boolean, toggleAlt: () -> Unit, send: (String) -> Unit, modifier: Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("terminal_keys", Context.MODE_PRIVATE) }
    val initial = stringResource(R.string.terminal_shift_tab)
    var keys by remember { mutableStateOf(prefs.getStringSet("keys", setOf(initial)).orEmpty().sorted()) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    val radius = MochiListDefaults.SectionCorner
    val mono = MochiTheme.textStyles.footnote.copy(fontFamily = FontFamily.Monospace)
    val tonal = MochiButtonStyle.Tonal
    @Composable
    fun key(label: String, active: Boolean? = null, click: () -> Unit) {
        MochiButton(onClick = click, minHeight = 44.dp, cornerRadius = radius / 2,
            modifier = Modifier.widthIn(min = 44.dp).semantics { if (active != null) selected = active },
            style = if (active == true) MochiButtonStyle.Filled else tonal,
            contentPadding = PaddingValues(horizontal = 6.dp)) { Text(label, style = mono) }
    }
    @Composable
    fun header(label: Int) {
        Text(stringResource(label), modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant)
    }
    MochiGlassSurface(modifier, cornerRadius = radius) {
        LazyColumn(
            Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            if (agent == "codex") item {
                FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    MochiLucideIcon("terminal", modifier = Modifier.padding(horizontal = 6.dp))
                    listOf(
                        Triple(R.string.stop, R.string.terminal_key_esc, "\u001b"),
                        Triple(R.string.terminal_queue, R.string.terminal_key_tab, "\t"),
                        Triple(R.string.edit, R.string.terminal_shift_left, "\u001b[1;2D"),
                    ).forEach { (label, key, sequence) ->
                        MochiButton(onClick = { send(sequence) }, style = tonal, minHeight = 44.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(label), style = MochiTheme.textStyles.subhead)
                                Text(stringResource(key), style = mono)
                            }
                        }
                    }
                }
            }
            item { header(R.string.terminal_shortcuts) }
            items(3) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shortcuts.slice(row * 2..row * 2 + 1).forEach { (label, code) ->
                        MochiButton(onClick = { send((code - 'A' + 1).toChar().toString()) },
                            modifier = Modifier.weight(1f), style = tonal, cornerRadius = radius / 2,
                            minHeight = 44.dp, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(stringResource(label), Modifier.weight(1f), style = MochiTheme.textStyles.subhead)
                            Text(stringResource(R.string.terminal_control_code, code.toString()), style = mono)
                        }
                    }
                }
            }
            item { header(R.string.terminal_keys) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    key(stringResource(R.string.terminal_key_alt), alt, toggleAlt)
                    key(stringResource(R.string.terminal_reverse_tab)) { send("\u001b[Z") }
                    key(stringResource(R.string.terminal_key_home)) { send("\u001b[H") }
                    key(stringResource(R.string.terminal_key_end)) { send("\u001b[F") }
                    key(stringResource(R.string.terminal_page_up)) { send("\u001b[5~") }
                    key(stringResource(R.string.terminal_page_down)) { send("\u001b[6~") }
                }
            }
            item { header(R.string.terminal_custom) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    keys.forEach { label -> key(label) { shortcutSequence(label)?.let(send) } }
                    MochiButton(onClick = { editing = true }, style = MochiButtonStyle.Outlined,
                        minHeight = 44.dp, cornerRadius = radius / 2) { Text(stringResource(R.string.add)) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    key(stringResource(R.string.terminal_key_dash)) { send("-") }
                    key(stringResource(R.string.terminal_key_slash)) { send("/") }
                    key(stringResource(R.string.terminal_key_pipe)) { send("|") }
                }
            }
        }
    }
    val current = draft.trim()
    val existing = keys.find { it.equals(current, ignoreCase = true) }
    MochiDialog(
        visible = editing, onDismissRequest = { editing = false; draft = "" },
        title = stringResource(R.string.terminal_custom), message = stringResource(R.string.terminal_hint),
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(if (existing == null) R.string.terminal_add else R.string.delete),
                enabled = shortcutSequence(current) != null && (existing != null || keys.size < 16),
                role = if (existing == null) MochiDialogActionRole.Primary else MochiDialogActionRole.Destructive) {
                keys = if (existing == null) (keys + current).sorted() else keys - existing
                prefs.edit().putStringSet("keys", keys.toSet()).apply()
                editing = false
                draft = ""
            },
        ),
    ) {
        MochiTextField(value = draft, onValueChange = { draft = it.take(16) },
            singleLine = true, placeholder = initial, modifier = Modifier.fillMaxWidth())
    }
}
