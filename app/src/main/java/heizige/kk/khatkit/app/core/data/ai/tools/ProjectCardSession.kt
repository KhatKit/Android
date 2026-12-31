package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.feature.chat.helper.gradleEvidence

import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspaceDirectory
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.app.feature.chat.helper.verificationTarget
import heizige.kk.khatkit.bridge.ProjectOperations
import heizige.kk.khatkit.bridge.UiBridge
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.nio.charset.CharacterCodingException

internal val projectMethods = mapOf(
    "vibe_apply_patch" to setOf("projectRead", "editPreview", "editApply"),
    "vibe_multi_edit" to setOf("projectRead", "editPreview", "editApply"),
    "vibe_file_move" to setOf("fileMove"),
    "vibe_file_delete" to setOf("fileDelete"),
    "vibe_symbol_search" to setOf("symbolSearch"),
    "vibe_references" to setOf("references"),
    "vibe_git_status" to setOf("gitStatus"),
    "vibe_git_diff" to setOf("gitDiff"),
    "vibe_verify" to setOf("verify"),
    "vibe_snapshot" to setOf("snapshot"),
    "vibe_rollback" to setOf("rollbackPreview", "rollbackApply"),
    "ai_memory_save" to setOf("memorySave"),
    "ai_memory_search" to setOf("memorySearch"),
    "ai_task_resume" to setOf("taskResume"),
)

internal fun CardManifest.permitsProject(method: String, interactive: Boolean): Boolean {
    if (method !in projectMethods[name].orEmpty() || "ai" !in triggers || engine != "wasm" ||
        "fs" !in requiredBridges || "fs:workspace" !in capabilities || "/workspace" !in permissions.fsRead ||
        permissions.methods["fs.$method"] == "deny") return false
    val fileOperation = method == "fileMove" || method == "fileDelete"
    val editor = fileOperation || name in setOf("vibe_apply_patch", "vibe_multi_edit", "vibe_rollback")
    if (editor && "/workspace" !in permissions.fsWrite) return false
    if (method == "verify" &&
        (!interactive || "ui:render" !in capabilities || "ui" !in requiredBridges ||
            permissions.methods["ui.confirm"] == "deny")) return false
    if (method.endsWith("Apply") || method == "memorySave" || fileOperation) {
        return interactive && "ui:render" in capabilities && "ui" in requiredBridges && permissions.methods["ui.confirm"] != "deny"
    }
    return true
}

// Frozen checks may include prose or shell fragments extracted from project instructions.
private val executableCheck = Regex(
    """(?:moon (?:check|build|test)(?: --target (?:wasm|wasm-gc|js|native))?|npm (?:test|run build)|\./gradlew (?::[\w-]+:|:)?(?:compile\w*Kotlin|test\w*|lint\w*|check))"""
)

private fun Map<*, *>.text(key: String) = get(key) as? String ?: failProject("INVALID_ARGUMENT")
private fun allowed(value: Boolean) { if (!value) failProject("PERMISSION_DENIED") }

internal fun ProjectResult.resultLimit(): Int {
    val value = getOrDefault("limit", 20) as? Number ?: failProject("INVALID_ARGUMENT")
    require(value.toDouble() == value.toInt().toDouble() && value.toInt() in 1..50)
    return value.toInt()
}

