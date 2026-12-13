package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.bridge.BridgeContext
import heizige.kk.khatkit.bridge.ScopedProjectFsBridge
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.engine.RustBridgeDispatcher
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectCardsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun symbolsDistinguishRecursiveCallsFromDeclarationsAndIgnoreLiterals() {
        val source = temp.newFile("main.kt")
        source.writeText("fun paint() = paint()\n/* paint() */\nval a = 'x'\nval b = \"paint()\"\n")
        val result = searchProjectSymbols(source, "main.kt", "paint", false, 5)
        val hit = (result["matches"] as List<*>).single() as Map<*, *>
        assertEquals("main.kt", hit["path"])
        assertEquals(15, hit["column"])
        assertEquals("/* paint() */", hit["after"])
    }

    @Test fun gitStatusKeepsRenamePathsAndFlagsBothAddedConflicts() {
        val raw = "RM new name\u0000old\nname\u0000?? unknown\u0000AA conflict\u0000 M incomplete"
        val result = WorkspaceCommandResult(0, raw, "", truncated = true).projectGitResult("gitStatus")
        val entries = (result["entries"] as List<*>).map { it as Map<*, *> }
        assertEquals(listOf("new name", "unknown", "conflict"), entries.map { it["path"] })
        assertEquals("old\nname", entries[0]["original_path"])
        assertTrue(entries[0]["staged"] == true && entries[0]["unstaged"] == true)
        assertEquals(true, entries[1]["untracked"])
        assertEquals(true, entries[2]["conflicted"])
        assertEquals(true, result["truncated"])
    }
    private val binding = CodingRunBinding("conversation", "branch", "assistant", "workspace")
    private val task = CodingRun("task", binding, "edit", CodingRunStatus.RUNNING,
        plan = listOf(CodingPlanStep("one", "edit", CodingStepStatus.COMPLETED), CodingPlanStep("two", "test")),
        createdAt = 1, updatedAt = 1)
    private val a = "/workspace/src/a.mbt"
    private val b = "/workspace/src/b.mbt"
    private val originals = mapOf(a to "// 中文🌙\nlet n = 1\n", b to "// 中文🌙\r\nlet k = 1\r\n")
    private val root by lazy { temp.newFolder("journal") }
    private val files by lazy { originals.mapValues { (path, text) ->
        temp.newFile(path.substringAfterLast('/')).apply { writeText(text) }
    } }
    private fun repo(hook: (Int) -> Unit = {}) = CodingBatchRepository(CodingChangeFileRepository(root), hook)
    private fun current(repo: CodingBatchRepository) = files.mapValues { (path, file) -> repo.read(task, path, file) }
    private fun plan(repo: CodingBatchRepository) = ProjectPreview(task.id, binding, "vibe_multi_edit",
        current(repo).values.map { ProjectEdit(it, it.text.replace("1", "2")) }, emptyMap())
    private fun apply(
        repo: CodingBatchRepository, plan: ProjectPreview,
        active: CodingRun = task,
        rules: () -> Map<String, String> = { emptyMap() }, accept: (String) -> Boolean = { true },
    ) = runBlocking {
        repo.applyPreview(plan, { active }, { rules() }, { files.getValue(it) }, accept, { false }, { it() })
    }
    private fun original() = originals.forEach { (path, text) ->
        assertArrayEquals(text.toByteArray(), files.getValue(path).readBytes())
    }
    private fun errorCode(code: String, block: () -> Unit) {
        assertEquals(code, assertThrows(ProjectFailure::class.java) { block() }.result["code"])
    }

    @Test fun previewConfirmOnceRestartAndUndoBothBytes() {
        val repo = repo()
        val plan = plan(repo)
        assertEquals(listOf("3a4cf144b77ed08b0863a9c1aba8f07ab78a79705f18f72889b23c8c2121eb4c",
            "ff53fcde431df5456d9a6bbed20d0a08eb54debeca4af6db36563dbbddf2e23b"), plan.edits.map { it.before.sha256 })
        val id = repo.preview(plan)["preview_id"] as String
        original()
        errorCode("PERMISSION_DENIED") { repo.consume(id, task.copy(id = "other"), plan.card) }
        errorCode("PERMISSION_DENIED") { repo.consume(id, task, "vibe_apply_patch") }
        var prompts = 0
        val result = apply(repo, repo.consume(id, task, plan.card)) {
            prompts++
            it.contains(a) && it.contains(b) && it.contains("+let n = 2")
        }
        assertEquals(1, prompts)
        assertEquals(true, result["ok"])
        errorCode("EXPIRED") { repo.consume(id, task, plan.card) }
        originals.forEach { (path, text) ->
            assertArrayEquals(text.replace("1", "2").toByteArray(), files.getValue(path).readBytes())
        }
        val restarted = repo()
        val batch = restarted.batch(task, result["batch_id"] as String)
        assertEquals(2, batch.entries.size)
        val rollback = restarted.rollback(task, batch, current(restarted), emptyMap())
        assertEquals(true, apply(restarted, rollback)["ok"])
        original()
    }

    @Test fun rollbackProtectsManualEditBeforeOrAfterPreviewAndDuringConfirmation() {
        val repo = repo()
        for (phase in 0..2) {
            original()
            val result = apply(repo, plan(repo))
            val batch = repo.batch(task, result["batch_id"] as String)
            if (phase == 0) files.getValue(b).writeText("manual")
            val rollback = repo.rollback(task, batch, current(repo), emptyMap())
            val id = repo.preview(rollback)["preview_id"] as String
            if (phase == 1) files.getValue(b).writeText("manual")
            var prompts = 0
            val response = apply(repo, repo.consume(id, task, rollback.card)) {
                prompts++
                if (phase == 2) files.getValue(b).writeText("manual") else assertFalse(it.contains(b))
                true
            }
            assertEquals(1, prompts)
            assertEquals(false, response["ok"])
            assertEquals("CONFLICT", response["code"])
            assertEquals(listOf(b), response["conflicts"])
            assertEquals(1, (response["files"] as List<*>).size)
            assertEquals(originals[a], files.getValue(a).readText())
            assertEquals("manual", files.getValue(b).readText())
            files.getValue(b).writeText(originals.getValue(b))
        }
    }

    @Test fun snapshotSurvivesRestartAndRequiresAllIndividualConfirmations() {
        val repo = repo()
        val result = repo.snapshot(task, current(repo).values.toList(), "baseline")
        assertEquals(50, result["bytes"])
        val restarted = repo()
        val batch = restarted.batch(task, result["snapshot_id"] as String)
        files.values.forEach { it.writeText("manual") }
        val plan = restarted.rollback(task, batch, current(restarted), emptyMap())
        var prompts = 0
        errorCode("CANCELLED") { apply(restarted, plan) { ++prompts == 1 } }
        assertEquals(2, prompts)
        assertTrue(files.values.all { it.readText() == "manual" })
        assertEquals(true, apply(restarted, plan) { prompts++; true }["ok"])
        assertEquals(4, prompts)
        original()
    }

    @Test fun refusalContentRuleAndQuotaFailuresNeverWrite() {
        var writes = 0
        val repo = repo { writes++ }
        errorCode("CANCELLED") { apply(repo, plan(repo)) { false } }
        var changed = false
        errorCode("CONFLICT") {
            apply(repo, plan(repo), rules = { if (changed) mapOf("AGENTS.md" to "changed") else emptyMap() }) {
                changed = true
                true
            }
        }
        original()
        val plan = plan(repo)
        files.getValue(b).writeText("manual")
        errorCode("CONFLICT") { apply(repo, plan) { error("stale preview") } }
        assertEquals(originals[a], files.getValue(a).readText())
        assertEquals("manual", files.getValue(b).readText())
        files.getValue(b).writeText(originals.getValue(b))
        val limited = CodingBatchRepository(CodingChangeFileRepository(root, maxEntries = 1)) { writes++ }
        assertThrows(IllegalStateException::class.java) { apply(limited, plan) }
        original()
        assertEquals(0, writes)
    }

    @Test fun compensatesFailureAndTracksUnrecoveredExternalChange() {
        val repo = repo { if (it == 1) throw IOException() }
        errorCode("IO_ERROR") { apply(repo, plan(repo)) }
        original()
        val concurrent = repo {
            if (it == 1) {
                files.getValue(a).writeText("manual")
                throw IOException()
            }
        }
        val result = assertThrows(ProjectFailure::class.java) { apply(concurrent, plan(concurrent)) }.result
        assertEquals("RECOVERY_REQUIRED", result["code"])
        assertEquals(listOf(a), result["unrecovered"])
        assertEquals("manual", files.getValue(a).readText())
        assertEquals(originals[b], files.getValue(b).readText())
    }

    @Test fun externalEditMatchingPlannedResultIsNeverMistakenForOurWrite() {
        val repo = repo { index ->
            if (index == 1) files.getValue(b).writeText(originals.getValue(b).replace("1", "2"))
        }
        val result = assertThrows(ProjectFailure::class.java) { apply(repo, plan(repo)) }.result
        assertEquals("CONFLICT", result["code"])
        assertEquals(listOf(b), result["conflicts"])
        assertEquals(emptyList<String>(), result["unrecovered"])
        assertEquals(originals.getValue(a), files.getValue(a).readText())
        assertEquals(originals.getValue(b).replace("1", "2"), files.getValue(b).readText())
        val receipt = repo.history(task) { current(repo)[it]?.sha256 }.single()
        assertEquals("aborted", receipt["state"])
        assertTrue(receipt.toString().contains("path=/workspace/src/b.mbt, status=conflict"))
        val aborted = repo.batch(task, result["batch_id"] as String)
        val rollback = repo.rollback(task, aborted, current(repo), emptyMap())
        assertEquals(emptyList<ProjectEdit>(), rollback.edits)
        assertEquals(listOf(b), rollback.conflicts)
    }

    @Test fun failedBackupReservationLeavesNoRecoverableChangeOrProjectWrite() {
        val tooSmall = CodingChangeFileRepository(root, maxRunBytes = 1024)
        val repo = CodingBatchRepository(tooSmall)
        assertThrows(IllegalStateException::class.java) {
            apply(repo, plan(repo))
        }
        assertTrue(tooSmall.recorded(binding.workspaceId, task.id).isEmpty())
        assertTrue(tooSmall.batches(task).isEmpty())
        original()
    }

    @Test fun aNewTaskCanRestoreEarlierBatchAndStandaloneSnapshotWithFreshConsent() {
        val originalRepo = repo()
        val snapshot = originalRepo.snapshot(task, current(originalRepo).values.toList(), "baseline")
        val applied = apply(originalRepo, plan(originalRepo))
        val oldPreview = originalRepo.preview(plan(originalRepo))["preview_id"] as String
        val newTask = task.copy(
            id = "task-next",
            binding = binding.copy(conversationId = "conversation-next", branchId = "branch-next"),
        )
        val restarted = repo()

        errorCode("PERMISSION_DENIED") {
            originalRepo.consume(oldPreview, newTask, "vibe_multi_edit")
        }
        val wrongProject = newTask.copy(binding = newTask.binding.copy(
            projectRoot = "/workspace/other", cwd = "/workspace/other",
        ))
        errorCode("NOT_FOUND") {
            restarted.projectBatch(wrongProject, applied["batch_id"] as String)
        }
        val wrongAssistant = newTask.copy(binding = newTask.binding.copy(assistantId = "other"))
        errorCode("NOT_FOUND") {
            restarted.projectBatch(wrongAssistant, snapshot["snapshot_id"] as String)
        }

        val oldBatch = restarted.projectBatch(newTask, applied["batch_id"] as String)
        val restoreBatch = restarted.rollback(newTask, oldBatch, current(restarted), emptyMap())
        var prompts = 0
        assertEquals(true, apply(restarted, restoreBatch, newTask) { prompts++; true }["ok"])
        assertEquals(1, prompts)
        original()
        assertEquals("restored", restarted.history(task) { current(restarted)[it]?.sha256 }
            .first { it["batch_id"] == applied["batch_id"] }["state"])

        files.values.forEach { file -> file.writeText("manual") }
        val oldSnapshot = restarted.projectBatch(newTask, snapshot["snapshot_id"] as String)
        val restoreSnapshot = restarted.rollback(newTask, oldSnapshot, current(restarted), emptyMap())
        prompts = 0
        assertEquals(true, apply(restarted, restoreSnapshot, newTask) { prompts++; true }["ok"])
        assertEquals(2, prompts)
        original()
        assertEquals("restored", restarted.history(task) { current(restarted)[it]?.sha256 }
            .first { it["snapshot_id"] == snapshot["snapshot_id"] }["state"])
    }

    @Test fun processDeathAfterFirstRenameReconcilesWithoutReplay() {
        val repo = repo { if (it == 1) throw InterruptedProcess() }
        assertThrows(InterruptedProcess::class.java) { apply(repo, plan(repo)) }
        val restarted = repo()
        fun history() = restarted.history(task) { current(restarted)[it]?.sha256 }.single()
        val receipt = history()
        assertEquals("recovery_required", receipt["state"])
        assertTrue(receipt.toString().contains("status=after"))
        assertTrue(receipt.toString().contains("status=before"))
        val batch = restarted.batch(task, receipt["batch_id"] as String)
        val rollback = restarted.rollback(task, batch, current(restarted), emptyMap())
        files.getValue(a).writeText("manual")
        assertTrue(history().toString().contains("status=conflict"))
        errorCode("CONFLICT") { apply(restarted, rollback) }
        assertEquals("manual", files.getValue(a).readText())
        assertEquals(originals[b], files.getValue(b).readText())
    }
    private class InterruptedProcess : Error()

    @Test fun wasmAbiRoutesRegisteredProjectMethodsAndHonorsDenial() {
        val context = BridgeContext("vibe_snapshot", "wasm", 1, permissions = mapOf("fs.delete" to "deny"))
        val methods = mutableSetOf<String>()
        val bridge = ScopedProjectFsBridge(context, ProjectCardFs("vibe_snapshot", "", null), { method, request, _ ->
            assertEquals("src/a.mbt", request["path"])
            methods += method
            mapOf("ok" to true)
        }, null)
        val dispatcher = RustBridgeDispatcher(mapOf("fs" to bridge))
        val args = """[{"path":"src/a.mbt"}]"""
        for (method in projectMethods.values.flatten().distinct()) {
            assertTrue(dispatcher.wasmAllowed("fs:workspace", "fs.$method", args))
            assertFalse(dispatcher.wasmAllowed("host", "fs.$method", args))
            assertEquals("""{"ok":true}""", dispatcher.dispatch("fs", method, args))
        }
        assertEquals(projectMethods.values.flatten().toSet(), methods)
        assertTrue(dispatcher.dispatch("fs", "delete", args).contains("__error"))
        assertTrue(bridge.javaClass.methods.none { it.name == "executeProject" })
    }

    @Test fun scopePermissionsBinaryLinksAndSize() {
        val editor = CardManifest(name = "vibe_multi_edit", engine = "wasm", triggers = listOf("ai"),
            capabilities = listOf("fs:workspace", "ui:render"),
            permissions = CardManifest.Permissions(fsRead = listOf("/workspace")))
        assertFalse(editor.permitsProject("editApply", true))
        val enabled = editor.copy(permissions = editor.permissions.copy(fsWrite = listOf("/workspace")))
        assertTrue(enabled.permitsProject("editApply", true))
        assertFalse(enabled.permitsProject("editApply", false))
        assertFalse(enabled.permitsProject("memorySave", true))
        assertFalse(enabled.copy(capabilities = emptyList()).permitsProject("editPreview", true))
        val repo = repo()
        val file = files.getValue(a)
        val link = file.resolveSibling("link")
        Files.createSymbolicLink(link.toPath(), file.toPath())
        for ((path, target) in listOf(a to link, "/other/a" to file, "/workspace/../b" to file)) {
            assertThrows(IllegalArgumentException::class.java) { repo.read(task, path, target) }
        }
        file.writeBytes(byteArrayOf(0))
        assertThrows(IllegalArgumentException::class.java) { repo.read(task, a, file) }
        file.writeBytes(ByteArray(262145))
        errorCode("LIMIT_EXCEEDED") { repo.read(task, a, file) }
        assertTrue(root.listFiles()!!.isEmpty())
    }

    @Test fun memoryFiltersBeforeConfirmationAndLimitsUtf16Units() {
        val dir = root.resolve("memory")
        val repo = ProjectMemoryRepository(dir)
        val valid = mapOf("key" to "ui", "value" to "本项目使用 Mochi", "source" to "manual")
        val reject: (String) -> Boolean = { error("should not confirm") }
        for (key in listOf("token", "SECRET", " secret ", "\u3000SeCrEt\u00a0", "\u00a0SeCrEt\u3000")) {
            errorCode("SENSITIVE_DATA") { repo.request(binding, valid + ("key" to key), reject) }
        }
        for ((field, limit) in mapOf("key" to 128, "value" to 1024, "source" to 256)) {
            for (s in listOf(
                "token = private-sample", "Secret : sample", "api_key", "a@sample.test", "```",
                "token\u2003：\u00a0private-sample", "password\u3000＝\u3000sample", "ＡＰＩ＿ＫＥＹ",
            )) {
                errorCode("SENSITIVE_DATA") { repo.request(binding, valid + (field to s), reject) }
            }
            for (c in "\u0085\u2028\u2029\r\n\u007f") {
                assertThrows(IllegalArgumentException::class.java) {
                    repo.request(binding, valid + (field to "a${c}b"), reject)
                }
            }
            errorCode("LIMIT_EXCEEDED") { repo.request(binding, valid + (field to "🌙".repeat(limit / 2) + "x"), reject) }
        }
        assertFalse(dir.exists())
        val max = mapOf("key" to "🌙".repeat(64), "value" to "🌙".repeat(512), "source" to "🌙".repeat(128))
        assertEquals(true, repo.request(binding, max) { true }["ok"])
    }

    @Test fun projectMemoryPersistenceRevisionDeletionIsolationAndReadOnlyResume() {
        val note = mapOf("key" to "ui", "value" to "本项目使用 Mochi")
        val repo = ProjectMemoryRepository(root)
        errorCode("CANCELLED") { repo.request(binding, note) { false } }
        assertTrue(root.listFiles()!!.isEmpty())
        val saved = repo.request(binding, note) { it.contains("Mochi") }
        val restart = ProjectMemoryRepository(root)
        assertEquals(saved, restart.request(binding, note) { error("duplicate") })
        for (other in listOf(binding.copy(workspaceId = "other"), binding.copy(assistantId = "other"),
            binding.copy(projectRoot = "/workspace/p", cwd = "/workspace/p"))) assertTrue(restart.list(other).isEmpty())
        val before = root.listFiles()!!.single().readBytes()
        val summary = taskSummary(task, restart.list(binding), listOf(mapOf("diff" to "+abc")), emptyList(), emptyList())
        assertTrue(summary.toString().contains("本项目使用 Mochi"))
        assertTrue(summary.toString().contains("+abc"))
        assertEquals(listOf("test"), summary["pending"])
        assertEquals("unverified", (summary["verification"] as Map<*, *>)["status"])
        assertArrayEquals(before, root.listFiles()!!.single().readBytes())
        val corrected = restart.request(binding, note + ("value" to "Use Mochi")) { true }
        assertEquals(2, corrected["revision"])
        assertEquals(saved["memory_id"], corrected["memory_id"])
        val delete = mapOf("action" to "delete", "key" to "ui")
        errorCode("CANCELLED") { restart.request(binding, delete) { false } }
        assertEquals(1, restart.list(binding).size)
        restart.request(binding, delete) { true }
        assertTrue(ProjectMemoryRepository(root).list(binding).isEmpty())
    }

    @Test fun runningIncompleteOrMissingEvidenceNeverPasses() {
        val session = WorkspaceCommandSession("id", "root", task.id, "moon test", "", WorkspaceCommandState.RUNNING,
            startedAt = 1)
        val read = WorkspaceCommandRead(session, "", "", 0, 0, false, true)
        fun status(value: WorkspaceCommandRead?): Any? {
            val summary = taskSummary(task, emptyList(), emptyList(), emptyList(),
                listOf(commandEvidence(task, "id", value)))
            return (summary["verification"] as Map<*, *>)["status"]
        }
        val exited = session.copy(state = WorkspaceCommandState.EXITED, finishedAt = 2)
        assertEquals("running", status(read))
        assertEquals("incomplete", status(null))
        assertEquals("incomplete", status(read.copy(session = exited)))
        assertEquals("incomplete", status(read.copy(session = exited.copy(exitCode = 0), logsAvailable = false)))
        assertEquals("incomplete", status(read.copy(session = exited.copy(ownerId = "other", exitCode = 0))))
    }
}
