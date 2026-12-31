package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingVerification
import heizige.kk.khatkit.app.feature.chat.data.CodingVerificationStatus
import heizige.kk.khatkit.app.feature.chat.data.VerificationTarget
import heizige.kk.khatkit.app.feature.chat.data.VerificationCheck
import heizige.kk.khatkit.app.feature.chat.data.VerificationKind
import java.io.File
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import javax.xml.parsers.DocumentBuilderFactory
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private suspend fun <T> evidenceOrNull(block: suspend () -> T): T? = try {
    withContext(Dispatchers.IO) { block() }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal suspend fun WorkspaceRepository.initialVerification(binding: CodingRunBinding, goal: String) =
    evidenceOrNull {
        val rules = loadWorkspaceInstructions(binding.workspaceId, binding.cwd)
        verificationPlan(resolveProjectPath(binding.workspaceId, binding.cwd), goal,
            rules.instructions.joinToString("\n") { it.content }).copy(blocked = !rules.complete)
    } ?: CodingVerification(blocked = true)

/** Caller holds the workspace mutation lock throughout capture. */
internal suspend fun WorkspaceRepository.verificationTarget(run: CodingRun): VerificationTarget? = evidenceOrNull {
    val binding = run.binding
    val rules = loadWorkspaceInstructions(binding.workspaceId, binding.cwd)
    check(rules.complete)
    val environment = verificationEnvironment(binding.workspaceId, binding.cwd)
    check(environment.exitCode == 0 && !environment.truncated && !environment.timedOut && environment.failure == null)
    val lines = environment.stdout.trim().lines()
    check(lines.size >= 2 && environment.stdout.length <= 4096)
    val hash = verificationInputs(resolveProjectPath(binding.workspaceId, binding.projectRoot))
    VerificationTarget(binding.workspaceId, binding.cwd, lines.first(), hash + rules.instructions.joinToString { it.sha256 },
        lines.drop(1).joinToString("\n"))
}

/** A queued flow value identifies the task, but its attempts may already be obsolete. */
internal suspend fun CodingRunRepository.latestForVerification(queued: CodingRun): CodingRun =
    requireNotNull(get(queued.id)).also { require(it.binding == queued.binding) }

internal suspend fun <T> WorkspaceRepository.withVerificationSnapshot(
    runs: CodingRunRepository,
    queued: CodingRun,
    read: suspend (CodingRun) -> T,
): T = withCommandSnapshot(queued.binding.workspaceId) { busy ->
    val latest = runs.latestForVerification(queued)
    read(latest.copy(verification = checkSnapshot(latest, busy)))
}

internal suspend fun WorkspaceRepository.rechecked(runs: CodingRunRepository, queued: CodingRun): CodingRun =
    evidenceOrNull { withVerificationSnapshot(runs, queued) { it } }
        ?: queued.copy(verification = queued.verification.copy(current = null, blocked = true))

private suspend fun WorkspaceRepository.checkSnapshot(run: CodingRun, busy: Boolean): CodingVerification {
    val report = run.verification
    if (report.attempts.isEmpty() || !report.consistent) return report
    val latest = report.attempts.associateBy { it.command }.values
    val reads = latest.associateWith { attempt ->
        evidenceOrNull { readCommand(run.binding.workspaceId, run.id, attempt.sessionId, maxBytes = 65536) }
    }
    val target = if (busy) null else verificationTarget(run)
    var checked = report.copy(current = target)
    for ((attempt, read) in reads) {
        if (read == null) {
            checked = checked.copy(attempts = checked.attempts.map {
                if (it == attempt) it.copy(status = CodingVerificationStatus.BLOCKED, logPath = null) else it
            })
        } else if (attempt.target == null || attempt.status == CodingVerificationStatus.RUNNING || !read.logsAvailable ||
            (attempt.status == CodingVerificationStatus.PASSED && target == attempt.target)) {
            checked = checked.observed(read, target, gradleEvidence(run, read.session))
        }
    }
    return checked
}

internal suspend fun WorkspaceRepository.gradleEvidence(run: CodingRun, session: WorkspaceCommandSession): Int? {
    if (!session.command.startsWith("./gradlew ") || session.exitCode != 0) return null
    return evidenceOrNull { gradleTestCount(resolveProjectPath(run.binding.workspaceId, run.binding.cwd), session) }
}

/** Only accept complete per-task JUnit reports written during this exact command. */
internal fun gradleTestCount(root: File, session: WorkspaceCommandSession): Int? = runCatching {
    val end = requireNotNull(session.finishedAt)
    val tasks = session.command.split(' ').filter { it.matches(Regex("""(?::?[\w-]+:)*test\w*""")) }
    require(tasks.isNotEmpty())
    var budget = 16L * 1024 * 1024
    val parser = DocumentBuilderFactory.newInstance().apply {
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply { setEntityResolver { _, _ -> error("External XML entity") } }
    tasks.sumOf { task ->
        val path = task.trimStart(':').split(':')
        val module = path.dropLast(1).fold(root.canonicalFile) { dir, name -> dir.resolve(name) }
        val directory = module.resolve("build/test-results/${path.last()}")
        require(directory.canonicalFile == directory)
        val reports = requireNotNull(directory.listFiles()).filter { it.name.startsWith("TEST-") && it.extension == "xml" }
        require(reports.size in 1..4096)
        reports.sumOf { report ->
            require(report.canonicalFile == report && report.isFile && report.lastModified() in session.startedAt..end)
            budget -= report.length()
            require(budget >= 0)
            val text = report.readText()
            require("<!DOCTYPE" !in text && "<!ENTITY" !in text && '\u0000' !in text)
            val suite = parser.parse(text.byteInputStream()).documentElement
            require(suite.tagName == "testsuite")
            for (key in listOf("failures", "errors", "skipped")) require(suite.getAttribute(key) == "0")
            for (key in listOf("failure", "error", "skipped")) require(suite.getElementsByTagName(key).length == 0)
            suite.getAttribute("tests").toInt().also { require(it == suite.getElementsByTagName("testcase").length) }
        }.also { require(it > 0) }
    }
}.getOrNull()

internal suspend fun CodingRunRepository.refreshVerification(id: String, workspaces: WorkspaceRepository) {
    val queued = get(id) ?: return
    if (queued.verification.attempts.isEmpty() || !queued.verification.consistent) return
    workspaces.withCommandSnapshot(queued.binding.workspaceId) { busy ->
        val run = latestForVerification(queued)
        val checked = workspaces.checkSnapshot(run, busy)
        updateVerification(id) { if (it == run.verification) checked else it }
    }
}

private val explanation = Regex("""^(请|帮我|please\s+)?\s*(解释|说明|分析|explain\b|describe\b|what\b|why\b)""", RegexOption.IGNORE_CASE)
private val modification = Regex("""修复|修改|实现|新增|改成|\b(fix|edit|change|implement|add)\b""", RegexOption.IGNORE_CASE)
private val commandStart = Regex("""(?<![\w.-])(?:moon (?:check|test|build)|npm (?:test|run build)|\./gradlew)\b""")
private val nextInstruction = Regex("""[ \t]+(?:and|then|or|moon|npm|\./gradlew)\b""")

// Only match a recorded session. This text is never submitted to a shell.
private fun verificationCommands(text: String): Sequence<String> = sequence {
    var index = 0
    while (index < text.length) {
        val match = commandStart.find(text, index) ?: break
        val start = match.range.first
        index = match.range.last + 1
        var quote: Char? = null
        while (index < text.length) {
            val c = text[index]
            when {
                c == '\n' || c == '\r' || c == '`' -> break
                c == '\\' && quote != '\'' && index + 1 < text.length -> index++
                quote != null -> if (c == quote) quote = null
                c == '"' || c == '\'' -> quote = c
                c in ";&|，。；！、" || (c == ',' && text.getOrNull(index + 1)?.isWhitespace() == true) -> break
                c.isWhitespace() && nextInstruction.matchesAt(text, index) -> break
            }
            index++
        }
        val command = text.substring(start, index).trimEnd()
        yield(if (text.getOrNull(start - 1) == '`') command else command.removeSuffix("."))
    }
}

internal fun verificationPlan(root: File, goal: String, rules: String): CodingVerification {
    if (explanation.containsMatchIn(goal.trim()) && !modification.containsMatchIn(goal)) return CodingVerification()
    val checks = linkedMapOf<String, VerificationCheck>()
    fun add(command: String, origin: String, required: Boolean = true) {
        val kind = if (command.contains("test", true)) VerificationKind.TEST else VerificationKind.COMPILE
        checks.putIfAbsent(command, VerificationCheck(command, kind, origin, required))
    }
    for ((origin, text) in listOf("user" to goal, "instructions" to rules)) {
        verificationCommands(text).forEach { add(it, origin) }
    }
    if (listOf("moon.mod", "moon.mod.json").any { root.resolve(it).isFile }) {
        add("moon check", "project")
        if (checks.keys.none { it.startsWith("moon test") }) add("moon test", "project")
        if (checks.keys.none { it.startsWith("moon build") }) add("moon build", "project", false)
    }
    if (root.resolve("gradlew").isFile) {
        add("./gradlew :app:compileDebugKotlin", "project")
        add("./gradlew :app:testDebugUnitTest", "project")
    }
    val manifest = root.resolve("package.json")
    if (manifest.isFile) {
        require(!Files.isSymbolicLink(manifest.toPath()) && manifest.length() <= 256 * 1024)
        val scripts = Json.parseToJsonElement(manifest.readText()).jsonObject["scripts"]?.jsonObject
        if (scripts?.containsKey("test") == true) add("npm test", "project")
        if (scripts?.containsKey("build") == true) add("npm run build", "project")
    }
    val interaction = Regex("""交互|界面|页面|按钮|\b(ui|button|form|page|interaction)\b""", RegexOption.IGNORE_CASE)
    if (interaction.containsMatchIn(goal) || interaction.containsMatchIn(rules)) {
        checks["interaction"] = VerificationCheck("interaction", VerificationKind.INTERACTION,
            if (interaction.containsMatchIn(goal)) "user" else "instructions")
    }
    val manual = Regex("""人工|手动|manual""", RegexOption.IGNORE_CASE)
    if (checks.isEmpty() || manual.containsMatchIn(goal) || manual.containsMatchIn(rules)) {
        checks["manual"] = VerificationCheck("manual", VerificationKind.MANUAL,
            if (manual.containsMatchIn(goal)) "user" else if (manual.containsMatchIn(rules)) "instructions" else "project")
    }
    return CodingVerification(checks.values.toList())
}

/** Hash names and bytes, including untracked files. Incomplete scans cannot attest a revision. */
internal fun verificationInputs(root: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32 * 1024)
    var remaining = 128L * 1024 * 1024
    var entries = 20_000
    fun visit(file: File, depth: Int) {
        require(depth <= 64 && --entries >= 0 && !Files.isSymbolicLink(file.toPath()))
        val path = file.relativeTo(root).invariantSeparatorsPath
        digest.update(path.toByteArray())
        digest.update(0)
        if (file.isDirectory) {
            digest.update(1)
            for (child in requireNotNull(file.listFiles()).sortedBy { it.name }) {
                if (child.isDirectory && child.name in setOf(".git", "_build", ".gradle")) continue
                if (child.name == "build" && child.isDirectory && !Files.isSymbolicLink(child.toPath()) &&
                    listOf("build.gradle", "build.gradle.kts").any { file.resolve(it).isFile }) continue
                visit(child, depth + 1)
            }
        } else {
            require(file.isFile)
            val size = file.length()
            require(size <= remaining)
            digest.update("file:$size:${file.canExecute()}\u0000".toByteArray())
            var count = 0L
            file.inputStream().use { stream ->
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    count += n
                    require(count <= size)
                    digest.update(buffer, 0, n)
                }
            }
            require(count == size)
            remaining -= size
        }
    }
    visit(root, 0)
    return digest.digest().joinToString("") { "%02x".format(it) }
}
