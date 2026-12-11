#!/usr/bin/env python3
"""Reject stale native cores or accidentally bundled Lua runtimes, including in APKs."""
from pathlib import Path
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[2]
MARKER = b"khatkit_base_runtime_without_lua_v1"
FORBIDDEN = (b"mlua-", b"mlua::", b"Lua 5.", b"LuaJIT", b"lua_engine.rs", b"LuaNative_native")


def check_core(name, data):
    if MARKER not in data or any(token in data for token in FORBIDDEN):
        raise ValueError(f"{name}: built-in core is stale or contains Lua; rebuild khatkit-core")
    print(f"Lua-free core OK: {name}")


def check_apk(path):
    with zipfile.ZipFile(path) as apk:
        cores = 0
        for name in apk.namelist():
            if not name.startswith("lib/") or not name.endswith(".so"):
                continue
            if name.endswith("/libkhatkit_core.so"):
                check_core(f"{path}:{name}", apk.read(name))
                cores += 1
            elif "lua" in Path(name).name.lower():
                raise ValueError(f"{path}: optional Lua library bundled: {name}")
        if not cores:
            raise ValueError(f"{path}: missing built-in core")


def main():
    paths = [Path(arg) for arg in sys.argv[1:]]
    if not paths:
        native = ROOT / "khatkit/src/main/jniLibs"
        paths = [native / abi / "libkhatkit_core.so" for abi in ("arm64-v8a", "x86_64")]
        for path in native.rglob("*.so"):
            if "lua" in path.name.lower():
                raise ValueError(f"optional Lua library in base jniLibs: {path}")
    for path in paths:
        if path.suffix == ".apk":
            check_apk(path)
        else:
            check_core(path, path.read_bytes())


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        sys.exit(f"::error::{error}")
