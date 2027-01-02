package heizige.kk.khatkit.workspace

import java.io.File

/** One argv (including argv[0]) for both Termux JNI and ProcessBuilder. */
data class WorkspaceShellLaunch(val argv: List<String>, val environment: Map<String, String>)

private val executableName = Regex("[a-zA-Z0-9_][a-zA-Z0-9_.+-]{0,254}")
fun isAgentExecutable(name: String): Boolean = executableName.matches(name)

// Login profiles can reset PATH. Resolve the same programs for inventory and PTY launches,
// without searching the mounted project or relative directories during automatic probes.
private const val SYSTEM_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
private const val AGENT_BIN_PATH = "/root/.local/share/khatkit/cli/bin:/root/.local/share/khatkit/cli/node/bin"
val agentShellPath = $$"""
    IFS=: read -ra dirs <<< "$PATH"
    PATH=$$AGENT_BIN_PATH
    for dir in "${dirs[@]}"; do
        case "$dir" in /workspace|/workspace/*) ;; /*) PATH+=":$dir" ;; esac
    done
    PATH+=":/root/.local/bin:/root/.npm-global/bin:/root/.opencode/bin:/root/.bun/bin:/root/.cargo/bin"
    for dir in /root/.nvm/versions/node/*/bin; do
        if [[ -d $dir ]]; then PATH+=":$dir"; fi
    done
    export PATH
""".trimIndent()

fun workspaceShellLaunch(
    nativeLibraryDir: File,
    linuxDir: File,
    filesDir: File,
    tempDir: File,
    bindMounts: List<WorkspaceBindMount>,
    compatibilityMode: Boolean,
    cwd: String = WorkspaceManager.ROOTFS_WORKSPACE_DIR,
    command: String? = null,
    agent: String? = null,
    agentArgs: List<String> = emptyList(),
): WorkspaceShellLaunch {
    val uproot = File(nativeLibraryDir, "libuproot.so")
    val legacy = compatibilityMode || !uproot.isFile
    val executable = if (legacy) File(nativeLibraryDir, "libproot_exec.so") else uproot
    if (!executable.isFile) throw WorkspaceProcessStartException(
        WorkspaceCommandFailure.PROOT_MISSING, "Workspace runtime not found: $executable",
    )
    val env = mutableMapOf("TMPDIR" to tempDir.absolutePath)
    if (legacy) {
        val loader = File(nativeLibraryDir, "libproot_loader.so")
        if (!loader.isFile) throw WorkspaceProcessStartException(
            WorkspaceCommandFailure.LOADER_MISSING, "proot loader not found: $loader",
        )
        env["PROOT_LOADER"] = loader.absolutePath
        env["PROOT_TMP_DIR"] = tempDir.absolutePath
        if (compatibilityMode) env["PROOT_NO_SECCOMP"] = "1"
    }
    val moon = runCatching { WorkspaceMoonBit(linuxDir).activeHome() }.getOrNull()
    val afterLogin = moon?.let {
        "export MOON_HOME=$it MOON_TOOLCHAIN_ROOT=$it PATH=\"$it/bin:\$PATH\"\n"
    }.orEmpty()
    val argv = buildList {
        add(executable.absolutePath)
        add("--root-id")
        if (legacy) add("--link2symlink")
        addAll(listOf("--kill-on-exit", "-r", linuxDir.absolutePath, "-w", cwd))
        addAll(listOf("-b", "${filesDir.absolutePath}:${WorkspaceManager.ROOTFS_WORKSPACE_DIR}"))
        for (mount in bindMounts) {
            if (mount.source.exists()) addAll(listOf("-b", "${mount.source.absolutePath}:${mount.target.trimEnd('/')}"))
        }
        for (path in WorkspaceManager.KERNEL_FS_MOUNTS) {
            if (File(path).exists()) addAll(listOf("-b", path))
        }
        if (!legacy) add("--")
        addAll(listOf(
            "/usr/bin/env", "-i", "HOME=/root", "USER=root", "SHELL=/bin/bash",
            "PATH=" + moon?.let { "$it/bin:" }.orEmpty() +
                if (command == null && agent == null) "$AGENT_BIN_PATH:$SYSTEM_PATH" else SYSTEM_PATH,
            "TERM=xterm-256color", "LANG=C.UTF-8", "LC_ALL=C.UTF-8",
        ))
        if (moon != null) addAll(listOf("MOON_HOME=$moon", "MOON_TOOLCHAIN_ROOT=$moon"))
        when {
            command != null -> addAll(listOf(
                "CI=true", "NO_COLOR=1", "PAGER=cat", "/bin/bash", "-l", "-c",
                afterLogin + "cd -- \"\$1\" && eval \"\$2\"", "khatkit", cwd, command,
            ))
            agent != null -> {
                // The executable is a positional parameter, never interpolated as shell text.
                require(isAgentExecutable(agent))
                addAll(listOf(
                    "/bin/bash", "-lc", "$agentShellPath\n${afterLogin}cd -- \"\$1\" && shift && exec -- \"\$@\"", "khatkit", cwd, agent,
                ))
                addAll(agentArgs)
            }
            else -> add("/bin/bash")
        }
    }
    return WorkspaceShellLaunch(argv, env)
}
