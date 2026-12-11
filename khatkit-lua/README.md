# 可选 Lua 运行库

APK 不包含 Lua 解释器。内置 `khatkit_core` 仅提供 JS / WASM；
本目录独立构建 `libkhatkit_lua.so`，与内置库没有链接依赖。
卡片 bridge、64 MiB 内存限制、取消 / 超时和 Lua 沙箱约束保持一致。

## 构建与分发

需要 Rust 的 `aarch64-linux-android`、`x86_64-linux-android` target 和 Android NDK 28.2.13676358。
只编译原生库和扩展 ZIP，不组装 APK：

```sh
ANDROID_NDK_HOME=/path/to/android/ndk/28.2.13676358 bash khatkit-lua/build-plugin.sh
```

产物为 `khatkit-lua/build/lua-runtime-1.0.0.zip` 和 `.zip.sha256`。
也可手动触发 GitHub Actions **Build optional Lua runtime**，下载
`khatkit-optional-lua-runtime` artifact。脚本绝不把 Lua 复制到 Android `jniLibs`。

通过现有 Hub 统一市场发布 ZIP，条目的 `kind=dependency`、`name=lua-runtime`，
`version` 与 ZIP manifest 一致，`sha256` 必须填写整个 ZIP 的摘要。
这是市场扩展包，不是 `/api/dependencies` 使用的 dex bridge jar。
构建扩展和发布到 Hub 是独立步骤；宿主代码不会自动上传市场条目。

包结构：

```text
manifest.json                 # plugin_id=lua-runtime, runtime_api=1, abi=[...]
lib/arm64-v8a/libkhatkit_lua.so
lib/x86_64/libkhatkit_lua.so
```

首次运行 Lua 卡片才查询配置的 Hub 并下载扩展；校验市场 SHA-256、
插件身份、运行库 API、设备 ABI、ELF 架构和解压大小后，只提取当前 ABI 的库。
运行库保存到 `files/runtimes/lua/<包摘要>/<ABI>/`，加载前复核库摘要。
冷启动优先使用已安装记录，允许离线执行；同进程并发安装由共享 Mutex 串行化。
Hub 没有该扩展时返回 `LUA_RUNTIME_REQUIRED`，不会隐式换引擎。

这是与 OCR / 终端插件相同的 Hub 市场信任边界：摘要由所配置的 Hub 提供，
卡片不能指定运行库 URL、文件或摘要。不依赖卡片清单声明原生依赖。

## 验证

`khatkit-core/build-android.sh` 重建两个基础库后自动执行不含 Lua 的检查。
Gradle `:khatkit:preBuild` 和 Build APK workflow 也会拒绝旧的含 Lua 基础库。
CI 另检查最终 APK 的基础库标记和可选 Lua `.so`，避免误打包。

宿主平台 JNI 测试分别传入两个库，Lua 库建议用 release 构建，以满足下载库的大小限制：

```sh
cargo build --manifest-path khatkit-core/Cargo.toml
cargo build --manifest-path khatkit-lua/Cargo.toml --release
KHATKIT_NATIVE_LIB="$PWD/khatkit-core/target/debug/libkhatkit_core.so" \
KHATKIT_LUA_NATIVE_LIB="$PWD/khatkit-lua/target/release/libkhatkit_lua.so" \
./gradlew :khatkit:testDebugUnitTest
```

仅设置 `KHATKIT_NATIVE_LIB` 时仍可运行 JS / WASM 测试；Lua JNI 测试按独立运行库的可用性判断。
真实 Android 下载、动态加载与设备交互需要设备测试，JVM 检查不能代替。
