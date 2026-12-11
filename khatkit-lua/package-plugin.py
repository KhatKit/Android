#!/usr/bin/env python3
"""Package native-only Lua extension for the existing dependency marketplace."""
import hashlib
import json
from pathlib import Path
import tomllib
import zipfile

root = Path(__file__).resolve().parent
version = tomllib.loads((root / "Cargo.toml").read_text())["package"]["version"]
targets = {"arm64-v8a": "aarch64-linux-android", "x86_64": "x86_64-linux-android"}
manifest = {
    "kind": "dependency",
    "name": "lua-runtime",
    "plugin_id": "lua-runtime",
    "version": version,
    "runtime_api": 1,
    "api_version": "1.0.0",
    "abi": list(targets),
    "display_name": {"en": "Lua runtime", "zh": "Lua 运行库"},
    "description": {"en": "Optional compatibility runtime for Lua cards.", "zh": "按需安装的 Lua 卡片兼容运行库。"},
}
output = root / "build" / f"lua-runtime-{version}.zip"
output.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
    archive.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=2))
    archive.write(root.parent / "LICENSE", "LICENSE")
    for abi, target in targets.items():
        archive.write(root / "target" / target / "release/libkhatkit_lua.so", f"lib/{abi}/libkhatkit_lua.so")
digest = hashlib.sha256(output.read_bytes()).hexdigest()
output.with_suffix(".zip.sha256").write_text(f"{digest}  {output.name}\n")
print(f"{output}\nsha256: {digest}")
