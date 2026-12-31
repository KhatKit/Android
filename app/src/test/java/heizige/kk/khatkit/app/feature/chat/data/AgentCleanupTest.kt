package heizige.kk.khatkit.app.feature.chat.data

import java.nio.file.Files
import kotlin.uuid.Uuid
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentCleanupTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun discardOnlyDeletedConversationAcrossParticipants() {
        val root = temp.newFolder()
        val deleted = Uuid.random()
        val kept = Uuid.random()
        val outside = temp.newFolder()
        val project = outside.resolve("$deleted").apply { writeText("keep") }
        val parents = listOf("agent-tasks", "agent-results/a", "agent-results/b")
        parents.forEach { parent ->
            for (id in listOf(deleted, kept)) {
                root.resolve("$parent/$id/children").apply { mkdirs() }.resolve("data").writeText("private")
            }
        }
        Files.createSymbolicLink(root.resolve("agent-tasks/$deleted/link").toPath(), outside.toPath())
        Files.createSymbolicLink(root.resolve("agent-results/link").toPath(), outside.toPath())
        repeat(2) { AgentExecutionJournal.discard(root, deleted) }
        parents.forEach { parent ->
            assertFalse(root.resolve("$parent/$deleted").exists())
            assertTrue(root.resolve("$parent/$kept/children/data").isFile)
        }
        assertTrue(project.isFile)
    }
}
