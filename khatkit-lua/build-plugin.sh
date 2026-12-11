#!/usr/bin/env bash
# Builds a separate market ZIP. Never copies Lua into any Android jniLibs directory.
set -euo pipefail
lua_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
lua_ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:?Set ANDROID_HOME or ANDROID_NDK_HOME}/ndk/28.2.13676358}"
lua_llvm="$lua_ndk/toolchains/llvm/prebuilt/linux-x86_64"
export PATH="$lua_llvm/bin:$PATH"
export AR="$lua_llvm/bin/llvm-ar"
for lua_abi in arm64-v8a x86_64; do
  case "$lua_abi" in
    arm64-v8a) lua_target=aarch64-linux-android; lua_cc=aarch64-linux-android26-clang ;;
    x86_64) lua_target=x86_64-linux-android; lua_cc=x86_64-linux-android26-clang ;;
  esac
  export CC="$lua_llvm/bin/$lua_cc"
  export CXX="${CC}++"
  lua_linker_key="CARGO_TARGET_$(tr '[:lower:]-' '[:upper:]_' <<< "$lua_target")_LINKER"
  env "$lua_linker_key=$CC" cargo build --manifest-path "$lua_root/khatkit-lua/Cargo.toml" \
    --release --locked --target "$lua_target" "$@"
done
python3 "$lua_root/khatkit-lua/package-plugin.py"
