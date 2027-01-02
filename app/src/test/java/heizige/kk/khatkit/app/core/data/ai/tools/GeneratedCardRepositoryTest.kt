package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.engine.RustScriptEngine
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GeneratedCardRepositoryTest {
    @get:Rule val temp = TemporaryFolder()
    private val js = LocalProgram("javascript", "return {value: args.x + 1};")
    private val first = LocalVersion("increment", "1.0.0", "Increment x", js.language, js.digest)

    @Test fun pausedToolStaysPrivateAcrossReopenRevertAndVersionChanges() {
        val directory = temp.newFolder()
        val repo = GeneratedCardRepository(directory)
        repo.install(first, null, js)
        val original = repo.list().single()
        repo.setEnabled(original, false)
        val paused = GeneratedCardRepository(directory).list().single()
        assertFalse(paused.enabled)
        assertThrows(IllegalArgumentException::class.java) { repo.resolve(paused.current) }
        assertThrows(IllegalArgumentException::class.java) { repo.setEnabled(original, true) }
        repo.install(first.copy(version = "1.1.0"), paused.current.revision, js)
        assertFalse(repo.list().single().enabled)
        repo.revert(repo.list().single())
        assertFalse(repo.list().single().enabled)
        repo.setEnabled(repo.list().single(), true)
        assertThrows(IllegalArgumentException::class.java) { repo.resolve(first) }
        assertEquals(js, repo.resolve(repo.list().single().current))
    }

    @Test fun installIsIsolatedAndStaleApprovalsCannotReplaceOrInvoke() {
        val directory = temp.newFolder()
        val repo = GeneratedCardRepository(directory)
        val other = GeneratedCardRepository(temp.newFolder())
        repo.install(first, null, js)
        assertEquals(js, GeneratedCardRepository(directory).resolve(first))
        assertTrue(other.list().isEmpty())
        assertThrows(IllegalArgumentException::class.java) { other.resolve(first) }
        val wrong = first.copy(version = "1.0.1")
        assertThrows(IllegalArgumentException::class.java) {
            repo.install(wrong, first.revision, js.copy(source = "return 42;"))
        }
        assertEquals(js, repo.resolve(first))
        val lua = LocalProgram("lua", "return {value=args.x + 1}")
        val next = LocalVersion(first.name, "1.1.0", first.purpose, lua.language, lua.digest)
        repo.install(next, first.revision, lua)
        assertEquals(lua, repo.resolve(next))
        assertThrows(IllegalArgumentException::class.java) { repo.resolve(first) }
        assertThrows(IllegalArgumentException::class.java) { repo.install(wrong, first.revision, js) }
        repo.revert(repo.list().single())
        val restored = repo.list().single().current
        assertEquals(js, repo.resolve(restored))
        assertNotEquals(restored.revision, first.revision)
        repo.uninstall(restored)
        assertTrue(repo.list().isEmpty())
        assertThrows(IllegalArgumentException::class.java) { repo.resolve(restored) }
    }

    @Test fun invalidIdentityAndChangedBytesFailClosed() {
        val directory = temp.newFolder()
        val repo = GeneratedCardRepository(directory)
        assertThrows(IllegalArgumentException::class.java) { repo.install(first.copy(name = "../a"), null, js) }
        assertThrows(IllegalArgumentException::class.java) { repo.install(first.copy(version = "../1"), null, js) }
        repo.install(first, null, js)
        directory.resolve("cards/increment/1.0.0/main.js").writeText("return 1;")
        assertThrows(IllegalArgumentException::class.java) { repo.resolve(first) }
    }

    @Test fun installedCodeAcceptsNewInputsWithoutCapturedDefaults() {
        val lib = System.getenv("KHATKIT_NATIVE_LIB")
        assumeNotNull(lib)
        System.load(lib!!)
        val repo = GeneratedCardRepository(temp.newFolder())
        repo.install(first, null, js)
        for (x in listOf(3, 97)) {
            val engine = RustScriptEngine.create(RustScriptEngine.KIND_JS)
            try {
                val actual = engine.eval(repo.resolve(first).source, mapOf("x" to x)).getOrThrow()
                assertEquals(x + 1, (actual["value"] as Number).toInt())
            } finally {
                engine.close()
            }
        }
    }
}
