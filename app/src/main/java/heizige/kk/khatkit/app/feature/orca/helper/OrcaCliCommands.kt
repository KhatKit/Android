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
        local apt=(apt-get -o Acquire::Retries=0 -o Acquire::http::Timeout=8 -o Acquire::https::Timeout=8
                   -o Acquire::Languages=none "$@")
        timeout -k 5s 60s "${apt[@]}" -o APT::Update::Error-Mode=any update || return 1
        # Preserve the furthest stage reached if a later source also fails.
        failure=43
        local packages=(install -y --no-install-recommends "${deps[@]}")
        timeout -k 5s 120s "${apt[@]}" --download-only "${packages[@]}" || return 1
        # Never interrupt dpkg or retry a failed package configuration against another mirror.
        "${apt[@]}" --no-download "${packages[@]}" || exit 44
    }
    stock_sources() {
        # Match only Ubuntu Base 24.04.3's untouched sources. Extra repositories take priority.
        local sources=(/etc/apt/sources.list.d/*.sources) lists=(/etc/apt/sources.list.d/*.list)
        [[ ${#sources[@]} == 1 && ${sources[0]} == /etc/apt/sources.list.d/ubuntu.sources ]] || return 1
        [[ ! -e ${lists[0]} && -f /etc/apt/sources.list ]] || return 1
        [[ $(sha256sum /etc/apt/sources.list) == 8ce6407d5487bed332b5fcb4aab26dacf3f516d811c26792efb0c67f06f1958b\ * ]] || return 1
        [[ $(sha256sum "${sources[0]}") == "$stock_hash "* ]]
    }
    install_deps() (
        (( ${#deps[@]} )) || exit 0
        type -P apt-get >/dev/null || exit 41
        failure=42
        keyring=/usr/share/keyrings/ubuntu-archive-keyring.gpg
        archive=
        if [[ -s $keyring ]] && grep -qx 'ID=ubuntu' /etc/os-release && grep -qx 'VERSION_CODENAME=noble' /etc/os-release; then
            case "$(dpkg --print-architecture)" in
                arm64) archive=ubuntu-ports; stock_hash=9fcfc0471807af385108d77aa63d0bdc3cc4f8e276a89f2bd9681f4bf8467a3f ;;
                amd64) archive=ubuntu; stock_hash=9a4af756e974a7a6b0a447705d1d12366cfa4d860d8722b652d69d8e1b44e34f ;;
            esac
        fi
        stock=false
        if [[ -n $archive ]] && stock_sources; then
            stock=true
        else
            try_source && exit 0
            [[ -n $archive ]] || exit "$failure"
        fi
        components=main
        [[ " ${deps[*]} " != *' python3-venv '* ]] || components='main universe'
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
                'Suites: noble noble-updates noble-security' "Components: $components" \
                "Signed-By: $keyring" > "$work/ubuntu.sources" || exit 41
            try_source -o "Dir::Etc::sourcelist=$work/ubuntu.sources" -o Dir::Etc::sourceparts=- \
                -o "Dir::State::lists=$work/lists" && exit 0
        done
        if $stock; then try_source && exit 0; fi
        exit "$failure"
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

internal fun installCommand(cli: OrcaCli): String =
    installRecipe(cli.executable, cli.packageName, cli == OrcaCli.Aider)

internal fun installCommand(cli: heizige.kk.khatkit.app.feature.orca.data.CliDescriptor): String {
    val python = cli.install.type == "pip"
    val spec = cli.install.`package` + (if (python) "==" else "@") + cli.install.version
    return installRecipe(cli.executable, spec, python)
}

private fun installRecipe(executable: String, spec: String, python: Boolean): String {
    val env = if ("==" in spec) "venvs/$executable" else executable
    val recipe = if (python) $$"""
        python3 -c 'import venv, ensurepip' || deps+=(python3 python3-venv)
        install_deps
        python3 -m venv "$prefix/$$env" || exit 41
        "$prefix/$$env/bin/python" -m pip install --disable-pip-version-check --index-url https://pypi.org/simple --upgrade $$spec
        ln -sfn "$prefix/$$env/bin/$$executable" "$prefix/bin/$$executable"
    """.trimIndent() else nodeRuntime + "\n" +
        "npm install --global --prefix \"\$prefix\" --registry=https://registry.npmjs.org --no-fund --no-audit --include=optional $spec"
    return preamble + bootstrap + "\n" + recipe
}
