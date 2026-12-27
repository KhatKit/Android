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
check_event codex '{"type":"history","begin":true,"rows":["{\"type\":\"event_msg\",\"payload\":{\"type\":\"user_message\",\"message\":\"hi\"}}"],"finish":true}' '"ask":"hi"'
check_event claude '{"type":"history","begin":true,"rows":["{\"type\":\"assistant\",\"message\":{\"content\":\"hello\"}}"],"finish":true}' '"answer":"hello"'
check_event gemini '{"type":"history","begin":true,"rows":["{\"type\":\"user\",\"content\":\"hello\"}"],"finish":true}' '"ask":"hello"'
check_event opencode '{"type":"history","begin":true,"rows":[{"message":"{\"role\":\"assistant\",\"text\":\"ok\"}"}],"finish":true}' '"answer":"ok"'
check_event aider '{"type":"history","begin":true,"rows":[{"line":"# aider chat started","offset":42},{"line":"#### test"}],"finish":true}' '"segment":"aider-42"'
for id in codex opencode claude gemini aider; do
    check_event "$id" '{"type":"profile"}' '"markers"'
    check_event "$id" '{"type":"catalog","lines":[]}' '"models":[]'
done
