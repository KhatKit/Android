package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.feature.orca.data.CliFailure
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.helper.installFailure
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.app.feature.orca.helper.installCommand
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OrcaAptTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun untouchedArm64StartsOnAliyunWithoutWaitingForPortsUbuntu() {
        val mirror = "http://mirrors.aliyun.com/ubuntu-ports/"
        assertEquals(listOf("$mirror update", "$mirror fetch", "$mirror install", "npm"), runRecipe(stock = true))
    }

    @Test fun extraRepositoryKeepsGuestFirstEvenWithStockUbuntuSources() {
        assertEquals(listOf("guest update", "guest fetch", "guest install", "npm"),
            runRecipe(stock = true, extra = true))
    }

    @Test fun stockRetainsOfficialSourceAsLastResort() {
        val first = "http://mirrors.aliyun.com/ubuntu-ports/ update"
        val second = "http://mirrors.ustc.edu.cn/ubuntu-ports/ update"
        assertEquals(listOf(first, second, "guest update", "guest fetch", "guest install", "npm"),
            runRecipe(stock = true, fail = "$first\n$second"))
    }

    @Test fun downloadFailureIsNotReportedAsIndexFailure() {
        val first = "http://mirrors.aliyun.com/ubuntu-ports/"
        val second = "http://mirrors.ustc.edu.cn/ubuntu-ports/"
        assertEquals(listOf("$first update", "$first fetch", "$second update", "guest update"),
            runRecipe(stock = true, fail = "$first fetch\n$second update\nguest update", exit = 43))
    }

    @Test fun reportsStageOrKnownCauseWithoutShowingPrivateSourceUrls() {
        fun reason(code: Int, stderr: String = "") = WorkspaceCommandResult(code, "", stderr).installFailure()
        assertEquals(CliFailure.AptIndex, reason(42))
        assertEquals(CliFailure.AptFetch, reason(43))
        assertEquals(CliFailure.AptInstall, reason(44))
        assertEquals(CliFailure.Storage, reason(44, "No space left on device"))
        assertEquals(CliFailure.Dns, reason(42, "Temporary failure resolving 'private.invalid'"))
        assertEquals(CliFailure.Signature, reason(43, "Hash Sum mismatch"))
        assertEquals(null, reason(0, "Temporary failure resolving 'first.invalid'"))
    }

    @Test fun workingGuestSourceNeedsNoMirror() {
        assertEquals(listOf("guest update", "guest fetch", "guest install", "npm"), runRecipe())
    }

    @Test fun freshArm64UsesSignedPortsMirrorAfterIndexFailure() {
        val mirror = "http://mirrors.aliyun.com/ubuntu-ports/"
        assertEquals(
            listOf("guest update", "$mirror update", "$mirror fetch", "$mirror install", "npm"),
            runRecipe(fail = "guest update"),
        )
    }

    @Test fun failedPackageFetchTriesNextMirrorWithSameSourceForAllSteps() {
        val first = "https://mirrors.aliyun.com/ubuntu/"
        val second = "https://mirrors.ustc.edu.cn/ubuntu/"
        assertEquals(
            listOf("guest update", "guest fetch", "$first update", "$first fetch",
                "$second update", "$second fetch", "$second install", "npm"),
            runRecipe(arch = "amd64", hasCa = true, fail = "guest fetch\n$first fetch"),
        )
    }

    @Test fun exhaustedMirrorsReportDependencyFailureAndCleanUp() {
        val updates = listOf("guest update", "http://mirrors.aliyun.com/ubuntu-ports/ update",
            "http://mirrors.ustc.edu.cn/ubuntu-ports/ update")
        assertEquals(updates, runRecipe(fail = updates.joinToString("\n"), exit = 42))
    }

    @Test fun neverMixUbuntuPackagesIntoAnotherDistribution() {
        assertEquals(listOf("guest update"), runRecipe(os = "debian", fail = "guest update", exit = 42))
    }

    @Test fun doesNotRepeatDpkgFailureOnOtherMirrors() {
        assertEquals(listOf("guest update", "guest fetch", "guest install"), runRecipe(fail = "guest install", exit = 44))
    }

    // Run the actual recipe with an isolated PATH: only local fixtures can act as package managers.
    private fun runRecipe(
        arch: String = "arm64",
        os: String = "ubuntu",
        stock: Boolean = false,
        extra: Boolean = false,
        hasCa: Boolean = false,
        fail: String = "",
        exit: Int = 0,
    ): List<String> {
        assumeTrue(File("/bin/bash").canExecute() && File("/usr/bin/timeout").canExecute())
        val home = temp.newFolder("home")
        val tmp = temp.newFolder("tmp")
        val bin = temp.newFolder("bin")
        fun tool(name: String, body: String) {
            val file = bin.resolve(name)
            file.writeText("#!/bin/bash\nset -eu\n$body\n")
            check(file.setExecutable(true))
        }
        for (name in listOf("mkdir", "chmod", "mktemp", "rm", "grep", "timeout")) {
            tool(name, "exec /usr/bin/$name \"\$@\"")
        }
        home.resolve("os-release").writeText("ID=$os\nVERSION_CODENAME=noble\n")
        if (stock) {
            home.resolve("sources.list").createNewFile()
            home.resolve("sources.list.d").mkdir()
            home.resolve("sources.list.d/ubuntu.sources").createNewFile()
            if (extra) home.resolve("sources.list.d/extra.list").createNewFile()
            tool("sha256sum", $$"""
                case "$1" in
                    */sources.list) hash=8ce6407d5487bed332b5fcb4aab26dacf3f516d811c26792efb0c67f06f1958b ;;
                    */ubuntu.sources) hash=9fcfc0471807af385108d77aa63d0bdc3cc4f8e276a89f2bd9681f4bf8467a3f ;;
                esac
                printf '%s  %s\n' "$hash" "$1"
            """.trimIndent())
        }
        home.resolve("keyring").writeText("fixture")
        if (hasCa) home.resolve("ca").writeText("fixture")
        tool("dpkg", "[[ \$1 == --print-architecture ]] && printf '%s' $arch")
        tool("node", "exit 0")
        tool("npm", "if [[ \$1 == install ]]; then printf 'npm\\n'; fi")
        tool("apt-get", $$"""
            source=guest
            for arg; do
                case "$arg" in
                    Dir::Etc::sourcelist=*)
                        file=${arg#*=}
                        [[ $file == "$TMPDIR"/* && $* == *Dir::Etc::sourceparts=-* ]]
                        [[ $* == *"Dir::State::lists=${file%/*}/lists"* ]]
                        grep -Fxq "Signed-By: $HOME/keyring" "$file"
                        grep -Fxq 'Suites: noble noble-updates noble-security' "$file"
                        grep -Fxq 'Components: main' "$file"
                        while read -r field value; do
                            if [[ $field == URIs: ]]; then source=$value; fi
                        done < "$file" ;;
                    update) [[ $* == *APT::Update::Error-Mode=any* ]]; stage=update ;;
                    --download-only) stage=fetch ;;
                    --no-download) stage=install ;;
                esac
            done
            if [[ $stage != update ]]; then
                [[ $* == *'install -y --no-install-recommends'* && $* == *git* ]]
                [[ -s $HOME/ca || $* == *ca-certificates* ]]
            fi
            printf '%s %s\n' "$source" "$stage"
            if grep -Fxq "$source $stage" "$HOME/fail"; then exit 100; fi
        """.trimIndent())
        home.resolve("fail").writeText(fail)
        val command = installCommand(OrcaCli.Codex)
            .replace("/root/", "$home/")
            .replace("/etc/apt/", "$home/")
            .replace("/etc/os-release", "$home/os-release")
            .replace("/etc/ssl/certs/ca-certificates.crt", "$home/ca")
            .replace("/usr/share/keyrings/ubuntu-archive-keyring.gpg", "$home/keyring")
        val process = ProcessBuilder("/bin/bash", "-c", command).apply {
            environment().clear()
            environment().putAll(mapOf("PATH" to bin.path, "HOME" to home.path, "TMPDIR" to tmp.path))
            redirectErrorStream(true)
        }.start()
        val lines = process.inputStream.bufferedReader().readLines()
        assertEquals(lines.toString(), exit, process.waitFor())
        assertEquals(emptyList<String>(), tmp.list()?.toList())
        return lines
    }
}
