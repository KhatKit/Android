package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.feature.orca.data.CliProgram
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.workspace.agentShellPath

// Never run version checks, npm or pip in a project with its own config or startup hooks.
private val preamble = "cd -- \"\$HOME\" || exit 1\n$agentShellPath\n"

internal fun probeCommand(versions: Boolean): String = preamble + $$"""
    set -o pipefail
    for tool in $${OrcaCli.entries.joinToString(" ") { it.executable }}; do
        state=missing
        version=
        if path=$(type -P "$tool") && [[ -f $path && -x $path ]]; then
            state=found
            if $${versions}; then
                if output=$(timeout -k 1s 10s "$path" --version 2>&1 | head -c 4096); then
                    if [[ $output =~ [0-9]+\.[0-9]+(\.[0-9]+)? ]]; then version=${BASH_REMATCH[0]}; fi
                else
                    state=failed
                fi
            fi
        fi
        printf 'kh-cli\t%s\t%s\t%s\n' "$tool" "$state" "$version"
    done
""".trimIndent()

/** Ignore shell login banners. A partial scan is not evidence that a tool is absent. */
internal fun parseInventory(stdout: String): Map<OrcaCli, CliProgram> {
    val lines = stdout.lineSequence().filter { it.startsWith("kh-cli\t") }.map { it.split('\t') }.toList()
    return buildMap {
        for (cli in OrcaCli.entries) {
            val fields = lines.single { it.size == 4 && it[1] == cli.executable }
            when (fields[2]) {
                "missing" -> continue
                "found" -> put(cli, CliProgram(fields[3].takeIf { it.matches(Regex("[0-9]+[.][0-9]+([.][0-9]+)?")) }))
                "failed" -> put(cli, CliProgram(versionFailed = true))
                else -> error("Unknown CLI probe result")
            }
        }
    }
}

// Ubuntu Base lacks even curl and CA certificates. Use the guest's signed apt repositories;
// keep Node and all CLI packages private to this rootfs, outside the mounted project.
private val bootstrap = $$"""
    set -e
    export DEBIAN_FRONTEND=noninteractive
    prefix="$HOME/.local/share/khatkit/cli"
    mkdir -p "$prefix/bin"
    deps=()
    [[ -s /etc/ssl/certs/ca-certificates.crt ]] || deps+=(ca-certificates)
    type -P git >/dev/null || deps+=(git)
    try_source() {
        local apt=(apt-get -o Acquire::Retries=1 -o Acquire::http::Timeout=12 -o Acquire::https::Timeout=12
                   -o Acquire::Languages=none "$@")
        timeout -k 5s 90s "${apt[@]}" -o APT::Update::Error-Mode=any update || return 1
        local packages=(install -y --no-install-recommends "${deps[@]}")
        timeout -k 5s 120s "${apt[@]}" --download-only "${packages[@]}" || return 1
        # Never interrupt dpkg or retry a failed package configuration against another mirror.
        "${apt[@]}" --no-download "${packages[@]}" || exit 41
    }
    install_deps() (
        (( ${#deps[@]} )) || exit 0
        type -P apt-get >/dev/null || exit 41
        try_source && exit 0

        # Only the stock Ubuntu Base release. Keep the guest's source files and indexes intact.
        keyring=/usr/share/keyrings/ubuntu-archive-keyring.gpg
        [[ -s $keyring ]] && grep -qx 'ID=ubuntu' /etc/os-release &&
            grep -qx 'VERSION_CODENAME=noble' /etc/os-release || exit 41
        case "$(dpkg --print-architecture)" in
            arm64) archive=ubuntu-ports ;;
            amd64) archive=ubuntu ;;
            *) exit 41 ;;
        esac
        work=$(mktemp -d) || exit 41
        trap 'rm -rf -- "$work"' EXIT
        chmod 755 "$work" || exit 41
        mkdir "$work/lists" || exit 41
        # Fresh Ubuntu Base has no TLS roots yet. As with its default HTTP source, require
        # Ubuntu archive signatures and package hashes even when bootstrapping ca-certificates.
        scheme=https
        [[ -s /etc/ssl/certs/ca-certificates.crt ]] || scheme=http
        for host in mirrors.aliyun.com mirrors.ustc.edu.cn; do
            printf '%s\n' 'Types: deb' "URIs: $scheme://$host/$archive/" \
                'Suites: noble noble-updates noble-security' 'Components: main universe' \
                "Signed-By: $keyring" > "$work/ubuntu.sources" || exit 41
            try_source -o "Dir::Etc::sourcelist=$work/ubuntu.sources" -o Dir::Etc::sourceparts=- \
                -o "Dir::State::lists=$work/lists" && exit 0
        done
        exit 41
    )
""".trimIndent()

// SHA-256 from https://nodejs.org/dist/v24.24.0/SHASUMS256.txt. No curl | sh.
private val nodeRuntime = $$"""
    if node -e 'process.exit(Number(process.versions.node.split(".")[0]) >= 22 ? 0 : 1)' && npm --version; then
        install_deps
    else
        case "$(uname -m)" in
            aarch64|arm64) arch=arm64; sha=1d72b6c0f94bed300f455af7a57c373b1b899cf6768c51176b336a200db5de31 ;;
            x86_64|amd64) arch=x64; sha=e18f625c59096773a08eabc889e41a9b44a265478ca3ad36441b66f8216dde17 ;;
            *) exit 41 ;;
        esac
        type -P curl >/dev/null || deps+=(curl)
        type -P xz >/dev/null || deps+=(xz-utils)
        install_deps
        tmp=$(mktemp -d "$prefix/.node.XXXXXXXX")
        trap 'rm -rf -- "$tmp"' EXIT
        curl --proto '=https' -fsSL --retry 2 "https://nodejs.org/dist/v24.24.0/node-v24.24.0-linux-$arch.tar.xz" -o "$tmp/node.tar.xz"
        printf '%s  %s\n' "$sha" "$tmp/node.tar.xz" | sha256sum -c -
        mkdir "$tmp/runtime"
        tar -xJf "$tmp/node.tar.xz" -C "$tmp/runtime" --strip-components=1
        "$tmp/runtime/bin/node" --version || exit 41
        if [[ -d $prefix/node ]]; then mv "$prefix/node" "$tmp/old"; fi
        mv "$tmp/runtime" "$prefix/node"
        hash -r
    fi
""".trimIndent()

internal fun installCommand(cli: OrcaCli): String {
    val recipe = if (cli == OrcaCli.Aider) $$"""
        python3 -c 'import venv, ensurepip' || deps+=(python3 python3-venv)
        install_deps
        python3 -m venv "$prefix/aider" || exit 41
        "$prefix/aider/bin/python" -m pip install --disable-pip-version-check --index-url https://pypi.org/simple --upgrade $${cli.packageName}
        ln -sfn "$prefix/aider/bin/aider" "$prefix/bin/aider"
    """.trimIndent() else nodeRuntime + "\n" +
        "npm install --global --prefix \"\$prefix\" --registry=https://registry.npmjs.org --no-fund --no-audit --include=optional ${cli.packageName}"
    return preamble + bootstrap + "\n" + recipe
}
