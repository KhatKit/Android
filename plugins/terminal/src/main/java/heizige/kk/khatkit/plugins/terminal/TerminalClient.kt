package heizige.kk.khatkit.plugins.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.net.Uri
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.terminal.TextStyle
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import heizige.kk.khatkit.terminal.api.TerminalDisplay
import heizige.kk.khatkit.terminal.api.TerminalEvents

private const val URL_MAX_WRAP_ROWS = 50


class TerminalClient(
    private val context: Context,
    private val events: TerminalEvents,
) : TerminalSessionClient {
    var terminalView: TerminalView? = null

    override fun onTextChanged(changedSession: TerminalSession) {
        events.changed()
        terminalView?.onScreenUpdated()
    }

    override fun onTitleChanged(changedSession: TerminalSession) {
        events.title(changedSession.title)
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        events.changed()
        terminalView?.onScreenUpdated()
        events.finished()
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("terminal", text))
    }

    override fun onPasteTextFromClipboard(session: TerminalSession) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            ?: return
        session.emulator?.paste(text)
    }

    override fun onBell(session: TerminalSession) = Unit

    override fun onColorsChanged(session: TerminalSession) {
        terminalView?.invalidate()
    }

    override fun onTerminalCursorStateChange(state: Boolean) {
        terminalView?.invalidate()
    }

    override fun getTerminalCursorStyle(): Int =
        TerminalEmulator.DEFAULT_TERMINAL_CURSOR_STYLE

    override fun logError(tag: String, message: String) {
        Log.e(tag, message)
    }

    override fun logWarn(tag: String, message: String) {
        Log.w(tag, message)
    }

    override fun logInfo(tag: String, message: String) {
        Log.i(tag, message)
    }

    override fun logDebug(tag: String, message: String) {
        Log.d(tag, message)
    }

    override fun logVerbose(tag: String, message: String) {
        Log.v(tag, message)
    }

    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
        Log.e(tag, message, e)
    }

    override fun logStackTrace(tag: String, e: Exception) {
        Log.e(tag, "Terminal error", e)
    }
}