/** No paths are installed into the ordinary fs bridge. Every read is bound to the AI arguments. */
internal class ProjectCardSession(
    private val manifest: CardManifest,
    private val args: ProjectResult,
    private val interactive: Boolean,
    private val workspace: String,
    private val cwd: String?,
    private val currentId: String?,
    private val assistant: String?,
    private val conversation: String?,
    private val repository: WorkspaceRepository,
    private val runs: CodingRunRepository?,
    private val changes: CodingChangeRepository?,
    private val title: ((Int) -> String)?,
) : ProjectCardFs(manifest.name, "", null), ProjectOperations {
    private val journal get() = changes ?: failProject("UNSUPPORTED_HOST")
    private val batches get() = journal.batches
    private val card get() = manifest.name
    private val inspected = mutableMapOf<String, String>()

    override fun executeProject(method: String, request: ProjectResult, ui: UiBridge?): ProjectResult = try {
        allowed(manifest.permitsProject(method, interactive))
        runBlocking { invoke(method, request, ui) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ProjectFailure) {
        e.result
    } catch (e: CodingChangeConflictException) {
        projectError("CONFLICT") + ("conflicts" to listOfNotNull(e.path))
    } catch (e: Exception) {
        projectError(when {
            e.message?.endsWith("_limit") == true -> "LIMIT_EXCEEDED"
            e is IllegalArgumentException || e is CharacterCodingException -> "INVALID_ARGUMENT"
            else -> "IO_ERROR"
        })
    }

    private suspend fun checkRead() {
        val project = repository.getById(workspace) ?: failProject("NOT_FOUND")
        allowed(!resolveWorkspaceToolApproval("workspace_read_file", project.toolApprovalOverrides()))
    }

    private fun matches(run: CodingRun) = run.binding.let {
        it.workspaceId == workspace && it.assistantId == assistant && it.conversationId == conversation &&
            it.cwd == normalizeWorkspaceDirectory(cwd)
    }

    private suspend fun current(): CodingRun {
        checkRead()
        val run = currentId?.let { runs?.get(it) } ?: failProject("NOT_FOUND")
        allowed(matches(run) && run.status.isInFlight)
        return run
    }

    private suspend fun read(run: CodingRun, path: String) =
        batches.read(run, path, repository.resolveProjectPath(workspace, path))

    private suspend fun rules(paths: List<String>, review: Boolean): Map<String, String> {
        val chains = paths.map { repository.loadWorkspaceInstructions(workspace, cwd, it) }
        if (chains.any { !it.complete }) failProject("CONFLICT", "reason" to "instructions_unavailable")
        val all = chains.flatMap { it.instructions }.distinctBy { it.source.path }
        val versions = all.associate { it.source.path to it.sha256 }
        if (review && versions.isNotEmpty() && args["instruction_versions"] != versions) {
            failProject("CONFLICT", "error" to "instructions_review_required", "instruction_versions" to versions,
                "instructions" to all.associate { it.source.path to it.content })
        }
        return versions
    }

    private suspend fun invoke(method: String, request: ProjectResult, ui: UiBridge?): ProjectResult {
        if (method == "taskResume") {
            allowed(request == args)
            checkRead()
            val projectRoot = currentId?.let { runs?.get(it)?.binding?.projectRoot }
            val tasks = conversation?.let { runs?.forConversation(it) }
                ?.filter { matches(it) && (projectRoot == null || it.binding.projectRoot == projectRoot) }.orEmpty()
            val id = args["task_id"] ?: currentId
            if (id == null && tasks.size > 1) return mapOf("ok" to true,
                "tasks" to tasks.map { mapOf("task_id" to it.id, "goal" to it.goal) })
            val task = tasks.singleOrNull { id == null || id == it.id } ?: failProject("NOT_FOUND")
            return resumeProject(task, journal, repository)
        }
        val run = current()
        fun confirm(resource: Int, message: String): Boolean {
            if (ui == null || title == null || ui.isCancelled()) failProject("CANCELLED")
            return ui.confirm(title(resource), message, true) && !ui.isCancelled()
        }
        when (method) {
            "memorySearch" -> {
                allowed(request == args)
                require(args.keys.all { it == "query" || it == "limit" })
                val query = args.text("query").trim()
                require(query.length in 1..256)
                val terms = query.split(Regex("\\s+"))
                val limit = args.resultLimit()
                val matches = journal.projectMemory.list(run.binding).filter { note ->
                    terms.all { term -> listOf("key", "value", "source").any {
                        (note[it] as? String)?.contains(term, ignoreCase = true) == true
                    } }
                }
                return mapOf("ok" to true, "memories" to matches.take(limit), "truncated" to (matches.size > limit))
            }
            "symbolSearch", "references" -> {
                allowed(request == args)
                require(args.keys.all { it in setOf("query", "path", "limit") })
                val path = normalizeWorkspacePath(args["path"] as? String ?: run.binding.projectRoot, cwd)
                val project = run.binding.projectRoot
                allowed(path == project || path.startsWith("$project/"))
                val root = repository.resolveProjectPath(workspace, path)
                return searchProjectSymbols(root, path.removePrefix(project).trimStart('/'),
                    args.text("query").trim(), method == "symbolSearch", args.resultLimit())
            }
            "gitStatus", "gitDiff" -> {
                allowed(request == args)
                return repository.projectGit(workspace, run.binding.projectRoot, method, args)
            }
            "verify" -> {
                allowed(request == args)
                val action = args.text("action")
                require(action in setOf("plan", "run", "status", "cancel"))
                val checks = run.verification.checks
                fun runnable(check: VerificationCheck) = !run.verification.blocked &&
                    check.kind in setOf(VerificationKind.COMPILE, VerificationKind.TEST) &&
                    executableCheck.matches(check.command)
                val pending = checks.map { it.command }.filter { command ->
                    run.verification.attempts.none { it.command == command }
                }
                if (action == "plan") {
                    require(args.keys == setOf("action"))
                    return mapOf("ok" to true, "checks" to checks.map { check ->
                        mapOf("command" to check.command, "kind" to check.kind.name.lowercase(),
                            "origin" to check.origin, "required" to check.required,
                            "runnable" to runnable(check),
                            "status" to run.verification.statusFor(check.command).name.lowercase())
                    }, "not_executed" to pending)
                }
                val runRepository = runs ?: failProject("UNSUPPORTED_HOST")
                if (action == "run") {
                    require(args.keys == setOf("action", "command"))
                    val command = args.text("command")
                    val check = checks.singleOrNull { it.command == command } ?: failProject("PERMISSION_DENIED")
                    allowed(runnable(check))
                    if (!confirm(R.string.dialog_project_verify, command)) failProject("CANCELLED")
                    var target: VerificationTarget? = null
                    val session = repository.startCommand(
                        workspace, run.id, command,
                        run.binding.cwd.removePrefix("/workspace").trimStart('/'),
                        timeoutMillis = 600_000,
                        beforeStart = {
                            allowed(current().binding == run.binding)
                            target = repository.verificationTarget(run)
                            if (ui?.isCancelled() != false) failProject("CANCELLED")
                            runRepository.updateVerification(run.id) { it.launching(command) }
                        },
                        afterStart = { started ->
                            runRepository.updateVerification(run.id) { it.started(run.id, started, target) }
                        },
                    )
                    return mapOf("ok" to true, "command" to check.command, "session_id" to session.id,
                        "state" to session.state.name.lowercase(), "exit_code" to session.exitCode,
                        "not_executed" to (pending - command))
                }
                require(args.keys == setOf("action", "session_id"))
                val sessionId = args.text("session_id")
                val attempt = run.verification.attempts.singleOrNull { it.sessionId == sessionId && it.runId == run.id }
                    ?: failProject("PERMISSION_DENIED")
                var page = repository.readCommand(workspace, run.id, sessionId, maxBytes = 64 * 1024)
                allowed(page.session.command == attempt.command && page.session.startedAt == attempt.startedAt &&
                    page.session.cwd == run.binding.cwd.removePrefix("/workspace").trimStart('/'))
                if (action == "cancel") {
                    repository.stopCommand(workspace, run.id, sessionId)
                    page = repository.readCommand(workspace, run.id, sessionId, maxBytes = 64 * 1024)
                }
                val stdout = StringBuilder(page.stdout)
                val stderr = StringBuilder(page.stderr)
                var pages = 1
                while (page.hasMore && page.session.state != WorkspaceCommandState.RUNNING &&
                    pages < 8) {
                    page = repository.readCommand(workspace, run.id, sessionId,
                        page.nextStdoutOffset, page.nextStderrOffset, 64 * 1024)
                    stdout.append(page.stdout)
                    stderr.append(page.stderr)
                    pages++
                }
                val completeRead = page.copy(stdout = stdout.toString(), stderr = stderr.toString())
                if (page.session.state != WorkspaceCommandState.RUNNING) {
                    repository.withCommandSnapshot(workspace) { busy ->
                        val updatedTarget = if (busy) null else repository.verificationTarget(run)
                        val reports = repository.gradleEvidence(run, completeRead.session)
                        runRepository.updateVerification(run.id) { it.observed(completeRead, updatedTarget, reports) }
                    }
                }
                val latest = runRepository.get(run.id) ?: run
                val commandSucceeded = page.session.state == WorkspaceCommandState.EXITED && page.session.failure == null &&
                    page.session.exitCode == 0 && !page.session.truncated && !completeRead.hasMore &&
                    completeRead.logsAvailable
                val failed = page.session.state != WorkspaceCommandState.RUNNING &&
                    (page.session.state != WorkspaceCommandState.EXITED || page.session.exitCode != 0 || page.session.failure != null)
                val status = latest.verification.statusFor(page.session.command)
                return mapOf("ok" to true, "command" to page.session.command, "session_id" to sessionId,
                    "state" to page.session.state.name.lowercase(), "exit_code" to page.session.exitCode,
                    "command_succeeded" to commandSucceeded, "failed" to failed,
                    "blocked" to (status == CodingVerificationStatus.BLOCKED),
                    "stdout" to completeRead.stdout, "stderr" to completeRead.stderr,
                    "logs_available" to completeRead.logsAvailable, "has_more" to completeRead.hasMore,
                    "truncated" to page.session.truncated,
                    "verification_status" to status.name.lowercase(),
                    "not_executed" to pending)
            }
            "memorySave" -> {
                allowed(request == args)
                val resource = if (args["action"] == "delete") R.string.dialog_project_memory_delete
                    else R.string.dialog_project_memory_save
                return journal.projectMemory.request(run.binding, request) {
                    confirm(resource, it) && runBlocking { current().binding == run.binding }
                }
            }
            "snapshot" -> {
                allowed(request == args)
                val paths = args["paths"] as? List<*> ?: failProject("INVALID_ARGUMENT")
                if (paths.size > 16) failProject("LIMIT_EXCEEDED")
                val files = paths.map {
                    require(it is String && it.isNotBlank())
                    read(run, normalizeWorkspacePath(it, cwd))
                }
                return batches.snapshot(run, files, args["label"] as? String, paths.map { it as String })
            }
            "editApply", "rollbackApply", "fileMove", "fileDelete" -> {
                if (method == "fileMove" || method == "fileDelete") {
                    allowed(request == args)
                    if (args["mode"] == "preview") {
                        val move = method == "fileMove"
                        require(args.keys.all { it in setOf("path", "mode", "instruction_versions") || move && it == "target" })
                        val from = read(run, normalizeWorkspacePath(args.text("path"), cwd))
                        if (!from.exists) failProject("NOT_FOUND")
                        val edits = buildList {
                            if (move) {
                                val to = read(run, normalizeWorkspacePath(args.text("target"), cwd))
                                if (to.exists) failProject("CONFLICT", "conflicts" to listOf(to.path))
                                add(ProjectEdit(to, from.text))
                            }
                            add(ProjectEdit(from, null))
                        }
                        return batches.preview(ProjectPreview(run.id, run.binding, card, edits,
                            rules(edits.map { it.path }, true), pairedMove = move))
                    }
                    require(args.keys == setOf("mode", "preview_id"))
                }
                allowed(args["mode"] == "apply" && request["preview_id"] == args["preview_id"])
                val plan = batches.consume(request.text("preview_id"), run, card)
                val resource = if (plan.source != null) R.string.dialog_project_restore else R.string.dialog_project_apply
                return batches.applyPreview(plan, ::current, { rules(it, false) },
                    { repository.resolveProjectPath(workspace, it) }, { confirm(resource, it) },
                    { ui?.isCancelled() != false }, { repository.withProjectMutation(workspace, it) })
            }
            "rollbackPreview" -> {
                allowed(args["mode"] == "preview" && request == args.filterKeys { it in setOf("batch_id", "snapshot_id") })
                require(request.size == 1)
                val batch = batches.projectBatch(run, request.text(request.keys.single()))
                require((request.keys.single() == "snapshot_id") == (batch.snapshot != null))
                val paths = batch.snapshot?.map { it.path } ?: batch.entries.map { it.path }
                val now = paths.associateWith { read(run, it) }
                val plan = batches.rollback(run, batch, now, emptyMap())
                return batches.preview(plan.copy(rules = rules(plan.edits.map { it.path }, true)))
            }
        }
        allowed(args["mode"] == "preview")
        val items = if (card == "vibe_multi_edit") (args["edits"] as? List<*>)?.map {
            it as? Map<*, *> ?: failProject("INVALID_ARGUMENT")
        } ?: failProject("INVALID_ARGUMENT") else listOf(args)
        val groups = items.groupBy { it.text("path") }
        if (groups.size > 16 || items.size > 128) failProject("LIMIT_EXCEEDED")
        if (method == "projectRead") {
            val raw = request.text("path")
            allowed(raw in groups && raw.isNotBlank())
            val file = read(run, normalizeWorkspacePath(raw, cwd))
            if (!file.exists) failProject("NOT_FOUND")
            if (groups.getValue(raw).any { "expected_sha256" in it && it.text("expected_sha256").lowercase() != file.sha256 }) {
                failProject("CONFLICT", "conflicts" to listOf(raw))
            }
            inspected[raw] = file.sha256
            return mapOf("ok" to true, "path" to raw, "sha256" to file.sha256, "content" to file.text)
        }
        val files = request["files"] as? List<*> ?: failProject("INVALID_ARGUMENT")
        require(files.size == groups.size)
        val edits = groups.keys.zip(files).map { (raw, item) ->
            require(item is Map<*, *>)
            allowed(raw == item["path"] && inspected[raw] == item.text("expected_sha256"))
            val file = read(run, normalizeWorkspacePath(raw, cwd))
            if (file.sha256 != inspected[raw]) failProject("CONFLICT", "conflicts" to listOf(raw))
            val content = item.text("content")
            require(content != file.text && '\u0000' !in content)
            if (content.encodeToByteArray(throwOnInvalidSequence = true).size > CodingBatchRepository.MAX_FILE)
                failProject("LIMIT_EXCEEDED")
            ProjectEdit(file, content)
        }
        return batches.preview(ProjectPreview(run.id, run.binding, card, edits, rules(edits.map { it.path }, true)))
    }
}

private fun ProjectPreview.confirm(accept: (String) -> Boolean) {
    val groups = if (independent) edits.map { listOf(it) } else listOf(edits)
    for (group in groups) {
        val message = group.joinToString("\n\n") { "${it.path}\n${it.diff()}" }
        if (!accept(message)) failProject("CANCELLED")
    }
}

/** A rollback may shrink to the remaining safe subset, but can never add a file after confirmation. */
internal suspend fun CodingBatchRepository.applyPreview(
    plan: ProjectPreview,
    current: suspend () -> CodingRun,
    rules: suspend (List<String>) -> Map<String, String>,
    resolve: suspend (String) -> java.io.File,
    accept: (String) -> Boolean,
    cancelled: () -> Boolean,
    mutate: suspend (suspend () -> ProjectResult) -> ProjectResult,
): ProjectResult {
    suspend fun verify(candidate: ProjectPreview): ProjectPreview {
        val task = current()
        allowed(task.id == plan.task && task.binding == plan.binding && task.status.isInFlight)
        if (System.nanoTime() - plan.created > 600_000_000_000L) failProject("EXPIRED")
        if (rules(plan.edits.map { it.path }) != plan.rules) failProject("CONFLICT", "reason" to "instructions_changed")
        val (safe, changed) = candidate.edits.partition {
            read(task, it.path, resolve(it.path)).sha256 == it.before.sha256
        }
        val conflicts = candidate.conflicts + changed.map { it.path }
        if (safe.isEmpty() || (conflicts.isNotEmpty() && (plan.source == null || plan.pairedMove))) {
            failProject("CONFLICT", "conflicts" to conflicts)
        }
        return candidate.copy(edits = safe, conflicts = conflicts)
    }
    val proposed = verify(plan)
    proposed.confirm(accept)
    return mutate {
        val approved = verify(proposed)
        if (cancelled()) failProject("CANCELLED")
        commit(approved, approved.edits.associate { it.path to resolve(it.path) })
    }
}
