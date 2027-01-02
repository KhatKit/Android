package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.engine.RustScriptEngine
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GeneratedCardRepositoryTest {
    @get:Rule val temp = TemporaryFolder()
    private val js = LocalProgram("javascript", "return {value: args.x + 1};")
    private val first = LocalVersion("increment", "1.0.0", "Increment x", js.language, js.digest)

    @Test fun saveReviewUsesOnlyHostTrialAndRejectsChangedOrMissingSource() = runBlocking {
        val repo = GeneratedCardRepository(temp.newFolder())
        var trial: LocalTrial? = null
        val tool = GeneratedCardSave("Owner", "id", { true }, repo, { trial }) { error("not WASM") }.tool()
        val input = buildJsonObject {
            put("name", first.name); put("version", first.version); put("purpose", first.purpose)
            put("source", "untrusted")
        }
        val review = requireNotNull(tool.prepareReview)
        suspend fun execute(args: JsonElement): JsonObject {
            val text = (tool.execute(args).single() as UIMessagePart.Text).text
            return Json.parseToJsonElement(text).jsonObject
        }
        val missing = review(input)
        assertFalse(missing.requiresApproval || tool.needsApproval(missing.input))
        assertEquals(deviceError("VERIFIED_TRIAL_REQUIRED"), execute(missing.input))
        fun receipt(code: String) = LocalTrial(UIMessagePart.Tool("trial", "run_script", buildJsonObject {
            put("language", "javascript"); put("code", code)
            putJsonObject("input") { put("x", "private-input") }
        }.toString(), output = listOf(UIMessagePart.Text("""{"value":2}"""))), null, "task")
        trial = receipt(js.source)
        val pending = review(input)
        assertTrue(pending.requiresApproval && tool.needsApproval(pending.input))
        assertEquals(js.source, pending.input.jsonObject.string("source"))
        assertFalse(pending.input.toString().contains("private-input"))
        assertEquals("TRIAL_OR_VERSION_CHANGED", execute(input).string("code"))
        trial = receipt("return {};")
        assertEquals("TRIAL_OR_VERSION_CHANGED", execute(pending.input).string("code"))
        trial = null
        assertEquals("TRIAL_OR_VERSION_CHANGED", execute(pending.input).string("code"))
        assertTrue(repo.list().isEmpty())
        trial = receipt(js.source)
        assertEquals("local__increment", execute(pending.input).string("installed"))
        assertEquals("TRIAL_OR_VERSION_CHANGED", execute(pending.input).string("code"))
        assertEquals(js, repo.resolve(repo.list().single().current))
    }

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
