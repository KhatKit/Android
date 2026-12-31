package heizige.kk.khatkit.app.feature.orca.helper

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CliFileCompletionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun onlyReplaceTheCurrentToken() {
        assertNull(cliFileQuery("foo@example.com"))
        assertNull(cliFileQuery("read @test now"))
        assertEquals("示", cliFileQuery("打开 @示"))
        assertEquals("打开 \"src/示 例.kt\" ", completeCliFile("打开 @示", "src/示 例.kt"))
    }

    @Test fun skipLinksAndGeneratedNames() = runBlocking {
        val root = folder.newFolder("project").toPath().toRealPath()
        val outside = folder.newFolder("external").toPath()
        Files.createFile(outside.resolve("secret.kt"))
        Files.createSymbolicLink(root.resolve("linked"), outside)
        Files.createSymbolicLink(root.resolve("alias.kt"), outside.resolve("secret.kt"))
        Files.createFile(Files.createDirectory(root.resolve("build")).resolve("ignore.kt"))
        Files.createFile(root.resolve(".hidden.kt"))
        Files.createFile(root.resolve("line\nbreak.kt"))
        Files.createFile(Files.createDirectory(root.resolve("src")).resolve("示 例.kt"))
        assertEquals(listOf("src/示 例.kt"), cliFileMatches(root, "KT"))
    }
}
