package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import heizige.kk.khatkit.app.core.data.datastore.AsrSetupIssue
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.getSelectedASRProvider
import heizige.kk.khatkit.app.core.data.datastore.recoverLocalModel
import heizige.kk.khatkit.app.core.data.datastore.withSavedASRProvider
import heizige.kk.khatkit.app.core.ui.context.LocalASRState
import heizige.kk.khatkit.app.core.ui.hooks.CustomAsrState
import heizige.kk.khatkit.app.core.ui.hooks.rememberCustomAsrState
import heizige.kk.khatkit.app.feature.chat.components.ai.VoiceInputSetupDialog
import heizige.kk.khatkit.asr.ASRProviderSetting
import heizige.kk.khatkit.asr.sherpa.SherpaModels
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w320dp-h720dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VoiceInputSetupTest {
    @get:Rule val compose = createComposeRule()

    @Test fun localModelRecoveryRequiresOneInstalledPresetAndRestoresItsType() {
        val empty = ASRProviderSetting.SherpaLocal(threads = 4)
        val preset = SherpaModels.PRESETS.first { it.streaming }
        assertSame(empty, empty.recoverLocalModel { false })
        assertSame(empty, empty.recoverLocalModel { true })
        val recovered = empty.recoverLocalModel { it == preset.id }
        assertEquals(empty.copy(modelId = preset.id, modelType = preset.type), recovered)
        assertSame(recovered, recovered.recoverLocalModel { error("Should not scan an explicit selection") })
    }

    @Test fun configuredLocalProviderReplacesOnlyIncompleteSelections() {
        val cloud = ASRProviderSetting.OpenAIRealtime()
        val local = ASRProviderSetting.SherpaLocal(modelId = SherpaModels.PRESETS.first().id)
        val empty = ASRProviderSetting.SherpaLocal()
        var settings by mutableStateOf(Settings(asrProviders = listOf(cloud), selectedASRProviderId = cloud.id))
        val client = OkHttpClient()
        lateinit var observed: CustomAsrState
        compose.setContent {
            val asr = rememberCustomAsrState(settings.getSelectedASRProvider(), client)
            SideEffect { observed = asr }
        }
        compose.runOnIdle {
            assertEquals(AsrSetupIssue.API_KEY, observed.setupIssue)
            settings = settings.withSavedASRProvider(local)
        }
        compose.runOnIdle {
            assertSame(local, settings.getSelectedASRProvider())
            assertNull(observed.setupIssue)
            assertTrue(observed.state.value.isAvailable)
            assertSame(cloud, settings.copy(selectedASRProviderId = cloud.id).getSelectedASRProvider())
            val previous = settings.copy(asrProviders = listOf(empty, local.copy(modelId = "")), selectedASRProviderId = empty.id)
            val edited = previous.withSavedASRProvider(local)
            assertSame(local, edited.getSelectedASRProvider())
            assertEquals(listOf(empty, local), edited.asrProviders)
            val ready = cloud.copy(apiKey = "test")
            val configured = Settings(asrProviders = listOf(ready), selectedASRProviderId = ready.id)
            assertSame(ready, configured.withSavedASRProvider(local).getSelectedASRProvider())
        }
    }

    @Test fun providerAndObservedFlowChangeTogetherWithoutReopeningChat() {
        val client = OkHttpClient()
        val cloud = ASRProviderSetting.OpenAITranscribe(apiKey = "  ")
        val other = ASRProviderSetting.DashScope(apiKey = "test")
        val local = ASRProviderSetting.SherpaLocal()
        var settings by mutableStateOf(Settings())
        lateinit var observed: CustomAsrState
        var available = false
        compose.setContent {
            val asr = rememberCustomAsrState(settings.getSelectedASRProvider(), client)
            CompositionLocalProvider(LocalASRState provides asr) {
                val current = LocalASRState.current
                val state = key(current) { current.state.collectAsState() }.value
                SideEffect {
                    observed = current
                    available = state.isAvailable
                }
            }
        }
        compose.runOnIdle {
            assertEquals(AsrSetupIssue.SERVICE, observed.setupIssue)
            assertFalse(available)
            settings = settings.copy(asrProviders = listOf(other, cloud), selectedASRProviderId = cloud.id)
        }
        compose.runOnIdle {
            assertEquals(AsrSetupIssue.API_KEY, observed.setupIssue)
            assertFalse(available)
            settings = settings.copy(asrProviders = listOf(other, cloud.copy(apiKey = "test")))
        }
        val configured = compose.runOnIdle {
            assertNull(observed.setupIssue)
            assertTrue(available)
            settings = settings.copy(asrProviders = settings.asrProviders.reversed())
            observed
        }
        compose.runOnIdle {
            assertSame(configured, observed)
            settings = settings.copy(asrProviders = listOf(local), selectedASRProviderId = local.id)
        }
        compose.runOnIdle {
            assertEquals(AsrSetupIssue.LOCAL_MODEL, observed.setupIssue)
            assertFalse(available)
            settings = settings.copy(asrProviders = listOf(local.copy(modelId = "test")))
        }
        compose.runOnIdle {
            assertNull(observed.setupIssue)
            assertTrue(available)
            assertNotSame(configured.state, observed.state)
        }
    }

    @Test fun setupDialogOffersCancelAndOneSettingsActionOnlyWhenNeeded() {
        var visible by mutableStateOf(true)
        var issue by mutableStateOf<AsrSetupIssue?>(null)
        var navigations = 0
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                VoiceInputSetupDialog(visible, issue, { visible = false }, { navigations++ })
            }
        }
        compose.onNodeWithText("设置语音输入").assertDoesNotExist()
        compose.runOnIdle { issue = AsrSetupIssue.API_KEY }
        compose.onNodeWithText("API 密钥", substring = true).assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle {
            assertFalse(visible)
            assertEquals(0, navigations)
            issue = AsrSetupIssue.LOCAL_MODEL
            visible = true
        }
        compose.onNodeWithText("本地识别", substring = true).assertIsDisplayed()
        compose.onNodeWithText("前往设置").performClick()
        compose.runOnIdle {
            assertFalse(visible)
            assertEquals(1, navigations)
        }
    }
}
