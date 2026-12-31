package heizige.kk.khatkit.app.core.data.ai.tools

import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceLanguageServiceTest {
    @get:Rule val temp = TemporaryFolder()

    private fun frame(json: String) = "Content-Length: ${json.toByteArray().size}\r\n\r\n$json"

    @Test fun serverReturnsOnlyExactWorkspaceLocations() {
        val response = frame("""{"method":"progress"}""") +
            frame("""{"id":1,"result":{"capabilities":{"workspaceSymbolProvider":true}}}""") +
            frame("""{"id":2,"result":[
            {"name":"工具","location":{"uri":"file:///workspace/src/Test.kt","range":{"start":{"line":5,"character":2}}}},
            {"name":"工具","location":{"uri":"file:///workspace/%2e%2e/secret","range":{"start":{"line":4,"character":1}}}},
            {"name":"工具箱","location":{"uri":"file:///workspace/other.kt"}}]}""")
        val output = ByteArrayOutputStream()
        val result = WorkspaceLsp(response.byteInputStream(), output).lookup("工具").single().jsonObject
        assertEquals(JsonPrimitive("src/Test.kt"), result["path"])
        assertEquals(JsonPrimitive(6), result["line"])
        assertTrue(output.toString("UTF-8").contains("workspace/symbol"))
    }

    @Test fun refusesUnsolicitedRequestsAndOversizedFrames() {
        for (response in listOf("Content-Length: 99999999\r\n\r\n", frame("""{"method":"workspace/applyEdit","id":1}"""))) {
            val output = ByteArrayOutputStream()
            assertTrue(runCatching { WorkspaceLsp(response.byteInputStream(), output).lookup("X") }.isFailure)
            assertFalse(output.toString().contains("applyEdit"))
        }
    }

    @Test fun projectIndexInvalidatesSameSizeChangesAndIgnoresRemovedFiles() {
        val file = temp.newFile("Main.kt").apply { writeText("class First") }
        val modified = file.lastModified()
        fun count(query: String) = (searchProjectSymbols(temp.root, "", query, true, 10)["matches"] as List<*>).size
        assertEquals(1, count("First"))
        file.writeText("class Other")
        file.setLastModified(modified)
        assertEquals(0, count("First"))
        assertEquals(1, count("Other"))
        file.delete()
        assertEquals(0, count("Other"))
    }
}
