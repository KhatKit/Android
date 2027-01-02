package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.ui.UIMessagePart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException

class FolderFileToolsTest {
    private val files = mutableMapOf("a.txt" to "猫😀", "sub/b.txt" to "second")
    private var allowed = true
    private var deny = false
    private var failPublish = false
    private val tree = object : AgentFileTree {
        override val root = TreeEntry("", "", true, null)
        override fun children(parent: TreeEntry, limit: Int): List<TreeEntry> = buildList {
            if (parent == root) add(TreeEntry("sub", "sub", true, null))
            for ((path, value) in files) if (path.substringBeforeLast('/', "") == parent.id) {
                add(TreeEntry(path, path.substringAfterLast('/'), false, value.encodeToByteArray().size.toLong()))
            }
        }
        override fun read(file: TreeEntry) = files.getValue(file.id).encodeToByteArray()
        override fun stage(parent: TreeEntry, name: String, bytes: ByteArray): TreeEntry {
            val id = "${parent.id}/$name".trimStart('/')
            check(id !in files)
            files[id] = bytes.decodeToString()
            return TreeEntry(id, name, false, bytes.size.toLong())
        }
        override fun rename(file: TreeEntry, name: String): TreeEntry {
            if (failPublish && file.name.startsWith("KhatKit-stage-")) throw IOException()
            val id = (file.id.substringBeforeLast('/', "") + "/" + name).trimStart('/')
            check(id !in files)
            files[id] = checkNotNull(files.remove(file.id))
            return file.copy(id = id, name = name)
        }
        override fun discardStage(file: TreeEntry) { files.remove(file.id) }
    }

    private val original = createDeviceFileTools(File("."), emptyList(), { false }, { "message" })
    private fun tools(token: String = "grant") =
        createFolderTools(original, FolderGrant(token, "primary:Demo"), { tree }, { allowed }, { deny })
    private fun tool(name: String) = tools().single { it.name == name }

    private suspend fun batchReview(): JsonElement {
        val hash = call(DEVICE_FILE_READ, "folder:/a.txt").requiredString("sha256")
        val input = buildJsonObject {
            putJsonArray("operations") {
                addJsonObject {
                    put("path", "folder:/new.txt"); put("action", "write")
                    put("expected_sha256", "absent"); put("text", "new")
                }
                addJsonObject {
                    put("path", "folder:/a.txt"); put("action", "delete"); put("expected_sha256", hash)
                }
            }
        }
        val review = requireNotNull(tool(DEVICE_FILE_BATCH).prepareReview).invoke(input)
        assertTrue(review.requiresApproval)
        assertEquals(2, review.input.jsonObject.getValue("preview").jsonArray.size)
        return review.input
    }

    private suspend fun batchExecute(input: JsonElement): JsonObject {
        val result = tool(DEVICE_FILE_BATCH).execute(input).single() as UIMessagePart.Text
        return Json.parseToJsonElement(result.text).jsonObject
    }

    @Test fun preflightRechecksEntireBatchBeforeFirstWrite() = runBlocking {
        val before = files.toMap()
        val review = batchReview()
        assertEquals(before, files)
        deny = true
        assertEquals("POLICY_DENIED", batchExecute(review).string("error"))
        assertEquals(before, files)
        deny = false
        files["a.txt"] = "changed"
        assertEquals("VERSION_CONFLICT", batchExecute(review).string("error"))
        assertFalse("new.txt" in files)
    }

    @Test fun onlyReviewedBatchPublishesAndReportsRecovery() = runBlocking {
        val review = batchReview()
        val edited = review.toString().replace("\"new\"", "\"changed\"")
        assertEquals("VERSION_CONFLICT", batchExecute(Json.parseToJsonElement(edited)).string("error"))
        assertFalse("new.txt" in files)
        val results = batchExecute(review).getValue("completed").jsonArray
        assertEquals("new", files["new.txt"])
        assertFalse("a.txt" in files)
        assertEquals("猫😀", files[results[1].jsonObject.requiredString("recovery_path").removePrefix("folder:/")])
    }
    @Test fun acceptsLocalSubtreesOnly() {
        assertTrue(validTreeRoot("primary:Download/演示"))
        for (id in listOf("primary:", "primary:Android/data", "primary:../folder", "volume", ":dir", "primary:x//y")) {
            assertFalse(validTreeRoot(id))
        }
    }
    private suspend fun call(name: String, path: String, block: JsonObjectBuilder.() -> Unit = {}): JsonObject {
        val input = buildJsonObject { put("path", path); block() }
        val tool = tool(name)
        val review = requireNotNull(tool.prepareReview).invoke(input)
        assertTrue(review.requiresApproval && tool.needsApproval(review.input))
        assertEquals("primary:Demo", review.input.jsonObject.getValue("selected_folder").jsonObject.string("directory"))
        return Json.parseToJsonElement((tool.execute(review.input).single() as UIMessagePart.Text).text).jsonObject
    }

