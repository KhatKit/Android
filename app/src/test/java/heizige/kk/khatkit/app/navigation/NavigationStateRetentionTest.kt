package heizige.kk.khatkit.app.navigation

import android.app.Application
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.mochiGlassMaterials

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavigationStateRetentionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `scroll and sheet opened during return survive window glass resuming`() {
        lateinit var navigator: MochiNavigator
        lateinit var list: LazyListState
        lateinit var sheet: MochiSheetState
        var dismissals = 0
        compose.setContent {
            MochiTheme(colors = darkColorScheme(), materials = mochiGlassMaterials(), systemBarAppearance = false) {
                navigator = rememberMochiNavigator("home")
                SharedTransitionLayout {
                    MochiNavHost(
                        navigator = navigator,
                        windowGlass = mochiWindowGlassEnabled(null, navigator.isTransitioning),
                    ) { route ->
                        if (route == "home") {
                            list = rememberLazyListState()
                            sheet = rememberMochiSheetState()
                            LazyColumn(state = list) {
                                items(100) { Spacer(Modifier.size(72.dp)) }
                            }
                            MochiSheet(state = sheet, onDismiss = { dismissals++ }) {
                                Spacer(Modifier.size(72.dp))
                            }
                        }
                    }
                }
            }
        }
        val originalList = compose.runOnIdle { list }
        val originalSheet = compose.runOnIdle { sheet }
        compose.runOnIdle { navigator.push("detail") }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { navigator.pop() }
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle {
            list.requestScrollToItem(15)
            sheet.show()
        }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle {
            assertTrue(navigator.isTransitioning)
            assertEquals(15, list.firstVisibleItemIndex)
            assertTrue(sheet.isVisible)
        }
        compose.mainClock.autoAdvance = true
        compose.runOnIdle {
            assertFalse(navigator.isTransitioning)
            assertEquals(0, dismissals)
            assertEquals(15, list.firstVisibleItemIndex)
            assertTrue(sheet.isVisible)
            assertSame(originalList, list)
            assertSame(originalSheet, sheet)
        }
    }
}
