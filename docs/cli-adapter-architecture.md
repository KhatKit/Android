# KhatKit 多 CLI 接入：工作区运行、按需解析、ChatPage 展示

> 下一阶段开发与验收见 [外部 CLI 深度接入升级规范](cli-chat-upgrade.md)。本文记录现有架构、ABI 与发布流程；升级规范中的目标功能按阶段验收。

**状态：Codex、OpenCode、Claude Code、Gemini CLI、Aider 适配器 1.1.0 已于 2026-12-27 发布至 [Hub 签名目录](https://heizige.top/api/khatkit/cli/index.json)。** `cli-adapters/` 是独立的 Rust 工程，不是 Android 模块或 assets。每个 CLI 产出自己的 `.kkcli`，APK 不携带这五个 WASM 或终端规则文件。未经发布的包、无法验签的包和任意自定义命令都不能获得聊天输入框。

## 从旧路径到新路径

过去 Orca 通过 `OrcaCli` 枚举扫描固定程序，在 Termux PTY 启动 Codex / OpenCode 等 TUI。`TerminalFrame` 从光标行、上下文和页脚判断输入框、菜单和工作模式，`TerminalTranscript` 合并重绘，`CliHistoryRepository` 读取原生记录。`CliChatBackend` 已经能把这些数据交给 `ChatPage`，无需增加新的聊天页。

现在安装面板来自 Hub 签名目录。**结构化模式不抓屏**，由工作区子进程的标准输入输出双向通信。PTY 只用于没有结构化协议的 CLI、登录和显式回退。

```text
KodeHeapServer ── 签名目录、按哈希校验的 .kkcli ──► CliAdapterRepository
                                                       │
OrcaCliPanel ── 一次确认 ──► CliInstallManager ──► 当前 Workspace 的 Linux
                                                       │
ChatPage ◄── CliChatBackend ◄── CliSessionManager ◄──► 进程 stdin/stdout
            │                       └── 每会话一个受限 WASM 实例
            └── TerminalChatSession ◄──► PTY（按帧解析）
```

`feature/orca/` 持有目录、安装与会话生命周期；`:workspace` 只管理文件、进程、镜像和挂载，不理解任何 CLI 协议。`feature/chat/` 使用原有路由 `Screen.Chat(id, cli = CliChatTarget(...))`，把会话状态投影为 `Conversation / MessageNode / UIMessage`，不调用普通 Assistant 推理、不把对话写入聊天库。Hub 不接收提示词、登录信息或 CLI 历史；CLI 仍会按自己的设置访问其服务商。

参考 [Orca Native Chat](https://github.com/stablyai/orca/blob/main/docs/site/content/docs/agents/native-chat.mdx) 和 [Orca 打开历史的逻辑](https://github.com/stablyai/orca/blob/main/mobile/src/agent-history/open-mobile-agent-history-chat.ts)：用原生会话 ID 关联活动进程与归档，不能把终端滚屏视为持久历史。

## 安装和复用边界

1. 选择工作区和 CLI，确认一次。`CliInstallManager` 在应用作用域内按工作区串行准备；先验包和试运行 `probe`，再修改 Linux。取消确认不创建进程。
2. `WorkspaceRepository.prepareCliLinux` 复用 READY 环境；只在 DISABLED、Linux 目录为空且 ABI 为 arm64-v8a 或 x86_64 时，下载 Ubuntu Base 24.04.3 并在解包前校验固定 SHA-256。BROKEN、已有残留或不支持的设备需手动处理，不能自动重装覆盖。
3. 在 guest 的 HOME 探测 `--version`。安装命令由 Kotlin 固定模板生成，只有明确缺失才安装。npm 使用私有前缀和现有兼容 Node 或固定哈希的 Node，pip 使用独立 venv。仅锁定顶层包，不保证传递依赖不变。版本不符保留已有程序，提示手动处理。CLI 包来自上游注册表，Hub 不托管 CLI 二进制。
4. 完成后点启动。首次登录由用户在该工作区的终端执行。启动前再核对版本；工作区内复用 Linux、运行时及 CLI 登录状态，跨工作区只复用验签后的解析包。安装标记是提示，不是执行授权。

## 适配器 ABI v2（源码，尚未发布）

Android 请求 `index.json?maxAbi=2`，继续验签并选择同一 ID 的最新兼容版本。未提供参数的旧客户端只接收 ABI v1。Codex `2.0.0` 适配器不改变 CLI 安装版本。旧包不获得新版能力。

- 新字段 `event {id,kind,detail,finished}`、`progress {id,text}`、`plan`、`status` 和 `failure` 按轮合并至只读时间线。文件展示直接使用 `changes[].path/diff`。普通消息与时间线保存在设备独立的 `cli-history.db`，不写助手数据库。恢复时不从记录恢复审批权或写入队列。
- `question {id,questions}` 由宿主排队；显式回答发 `answer {requestId,answers}`，只允许写回同一个请求。`resolved`、断开和轮次结束使按钮失效。原有 `approval` 仍只在明确操作时写入。
- `steer {turn,session,text}` 对应 `turn/steer` 的 `expectedTurnId`；`steered` 为回执。排队是宿主行为，不走 steer，停止或失败后需手动继续。`skills`、`efforts` 仅使用协议实际返回的候选项。
- 历史检索限本机库；原生旧档案仍经 v1 阅读器导入。设备验收见 [Agent 与 CLI 手动验收](agent-cli-verification.md)。
- `cards` 仅在用户勾选时启动独立回环 HTTP 服务。宿主在 WASM 输出之后对 `thread/start` 或已核验 ID 的 `thread/resume` 注入 `config.mcp_servers.khatkit`，不通过命令行、环境或 WASM 传递授权头。协议依据：[ThreadStartParams](https://github.com/openai/codex/blob/main/codex-rs/app-server-protocol/schema/json/v2/ThreadStartParams.json)、[ThreadResumeParams](https://github.com/openai/codex/blob/main/codex-rs/app-server-protocol/schema/json/v2/ThreadResumeParams.json)、[配置 Schema](https://github.com/openai/codex/blob/main/codex-rs/core/config.schema.json)。固定 CLI 版本的真实连接仍待测试。长文本及卡片私有目录下的文件快照仅可在本进程通过引用读取，默认不开放任意文件路径。

## 适配器 ABI v1

| 包（`examples/` 下同名 `.json` 和 `.rs`） | 主协议 | 已实现的协议能力，实际取决于 CLI 版本和账户 |
|---|---|---|
| codex | `app-server` JSON-RPC | 线程新建/恢复、流、工具状态、命令/文件审批、取消、模型列表、本地图片 |
| opencode | `acp` | 会话新建、按 `loadSession` 恢复、流、工具、单次授权、取消、模型 |
| gemini | `--acp` | 独立入口和登录错误处理，与 OpenCode 共用 ACP 编解码源码 |
| claude | `-p` + 双向 `stream-json` | 文本增量、工具、审批、打断、`--resume` |
| aider | PTY | 提示符、文本、去除状态噪声；共享日志分段只读，不能精确恢复单段 |

宿主调用现有 `WasmScriptEngine.Parser`，不注册卡片 bridge，不传 Android Context、令牌或文件句柄。包导出 `kk_init / kk_alloc / kk_free / kk_handle / kk_shutdown / kk_last_error`。32 MiB 内存、每次 1000 ms 对应的 fuel 预算、输入/输出各限 1 MiB。进程 stdout 仅接受逐行 JSON 对象，单行不超过 512 KiB；单独排空 stderr，不混入消息。

事件使用 UTF-8 JSON，每次返回一个对象，无动作返回 `{}`。新增 CLI 可从 `examples/opencode.rs` 或 `examples/aider.rs` 起步。

| 输入 `type` | 数据与返回值 |
|---|---|
| `probe` / `start` | 试载可声明 `pty:true`；启动返回 `write:[对象]` 握手或 `ready:true` |
| `line` | `line` 是 CLI 输出对象，宿主附上 `session/turn/model`。返回 `session/turn/ready/models/delta/tool/done`，或 `error/login` |
| `send` / `cancel` / `model` | 用户输入在 `text`，图片路径在 `images`，选择在 `model`。`send` 必须生成一条 JSON 消息，不能返回 shell 命令 |
| `frame` | 终端上文 `above`、光标行 `cursor`、当前编辑内容 `input`；返回 `output` 和 `ready`。不能返回按键 |
| `profile` | PTY 启动前获取 `markers`、可选的 `editor/model/mode/status/overlay` 等识别规则。宿主使用 RE2/J 编译，缺失或无效时不开放 PTY 聊天 |
| `catalog` | 传入 `lines`，返回 `models:[{id,name,variants,image}]`。宿主再校验 ID、显示名和推理等级。区别于结构化会话的 `model` 操作 |
| `history` | 每个文件或 SQLite 会话先传 `begin:true,name` 重置状态，再传 `rows` 或分片 `chunk,last`，最后 `finish:true`。每次接收 `events` 数组，`more:true` 时传 `next:true` 取下一页 |

`history` 返回的事件可设置 `id/title`、追加 `ask`、更新当前轮 `answer`、以 `segment/stamp` 分段或以 `exclude:true` 排除整个会话。宿主只接收文本和标识符，不执行适配器提供的文件路径、SQL 或按键。JSONL 保留首行和完整行尾部，单文件最多读取 2 MiB 正文，分批发送；每个会话最多展示最近 40 轮。关联历史时校验原生 ID，隐藏注入上下文，不持久化解析结果。

每个会话仅一个消费者读写协议。握手后 `line` 不可再主动写 stdin。审批返回 `approval:{id,description,allow,deny}`，两种回复是候选 JSON，只有当前界面的用户决定能消费待处理请求一次。并发审批或未知必答请求不能默许。握手限时 30 秒。用户主动打开终端时，只有在没有恢复旧会话、没有发出可能创建会话的后续握手或用户消息、且声明 PTY 支持时才附加解析器；其余情况只开原始终端，不重放提示词。

应用内切换页面只重新绑定会话。显式关闭、删除工作区或刷新后发现撤销会终止相应进程。只保存工作区、CLI、路由 UUID 到原生 ID 的绑定。进程死亡后以原生历史为准，点击恢复才启动；不按最近一条记录猜测。图片通过会话专属临时目录映射到 `/kk-images`，会话退出清理。

## 服务端与发布

`KodeHeapServer/modules/khatkit/src/service/KhatKitCliStore.kt` 复用 `KhatKitDependencySigner`。第一阶段是单写者文件存储：`uploads/khatkit-cli-artifacts/<sha256>.kkcli` 不可变，`releases.json` 原子替换作为提交点。需持久卷、私有存储，不能把该目录挂成静态下载。多实例写入前需把状态迁至带唯一键和条件更新的数据库。

```bash
rustup target add wasm32-unknown-unknown
cargo test --locked --examples --manifest-path cli-adapters/Cargo.toml
bash cli-adapters/smoke.sh
sha256sum cli-adapters/target/*.kkcli
```

`smoke.sh` 调用 `package.sh`，再通过仓内 wasmi 执行五个发布产物，覆盖实时协议、历史、终端配置与模型目录。Android 的历史、模型 JVM 测试需要 Cargo，用 `src/bin/archive_fixture.rs` 调用同一套 Rust 入口，测试程序不进入包。打包仅需 `bash cli-adapters/package.sh`。`.kkcli` 是最大 8 MiB 的 ZIP，必含 `manifest.json`、`adapter.wasm`，可选 `icon.png`、`locales/en.json`、`locales/zh.json`。拒绝重复路径、非白名单文件及超限条目。

1. 部署带签名配置的 Hub，确认公钥与 Android 固定公钥一致。DEVELOPER 或 ADMIN 携带管理端 JWT，`POST /admin/khatkit/cli/upload`，请求体直接传 ZIP 字节。记录响应的 `sha256`，此时为 `pending`，不公开。
2. 审核源码、安装包名和版本、参数、权限、真实 CLI 协议及哈希；服务端格式校验不会替代人工审核。ADMIN 或 DEVELOPER 账号携带 JWT 调用 `POST /admin/khatkit/cli/{id}/{version}/publish?sha256=…`。这里的 `version` 是适配器版本，非 `install.version`。
3. `GET /api/khatkit/cli/index.json` 或 `GET /api/khatkit/cli/{id}` 返回 `{payload,signature}`。先验原始 payload 字符串，再解码 `khatkit-cli-v1`。客户端选各 ID 最新兼容版；`GET /api/khatkit/cli/{id}/{version}/download` 下载。验包签名、SHA-256、清单一致性及 WASM 试载通过才缓存。
4. ADMIN 或 DEVELOPER 账号调用同路径 `revoke?sha256=…` 代替 `publish` 撤销；下载返回 410。版本不可覆盖或重新发布，修复要升版本。目录保留撤销记录，拒绝早于本机缓存 `issuedAt` 的索引。网络不可用时可复用已验证缓存，离线设备不能即时得知撤销，重新进入面板或刷新后才生效。

## 迁移边界

每个包由 `examples/<id>.rs` 引入自己的 `history/<id>.rs` 和 `terminal/<id>.json`，只包含该 CLI 的实时协议、历史消息解码、终端规则和模型列表映射。Codex 合并双来源消息，Claude 过滤工具和分支记录，Gemini 应用追加更新与回退，OpenCode 组合消息和分片，Aider 按日志字节位置分段。包版本 `1.1.0` 在 ABI v1 新增 `history/profile/catalog` 能力，不改变 `install.version`。升级时应先发布新版适配器。旧包缺少对应能力时不回退到内置解析；没有历史文件时不会为读历史下载包，离线阅读需要已验证的目录和适配包缓存。活动 PTY 同步历史复用启动时的包，独立创建历史解析实例，并检查撤销状态。

新增使用现有安装模板和事件集的 stdio CLI，只需添加 Rust 入口、清单、Cargo example 声明和测试，发布后即可安装并开始新聊天。Android 仍按 `OrcaCli` 限定原生记录位置、旧版文件索引、OpenCode 只读查询、模型探测命令及必要的字段筛选；通用终端防误输入、模型菜单操作和图片路径也由宿主管理。全新 ID 不会自动获得本地历史与专有菜单能力，扩展这些权限必须先修改宿主。

## 手动验收（待真机执行）

**改动点**：`feature/orca/OrcaCliPanel.kt:149` 动态目录、安装与停止确认；`feature/chat/CliChatBackend.kt:73` 活动会话和归档重连；`feature/chat/CliInputActions.kt:76` 输入、模型、审批和中断；`feature/chat/ChatPage.kt:431` 图片入口。相对 `app/src/main/java/heizige/kk/khatkit/app/`。

**复现路径**：先在测试 Hub 发布匹配包并确保客户端连接该环境。启动 → 聊天抽屉 → Orca → 选择空工作区 → 安装 → 终端按 CLI 要求登录 → 返回 Orca → 启动 → ChatPage。另备一个已有 Linux 和不同版本 CLI 的工作区。

**预期结果**

- [ ] 取消确认不安装；确认一次后按需准备环境；同一工作区再次打开无需重装，另一个工作区不继承登录。
- [ ] 已有不同版本不被覆盖。断网首次使用提示重试，有有效缓存时可加载本地包。
- [ ] 发中文和多行文本，增量只形成一条回复。审批未点击时无回复，拒绝和允许各只发一次；检查停止、模型切换、Codex 图片。
- [ ] 切页回来无重复进程。关闭确认取消后继续运行，确认后退出。重进历史只读取指定 ID，显式恢复不重放用户输入。
- [ ] Aider 重绘不追加重复内容；登录、审批、菜单不自动按回车。自定义命令仅打开终端。
- [ ] 用已缓存的五个包断网重进历史，核对原生 ID、轮次和代码块；工具结果、内部上下文和子代理会话不出现在正文。无对应包的工作区不显示伪造历史。
- [ ] 刷新撤销目录后停止受影响会话，其他版本不受影响。验签失败不运行新包。

**边界**：浅/深色、玻璃开关、减弱动效、大字号、窄屏/宽屏、预测性返回取消与完成；安装中切工作区、进程被杀、网络中断、磁盘不足、版本错配、握手超时及发送后断连。真实登录、工具授权和模型调用需要单独验证，协议样本测试不能替代。
