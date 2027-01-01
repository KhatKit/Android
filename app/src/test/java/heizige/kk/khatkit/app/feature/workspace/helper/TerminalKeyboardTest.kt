package heizige.kk.khatkit.app.feature.workspace.helper

import android.app.Activity
import heizige.kk.khatkit.plugins.terminal.TerminalKeyboard
import android.app.Application
import android.os.Looper
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class TerminalKeyboardTest {
    @Test fun dismissReleasesNativeFocusAndCancelsQueuedReopen() {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            controller.windowFocusChanged(true)
            val activity = controller.get()
            val editor = EditText(activity)
            activity.setContentView(editor)
            val ime = shadowOf(activity.getSystemService(InputMethodManager::class.java))
            val keyboard = TerminalKeyboard()
            val main = shadowOf(Looper.getMainLooper())
            keyboard.show(editor)
            main.idle()
            assertTrue(editor.hasFocus())
            assertTrue(ime.isSoftInputVisible)
            keyboard.show(editor)
            keyboard.dismiss()
            main.idle()
            assertFalse(editor.hasFocus())
            assertFalse(ime.isSoftInputVisible)
            keyboard.show(editor)
            main.idle()
            assertTrue(ime.isSoftInputVisible)
            keyboard.dismiss()
        }
    }
}
