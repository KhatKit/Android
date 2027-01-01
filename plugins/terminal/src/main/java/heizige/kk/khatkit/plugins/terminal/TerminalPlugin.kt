package heizige.kk.khatkit.plugins.terminal

import android.content.Context
import android.graphics.Typeface
import android.view.View
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TextStyle
import com.termux.terminal.TerminalSession as NativeSession
import heizige.kk.khatkit.terminal.api.*

class TerminalPlugin : TerminalRuntime {
    override fun open(context: Context, root: String, cwd: String, argv: Array<String>,
                      env: Array<String>, events: TerminalEvents): TerminalSession {
        val client = TerminalClient(context.applicationContext, events)
        val session = NativeSession(argv[0], cwd, argv, env, 2_000, client)
        session.mSessionName = root
        return Session(session, client)
    }
}

private class Session(private val native: NativeSession, private val client: TerminalClient) : TerminalSession {
    override val pid get() = native.pid
    override val exitStatus get() = native.exitStatus
    override val isRunning get() = native.isRunning
    override val emulator get() = native.emulator?.let(::TermuxScreen)
    override fun write(text: String) = native.write(text)
    override fun updateSize(columns: Int, rows: Int) = native.updateSize(columns, rows)
    override fun finishIfRunning() = native.finishIfRunning()

    override fun attach(context: Context, font: Typeface, size: Int): TerminalDisplay {
        val adapter = TerminalViewAdapter(context)
        adapter.view.apply {
            isFocusableInTouchMode = true
            setTextSize(size)
            setTypeface(font)
            setTerminalViewClient(adapter)
            attachSession(native)
            client.terminalView = this
            onScreenUpdated()
        }
        return adapter
    }

    override fun detach(view: View?) {
        if (view == null || view === client.terminalView) client.terminalView = null
    }
}

class TermuxScreen(private val emulator: TerminalEmulator) : TerminalScreen {
    override val columns get() = emulator.mColumns
    override val rows get() = emulator.mRows
    override val cursorRow get() = emulator.cursorRow
    override val cursorCol get() = emulator.cursorCol
    override val activeTranscriptRows get() = emulator.screen.activeTranscriptRows
    override fun getLineWrap(row: Int) = emulator.screen.getLineWrap(row)
    override fun getSelectedText(left: Int, top: Int, right: Int, bottom: Int): String =
        emulator.screen.getSelectedText(left, top, right, bottom)
    override fun background(row: Int, column: Int) =
        TextStyle.decodeBackColor(emulator.screen.getStyleAt(row, column))
    override fun paste(text: String) = emulator.paste(text)
}
