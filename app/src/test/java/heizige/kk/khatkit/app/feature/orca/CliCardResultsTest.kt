package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.core.network.McpToolResult
import heizige.kk.khatkit.app.feature.orca.helper.CliCardResults
import java.nio.file.Files
import java.util.Base64
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CliCardResultsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun onlyOwnRegularFilesAreSnapshottedAndReferencesExpire() {
        val files = temp.newFolder("files")
        val results = CliCardResults(files)
        val own = files.resolve("khatkit/store/demo/files").apply { mkdirs() }
        val photo = own.resolve("photo.png").apply { writeText("image") }
        val secret = files.resolve("secret").apply { writeText("private") }
        val link = own.resolve("link")
        Files.createSymbolicLink(link.toPath(), secret.toPath())
        val raw = JsonArray(listOf(photo, secret, link).map { JsonPrimitive(it.absolutePath) })
        val output = results.protect("demo", McpToolResult(raw.toString()))
        val items = Json.parseToJsonElement(output.text).jsonArray
        assertFalse(output.text.contains(files.absolutePath))
        assertEquals("[private file]", items[1].jsonPrimitive.content)
        assertEquals("[private file]", items[2].jsonPrimitive.content)
        val ref = items[0].jsonObject.getValue("ref").jsonPrimitive.content
        photo.writeText("changed")
        val page = Json.parseToJsonElement(results.read(ref, 0).text).jsonObject
        assertEquals("image", String(Base64.getDecoder().decode(page.getValue("base64").jsonPrimitive.content)))
        assertTrue(CliCardResults(files).read(ref, 0).isError)
        assertTrue(results.read(secret.path, 0).isError)
        results.clear()
        assertTrue(results.read(ref, 0).isError)
    }
}
