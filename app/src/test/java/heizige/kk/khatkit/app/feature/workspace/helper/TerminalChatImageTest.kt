package heizige.kk.khatkit.app.feature.workspace.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.components.ai.voiceDraftText
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryTurn
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import heizige.kk.khatkit.app.feature.orca.data.parseCliModels
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.Base64

class TerminalChatImageTest {
    @get:Rule val temp = TemporaryFolder()
    private val source by lazy { temp.newFolder("uploads") }
    private val first by lazy { temp.newFolder("tab-a") }
    private val second by lazy { temp.newFolder("tab-b") }
    private val bridge by lazy { CliImageBridge(source, first) }
    private val model = CliModel("test/vision", "Test", "test", imageInput = true)
    private val bytes = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=",
    )
    private fun image(file: File = source.resolve("a b [x];\$a.jpg")) =
        UIMessagePart.Image(file.apply { writeBytes(bytes) }.toURI().toString())

    @Test fun isolatedMountContainsOnlySelectedImagesAndNeverAndroidPaths() {
        val selected = image()
        image(source.resolve("private.png"))
        val batch = bridge.prepare(OrcaCli.OpenCode, listOf(selected), "describe")
        assertTrue(batch.wire.matches(Regex("""Read image: /kk-images/[0-9a-f]{16}\.png \| describe""")))
        assertEquals("describe", cliDisplayQuestion(batch.wire))
        assertEquals(1, first.listFiles()!!.size)
        assertTrue(batch.files.single().readBytes().contentEquals(bytes))
        assertTrue(second.listFiles()!!.isEmpty())
        val gemini = CliImageBridge(source, second).prepare(OrcaCli.Gemini, listOf(selected), "")
        assertTrue(gemini.wire.startsWith("Read image: @/kk-images/"))
        assertFalse(gemini.wire.contains(source.path))
        assertTrue(gemini.files.single().parentFile == second)
        assertFalse(cliDisplayQuestion(gemini.wire).contains(CLI_IMAGE_MOUNT))
    }

    @Test fun invalidAndUnselectedContentIsRejectedAndPartialBatchRolledBack() {
        val outside = temp.newFile("private.png")
        val good = image()
        val external = image(outside)
        val link = Files.createSymbolicLink(source.resolve("link.png").toPath(), outside.toPath()).toFile()
        val text = source.resolve("text.png").apply { writeText("not an image, regardless of extension") }
        for (bad in listOf(external, UIMessagePart.Image(link.toURI().toString()), UIMessagePart.Image(text.toURI().toString()),
            UIMessagePart.Image("content://image/42"), UIMessagePart.Image("https://example.org/image.png"))) {
            assertTrue(runCatching { bridge.prepare(OrcaCli.Claude, listOf(good, bad), "caption") }.isFailure)
            assertTrue(first.listFiles()!!.isEmpty())
        }
        assertTrue(runCatching { bridge.prepare(OrcaCli.Claude, List(5) { good }, "") }.isFailure)
        assertTrue(runCatching { bridge.prepare(OrcaCli.Claude, listOf(good), "first\rsecond") }.isFailure)
        assertTrue(runCatching { bridge.prepare(OrcaCli.Claude, listOf(good), "a".repeat(4000)) }.isFailure)
        assertTrue(first.listFiles()!!.isEmpty())
    }

    @Test fun visionFlagsUseActiveModelAndDoNotFallBackToOtherProviders() {
        val models = parseCliModels(OrcaCli.OpenCode, """
            {"id":"one/a","name":"Same","variants":[],"image":true}
            {"id":"two/a","name":"Same","variants":[],"image":false}
            {"id":"two/b","name":"Undefined","variants":[]}
        """.trimIndent())
        assertEquals(ImageSupport.Supported, models.imageSupport("one/a", "Same"))
        assertEquals(ImageSupport.Unsupported, models.imageSupport("two/a", "Same"))
        assertEquals(ImageSupport.Unknown, models.imageSupport(null, "Same"))
        assertEquals(ImageSupport.Unknown, models.imageSupport("two/b", "Undefined"))
        assertEquals(ImageSupport.Unknown, models.imageSupport("other/b", "Same"))
    }

    private val writes = mutableListOf<String>()
    private var typed = ""
    private val profile = OrcaCli.OpenCode.fixtureProfile()
    private fun session() = TerminalChatSession(
        screen = { TerminalFrame("┃ $typed", "┃ $typed", 2, profile, above = "", below = "┃ Build · Test OpenCode") },
        running = { true }, paste = { typed = it; writes += it }, enter = { writes += "enter"; typed = "" },
        cli = OrcaCli.OpenCode, images = bridge,
    )

    @Test fun noImplicitDowngradeToPlainTextAndUnknownRequiresConfirmation() = runBlocking {
        val chat = session()
        chat.edit("draft")
        chat.setModels(listOf(model.copy(imageInput = false)))
        assertFalse(chat.sendWithImages(listOf(image()), true) { true })
        chat.setModels(listOf(model.copy(imageInput = null)))
        assertFalse(chat.sendWithImages(listOf(image()), false) { true })
        assertEquals("draft", chat.state.value.draft)
        assertTrue(writes.isEmpty())
        assertTrue(first.listFiles()!!.isEmpty())
        assertTrue(chat.sendWithImages(listOf(image()), true) { true })
        assertEquals("enter", writes.last())
    }

    @Test fun sendWithImageOnlyKeepsPreviewWhenHistoryReplacesTheFrame() = runBlocking {
        val chat = session()
        val part = image()
        chat.setModels(listOf(model))
        assertTrue(chat.sendWithImages(listOf(part), false) { true })
        val wire = writes.first()
        assertTrue(wire.startsWith("Read image: /kk-images/"))
        assertEquals(listOf(wire), chat.questions())
        chat.restore(CliHistoryEntry(OrcaCli.OpenCode, "ses_photo", "photo", 1, listOf(CliHistoryTurn(wire, "answer"))))
        val messages = chat.state.value.conversation.messageNodes.map { it.currentMessage }
        assertEquals(listOf(part), messages.first().parts)
        assertEquals("answer", messages.last().toText())
        assertTrue(messages.none { it.toText().contains(CLI_IMAGE_MOUNT) })
    }

    @Test fun voiceTranscriptionRemainsOneDraftAndNeverWritesToTheTerminal() {
        val chat = session()
        val text = voiceDraftText("已有", "第一句\r\n第二句\t第三句", terminal = true)
        assertEquals("已有 第一句 第二句 第三句", text)
        chat.editor.setMessageText(text)
        assertEquals(text, chat.editor.textContent.text.toString())
        assertTrue(writes.isEmpty())
        assertEquals("a\nb", voiceDraftText("", "a\nb", terminal = false))
    }

    @Test fun changingModelBetweenPasteAndEnterCancelsTheImageAndRetainsDraft() = runBlocking {
        var active = "Test"
        val chat = TerminalChatSession(
            screen = { TerminalFrame("┃ $typed", "┃ $typed", 2, profile, above = "", below = "┃ Build · $active OpenCode") },
            running = { true }, paste = { typed = it; active = "TextOnly" }, enter = { writes += "enter" },
            cli = OrcaCli.OpenCode, images = bridge,
        )
        chat.setModels(listOf(model, model.copy(id = "text", label = "TextOnly", imageInput = false)))
        chat.edit("look")
        assertFalse(chat.sendWithImages(listOf(image()), false) { true })
        assertTrue(writes.isEmpty())
        assertTrue(first.listFiles()!!.isEmpty())
        assertEquals("look", chat.state.value.draft)
    }

    @Test fun changeOfTabDuringCopyCancelsWithoutWritingAndKeepsTheDraft() = runBlocking {
        val chat = session()
        chat.edit("draft")
        chat.setModels(listOf(model))
        var calls = 0
        assertFalse(chat.sendWithImages(listOf(image()), false) { ++calls == 1 })
        assertTrue(writes.isEmpty())
        assertTrue(first.listFiles()!!.isEmpty())
        assertEquals("draft", chat.state.value.draft)
    }
}
