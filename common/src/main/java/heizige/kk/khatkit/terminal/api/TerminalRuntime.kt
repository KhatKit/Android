package heizige.kk.khatkit.terminal.api

import android.content.Context
import android.graphics.Typeface
import android.view.View

/** Stable host/plugin boundary. The runtime owns both the emulator and its JNI class loader. */
interface TerminalRuntime {
    fun open(context: Context, root: String, cwd: String, argv: Array<String>, env: Array<String>,
             events: TerminalEvents): TerminalSession
}

interface TerminalEvents {
    fun changed()
    fun title(value: String?)
    fun finished()
}

interface TerminalSession {
    val pid: Int
    val exitStatus: Int
    val isRunning: Boolean
    val emulator: TerminalScreen?
    fun write(text: String)
    fun updateSize(columns: Int, rows: Int)
    fun finishIfRunning()
    fun attach(context: Context, font: Typeface, size: Int): TerminalDisplay
    fun detach(view: View?)
}

interface TerminalDisplay {
    val view: View
    var controlDown: Boolean
    var altDown: Boolean
    fun keyboard(show: Boolean)
    fun resizeText(size: Int)
    fun colors(foreground: Int, background: Int, cursor: Int)
}

interface TerminalScreen {
    val columns: Int
    val rows: Int
    val cursorRow: Int
    val cursorCol: Int
    val activeTranscriptRows: Int
    fun getLineWrap(row: Int): Boolean
    fun getSelectedText(left: Int, top: Int, right: Int, bottom: Int): String
    fun background(row: Int, column: Int): Int
    fun paste(text: String)
}
