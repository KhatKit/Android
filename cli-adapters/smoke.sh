#!/usr/bin/env bash
# Run the release binaries through the same wasmi engine as the Android JNI wrapper.
set -euo pipefail
cd "$(dirname "$0")"
bash package.sh
host=../docscard-runtime-wasm
check_event() {
    local id=$1 event=$2 want=$3 output
    output=$(cargo run --quiet --locked --manifest-path "$host/Cargo.toml" --bin docscard -- run \
        --card "target/wasm32-unknown-unknown/release/examples/$id.wasm" \
        --manifest "$host/examples/unicode_tool/manifest.json" --event "$event")
    if [[ "$output" != *"$want"* ]]; then
        printf '%s: expected %s; got %s\n' "$id" "$want" "$output" >&2
        exit 1
    fi
    printf '%s: %s\n' "$id" "$output"
}
check_event codex '{"type":"start"}' '"method":"initialize"'
check_event claude '{"type":"send","text":"你好"}' '"content":"你好"'
check_event opencode '{"type":"start"}' '"protocolVersion":1'
check_event gemini '{"type":"line","line":{"error":{"code":-32000}}}' '"login":true'
check_event aider '{"type":"frame","cursor":"ask>","above":"hello"}' '"ready":true'
