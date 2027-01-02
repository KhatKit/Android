<div align="center">
  <img src="docs/khatkit.svg" alt="KhatKit 应用图标" width="100" height="100" />
  <h1>KhatKit</h1>
  <p>在 Android 上与多种模型对话，调用工具卡片，自动完成重复操作。</p>
</div>

KhatKit 是一款基于 [RikkaHub](https://github.com/rikkahub/rikkahub) 深度定制的原生 Android AI 助手。
你可以为不同任务配置独立的助手，分别选择模型、工具和可访问的文件夹。例如，让一个助手搜索资料、分析文档，
让另一个助手在绑定的 Linux 工作区里修改代码、运行测试。

## 主要功能

### 一个客户端，连接多种模型

KhatKit 支持 OpenAI、Google、Anthropic 以及兼容这些接口的服务商。你可以按任务选择模型和服务商，
配置自定义 API 地址、请求头与请求体，并为每个助手单独设置提示词、工具和模型参数。
会话支持消息分支，重新生成或探索不同回答时可以保留原来的对话路径。

### 工具卡片与助手私有工具

你可以从 Hub 按需安装工具卡片，在卡片界面直接操作，或让助手在对话中调用卡片完成计算、查询和内容处理。
对于经常重复的计算，还可以让助手在对话中编写工具。查看源码和试运行结果后，你可以将它保存为当前助手的私有工具。
其他助手无法调用这个工具。

默认卡片运行时使用 MoonBit 编译的 WebAssembly；现有卡片还兼容 Lua、JavaScript 和 command。
宿主通过统一 bridge 提供网络、文件、存储、媒体、图像、AI 与系统能力，让不同运行时的卡片复用同一套
Android 集成。运行时和能力接口见[卡片运行时说明](docs/card-runtime.md)与
[脚本 API 参考](docs/script-api-reference.md)。

卡片源码与产物由独立的 [KhatKitCards](https://github.com/KhatKit/Crads) 仓库维护。

### 设备自动化与项目工作区

无障碍自动化支持查找界面节点、点击、输入、滚动和手势。你可以录制操作生成卡片，也可以用触发器和工作流
编排重复任务。Root、Shizuku 和无障碍等高权限能力按需启用；是否开放由设备上的授权状态决定。

KhatKit 提供基于 PRoot 的 Linux 工作区。绑定项目目录并启用 Shell 后，助手可以在工作区内读写文件、
执行命令。你可以按工作区设置工具审批，也可以为可信项目开启「项目自主执行」，让当前助手在单聊编程任务中
连续运行前台命令。后台命令和明确设为需审批的工具仍需确认。

### 一套能力，多种入口

卡片不仅能从聊天中被 AI 调用，也能在 App 工具界面独立运行。KhatKit 还内置 Web API 和 MCP 服务，
可将本机卡片提供给 vFlow、Claude Desktop、Cursor 等支持 MCP 的客户端使用。

搜索、文档解析、代码高亮、图片生成、语音转写与朗读、AI 翻译等能力也集成在客户端中；聊天消息可呈现
代码、表格、LaTeX 和 Mermaid 内容。这样日常对话、资料处理和自动化任务可以在同一个工作流里完成。

### 界面与日常体验保持一致

KhatKit 使用原生 Android 与 Jetpack Compose 构建，以 Material 3 作为页面骨架，并通过
[Mochi Compose](https://github.com/feice11/mochi-compose) 提供统一的主题、字阶、形状和交互设计。
应用支持浅色、深色及多种外观配置，并提供首次启动引导，帮助你逐步配置服务商和所需权限。

## 项目生态

KhatKit 的客户端、卡片和 Hub 服务端分别维护，职责清晰，也能独立演进：

| 项目 | 作用 |
| --- | --- |
| [KhatKit Android](https://github.com/KhatKit/Android) | Android 客户端、卡片运行时、自动化与本机 Web API |
| [KhatKitCards](https://github.com/KhatKit/Crads) | 独立卡片源码、MoonBit SDK 与卡片发布产物 |
| [KodeHeapServer](https://github.com/KhatKit/KServer) | Hub 服务端：扩展市场、账户与工具授权、公告和应用更新 |
| [Mochi Compose](https://github.com/feice11/mochi-compose) | 客户端 UI 组件库与设计系统 |

应用包名为 `heizige.kk.khatkit`。更多变化见[更新日志](CHANGELOG.md)。

## 开发与构建

开发环境需要 JDK 21、Android SDK（compileSdk 37.2）和仓库自带的 Gradle wrapper。修改卡片 native 运行时
时还需要 NDK 28.2.13676358 与 Rust。Mochi 的本地补丁依赖可通过
[构建脚本](.github/scripts/build-mochi.sh)准备。

本地编译和 JVM 单元测试如下。完整测试套件会调用 MoonBit 工具链，运行前请确认 `moon` 已加入 `PATH`。

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
```

Debug 和 Release APK 通过 GitHub Actions 的 **Build APK** workflow 构建；提交并推送代码后，在 Actions
中运行 workflow 并下载构建产物。开发约定与详细架构见 [AGENTS.md](AGENTS.md) 和
[架构地图](docs/architecture-map.md)。

## 许可证

本项目基于 [GNU Affero General Public License v3.0](LICENSE)（AGPL-3.0）开源。
