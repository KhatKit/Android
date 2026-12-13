package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.ProjectResult
import heizige.kk.khatkit.workspace.WorkspaceCommandResult

internal suspend fun WorkspaceRepository.projectGit(
    workspace: String, root: String, method: String, args: ProjectResult,
): ProjectResult {
    val git = "GIT_OPTIONAL_LOCKS=0 git -c core.fsmonitor=false --no-pager"
    val command = when (method) {
        "gitStatus" -> {
            require(args.isEmpty())
            "$git status --porcelain=v1 -z --untracked-files=all -- ."
        }
        else -> {
            require(args.keys.all { it == "staged" })
            require("staged" !in args || args["staged"] is Boolean)
            val scope = if (args["staged"] == true) "--cached" else ""
            "$git diff --no-ext-diff --no-textconv --no-color $scope -- ."
        }
    }
    val directory = root.removePrefix("/workspace").trimStart('/')
    return executeCommand(workspace, command, directory, 30_000).projectGitResult(method)
}

internal fun WorkspaceCommandResult.projectGitResult(method: String): ProjectResult {
    val summary = mapOf("ok" to (exitCode == 0 && !timedOut && failure == null),
        "exit_code" to exitCode, "timed_out" to timedOut, "failure" to failure?.name,
        "stderr" to stderr.take(8192))
    val clipped = truncated || stderr.length > 8192
    if (method == "gitStatus") {
        val records = stdout.split('\u0000')
        val entries = buildList {
            var index = 0
            while (index < records.lastIndex && size < 500) {
                val record = records[index++]
                if (record.length < 4) continue
                val staged = record[0].toString()
                val unstaged = record[1].toString()
                val entry = linkedMapOf<String, Any>(
                    "index_status" to staged,
                    "worktree_status" to unstaged,
                    "path" to record.substring(3),
                    "staged" to (staged != " " && staged != "?"),
                    "unstaged" to (unstaged != " " && unstaged != "?"),
                    "untracked" to (staged == "?" && unstaged == "?"),
                    "conflicted" to (staged == "U" || unstaged == "U" || record.take(2) in setOf("AA", "DD")),
                )
                if (staged == "R" || staged == "C" || unstaged == "R" || unstaged == "C") {
                    if (index >= records.lastIndex) break
                    entry["original_path"] = records[index++]
                }
                add(entry)
            }
        }
        return summary + mapOf("entries" to entries,
            "truncated" to (clipped || records.last().isNotEmpty() || entries.size == 500))
    }
    val diff = stdout.take(64 * 1024)
    return summary + mapOf("diff" to diff, "truncated" to (clipped || stdout.length > diff.length),
        "files" to diff.lineSequence().filter { it.startsWith("diff --git ") }.map { it.removePrefix("diff --git ") }.toList())
}
