package heizige.kk.khatkit.app.feature.workspace.helper

import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TextStyle
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli

/** Verification only. The chat UI never uses terminal text as its menu data. */
internal data class CliPicker(val effort: Boolean, val highlighted: String?)

private val pickerTitle = Regex("""(?i)^(?:select|choose|pick|switch)(?: a| an| the)? (model|variant|reasoning (?:effort|level)|effort(?: level)?)\b""")
private val selected = Regex("""^[❯›»>●◉*]\s*(?:\d+[.)]\s*)?(.+)""")
private val optionEnd = Regex("""(?i)^(?:esc\b|enter\b|press enter|ctrl\+|view all providers|connect provider|tab to |[↑↓←→]|[─╰└▀]{2,})""")

/** An OpenCode modal floats over unrelated text on both sides. Crop to the contiguous
 * background of the header *before* looking for highlights or testing the option label. */
internal fun TerminalEmulator.modelPicker(cli: OrcaCli?, visible: String): CliPicker? {
    if (cli == null || cli == OrcaCli.Aider || !pickerHint.containsMatchIn(visible)) return null
    val mid = mColumns / 2
    fun color(row: Int, col: Int) = TextStyle.decodeBackColor(screen.getStyleAt(row, col))
    for (top in mRows - 1 downTo 0) {
        var left = 0
        var right = mColumns - 1
        val panel = color(top, mid)
        val open = cli == OrcaCli.OpenCode
        if (open) {
            left = mid
            right = mid
            while (left > 0 && color(top, left - 1) == panel) left--
            while (right < mColumns - 1 && color(top, right + 1) == panel) right++
        }
        fun line(row: Int) = screen.getSelectedText(left, row, right, row).trim().trim('│', '┃', '║').trim()
        val header = line(top)
        val kind = pickerTitle.find(header)?.groupValues?.get(1) ?: continue
        if (open && !header.endsWith("esc", true)) continue
        val effort = !kind.equals("model", true)
        for (row in top + 1 until mRows) {
            val text = line(row)
            if (optionEnd.containsMatchIn(text)) break
            if (text.isBlank()) continue
            val label = if (open) {
                if (row < top + 3 || color(row, mid) == panel) continue
                text.trimStart('●', '•', ' ', '✓')
            } else selected.matchEntire(text)?.groupValues?.get(1) ?: continue
            return CliPicker(effort, label.substringBefore("  ").trim())
        }
        return CliPicker(effort, null)
    }
    return null
}
private val pickerHint = Regex("""(?i)(?:select|choose|pick|switch) (?:a |an |the )?(?:model|variant|reasoning |effort)""")