    @Test fun pagedSearchAndReadAreScopedToTheFolder() = runBlocking {
        val first = call(DEVICE_FILE_SEARCH, "folder:/") { put("query", ".TXT"); put("limit", 1) }
        assertEquals("1", first.string("next_offset"))
        val second = call(DEVICE_FILE_SEARCH, "folder:/") { put("query", ".txt"); put("offset", 1) }
        assertEquals("folder:/sub/b.txt", second.getValue("entries").jsonArray.single().jsonObject.string("path"))
        assertEquals("猫", call(DEVICE_FILE_READ, "folder:/a.txt") { put("limit", 4) }.string("text"))
        assertEquals("😀", call(DEVICE_FILE_READ, "folder:/a.txt") { put("offset", 3) }.string("text"))
    }

    @Test fun createConflictAndGuardedReplacement() = runBlocking {
        suspend fun write(expected: String) = call(DEVICE_FILE_WRITE, "folder:/new.txt") {
            put("expected_sha256", expected); put("text", "updated")
        }
        val created = write("absent")
        assertEquals("updated", files["new.txt"])
        assertEquals("VERSION_CONFLICT", write("absent").string("error"))
        files["new.txt"] = "external"
        assertEquals("VERSION_CONFLICT", write(created.requiredString("sha256")).string("error"))
        val hash = call(DEVICE_FILE_READ, "folder:/new.txt").requiredString("sha256")
        val backup = write(hash).requiredString("recovery_path")
        assertEquals("external", files[backup.removePrefix("folder:/")])
        assertEquals("updated", files["new.txt"])
    }

    @Test fun copyRenameDeleteAndRestore() = runBlocking {
        val hash = call(DEVICE_FILE_READ, "folder:/a.txt").requiredString("sha256")
        suspend fun move(from: String, to: String, copy: Boolean = false) = call(DEVICE_FILE_MOVE, from) {
            put("destination", to); put("copy", copy); put("expected_sha256", hash)
        }
        assertEquals("DESTINATION_EXISTS", move("folder:/a.txt", "folder:/sub/b.txt").string("error"))
        assertEquals("true", move("folder:/a.txt", "folder:/sub/c.txt", true).string("ok"))
        assertEquals("猫😀", files["a.txt"])
        assertEquals("猫😀", files["sub/c.txt"])
        assertEquals("true", move("folder:/sub/c.txt", "folder:/sub/renamed.txt").string("ok"))
        val result = call(DEVICE_FILE_DELETE, "folder:/sub/renamed.txt") { put("expected_sha256", hash) }
        assertFalse("sub/renamed.txt" in files)
        assertEquals("true", move(result.requiredString("recovery_path"), "folder:/sub/restored.txt").string("ok"))
        assertEquals("猫😀", files["sub/restored.txt"])
    }

    @Test fun failedPublishRollsBackAndCleansStage() = runBlocking {
        val before = files.toMap()
        val hash = call(DEVICE_FILE_READ, "folder:/a.txt").requiredString("sha256")
        failPublish = true
        val result = call(DEVICE_FILE_WRITE, "folder:/a.txt") { put("expected_sha256", hash); put("text", "replacement") }
        assertEquals("FILE_OPERATION_FAILED", result.string("error"))
        assertEquals(before, files)
    }

    @Test fun moveAcrossFoldersChecksAndKeepsRecoveryCopy() = runBlocking {
        val hash = call(DEVICE_FILE_READ, "folder:/a.txt").requiredString("sha256")
        val result = call(DEVICE_FILE_MOVE, "folder:/a.txt") {
            put("destination", "folder:/sub/new.txt"); put("expected_sha256", hash)
        }
        assertFalse("a.txt" in files)
        assertEquals("猫😀", files["sub/new.txt"])
        assertEquals("猫😀", files[result.requiredString("recovery_path").removePrefix("folder:/")])
    }

    @Test fun refuseUnreviewedRevokedRedirectedAndOutOfScopeEffects() = runBlocking {
        val before = files.toMap()
        val tool = tool(DEVICE_FILE_DELETE)
        val hash = call(DEVICE_FILE_READ, "folder:/a.txt").requiredString("sha256")
        val input = buildJsonObject { put("path", "folder:/a.txt"); put("expected_sha256", hash) }
        val review = requireNotNull(tool.prepareReview).invoke(input)
        assertTrue(tool.execute(input).toString().contains("PERMISSION_REVOKED"))
        val replaced = tools("new").single { it.name == DEVICE_FILE_DELETE }
        assertTrue(replaced.execute(review.input).toString().contains("PERMISSION_REVOKED"))
        deny = true
        assertTrue(tool.execute(review.input).toString().contains("POLICY_DENIED"))
        deny = false
        for (path in listOf("/tmp/file", "folder:/../file", "folder:/sub//file", "folder:/", "folder:/sub\\file")) {
            assertEquals("INVALID_ARGUMENT", call(DEVICE_FILE_DELETE, path) { put("expected_sha256", hash) }.string("error"))
        }
        allowed = false
        assertTrue(tool.execute(review.input).toString().contains("PERMISSION_REVOKED"))
        assertEquals(before, files)
    }
}
