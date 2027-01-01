package heizige.kk.khatkit.app.feature.settings

import android.app.Application
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.feature.settings.provider.providerSection
import heizige.kk.khatkit.asr.ASRProviderSetting
import heizige.kk.khatkit.asr.sherpa.SherpaModels
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProviderDragTest {
    @get:Rule val compose = createComposeRule()
    private val ids = List(4) { Uuid.random() }
    private val moves = mutableListOf<Pair<Uuid, Uuid>>()
    private var clicks = 0

    private fun center(index: Int) =
        compose.onNodeWithText("row$index").fetchSemanticsNode().boundsInRoot.center

    private fun startDrag(): Float {
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                val state = rememberLazyListState()
                val section = providerSection(state, ids, { it }, { _, from, to -> moves += from to to }) { id, modifier ->
                    MochiListRow(title = "row${ids.indexOf(id)}", modifier = modifier, onClick = { clicks++ })
                }
                LazyColumn(state = state, content = section)
            }
        }
        val start = center(0)
        val height = center(1).y - start.y
        compose.onRoot().performTouchInput {
            down(start)
            advanceEventTime(800)
            moveBy(Offset(0f, height))
        }
        compose.waitForIdle()
        assertEquals(start.y, center(1).y, 2f)
        assertEquals(0, moves.size)
        return height
    }

    @Test fun dragContinuesAcrossRowsAndOnlyCommitsOnceOnRelease() {
        val height = startDrag()
        compose.onRoot().performTouchInput {
            advanceEventTime(500)
            moveBy(Offset(0f, height))
        }
        compose.waitForIdle()
        assertEquals(0, moves.size)
        compose.onRoot().performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(listOf(ids[0] to ids[2]), moves)
            assertEquals(0, clicks)
        }
    }

    @Test fun cancelledGestureRestoresOrderWithoutSavingOrOpeningRow() {
        startDrag()
        compose.onRoot().performTouchInput { cancel() }
        compose.waitForIdle()
        assertEquals(0, moves.size)
        assertEquals(0, clicks)
        check(center(0).y < center(1).y)
    }

    @Test fun speechListShowsModelAndReordersWithoutChangingSelection() {
        val models = SherpaModels.PRESETS.take(3)
        val providers = models.mapIndexed { index, model ->
            ASRProviderSetting.SherpaLocal(name = "row$index", modelId = model.id, modelType = model.type)
        }
        val settings = Settings(asrProviders = providers, selectedASRProviderId = providers.first().id)
        var saved: Settings? = null
        lateinit var subtitle: String
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                subtitle = models.first().localizedDisplayName(LocalContext.current)
                ASRProviderList(settings, { saved = it(settings) }, { error("Unexpected edit") })
            }
        }
        compose.onNodeWithText(subtitle).assertIsDisplayed()
        val first = center(0)
        val second = center(1)
        compose.onRoot().performTouchInput {
            down(first)
            advanceEventTime(800)
            moveTo(second)
        }
        compose.waitForIdle()
        assertEquals(null, saved)
        compose.onRoot().performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(listOf(providers[1], providers[0], providers[2]), saved?.asrProviders)
            assertEquals(settings.selectedASRProviderId, saved?.selectedASRProviderId)
        }
    }
}
