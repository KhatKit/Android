package heizige.kk.khatkit.app.core.data.repository

import heizige.kk.khatkit.workspace.WorkspaceCommandResult

/** Pinned Ubuntu Base images. Neither the assistant nor a restored task supplies a URL or a command. */
internal enum class LinuxImage(val abi: String, val arch: String, val sha256: String) {
    ARM64("arm64-v8a", "arm64", "7b2dced6dd56ad5e4a813fa25c8de307b655fdabc6ea9213175a92c48dabb048"),
    AMD64("x86_64", "amd64", "6bc2cde3930ad088b3bb46fa45279e96d25bc3810f209850ecbe4722711874f9");

    val url get() = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-$arch.tar.gz"

    companion object {
        fun forAbi(abi: String?) = entries.singleOrNull { it.abi == abi }
    }
}

internal const val LINUX_SETUP_PROBE = """
    test "${'$'}PWD" = /workspace && test -r . && test -w . && test -x /bin/bash &&
    test -d /root && test -w /tmp && command -v uname >/dev/null &&
    printf '%s\n' KHATKIT_LINUX_READY
"""

internal fun WorkspaceCommandResult.passedLinuxProbe() =
    failure == null && exitCode == 0 && !timedOut && !truncated && stdout.trim() == "KHATKIT_LINUX_READY"
