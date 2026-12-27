#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
cargo build --locked --release --examples --target wasm32-unknown-unknown
for spec in examples/*.json; do
    id=$(basename "$spec" .json)
    dir=$(mktemp -d target/package.XXXXXXXX)
    cp "$spec" "$dir/manifest.json"
    cp "target/wasm32-unknown-unknown/release/examples/$id.wasm" "$dir/adapter.wasm"
    (cd "$dir" && TZ=UTC touch -t 200001010000 manifest.json adapter.wasm &&
        TZ=UTC zip -q -X bundle.zip manifest.json adapter.wasm)
    mv "$dir/bundle.zip" "target/$id.kkcli"
    unlink "$dir/manifest.json"
    unlink "$dir/adapter.wasm"
    rmdir "$dir"
done
