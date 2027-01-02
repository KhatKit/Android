package heizige.kk.khatkit.app.feature.automation

import android.app.Application
import android.app.Dialog
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import heizige.kk.khatkit.app.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ApprovalButtonsTest {
    @get:Rule val compose = createComposeRule()
    private val request = mutableStateOf(1)
    private val active = mutableStateOf(true)
    private val answers = mutableListOf<String>()

    private fun label(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun showButtons(systemWindow: Boolean, oneShot: Boolean = false) {
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                val id = request.value
                key(id) {
                    ApprovalButtons(
                        systemWindow = systemWindow,
                        oneShot = oneShot,
                        active = active.value,
                        onApprove = { answers += "allow $id" },
                        onDeny = { answers += "deny $id" },
                        onRemember = { answers += "remember $id" },
                    )
                }
            }
        }
    }

    @Test
    fun approvalWorksInServiceWindowWithoutActivity() {
        val controller = Robolectric.buildService(AutomationOverlayService::class.java).create()
        val service = controller.get()
        val manager = service.getSystemService(WindowManager::class.java)
        val window = service.createOverlayWindow()
        try {
            window.setContentView(ComposeView(service).apply {
                setContent {
                    MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                        ApprovalButtons(
                            systemWindow = true,
                            active = true,
                            onApprove = { answers += "allow" },
                            onDeny = { answers += "deny" },
                            onRemember = { answers += "remember" },
                        )
                    }
                }
            })
            window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            manager.addView(window.decorView, window.attributes)
            // Match attachOverlay after WindowManager accepts the view.
            (service.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.RESUMED
            compose.onNodeWithContentDescription(label(R.string.approval_allow)).performClick()
            compose.runOnIdle { assertEquals(listOf("allow"), answers) }
        } finally {
            if (window.decorView.isAttachedToWindow) manager.removeViewImmediate(window.decorView)
            controller.destroy()
        }
    }

    @Test
    fun externalLongPressWaitsForAnExplicitChoice() {
        showButtons(systemWindow = true)
        compose.onNodeWithContentDescription(label(R.string.approval_allow)).performTouchInput { longClick() }
        compose.onNodeWithText(label(R.string.approval_allow_once)).assertExists()
        compose.runOnIdle { assertEquals(emptyList<String>(), answers) }
        compose.onNodeWithText(label(R.string.approval_allow_ten_minutes)).performClick()
        compose.runOnIdle { assertEquals(listOf("remember 1"), answers) }
    }

    @Test
    fun exitingOverlayClosesMenuAndIgnoresTaps() {
        showButtons(systemWindow = true)
        val allow = compose.onNodeWithContentDescription(label(R.string.approval_allow))
        allow.performTouchInput { longClick() }
        compose.onNodeWithText(label(R.string.approval_allow_once)).assertExists()
        compose.runOnIdle { active.value = false }
        compose.onNodeWithText(label(R.string.approval_allow_once)).assertDoesNotExist()
        allow.performTouchInput { click() }
        compose.runOnIdle { assertEquals(emptyList<String>(), answers) }
    }

    @Test
    fun overlayDecorWrapsContentWithoutDialogInsets() {
        compose.runOnIdle {
            val context = RuntimeEnvironment.getApplication()
            val window = requireNotNull(Dialog(context, R.style.Theme_KhatKit_AutomationOverlay).window)
            window.setContentView(View(context), ViewGroup.LayoutParams(240, 68))
            val limit = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST)
            window.decorView.measure(limit, limit)
            assertEquals(240, window.decorView.measuredWidth)
            assertEquals(68, window.decorView.measuredHeight)
        }
    }

    @Test
    fun externalMenuDisappearsWhenRequestChanges() {
        showButtons(systemWindow = true)
        compose.onNodeWithContentDescription(label(R.string.approval_allow)).performTouchInput { longClick() }
        compose.onNodeWithText(label(R.string.approval_allow_once)).assertExists()
        compose.runOnIdle { request.value++ }
        compose.onNodeWithText(label(R.string.approval_allow_once)).assertDoesNotExist()
        compose.onNodeWithContentDescription(label(R.string.approval_deny)).performClick()
        compose.runOnIdle { assertEquals(listOf("deny 2"), answers) }
    }

    @Test fun externalTapAllowsOnce() = tapAllowsOnce(systemWindow = true)
    @Test fun inAppTapAllowsOnce() = tapAllowsOnce(systemWindow = false)

    @Test fun isolatedRequestHasNoRememberMenu() {
        showButtons(systemWindow = true, oneShot = true)
        compose.onNodeWithContentDescription(label(R.string.approval_allow_once)).performClick()
        compose.onNodeWithText(label(R.string.approval_allow_ten_minutes)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("allow 1"), answers) }
    }

    private fun tapAllowsOnce(systemWindow: Boolean) {
        showButtons(systemWindow)
        compose.onNodeWithContentDescription(label(R.string.approval_allow)).performClick()
        compose.runOnIdle { assertEquals(listOf("allow 1"), answers) }
    }
}
