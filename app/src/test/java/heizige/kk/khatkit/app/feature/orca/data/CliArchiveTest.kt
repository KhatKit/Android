package heizige.kk.khatkit.app.feature.orca.data

import android.app.Application
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.core.data.model.MessageNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CliArchiveTest {
    @Test fun offlineHistoryAndFullTextIndexSurviveRestartWithoutCrossingSessions() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = CliConversationRepository(context)
        val nodes = buildList {
            repeat(100) {
                add(MessageNode.of(UIMessage.user("question $it")))
                val text = if (it == 0) "x".repeat(65532) + "开头定位连续文字😀" + "尾".repeat(720000)
                    else "reply $it " + "code ".repeat(1200)
                add(MessageNode.of(UIMessage.assistant(text)))
            }
        }
        store.save("w", "codex", "a", nodes, 0, false)
        store.save("w", "codex", "b", nodes.take(1), 0, true)
        store.save("w", "claude", "a", nodes.take(2), 0, false)
        val offline = CliConversationRepository(context)
        assertEquals(nodes, offline.load("w", "codex", "a")!!.second)
        assertTrue(offline.load("w", "codex", "b")!!.first.interrupted)
        assertNull(offline.load("other", "codex", "a"))
        assertTrue(offline.search("other", "question").isEmpty())
        assertEquals(2, offline.search("w", "定位连续文字").size)
        assertEquals(nodes.last().id.toString(), offline.search("w", "reply 99").single().node)
        val replaced = nodes.dropLast(1) + MessageNode.of(UIMessage.assistant("new last"))
        offline.save("w", "codex", "a", replaced, 199, false)
        assertTrue(offline.search("w", "reply 99").isEmpty())
        assertEquals(replaced, offline.load("w", "codex", "a")!!.second)
        assertTrue(offline.search("w", "\" OR * :)").isEmpty())
    }
}
