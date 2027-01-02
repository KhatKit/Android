package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.AgentToolRegistry
import heizige.kk.khatkit.app.core.data.ai.needsCatalogueRefresh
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
    private var failBackup = false
    private var failRollback = false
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
            if (failBackup && name.startsWith("KhatKit-recover-")) throw IOException()
            if (failRollback && file.name.startsWith("KhatKit-recover-")) throw IOException()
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

    @Test fun currentDirectoryQueriesDiscoverSelectedRootWithoutDisclosingItsLabel() = runBlocking {
        val registry = AgentToolRegistry(tools(), personal = true)
        val search = registry.visible().single { it.name == "tool_search" }
        for (query in listOf("本次路径有什么文件", "列出当前目录", "已选目录有哪些文件")) {
            val output = search.execute(buildJsonObject { put("query", query) }).single() as UIMessagePart.Text
            assertTrue(output.text.contains(DEVICE_FILE_LIST))
            assertFalse(output.text.contains("primary:Demo"))
        }
        for (name in listOf(DEVICE_FILE_LIST, DEVICE_FILE_READ)) {
            val tool = registry.visible().single { it.name == name }
            val schema = tool.parameters() as InputSchema.Obj
            assertEquals(listOf("path"), schema.required)
            assertTrue(schema.properties.getValue("path").toString().contains("folder:/"))
            assertTrue("limit" in schema.properties && "offset" in schema.properties)
            assertFalse(schema.toString().contains("primary:Demo"))
            if (name == DEVICE_FILE_LIST) assertTrue("folder:/" in tool.systemPrompt(Model(), emptyList()))
        }
        val entries = call(DEVICE_FILE_LIST, "folder:/").getValue("entries").jsonArray
        assertEquals(listOf("folder:/sub", "folder:/a.txt"), entries.map { it.jsonObject.string("path") })
        assertEquals("猫😀", call(DEVICE_FILE_READ, entries.last().jsonObject.requiredString("path")).string("text"))
    }

    @Test fun missingFolderGivesSetupInsteadOfReadingOrApprovingAnAbsolutePath() = runBlocking {
        for (selected in listOf(false, true)) {
            val tools = createFolderTools(original, null, { error("must not open tree") }, { false },
                previouslySelected = selected)
            assertEquals(setOf(DEVICE_FILE_LIST, DEVICE_FILE_READ), tools.map { it.name }.toSet())
            for (tool in tools) {
                val args = buildJsonObject { put("path", "folder:/") }
                assertFalse(tool.needsApproval(args))
                assertTrue(tool.needsApproval(buildJsonObject { put("path", "/sdcard") }))
                val output = tool.execute(args)
                val error = Json.parseToJsonElement((output.single() as UIMessagePart.Text).text).jsonObject
                assertEquals(if (selected) "FOLDER_REVOKED" else "FOLDER_REQUIRED", error.string("code"))
                assertEquals("select_folder", error.string("next_action"))
                assertTrue(UIMessagePart.Tool("id", tool.name, args.toString(), output = output).needsCatalogueRefresh())
            }
        }
    }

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

    @Test fun partialBatchSeparatesCommittedEffectsFromUnknownAndUnstartedOperations() = runBlocking {
        val raw = batchReview().jsonObject
        val third = buildJsonObject {
            put("action", "write"); put("path", "folder:/never.txt")
            put("expected_sha256", "absent"); put("text", "later")
        }
        val args = JsonObject(raw + ("operations" to JsonArray(raw.getValue("operations").jsonArray + third)))
        val reviewed = requireNotNull(tool(DEVICE_FILE_BATCH).prepareReview).invoke(args)
        failBackup = true
        val result = batchExecute(reviewed.input)
        assertEquals("FILE_OPERATION_FAILED", result.string("code"))
        assertEquals("folder:/new.txt", result.getValue("completed").jsonArray.single().jsonObject.string("path"))
        assertEquals("folder:/a.txt", result.getValue("inspect_before_retry").jsonObject.string("path"))
        assertEquals("folder:/never.txt", result.getValue("unstarted_operations").jsonArray.single().jsonObject.string("path"))
        assertFalse("never.txt" in files)
        assertEquals("new", files["new.txt"])
    }

    @Test fun restoreRequiresBothDigestsAndKeepsEachVersion() = runBlocking {
        val path = "folder:/a.txt"
        val prior = call(DEVICE_FILE_READ, path).requiredString("sha256")
        val write = call(DEVICE_FILE_WRITE, path) { put("text", "later"); put("expected_sha256", prior) }
        val backup = write.requiredString("recovery_path")
        assertEquals(prior, write.string("recovery_sha256"))
        suspend fun restore(expected: String, digest: String = prior, from: String = backup) =
            call(DEVICE_FILE_RESTORE, path) {
                put("recovery_path", from); put("recovery_sha256", digest); put("expected_sha256", expected)
            }
        val now = write.requiredString("sha256")
        assertEquals("VERSION_CONFLICT", restore("absent").string("code"))
        assertEquals("VERSION_CONFLICT", restore(now, now).string("code"))
        assertEquals("INVALID_ARGUMENT", restore(now, from = "folder:/sub/b.txt").string("code"))
        deny = true
        assertEquals("POLICY_DENIED", restore(now).string("code"))
        deny = false
        failPublish = true
        assertEquals("FILE_OPERATION_FAILED", restore(now).string("code"))
        assertEquals("later", files["a.txt"])
        failPublish = false
        val result = restore(now)
        assertEquals(prior, result.string("sha256"))
        assertEquals(now, result.string("recovery_sha256"))
        assertEquals("later", files[result.requiredString("recovery_path").removePrefix("folder:/")])
        assertEquals("猫😀", files["a.txt"])
        assertEquals("猫😀", files[backup.removePrefix("folder:/")])
        call(DEVICE_FILE_DELETE, path) { put("expected_sha256", prior) }
        assertEquals(prior, restore("absent").string("sha256"))
        assertEquals("猫😀", files["a.txt"])
    }

    @Test fun singleEditCannotChangeContentOrBypassItsReviewedPlan() = runBlocking {
        val write = tool(DEVICE_FILE_WRITE)
        val input = buildJsonObject { put("path", "folder:/new.txt"); put("text", "one"); put("expected_sha256", "absent") }
        val reviewed = requireNotNull(write.prepareReview).invoke(input).input.jsonObject
        assertEquals("create", reviewed.getValue("preview").jsonObject.string("action"))
        for (invalid in listOf(JsonObject(reviewed - "preview"), JsonObject(reviewed + ("text" to JsonPrimitive("two"))))) {
            assertTrue(write.execute(invalid).toString().contains("VERSION_CONFLICT"))
            assertFalse("new.txt" in files)
        }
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

    @Test fun failedRollbackReturnsEnoughInformationForAReviewedRestore() = runBlocking {
        val path = "folder:/a.txt"
        val digest = call(DEVICE_FILE_READ, path).requiredString("sha256")
        failPublish = true
        failRollback = true
        val failure = call(DEVICE_FILE_WRITE, path) { put("text", "replace"); put("expected_sha256", digest) }
        assertEquals("RESTORE_REQUIRED", failure.string("code"))
        assertEquals(digest, failure.string("recovery_sha256"))
        assertFalse("a.txt" in files)
        failPublish = false
        failRollback = false
        val result = call(DEVICE_FILE_RESTORE, failure.requiredString("path")) {
            put("recovery_path", failure.requiredString("recovery_path"))
            put("recovery_sha256", failure.requiredString("recovery_sha256"))
            put("expected_sha256", "absent")
        }
        assertEquals(digest, result.string("sha256"))
        assertEquals("猫😀", files["a.txt"])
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