internal class TerminalViewAdapter(
    private val context: Context,
) : TerminalViewClient, TerminalDisplay {
    override val view = TerminalView(context, null)
    override var controlDown: Boolean = false
    override var altDown: Boolean = false
    override fun keyboard(show: Boolean) = if (show) keyboard.show(view) else keyboard.dismiss()
    override fun resizeText(size: Int) = view.setTextSize(size)
    private var palette: IntArray? = null
    override fun colors(foreground: Int, background: Int, cursor: Int) {
        palette = intArrayOf(foreground, background, cursor)
        view.setBackgroundColor(background)
        onEmulatorSet()
    }

    override fun onScale(scale: Float): Float = Math.max(0.8f, Math.min(scale, 1.25f))

    override fun onSingleTapUp(e: MotionEvent) {
        if (openUrlAtTap(e)) return
        focusAndShowKeyboard()
    }

    /**
     * 检测点击位置是否落在一个 URL 上, 是则用浏览器打开并返回 true.
     * TerminalView 0.118.0 没有内置链接点击, 这里基于 getColumnAndRow() + 屏幕缓冲文本自行实现,
     * 并通过 getLineWrap() 还原被软换行拆开的长 URL.
     */
    private fun openUrlAtTap(e: MotionEvent): Boolean {
        if (view.isSelectingText) return false
        val emulator = view.mEmulator ?: return false
        val screen = emulator.getScreen()
        val columns = emulator.mColumns
        val columnAndRow = view.getColumnAndRow(e, true)
        val column = columnAndRow[0]
        val row = columnAndRow[1]
        val rows = emulator.mRows
        val minAccessibleRow = -screen.activeTranscriptRows
        val maxAccessibleRow = rows - 1
        if (column < 0 || column >= columns) return false
        if (row < minAccessibleRow || row > maxAccessibleRow) return false

        // 向上/向下扩展到完整逻辑行(被软换行拆开的行 mLineWrap 为 true).
        // 限制最多扩展 URL_MAX_WRAP_ROWS 行: 真实 URL 跨不了这么多行, 同时避免连续无换行的
        // 长输出导致单次点击遍历整个 transcript.
        val minRow = Math.max(row - URL_MAX_WRAP_ROWS, minAccessibleRow)
        val maxRow = Math.min(row + URL_MAX_WRAP_ROWS, maxAccessibleRow)
        var startRow = row
        while (startRow > minRow && screen.getLineWrap(startRow - 1)) startRow--
        var endRow = row
        while (endRow < maxRow && screen.getLineWrap(endRow)) endRow++

        val line = StringBuilder()
        var tapIndex = -1
        for (r in startRow..endRow) {
            if (r == row) {
                // 用 [0, column] 这段文本的长度精确换算点击字符在本行内的下标, 避免宽字符错位
                tapIndex = line.length + Math.max(screen.getSelectedText(0, r, column, r).length - 1, 0)
            }
            line.append(screen.getSelectedText(0, r, columns - 1, r))
        }
        if (tapIndex < 0) return false

        val match = URL_REGEX.matcher(line)
        while (match.find()) {
            if (tapIndex < match.start() || tapIndex >= match.end()) continue
            val url = URL_TRAILING_TRIM.matcher(match.group()).replaceFirst("")
            return try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } catch (error: Exception) {
                Log.w("WorkspaceTerminal", "Failed to open URL", error)
                false
            }
        }
        return false
    }

    internal val keyboard = TerminalKeyboard()

    fun focusAndShowKeyboard() {
        keyboard.show(view)
    }

    override fun shouldBackButtonBeMappedToEscape(): Boolean = false

    override fun shouldEnforceCharBasedInput(): Boolean = true

    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

    override fun isTerminalViewSelected(): Boolean = true

    override fun copyModeChanged(copyMode: Boolean) = Unit

    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false

    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false

    override fun onLongPress(event: MotionEvent): Boolean = false

    override fun readControlKey(): Boolean = controlDown

    override fun readAltKey(): Boolean = altDown

    override fun readShiftKey(): Boolean = false

    override fun readFnKey(): Boolean = false

    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false

    override fun onEmulatorSet() {
        val values = palette ?: return
        val colors = view.mEmulator?.mColors?.mCurrentColors ?: return
        colors[TextStyle.COLOR_INDEX_FOREGROUND] = values[0]
        colors[TextStyle.COLOR_INDEX_BACKGROUND] = values[1]
        colors[TextStyle.COLOR_INDEX_CURSOR] = values[2]
        view.invalidate()
    }

    override fun logError(tag: String, message: String) {
        Log.e(tag, message)
    }

    override fun logWarn(tag: String, message: String) {
        Log.w(tag, message)
    }

    override fun logInfo(tag: String, message: String) {
        Log.i(tag, message)
    }

    override fun logDebug(tag: String, message: String) {
        Log.d(tag, message)
    }

    override fun logVerbose(tag: String, message: String) {
        Log.v(tag, message)
    }

    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
        Log.e(tag, message, e)
    }

    override fun logStackTrace(tag: String, e: Exception) {
        Log.e(tag, "Terminal view error", e)
    }
}


private val URL_REGEX = java.util.regex.Pattern.compile("""(?i)(https?|ftp)://[\w\-._~:/?#\[\]@!$&'()*+,;=%]+""")

// 终端里 URL 后面常跟标点(行尾句号、被括号包裹等), 打开前去掉这些结尾字符
private val URL_TRAILING_TRIM = java.util.regex.Pattern.compile("""[.,;:!?)\]}'"]+$""")

/** The PTY view, not Compose's text input service, owns this IME request. */
class TerminalKeyboard {
    private var target: View? = null
    private val showRequest = Runnable {
        val view = target ?: return@Runnable
        if (view.isAttachedToWindow && view.isShown && view.hasWindowFocus() && view.requestFocus()) {
            view.context.getSystemService(InputMethodManager::class.java)?.showSoftInput(view, 0)
        }
    }

    fun show(view: View) {
        target?.removeCallbacks(showRequest)
        target = view
        view.isFocusableInTouchMode = true
        view.post(showRequest)
    }

    fun dismiss() {
        val view = target ?: return
        target = null
        view.removeCallbacks(showRequest)
        val token = view.windowToken
        // clearFocus alone can immediately refocus the only editor in a window.
        view.isFocusable = false
        view.clearFocus()
        if (token != null) {
            view.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(token, 0)
        }
    }
}
