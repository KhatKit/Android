# KhatKit 卡片脚本开发文档

> 新卡片默认使用 **MoonBit → WASM**，开发和分发约定见
> [卡片运行时](card-runtime.md#默认引擎与可选脚本)。Lua 是显式选择的兼容格式；
> 本文的 Lua / JS 示例用于这类卡片，新 Lua 卡片应填写 `engine: "lua"`。
> Lua 引擎不随 APK 内置；首次运行需要从配置的 Hub 下载 `lua-runtime` 扩展。

本文档是 KhatKit 卡片开发的权威说明，覆盖 manifest 规范、脚本运行时、bridge 用法、触发器与自动化审批、安全合规与常见问题。内容以仓库当前代码为准（`card-validator`、`:khatkit`、`:khatkit-core`、`:app`）。

**接口清单以 [`script-api-reference.md`](script-api-reference.md) 为准**：那里列全了宿主提供的每个 bridge / 每个方法（签名、返回、脚本是否可调），并由 `BridgeApiDocTest` 双向校验，改了代码不改文档就会测试失败。本文的第 4 节讲「怎么用」，接口有没有、签名是什么去查那份清单。

配套阅读（可选，不作为必读依赖）：

- `docs/script-api-reference.md`：脚本可用宿主接口清单（权威索引，测试强制同步）
- `docs/triggers.md`：事件触发的最小说明（本文第 2.9、5 节已完整覆盖）

---

## 目录

1. [快速开始](#1-快速开始)
2. [card.json（manifest）完整参考](#2-cardjsonmanifest完整参考)
3. [脚本运行时](#3-脚本运行时)
4. [Bridge API 参考](#4-bridge-api-参考)
5. [自动化专题](#5-自动化专题)
6. [安全与合规](#6-安全与合规)
7. [调试与常见问题](#7-调试与常见问题)
8. [完整示例卡片](#8-完整示例卡片)
9. [附录：事件速查 / 错误码 / 能力对照](#9-附录)

---

## 1. 快速开始

### 1.1 卡片是什么

一张卡片 = 一个目录：`card.json`（声明）+ 一个入口脚本（`main.lua` / `main.js`），或 `engine: command` 时的纯命令模板。

- 卡片通过 `parameters`（标准 JSON Schema）暴露给 AI，AI 以 `khatkit__<name>` 工具名调用并填参。
- 脚本在宿主进程内执行，只能调用 `card.json` 中声明过的 bridge（纯文案 `i18n` 始终可用）；网络、文件、下载、UI 都由宿主 Kotlin 实现（厚宿主、薄脚本）。
- WASM 和 QuickJS（rquickjs）由内置 `khatkit_core` 提供；Lua 5.4（mlua）由按需下载的 `khatkit_lua` 提供。Lua / JS 共用同一套 bridge API，卡片显式选择对应的入口和语法。
- 脚本里出现的 bridge 调用与域名必须先在 manifest 里声明，`card-validator` 会做静态校验。

### 1.2 目录结构

```
cards/<name>/
  card.json      必须，manifest
  main.lua       入口（entry.lua）
  main.js        入口（entry.js）
  widget.lua     可选，聊天页小组件的独立入口（widget.entry.lua）
  README.md      可选
```

卡片不再放在 GitHub 项目的 APK assets 中。开发/维护目录为 Android 工作区的 `/home/heizige/文档/Android/KhatKitCards/<name>/`（服务端部署目录为 `/opt/KhatKitCards/<name>/`），由 Hub 独立分发。第三方卡片由卡片市场下载，解压到应用缓存目录的 `khatkit/cards/<name>/<version>/`。

### 1.3 最小 card.json

```json
{
  "name": "hello_card",
  "version": "1.0.0",
  "description": "示例卡片：向用户问好",
  "author": "you",
  "license": "MIT",
  "engine": "lua",
  "entry": { "lua": "main.lua" },
  "privilege": "none",
  "requires": { "bridges": ["ui"], "libs": [], "bins": [], "env": [] },
  "network": { "allow": [] },
  "parameters": {
    "type": "object",
    "properties": {
      "name": { "type": "string", "description": "要问候的人" }
    },
    "required": ["name"]
  },
  "ui": {
    "name": { "source": "ui", "widget": "input" }
  },
  "tags": { "domain": "text", "action": "create", "scene": "daily" }
}
```

### 1.4 最小 main.lua

Lua 脚本是一个 chunk，**最后用 `return` 返回一个 table**；参数在全局 `args` 里。

```lua
local name = args.name

-- AI 已填参就跳过表单；缺参数时才弹 UI 兜底
if not name or name == "" then
  local Column, TextField = ui.Column, ui.TextField
  local v = ui.form("打个招呼", Column {
    TextField { id = "name", label = "名字", value = "", required = true }
  })
  if not v then return { cancelled = true } end
  name = v.name
end

if not name or name == "" then return { error = "缺少名字" } end
return { message = "Hello, " .. name }
```

### 1.5 最小 main.js

JS 脚本顶层可以直接 `return`；参数在全局 `args` 里。

```js
let name = args.name;
if (!name) {
  const v = ui.form("打个招呼", [
    { type: "input", id: "name", label: "名字" }
  ]);
  if (!v) return { cancelled: true };
  name = v.name;
}
if (!name) return { error: "缺少名字" };
return { message: "Hello, " + name };
```

### 1.6 安装与运行方式

| 入口 | 说明 |
|---|---|
| 外部卡片 | 维护在独立 `KhatKitCards/<name>/` 目录，通过 Hub 分发；APK 不再打包卡片。 |
| 卡片市场 | 按 Hub 索引搜索 → 「安装 / 更新 / 卸载」，下载 zip 后落缓存；可在市场里查看/撤销卡片密钥。 |
| AI 调用 | `triggers` 含 `ai` 的卡片会以 `khatkit__<name>` 暴露给模型，AI 按 `parameters` 填参调用；云端未安装的卡片会在首次调用时按需下载。 |
| 用户手动 | `triggers` 含 `user` 的卡片在市场卡片上有「运行」按钮；不带参数运行，缺参数时由脚本自己弹 `ui.form`。 |
| 事件触发 | manifest 里声明 `events` 的卡片，在系统事件（定时/通知/应用启动/充电/Wi-Fi/网络/电量/屏幕/剪贴板/蓝牙/位置）发生时自动运行；总开关在「设置 → 自动化触发器」。 |
| AI 设备工具 | 无障碍服务在线时，AI 获得宿主专用 `khatkit__device_act`（`overlay_hide/show`、`screen_state`、`unlock`）；截图/点击等基本操作改由 a11y 卡片（`a11y_screen`、`a11y_act`、`a11y_visual_act`、`a11y_trace_replay`）承担。 |

`triggers` 与 `events` 相互独立：事件触发不要求声明 `["ai"]` 或 `["user"]`。

### 1.7 推荐开发循环

1. 在 `/home/heizige/文档/Android/KhatKitCards/<name>/` 下写 `card.json` + `main.lua`/`main.js`。
2. 用 AI 调用或市场「运行」触发，观察返回值与自动化看板。
3. 跑静态校验：`./gradlew :card-validator:run --args="/home/heizige/文档/Android/KhatKitCards"`。
4. 发布到 Hub 时保持 `version` 递增，客户端靠版本号判断更新。

---

## 2. card.json（manifest）完整参考

解析实现：`card-validator/.../CardManifest.kt` + `CardParser.kt`；校验实现：`CardValidator.kt`。JSON 解析使用 `ignoreUnknownKeys = true`，未知字段会被忽略（但校验器会拒绝未知的枚举值）。

### 2.1 顶层字段总表

| 字段 | 类型 | 默认值 | 必填 | 说明与校验 |
|---|---|---|---|---|
| `name` | string | — | 是 | 全局唯一。必须匹配 `^[a-z][a-z0-9_]{1,63}$`：小写字母开头，后接 1–63 个小写字母/数字/下划线（总长 2–64）。否则 `NAME_INVALID`。 |
| `version` | string | `"0.0.0"` | 否 | 建议 SemVer（`1.2.3`，可带 `-beta`/`+build`）。不匹配只报 WARNING `VERSION_NOT_SEMVER`。内置卡片靠它判断覆盖更新。 |
| `description` | string | `""` | 否 | 一句话说明，展示给用户并作为 AI 工具描述的一部分（Hub 的 `summary` 优先）。 |
| `default_locale` | string | `"en"` | 否 | 卡片默认语言的 BCP 47 标签，见 2.11。 |
| `i18n` | object | `{}` | 否 | `{语言码: {文案键: 翻译}}`，不限语言种类，见 2.11。 |
| `author` | string | `""` | 否 | 作者。 |
| `license` | string | `""` | 否 | 许可证。 |
| `engine` | string | `"wasm"` | 否 | 新卡片默认 WASM；Lua / JS 卡片显式填写 `lua` / `js`，兼容旧 `auto` / `command`，其他值报 `ENGINE_UNKNOWN`。 |
| `entry` | object | `{}` | 条件 | `{ "lua": "main.lua", "js": "main.js" }`，至少一个与 `engine` 匹配（见 2.2）。 |
| `widget` | object | null | 否 | 空聊天页内嵌小组件：独立脚本入口、自动启动与最小能力集；字段/校验码/硬限制见 2.12。 |
| `privilege` | string | `"none"` | 否 | `none` / `elevated`，其他值报 `PRIVILEGE_UNKNOWN`。声明性字段，见 6.1。 |
| `requires` | object | `{}` | 否 | 能力声明，见 2.3。 |
| `network` | object | `{}` | 否 | `{ "allow": ["api.example.com"] }`，见 2.4。 |
| `permissions` | object | `{}` | 否 | 方法级权限与文件目录白名单，见 2.10。 |
| `parameters` | object | `{}` | 否 | 标准 JSON Schema，AI 填参依据，见 2.5。 |
| `ui` | object | `{}` | 否 | 参数 UI 声明（CI 白名单校验），见 2.5。 |
| `triggers` | array | `["ai","user"]` | 否 | `ai` / `user`，不允许空数组、重复或未知值，见 2.8。 |
| `events` | array | `[]` | 否 | 事件触发声明，18 种类型，见 2.9。 |
| `tags` | object | null | **是** | `{ "domain": ..., "action": ..., "scene": ... }`，词表见 2.6；缺失报 `TAGS_MISSING`。 |
| `compliance` | object | null | 条件 | `{ "risk": "low\|medium\|high", "note": "..." }`；`tags.domain == "game"` 时必填。 |
| `store` | object | `{ "quota_mb": 50, "secret": false }` | 否 | 卡片存储配额（file + db 合计）与敏感标记；`quota_mb` 最小按 1MB 生效。 |
| `pricing` | object | null | 否 | 调用计费：`{ "price": 0.0, "currency": "CNY" }`。缺省 = 免费；`price` 不能为负（`PRICING_PRICE_INVALID`），`currency` 不能空（`PRICING_CURRENCY_INVALID`）。实际扣费由 Hub 的套餐/工具次数结算，见 4.11。 |
| `command` | string | null | 条件 | `engine == "command"` 时必填，`{}` 占位符由宿主做白名单转义，见 3.8。 |

字段命名注意：事件里的 `package`、`level_below`、`level_above`、`radius_m` 使用下划线；
`text_contains` / `textContains`、`title_contains` / `titleContains` 两种写法都接受（`@JsonNames`）。
`requires` 里的 `dependencies` 同样兼容旧写法 `plugins`。

### 2.2 engine 与 entry 规则

| engine | entry 要求 | 运行时行为 |
|---|---|---|
| `wasm`（默认） | ABI manifest + `card.wasm` | MoonBit 编译后的默认分发格式，详见[卡片运行时](card-runtime.md#默认引擎与可选脚本)。 |
| `lua` | `entry.lua` 非空 | 用 Lua 引擎执行 `entry.lua`。缺失报 `ENTRY_MISSING`。 |
| `js` | `entry.js` 非空 | 用 QuickJS 引擎执行 `entry.js`。缺失报 `ENTRY_MISSING`。 |
| `auto` | `entry.lua` / `entry.js` 至少一个 | 按文件存在性选择：**JS 优先**（`entry.js` 存在即用 JS，否则 Lua）；两者都缺报 `ENTRY_MISSING`。 |
| `command` | 不读 entry | 执行 `command` 模板，`command` 为空报 `COMMAND_MISSING`。 |

### 2.3 requires

```json
"requires": {
  "bridges": ["tool", "ui", "store"],
  "libs": [
    { "name": "@khatkit/std", "lang": "js", "version": "^1.0.0" }
  ],
  "bins": [],
  "env": [],
  "dependencies": []
}
```

- `bridges`：声明脚本会用到的桥，取值只能是 `tool` `net` `fs` `json` `crypto` `time` `host` `system` `ai` `mediaPicker` `ui` `web` `browser` `download` `store` `shizuku` `root` `accessibility` `imageToolbox` `schedule` `i18n`，未知值报 `BRIDGE_UNKNOWN`。`i18n` 是始终注入的桥，写不写都不影响运行，只在需要显式声明能力时列上。运行时要求设备**全部具备**这些能力，缺任何一个返回 `BRIDGE_UNAVAILABLE`（错误文案会提示去「+」面板开启对应权限）。
- `libs`：共享库声明。`name` 为库名；`lang` 为 `lua` / `js`（默认 `js`）；`version` 为 SemVer 范围（默认 `*`）。宿主解析顺序：内置层 `assets/libs/<dir>/<version>/` → Hub CDN 共享库 registry；**只解析与当前引擎同语言的库**。脚本内用 `require(name)` 使用（Lua 走 `package.preload`，JS 为 CommonJS 形态）。
- `bins` / `env`：当前宿主版本未消费，保留字段，可留空数组。
- `dependencies`：原生依赖包（旧字段名 `plugins` 仍可解析）。依赖产物是从 Hub 下载的含 `classes.dex` 的 jar，校验 sha256 后由宿主 `DexClassLoader` 加载，**注册成同名 bridge**（如 `imageToolbox`），脚本调用方式与内置 bridge 一致：

  ```json
  "dependencies": [
    { "name": "imageToolbox", "version": "1.4.0", "sha256": "<64 位小写十六进制>", "signature": "<base64 DER>" }
  ]
  ```

  字段：`name` 小写开头、允许 camelCase（bridge 名）；`version` SemVer；`url` 留空时走 Hub 约定地址 `/api/dependencies/<name>/<version>`；`sha256` 必填且 64 位小写十六进制；`signature` 是 ECDSA P-256/SHA256withECDSA 分离签名（DER base64），缺失或验签失败一律拒绝加载。校验与加载错误码见 3.3 的 `DEPENDENCY_*`。

内置共享库 `@khatkit/std` 目前提供：

| Lua | JS | 说明 |
|---|---|---|
| `std.join_path(...)` | `std.joinPath(...)` | 拼接路径并合并重复 `/` |
| `std.file_size(bytes)` | `std.formatSize(bytes)` | 人类可读体积（B/KB/MB/GB/TB） |

### 2.4 network.allow

```json
"network": { "allow": ["api.example.com", "127.0.0.1"] }
```

- 空数组（默认）= 不允许联网，脚本里出现的任何 `http(s)://host` 都会被 CI 判定违规。
- CI 扫描脚本正文里的 `http(s)://<host>`，要求 host 等于白名单项或为其子域：`host == allowed || host.endsWith("." + allowed)`，比较时不区分大小写。例如声明 `example.com` 允许 `api.example.com`，但不允许 `example.com.evil.net`。
- 违规报 `NETWORK_UNDECLARED`。**运行时也会逐请求校验**：`net.*` 每次请求前解析 host，未命中白名单直接返回中文错误；旧 `tool.http*` 已废弃，请改用 `net`（见 [script-api-reference.md](script-api-reference.md) §3.1）。
- 声明 `127.0.0.1` / `localhost` 可以访问本机服务（如 vFlow 的本地 Web API）。

### 2.5 parameters 与 ui

`parameters` 是标准 JSON Schema，宿主直接读取其中的 `properties` 与 `required` 转成 AI 工具的输入 schema（`manifestInputSchema()`）。没有 `properties` 时卡片对 AI 仍可调用，只是没有参数表单。

```json
"parameters": {
  "type": "object",
  "properties": {
    "path": { "type": "string", "description": "文件路径" },
    "quality": { "type": "integer", "minimum": 10, "maximum": 100 }
  },
  "required": ["path"]
}
```

`ui` 是参数与组件映射的声明式元数据（给工具链/审核用，**宿主不会据此自动弹表单**，实际表单由脚本调用 `ui.form` 时描述）：

```json
"ui": {
  "path":    { "source": "ui", "widget": "file_picker" },
  "quality": { "source": "ui", "widget": "slider", "min": 10, "max": 100 }
}
```

- `source` 只能是 `ai` / `ui`，否则 `UI_SOURCE_INVALID`。
- `widget` 必须在宿主已实现的白名单内，否则 `UI_WIDGET_UNKNOWN`。白名单 = 旧式小写项 + 节点名两套写法：
  - 旧式（历史写法）：`text` `input` `number` `switch` `slider` `select` `radio` `file_picker` `dir_picker` `button` `progress` `markdown` `divider` `custom`。
  - 节点名（与 `ui.show` 的节点同名，推荐）：`Column` `Row` `Box` `Spacer` `Divider` `Card` `Section` `Text` `Markdown` `Image` `Badge` `ProgressBar` `TextField` `NumberField` `Switch` `Checkbox` `Slider` `Select` `RadioGroup` `FilePicker` `DirPicker` `Button`。
- 注意：`file_picker` / `dir_picker` 渲染为**路径文本框 + 「浏览」按钮**：不点按钮就是纯文本输入（历史行为不变），点按钮才弹选择器。`file_picker` 的 `filter` 描述媒体（`image/*`、`png` 等）时走应用内媒体选择器，其余（`application/pdf`、`*/*` 等）走系统文件选择器；`multiple = true` 允许多选，回填值是**换行分隔**的路径列表。`dir_picker` 弹系统目录选择器，回填目录的绝对路径（无法还原为真实路径时保持原值）。

### 2.6 tags（受控词表）

`tags` 必填（`TAGS_MISSING`），`domain` / `action` 各选一个，`scene` 可选：

- `domain`（10 选 1）：`file`（文件）`media`（图片/视频/音频）`app`（应用管理）`system`（系统设置）`net`（网络请求）`text`（文本处理）`device`（设备控制：屏幕/传感器）`game`（游戏：画面识别/挂机/自动任务）`social`（社交通讯）`data`（结构化数据：表格/数据库）。
- `action`（7 选 1）：`read` `convert` `batch` `clean` `monitor` `control` `create`。
- `scene`（可选，5 选 1）：`work` `dev` `daily` `privacy` `gaming`。

不合法分别报 `TAG_DOMAIN_INVALID` / `TAG_ACTION_INVALID` / `TAG_SCENE_INVALID`。`domain == "game"` 时必须提供 `compliance`，否则 `GAME_COMPLIANCE_MISSING`。

### 2.7 compliance / store / command

```json
"compliance": { "risk": "medium", "note": "需要无障碍权限，点击结果请自行确认" },
"store": { "quota_mb": 5, "secret": false },
"command": "pm disable {pkg}"
```

- `compliance.risk` 约定为 `low|medium|high`（默认 `low`），`note` 写清风险；除 `game` 域强制外，校验器不检查取值，请如实填写。
- `store.quota_mb` 控制卡片 `store` 文件 + 数据库的合计配额，超限写入报中文错误；`store.secret` 为保留标记，密钥 `secretGet/secretSet` 始终走 Keystore 加密。
- `command` 模板中的 `{参数名}` 会被 `args` 替换，宿主只允许 `[A-Za-z0-9._\-/:@]` 字符，含空格/中文/管道等一律拒绝执行；缺参数会失败。命令优先经 Shizuku，其次 root（见 3.8）。

### 2.8 triggers

```json
"triggers": ["ai", "user"]
```

- `ai`：卡片暴露为 AI 工具 `khatkit__<name>`，模型可调用；未声明 `ai` 的卡片不在工具列表里，调用会被拒绝（`TRIGGER_DENIED`）。
- `user`：卡片市场显示「运行」按钮。
- 默认两者都有；空数组报 `TRIGGER_EMPTY`，未知值（如 `timer`）报 `TRIGGER_UNKNOWN`，重复值报 `TRIGGER_DUPLICATE`。
- 触发来源同时决定运行期 UI 策略：`ai` / `user` 默认允许弹层，`schedule` / `on` / flow 默认 HEADLESS（`ui.*` 立即返回，不阻塞），见 3.5。
- 设备能力过滤：`requires.bridges` 有缺失的卡片对 AI 不可见；`privilege: elevated` 还要求设备具备 `shizuku` / `root` / `accessibility` 之一。

### 2.9 events（事件触发）

`events` 是数组，每项一个事件；一个卡片可以声明多个。总开关关闭时不会触发。事件运行参数通过 `args.event` 注入。

```json
"events": [
  { "type": "schedule", "times": ["08:00", "21:30"], "days": [1, 2, 3, 4, 5] },
  { "type": "schedule", "intervalMinutes": 30 },
  { "type": "notification", "package": "com.tencent.mm", "titleContains": "红包" },
  { "type": "app_launch", "package": "com.tencent.mm" },
  { "type": "charging", "state": "connected" }
]
```

#### 通用字段

| 字段 | 类型 | 说明 |
|---|---|---|
| `type` | string | 必填，仅 18 种取值（下表）；未知报 `EVENT_TYPE_UNKNOWN`。 |
| `times` | string[] | schedule 专用，严格 `HH:mm`（`00:00`–`23:59`）。 |
| `intervalMinutes` | int | schedule 专用，间隔分钟数，与 `times` 二选一。 |
| `days` | int[] | schedule 专用，1=周一 … 7=周日；空 = 每天。 |
| `calendar` | string | schedule 专用，`any`（默认）/ `workday` / `weekend` / `holiday`，按中国节假日日历过滤；其他事件写非默认值报 `EVENT_CALENDAR_UNSUPPORTED`，取值非法报 `EVENT_CALENDAR_INVALID`。 |
| `package` | string | notification / notification_click / notification_reply / app_launch / app_exit / app_install / app_uninstall 的包名；空 = 不限制（`notification_reply` / `app_exit` 必填）。 |
| `titleContains` | string | notification / notification_click / notification_reply 的标题包含（忽略大小写）；兼容 `title_contains`。 |
| `textContains` / `text_contains` | string | notification / notification_click / notification_reply 的正文包含；clipboard 新文本包含（忽略大小写）。 |
| `state` | string | 各状态类事件的转换方向/目标状态。 |
| `ssid` | string | wifi 热点名，空 = 任意；匹配忽略大小写。 |
| `device` | string | bluetooth 设备名包含，空 = 任意；匹配忽略大小写。 |
| `level_below` | int | battery：电量 ≤ 该值触发；`-1` 表示未设置。 |
| `level_above` | int | battery：电量 ≥ 该值触发；`-1` 表示未设置。 |
| `lat` / `lon` | double | location 圆心纬度 `[-90,90]` / 经度 `[-180,180]`。 |
| `radius_m` | int | location 半径（米，≥1）。 |

#### 18 种事件类型：匹配、校验与参数

| type | 必填/校验 | 运行时匹配 | `args.event` 字段 |
|---|---|---|---|
| `schedule` | 需要 `times` 或 `intervalMinutes`（≥1），否则 `EVENT_SCHEDULE_EMPTY`；`intervalMinutes` 不能为负；`times` 格式错 `EVENT_TIME_INVALID`；`days` 越界 `EVENT_DAY_INVALID`；`calendar` 取值错 `EVENT_CALENDAR_INVALID` | `times` 模式由**精确闹钟**（`TriggerExactAlarmScheduler`）在到点时唤醒服务，每 60 秒 tick 只作兜底（无闹钟权限 / `intervalMinutes` 模式）；命中本地时间 `HH:mm`（同分钟去重，跨天可重触发）或达到间隔；`days` 限定星期，`calendar` 按工作日/休息日/法定假日过滤 | `type`, `time`（如 `"08:00"`；间隔模式为当前时间） |
| `notification` | `package` / `titleContains` / `textContains` 不能全空，否则 `EVENT_NOTIFICATION_EMPTY` | 通知监听服务收到通知；包名精确匹配，标题/正文包含、忽略大小写 | `type`, `package`, `title`, `text` |
| `app_launch` | 无（`package` 可空 = 任意应用） | 无障碍服务每秒轮询前台包名变化；包名精确匹配 | `type`, `package` |
| `charging` | `state` 必须是 `connected` / `disconnected`，否则 `EVENT_CHARGING_STATE_INVALID` | 插拔充电器广播 | `type`, `state` |
| `wifi` | `state` 可空（任意变化）或 `connected`/`disconnected`，否则 `EVENT_WIFI_STATE_INVALID` | Wi-Fi 连接/断开回调；`ssid` 为空不限热点，否则精确匹配（忽略大小写） | `type`, `ssid`, `state` |
| `network` | `state` 必须是 `online` / `offline`，否则 `EVENT_NETWORK_STATE_INVALID` | 默认网络可用/丢失回调 | `type`, `state` |
| `battery` | 至少需要 `level_below` / `level_above` / `state` 之一（否则 `EVENT_BATTERY_EMPTY`）；state 只能 `charging`/`discharging`；level 取 `0..100`；两者同时设置时 `level_below < level_above`（否则 `EVENT_BATTERY_LEVEL_RANGE`） | 电量广播；`state` 空 = 不限充放电；`level_below>=0` 且电量 ≤ 值，或 `level_above>=0` 且电量 ≥ 值；均未设阈值时按 state 命中 | `type`, `state`, `level`（电量百分比） |
| `screen` | `state` 必须是 `on` / `off` / `unlocked` / `locked`，否则 `EVENT_SCREEN_STATE_INVALID` | 亮屏、灭屏（带锁屏时为 `locked`，否则 `off`）、解锁广播 | `type`, `state` |
| `clipboard` | `text_contains` / `textContains` 必填，否则 `EVENT_CLIPBOARD_EMPTY` | 每 2 秒轮询剪贴板，新文本包含关键字（忽略大小写）触发；Android 10+ 后台读取受限会静默跳过 | `type`, `text` |
| `bluetooth` | `state` 必须是 `connected` / `disconnected`，否则 `EVENT_BLUETOOTH_STATE_INVALID` | 蓝牙 ACL 连接/断开广播；`device` 空 = 任意，否则设备名包含（忽略大小写）；API 31+ 需要 `BLUETOOTH_CONNECT` | `type`, `state`, `device` |
| `location` | `state` 必须是 `enter` / `exit`（否则 `EVENT_LOCATION_STATE_INVALID`）；`lat`/`lon` 必填且范围合法；`radius_m ≥ 1` | 每 60 秒取一次最近位置（GPS/网络）；每个事件独立维护内外状态，**首次采样只记基线**，之后按 enter/exit 方向在边界转换时触发 | `type`, `state`, `lat`, `lon`（当前坐标） |
| `notification_click` | 与 `notification` 相同：`package` / `titleContains` / `textContains` 不能全空，否则 `EVENT_NOTIFICATION_CLICK_EMPTY` | 通知被移除且 reason 为「用户点击」；匹配语义同 `notification` | `type`, `package`, `title`, `text` |
| `notification_reply` | `package` 必填，否则 `EVENT_NOTIFICATION_REPLY_PACKAGE_REQUIRED`；`titleContains` / `textContains` 针对恢复出来的文本 | **启发式**：用户点击带 RemoteInput 的通知后，同包名在短窗口内到达的下一条通知视为一次直接回复；拿不到回复原文，也无法区分是否真的发送成功 | `type`, `package`, `title`, `text` |
| `app_exit` | `package` 必填，否则 `EVENT_APP_EXIT_PACKAGE_REQUIRED` | 无障碍轮询前台包名，**防抖确认后仍未回前台**才派发（避免切屏/系统弹层误报） | `type`, `package` |
| `app_install` | 无（`package` 留空 = 任意应用） | `PACKAGE_ADDED` 广播；应用升级（`EXTRA_REPLACING`）不触发 | `type`, `package` |
| `app_uninstall` | 无（`package` 留空 = 任意应用） | `PACKAGE_REMOVED` 广播；应用升级不触发 | `type`, `package` |
| `shortcut` | `name` 必填（快捷方式显示名称），否则 `EVENT_SHORTCUT_NAME_REQUIRED` | 桌面快捷方式（宿主为每个声明的 `shortcut` 事件发布一枚快捷方式）；点击后运行卡片 | `type`, `name` |
| `tile` | `name` 必填（磁贴显示名称），否则 `EVENT_TILE_NAME_REQUIRED` | 快捷设置磁贴（`TriggerTileService` 为每个声明的 `tile` 事件同步一枚磁贴）；点击后运行卡片 | `type`, `name` |

快捷方式 / 磁贴类事件的 `package` / `titleContains` 等字段不参与匹配；它们靠 `name` 区分同一卡片上的多条声明。

脚本读取事件参数：

```lua
local event = args.event or {}
if event.type == "notification" then
  local pkg, title, text = event.package, event.title, event.text
elseif event.type == "schedule" then
  local time = event.time
elseif event.type == "battery" then
  local level, state = event.level, event.state
end
```

事件运行还有冷却（防抖）与失败重试，详见 5.3。

### 2.10 permissions（方法级权限与文件目录白名单）

`permissions` 让卡片把「哪些方法可以直接用、哪些要问用户」写进 manifest，Hub 审核时可见。

```json
"permissions": {
  "methods": { "ai.chat": "allow", "fs.delete": "ask" },
  "fsRead": ["/storage/emulated/0/DCIM"],
  "fsWrite": [],
  "grants": []
}
```

| 字段 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `methods` | object | `{}` | key 为 `<bridge>.<method>`，value 为 `allow` / `ask` / `deny`。 |
| `fsRead` | string[] | `[]` | `fs` 可读目录前缀。空 = 只允许卡片私有目录。 |
| `fsWrite` | string[] | `[]` | `fs` 可写目录前缀。空 = 只允许卡片私有目录。 |
| `grants` | string[] | `[]` | 预留：希望宿主先做的预检。当前宿主忽略。 |

- **已登记的 method key**（其他 key 报 `PERMISSION_METHOD_UNKNOWN`）：
  `net.get` / `net.post` / `net.put` / `net.delete` / `net.multipart` / `net.streamText` / `net.toFile` / `net.head`、
  `fs.read` / `fs.write` / `fs.exists` / `fs.stat` / `fs.list` / `fs.copy` / `fs.move` / `fs.mkdir` / `fs.delete` /
  `fs.zip` / `fs.unzip` / `fs.readBase64` / `fs.saveBase64` / `fs.openDir`、
  `ai.chat` / `ai.complete` / `system.launchApp` / `mediaPicker.pickMedia` /
  `browser.open` / `browser.snapshot` / `browser.act` / `browser.close`。
- value 非法报 `PERMISSION_VALUE_INVALID`；key 所属 bridge 没写进 `requires.bridges` 报 `PERMISSION_UNDECLARED_METHOD`。
- **默认值**：没声明的方法按各 bridge 的默认策略走——`ai.chat` / `ai.complete` / `fs.delete` / `system.launchApp`
  默认 `ask`（每次调用要用户点允许，类别见 [script-api-reference.md](script-api-reference.md)），其余默认直接放行。
- **`allow` 是真的不再问**：`permissions.methods` 里写了 `allow` 的方法，宿主在调用前就记账，
  实现层不会再弹审批框（默认 `ask` 的那四个也一样）。写了 `deny` 则是**调用前直接失败**，
  返回 `{"__error":"卡片声明禁止调用该能力：<bridge>.<method>"}`。
  运行时硬超时排在策略之前：已经超时的运行，任何方法都先返回超时错误。
- 同时在 `network.allow` 与 `permissions.methods` 里声明 `net.*` 只是 WARNING（`PERMISSIONS_NETWORK_LEGACY`），不阻断发布；
  出网仍以 `network.allow` 的域白名单为准，`permissions` 只管审批方式。
- `fsRead` / `fsWrite` 是**前缀白名单**，`fs` 的每个路径都会做规范化（含符号链接）后校验，越界返回中文错误；
  访问共享存储还需要宿主已授予「所有文件访问」。

---

### 2.11 多语言文案

卡片不再受宿主已有翻译语言列表限制：任何 Android 能表达的 BCP 47 语言标签都可使用，
例如 `zh-CN`、`zh-Hant-TW`、`pt-BR`、`sr-Latn-RS`、`ar`。**支持语言不等于自动翻译**：
作者提供翻译，宿主按 Android 当前应用的语言偏好选择。普通字符串和没有 `i18n` 的旧卡片保持原样。

```json
{
  "name": "daily_note",
  "description": "A private scratchpad",
  "default_locale": "en",
  "i18n": {
    "en": {
      "name": "Daily note",
      "description": "A private scratchpad",
      "note_label": "Note",
      "save": "Save",
      "saved": "Saved {count} characters"
    },
    "zh": {
      "name": "随手记",
      "description": "保存在本机的便笺",
      "note_label": "便笺",
      "save": "保存",
      "saved": "已保存 {count} 个字符"
    }
  }
}
```

- `name` 是不可翻译的稳定 ID（工具名、缓存目录和权限都靠它）；`i18n.*.name` 是面向用户的名称。
- `i18n.*.description` 翻译介绍；未提供时保留顶层 `description`。
- 每个文案键单独回退：依次检查用户的每种偏好语言，其精确标签 → 语言+脚本 → 语言+地区 → 基础语言，
  再检查 `default_locale` 的同样回退链，最后 `en`。不随意选另一种文字体系；仍无翻译则返回原文或文案键。
  标签忽略大小写，并兼容 `_` 分隔写法。
- JSON Schema 的介绍/标题和 `ui` 参数配置里的文案可写成 `@string/note_label`；
  `ui.show` / `ui.screen` / `ui.form` 的节点文案、弹层标题、操作标签也支持相同引用。
  ID、工具名、`Button.action`、枚举值等程序标识应保持固定，不要写成翻译引用。
- 语言码本身会被校验：非法 BCP 47 报 `LOCALE_INVALID`，忽略大小写/下划线后重复报 `LOCALE_DUPLICATE`。
- 脚本可在 Lua / JS 中使用始终注入的 `i18n`，不需要额外权限或写入 `requires.bridges`。

```lua
local label = i18n.text("saved", { count = 12 })
local language = i18n.locale() -- 当前应用首选语言标签
ui.show(ui.Column {
  ui.Text { text = label },
  ui.Button { label = "@string/save", action = "save" }
})
```

```js
const label = i18n.text("saved", { count: 12 });
ui.show({ __ui: "Text", props: { text: label }, children: [] });
```

`{key}` 是简单命名占位符，不是 ICU MessageFormat；需要复数、性别或复杂日期格式时由脚本按语言处理。
语言切换会重新加载欢迎页小组件；已打开的普通弹层使用它所属运行的语言快照。
Hub 索引的 `display_name`、`summary` 等市场元数据继续使用索引已有的多语言字段，发布时也要同步这些翻译；
manifest 的 `i18n` 不会修改远端索引。

### 2.12 聊天页小组件（widget）开发规范

**只有已安装且声明 `widget` 的卡片才参与**；不自动下载市场卡片，也不把普通 `entry` 当自启动任务。
小组件是**前台欢迎页里的一张内联卡片**，不是 Android 桌面 Widget、不后台常驻、不轮询。

#### 声明与校验

```json
"widget": {
  "entry": { "lua": "widget.lua" },
  "autostart": true,
  "title": "@string/name",
  "bridges": ["ui", "store"]
}
```

| 字段 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `entry` | object | 必填 | 独立入口，`lua` / `js` 必须与卡片 `engine` 匹配（`auto` 仍 JS 优先，再回退 Lua）。路径必须在卡片目录内，且不能等于普通入口。 |
| `autostart` | boolean | `true` | 用户还没手动设置过的初始开关；设置过一次后存 `chat_widget.<卡片名>`，重启/更新保留，卸载清除。 |
| `title` | string | 卡片本地化名称 | 卡片标题行文案，支持 `@string/key`。 |
| `bridges` | string[] | 继承 `requires.bridges` | 只能收紧为父清单的**子集**且必须含 `ui`；用到的最小能力集里的原生依赖才会被加载。 |

校验码（静态校验器 + 运行前各判一次，任一命中直接失败）：

| 码 | 触发条件 |
|---|---|
| `WIDGET_ENGINE` | `engine: command` 卡片声明了 `widget`；或运行时 `requires.bridges` 里没有 `ui`。 |
| `WIDGET_UI` | `requires.bridges` 没声明 `ui`。 |
| `WIDGET_BRIDGES` | `widget.bridges` 不含 `ui`，或不是 `requires.bridges` 的子集。 |
| `WIDGET_ENTRY` | 没有入口，或入口语言与 `engine` 不匹配（`lua` 卡片只给 `js` 等）。 |
| `WIDGET_PATH` | 入口路径是绝对路径、含 `\`、含 `..` / `.` / 空段，或解析后跑出卡片目录。 |
| `WIDGET_MAIN_ENTRY` | 入口与普通入口（`entry.lua` / `entry.js`）指向同一个文件。 |
| `WIDGET_SCRIPT_MISSING` | 清单里写了入口，但打包里没有这个文件。 |
| `WIDGET_UNAVAILABLE` | 运行期发现卡片没有 `widget` 声明。 |

#### 脚本入口契约

- **独立入口、独立运行**：每次刷新/点按钮都是一次完整运行，走方法策略、域名白名单、文件授权、并发闸门与计量，但不显示卡片级审批。`triggers` 里不需要写 `widget`，也不需要 `ai` / `user`。
- **参数**：`args.widget = { action, values, locale }`；`args.__khatkit_trigger == "聊天小组件"`。首次加载时 `action == ""`、`values == {}`；标题栏刷新使用脚本声明的 `refresh_action`（未声明时仍为空），并收集当前字段值；`locale` 是当前首选语言标签（同时驱动 `i18n` 与 `@string/key` 解析）。
- **返回值**：普通 map，可带 `error` 字段（非空字符串会被宿主当作失败展示）；**内容只能靠 `ui.show`**，不调就是 `WIDGET_EMPTY`。
- **预算**：30 秒硬预算（含排队等待），到点 `WIDGET_TIMEOUT`。所以小组件入口只做「读缓存 + 画内容」，不要在里面跑长任务、下载大依赖或发模型请求。

```lua
-- widget.lua
local Column, Text, TextField, Button = ui.Column, ui.Text, ui.TextField, ui.Button
local event = args.widget or {}

if event.action == "save" then
  local note = tostring((event.values or {}).note or "")
  store.kvSet("note", note)          -- 写入只放在明确的按钮分支
end

ui.show(Column {
  spacing = 8,
  Text { text = i18n.text("note_title"), style = "subtitle" },
  TextField {
    id = "note", label = "@string/note_label",
    value = store.kvGet("note", ""), multiline = true,
  },
  Button { label = "@string/save", action = "save", tone = "primary" },
}, { refresh_action = "refresh_note" })
return { ok = true }
```

`ui.show(node, { refresh_action = "refresh_note" })` 可以声明标题栏刷新图标的事件；
事件须为非空字符串，最多 128 字符，不必在内容区再放同名按钮。
用户点刷新后按普通按钮的字段校验规则回传 `args.widget.action` 和 `values`。
未声明则保留原有的空事件刷新；多次 `ui.show` 以最后一次的内容与刷新事件为准。
自动加载仍传空事件：联网、写入放在明确的刷新事件分支，不能因为声明事件而在首屏执行。

#### 运行期 UI 限制（硬限制，不是建议）

| 能力 | 小组件入口 |
|---|---|
| `ui.show(node, options)` | **唯一可用**的 UI 出口；多次调用以最后一次为准。 |
| `ui.form` / `ui.screen` / `ui.sheet` / `ui.webSheet` / `ui.confirm` | 抛 `WIDGET_MODAL_UNSUPPORTED`——小组件不得抢焦点弹宿主弹层。 |
| `FilePicker` / `DirPicker` 字段 | 抛 `WIDGET_PICKER_UNSUPPORTED`——要选文件请走普通入口。 |
| `ui.progress` | no-op（进度只在运行看板上体现）。 |
| `ui.automationStatus` / `ui.isCancelled` | 照常可用；离开页面/关开关时 `isCancelled()` 变 true。 |
| 节点数 | 根节点整棵树 **≤ 64 个节点**，超出 `WIDGET_TOO_LARGE`。 |
| 根节点为 `Card` | 宿主把根 `Card` 降级成 `Column`（外层边框/标题由宿主负责，卡片里再套一层就显得重复）。 |
| `options.refresh_action` | 声明标题栏刷新图标的事件；不声明时回传空事件。 |
| 弹层 `options`（`title` / `height` / `fullscreen` / `hide_topbar` / `dismissable` 等） | 无效——小组件不是弹层，高度只由你给出的节点树决定（不设上限、卡内不滚动）。 |

#### 交互回流

点 `Button` 后宿主：清空错误 → 按 `id` 收集字段值 → 校验 `required` / 范围 / 枚举；
校验通过就把这一轮的 `action` 与 `values` 作为 `args.widget.action` / `args.widget.values`
**重跑同一个小组件入口**，内容返回后原地替换。等待新内容期间旧内容以 `readOnly = true` 渲染，
避免用户重复点。这意味着**状态要自己持久化**（`store.kvSet` / `store.sql`），
不要指望宿主记住上一次运行的局部变量。

#### 宿主生命周期与外观（脚本改不了）

- 进入前台空聊天页且开关打开时执行一次；**结果缓存**在聊天页 ViewModel 内，重组、旋转、来回切页面都不重跑。
- 点标题行刷新按钮 = 使用 `refresh_action` 重跑同一入口；顶栏不提供关闭图标，小组件开关统一放在「组件」标题右侧的管理入口。
- 发出消息、离开页面、进入后台 → 未完成的运行被取消（`pause()`）。
- 卡片更新或应用语言变化 → 丢弃旧内容，下次进入重跑。

**外观全部由宿主决定**（脚本只能提供节点树，改不了下面任何一条）：

| 维度 | 规则 |
|---|---|
| 排列 | 多个小组件**按添加顺序**（= 安装顺序，不是名字字典序）从上到下排；更新卡片不会改变它原来的位置。 |
| 圆角 | 一组小组件拼成**一张卡**：第一张只圆上边、最后一张只圆下边、中间四张角是小圆角，组内间距 `gap`；圆角数值取设置 → 界面 → 列表卡片样式（默认 20dp / 4dp / 2dp，Miuix 是 20dp / 0 / 0）。 |
| 边框 | **没有边框**——贴合靠同色底 + 共享圆角，不给卡片描边。 |
| 顶栏 | 原生 `KedgeOptionItem`：24dp 图标 + 小组件标题（`widget.title`，缺省用 `i18n.name`）+ 一句说明（`i18n.description`，没有就只显示标题），右侧只保留刷新图标。 |
| 内容区 | 完整显示，**没有高度上限、卡内不再滚动**；长度 = 节点树高度，跟着整页一起滚。所以别塞几百行的表——`≤64` 节点的限制就是为此。 |
| 动画 | 整张小组件淡入上浮；首次内容出现时淡入滑入，刷新保留原内容；父 `Column` 使用 `animateContentSize()` 平滑改变高度。 |
| 状态 | 加载中在标题栏刷新按钮内原位替换为 20dp 指示器，不增加内容行，保留已有内容并拦截重复刷新；失败显示「小组件暂时无法加载」+ 最多 3 行错误摘要；入口跑空（`WIDGET_EMPTY`）显示一行占位提示。 |

- 一个都没开启时，欢迎页该位置换成一行「添加小组件」；「组件」标题右侧的编辑按钮始终存在，点开是开关列表。

#### 错误与排错

| 码 / 现象 | 含义与处理 |
|---|---|
| `WIDGET_EMPTY` | 脚本跑完没有调 `ui.show`。加一次 `ui.show`，注意别只在某个分支里调。 |
| `WIDGET_TOO_LARGE` | 节点超 64。拆成更少的组件或只留关键信息。 |
| `WIDGET_PICKER_UNSUPPORTED` | 用了选择器字段，换成 `TextField` 手输或改走普通入口。 |
| `WIDGET_MODAL_UNSUPPORTED` | 调了弹层型 `ui.*`，改成 `ui.show` + 内联按钮。 |
| `WIDGET_TIMEOUT` | 超 30 秒。检查是不是同步网络 / 大文件 / 模型调用。 |
| `WIDGET_FAILED` | 其他异常的兜底码（拿不到具体错误信息时用它），同上先看运行日志。 |
| `CARD_DENIED` / `CARD_ALREADY_RUNNING` / `DEPENDENCY_*` | 与普通运行同义：审批被拒、并发闸门、原生依赖失败。宿主只展示错误摘要，完整信息看运行日志。 |

#### 开发清单

1. `requires.bridges` 必须含 `ui`；只想用最小能力就用 `widget.bridges` 收紧，别把 `root` / `shizuku` 带进来。
2. 入口单独一个 `widget.lua` / `widget.js`，不要复用 `main.lua`（校验直接报 `WIDGET_MAIN_ENTRY`）。
3. 首屏只读：默认分支只读缓存 + `ui.show`；写入只放在明确的 `action` 分支。
4. 根节点用 `Column`，不套 `Card`，不写卡片圆角/描边/装饰性大间距——外壳（圆角、边框、间距、顶栏）全由宿主决定。
5. 内容完整展示：不要自己在卡片里再套滚动容器（`Scroll` / 固定高度列表），高度只由节点树决定。
6. 文案走 `@string/key` 或 `i18n.text`（市场卡片的多语言要求），别硬编码中文。
7. 图标/图片用卡片已授权目录内的本地路径或 `content://`。
8. 自测：改完跑静态校验 `./gradlew :card-validator:run --args="<卡片目录>"`，
   再进空聊天页看开关列表里有没有它、刷新一次是否出内容、点按钮是否按预期回流。

> 完整可运行示例位于独立卡片工作区 `KhatKitCards/daily_note/`，包含普通入口、
> 独立小组件入口与多语言字典；安装分发仍经 Hub，不随 APK 打包。

---

## 3. 脚本运行时

### 3.1 执行模型

- 引擎：`EngineFactory` 创建 `RustScriptEngine`，JS 使用内置 `khatkit_core`，Lua 使用独立 `khatkit_lua`。执行 Lua 前由宿主按需下载并加载运行库；Hub 未提供时返回 `LUA_RUNTIME_REQUIRED`，下载 / 校验 / 加载失败返回 `LUA_RUNTIME_UNAVAILABLE`。native 句柄不跨线程，每次执行新建实例并 `close()`。
- 每次 `CardExecutor.execute()` 在一个线程上同步执行脚本：先解析共享库（可能挂起），再注入 bridge，再 `eval`。脚本执行期间**没有挂起点**，宿主不会抢占。
- 并发上限：`CardRunManager` 默认最多同时运行 2 张卡片（AI / 用户 / 事件共用一个闸门）；同一卡片在事件触发下还有按类型的冷却与去重。
- Lua 只开放 `string` / `table` / `math` / `utf8` 和受限 `package`；不提供 `os` / `io` / `debug`、文件加载器或动态原生库加载，文件与系统操作统一走 bridge。JS 是 QuickJS：支持 `const/let`、箭头函数、模板字符串等 ES2020 语法，但**没有** `console` / `setTimeout` / `fetch` / `process` 等宿主 API；引擎不驱动 Promise 任务队列，`async/await`、`Promise.then` 不会继续执行，请写同步脚本。
- 引擎差异：不要用引擎独有特性。需要通用逻辑时优先 `@khatkit/std` 或自己写库。

### 3.2 args 与返回值约定

- 参数：AI/表单填好的参数通过全局 `args` 注入（Lua table / JS object）。事件触发时额外带 `args.event`（见 2.9）。
- 返回值：脚本最后 `return` 一个值。
  - 返回对象（table/object）→ `EngineResult.Ok(map)`，键值原样回给调用方。
  - 返回数组、字符串、数字、布尔、`nil`/`undefined`、`null` → 包装成 `{ "result": <值> }`。
  - 返回空 table `{}` → 空 map。
- 宿主对返回值的解释：
  - `{ error = "..." }`：脚本级失败。用户手动运行会弹出该文案；事件触发记为失败（可重试）；AI 调用会看到包含 `error` 字段的 JSON。
  - `{ cancelled = true }`：用户在表单里取消，用户运行提示取消，事件/AI 视为正常结果（按成功处理）。
  - 其他键随意，AI 会读整个 JSON，保持精简：大文本写文件、只回路径与摘要。
- 用户运行（`runCard`）与事件运行会检查返回里的 `error` 字段；AI/`runCardWithStatus` 直接返回 Ok。

### 3.3 错误处理

两层错误要分清：

1. **脚本运行时错误**（Lua `error()`、JS `throw`、语法错误、native panic）：引擎捕获后转成 `EngineResult.Err("RUST_RUNTIME", 原因)`，AI 侧显示为 `{"error":"..."}`，不会打断整轮生成；事件触发记录失败并可重试。
2. **bridge 调用错误**（文件不存在、无权限、参数非法、反射失败）：宿主不向脚本抛异常，而是把这次调用编码成 `{"__error":"中文说明"}` 返回。**脚本拿到的是 table/object，不是异常**，需要自己检查：

```lua
local res = tool.readText(path)
if type(res) == "table" and res.__error then
  return { error = "读取失败：" .. tostring(res.__error) }
end
```

```js
const res = tool.readText(path);
if (res && res.__error) return { error: "读取失败：" + res.__error };
```

`RustScriptEngine` 约定：native 返回 JSON 对象且含 `__error` 键时转成 `Err("RUST_RUNTIME", ...)`；正常对象转成 `Ok`。因此脚本主动返回 `{ __error = "..." }` 也会被当成运行时错误。

其余执行错误码：

| 错误码 | 触发场景 |
|---|---|
| `BRIDGE_UNAVAILABLE` | 设备缺少 `requires.bridges` 里的能力（缺 Shizuku/root/无障碍/所有文件访问等）。 |
| `BRIDGE_INJECT_FAILED` | 依赖在注入阶段解析失败（能力协商兜底）。 |
| `CARD_EXECUTOR` | 执行器内未预期异常统一收敛。 |
| `CARD_RUN_CRASH` / `CARD_CANCELLED` | 并发闸门内崩溃 / 协程被取消。 |
| `CARD_DENIED` | AI 调用时用户在看板上拒绝了本次运行的授权。 |
| `CARD_UNAVAILABLE` / `TRIGGER_DENIED` / `CARD_TOOL` | AI 调用时卡片不可下载 / 未声明 `ai` / 工具层异常。 |
| `COMMAND_*` | command 卡片的命令缺失、宿主无执行能力、执行失败。 |
| `CARD_ALREADY_RUNNING` | 用户手动入口：同一张卡片上一轮还没结束就再次「运行」。AI / 事件入口共用并发闸门，不返回这个码。 |
| `DEPENDENCY_*` | `requires.dependencies` 原生依赖包失败：`DEPENDENCY_UNAVAILABLE`（未下载/无法解析）、`DEPENDENCY_SHA256_INVALID`、`DEPENDENCY_SIGNATURE_MISSING` / `DEPENDENCY_SIGNATURE_INVALID`、`DEPENDENCY_PUBKEY_INVALID` / `DEPENDENCY_PUBKEY_MISMATCH`、`DEPENDENCY_URL_INVALID`、`DEPENDENCY_HUB_UNCONFIGURED`、`DEPENDENCY_REVOKED`、`DEPENDENCY_VERSION_UNAVAILABLE`、`DEPENDENCY_DOWNLOAD_FAILED`。依赖失败时卡片直接失败，不会以「缺 bridge」形式继续。 |

### 3.4 超时、取消与状态

- **存在单次运行的硬超时**（`RunDeadline`），但它是**协作式**的：只能在 bridge 调用前判定，不能抢占正在执行的 native 线程。
  初始值来自运行入口（聊天页小组件固定 30 秒，AI / 用户 / 事件入口默认不限），脚本可用 `host.setTimeout(ms)` 自行改写（`ms=0` 取消限制）。
  超时后任何 bridge 调用都返回 `{"__error":"卡片运行超时，已终止"}`。
- 长任务请把大文件交给 `download` bridge，循环任务每步轮询 `ui.isCancelled()`；纯计算死循环不会被硬超时打断，只会在下一次 bridge 调用时报超时。
- 取消是**协作式**的：悬浮看板点「停止」只设置标记（`AutomationBus.requestCancel()`），脚本不轮询就不会退出；宿主无法抢占正在执行的 native 线程。
- `ui.form` / `ui.confirm` 阻塞等待用户操作，等待上限 300 秒（运行期限更短时取运行期限）。**超时只代表没等到，不等于取消**：
  脚本拿到 `nil` / `false` 继续跑，弹层留在屏幕上，用户之后提交时宿主按「原参数 + 用户值」续跑一次并把结果补发回会话（见 3.5）。
- 弹层外观按次可控（`options`，字段见 4.2）：`orientation="landscape"|"portrait"|"auto"` 在弹层显示期间把 Activity 锁到对应方向（关闭/超时/取消后还原 `UNSPECIFIED`），`fullscreen=true` 占满屏幕，`hide_topbar` / `hide_bottombar` 隐藏顶/底栏，`dismissable=false` 锁死（点遮罩、返回键、下滑都关不掉，只能点弹层里的按钮）。
- `download.status(id, waitSeconds)` 的等待、`shizuku.shell`（30 秒）、`root.shell`（30 秒）有各自超时。
- 常用骨架：

```lua
for i = 1, 100 do
  if ui.isCancelled() then return { cancelled = true } end
  ui.automationStatus("第 " .. i .. " 步")
  -- ... 具体动作 ...
  tool.sleep(1)
end
```

### 3.5 运行期 UI 策略（INTERACTIVE / HEADLESS）与异步续跑

卡片里的 `ui.*` 是**运行级能力**，开不开由宿主按「这次是谁在运行」决定，脚本不用为无人值守改代码。

| 触发来源（`args.__khatkit_trigger`） | 默认 UI 策略 | 说明 |
|---|---|---|
| `AI`（`khatkit__<卡片名>`） | `INTERACTIVE` | 缺必填参数时宿主先弹 schema 表单补参 |
| `用户`（市场 / 本机页点「运行」） | `INTERACTIVE` | 同上 |
| `聊天小组件` | `INTERACTIVE`（运行期 `CardWidgetBridge`） | 只能用 `ui.show` 画节点树，不能弹宿主弹层 |
| `定时任务` / `事件触发` / `flow` | `HEADLESS` | 无人值守，没有会话可回 |

- **HEADLESS 语义**：`ui.form` / `ui.screen` / `ui.sheet` / `ui.webSheet` 立即返回 `nil`，`ui.confirm` 立即返回 `false`，`ui.show` / `ui.progress` / `ui.automationStatus` 是 no-op，`ui.isCancelled()` 恒为 `false`；宿主也不会在运行前弹「缺参 schema 表单」，脚本按缺参自己兜底。脚本按「用户没给值」降级跑完：不会挂在弹层上等 300 秒，也不会在后台留下弹层。抛错不是这里的语义——「无人值守拿不到用户输入」是正常结果，不该判整卡失败。
- **AI 可以按次选择**：工具参数加 `"__khatkit_ui": "headless"` 表示「只要结果、不要弹层」，`"interactive"` 或不传则用上表默认。宿主会把该键从脚本参数里剥掉，脚本侧照旧从 `args.__khatkit_trigger` 判断来源。
- **`args.__khatkit_trigger` 所有入口都注入**：`AI` / `用户` / `聊天小组件` / `定时任务` / `事件触发` / `flow`。脚本可据此分支，例如 AI 调用时静默、用户点开时才弹配置页：

```lua
if args.__khatkit_trigger == "用户" then
  local v = ui.form("配置", ui.Column { ui.TextField { id = "kw", label = "关键词", required = true } })
  if not v then return { cancelled = true } end
  return run(v.kw)
end
return run(args.kw or "默认")
```

**等待超时 ≠ 用户取消**，阻塞型 `ui.*` 超过等待上限后：

1. 脚本拿到 `nil` / `false` 继续跑，本次运行正常收尾；AI 的工具结果里会多一个 `ui_pending` 字段，提示「用户在操作，稍后结果会自动补发」，**不要**当成拒绝再调一次。
2. 弹层留在屏幕上并标记为过期。用户之后提交时，宿主用「本次运行原参数 + 用户提交的值」重跑一次卡片：注入**回放 UI**（`ReplayUiBridge`）—— 脚本下一次同类阻塞调用（`ui.form` / `ui.screen` / `ui.sheet` / `ui.confirm`）直接拿到用户之前提交的值，不再弹层、也不再等待。续跑结果作为**新消息补发回原会话**并触发新一轮生成，AI 直接接着往下走；用户点关闭/取消则只补一条「本次交互取消」，不触发再生成。
3. 续跑有效期 15 分钟，超时丢弃。只有 `AI` / `用户` 触发的运行会登记续跑上下文（无人值守没有会话可回）。

**宿主不在场时立即降级**：Compose 宿主未挂载（后台、桌面、纯工具调用）时，阻塞型 `ui.*` 先等 1.5 秒挂载宽限，仍不在场就返回 `nil`，不会把脚本线程挂满 300 秒。

### 3.6 engine: auto 的选择

`auto` 同时声明 `entry.lua` 与 `entry.js` 时，**优先执行 JS**（`entry.js` 文件存在即选 JS）。发布卡片时建议写死 `lua` 或 `js`，避免行为随打包内容变化。

### 3.7 共享库 require

- Lua：`local std = require("@khatkit/std")`，库源码被注册到 `package.preload`，`require` 时执行并返回其返回值。
- JS：`const std = require("@khatkit/std")`，CommonJS 形态；模块只加载一次并缓存。
- 只加载与当前引擎同语言的库；命中的内置层不联网，否则回源 Hub 并按需缓存到 `cacheDir/libs`。

### 3.8 engine: command（无脚本卡片）

```json
{
  "name": "disable_bloat",
  "engine": "command",
  "command": "pm disable {pkg}",
  "privilege": "elevated",
  "requires": { "bridges": ["shizuku"] },
  "parameters": {
    "type": "object",
    "properties": { "pkg": { "type": "string" } },
    "required": ["pkg"]
  },
  "tags": { "domain": "app", "action": "control" }
}
```

- 模板占位符为 `{参数名}`；每个值必须匹配 `^[A-Za-z0-9._\-/:@]+$`，否则直接拒绝（脚本无法拼命令、无法注入空格或管道）。
- 执行顺序：Shizuku 可用走 Shizuku（命令按空白切分直接 exec，不经 shell 解析），否则 root；两者都不可用返回 `COMMAND_UNAVAILABLE`。
- 返回 `{ "output": "..." }`：动作级 exec 的空输出是 `[ok]`，非空是 stdout；**退出码非 0 也算成功**，输出文本形如 `[exit N] ...`，脚本要自己判 `string.find(out, "^%[exit 0%]")` 或匹配 `[exit`。
- 只有缺少执行能力（`COMMAND_UNAVAILABLE`）、`command` 为空（`COMMAND_MISSING`）或占位符参数非法/命令抛异常（`COMMAND_FAILED`）才是错误码。

---

## 4. Bridge API 参考

本节讲每个 bridge 的用法与坑；**接口全量清单（每个方法一行）见 [`script-api-reference.md`](script-api-reference.md)**。

通用规则：

- 脚本里按接口名点号调用：`tool.readText(...)`、`accessibility.click({...})`。只有 `requires.bridges` 声明过的桥会被注入，未声明的全局名不存在。
- 方法通过反射按名字调用；参数类型自动转换：JSON 对象 → `Map`，数组 → `List`，数字 → `Int/Long/Double/Float`，布尔 → `Boolean`，字符串 → `String`，缺省对象参数 → `null`，缺省原始类型参数 → `0/false`。**Kotlin 的默认参数值在脚本调用时不会生效**（拿不到默认值），所有可选参数请显式传参，例如 `net.get(url, {})`、`accessibility.findColor("#FF0000", 16, "")`、`net.multipart(url, fields, nil, nil, {}, true)`。
- 参数个数不足会补 `null/0/false`；多传的参数被忽略。
- 非空返回（Map/List/JSON 字符串）跨引擎会 JSON 化；Kotlin 对象（如 `DownloadHandle`）只会变成无意义的字符串，脚本不要使用返回这类对象的方法。

### 4.1 tool（L0：文件 / 网络 / 媒体 / 压缩 / OCR）

> **新卡片别再用这一节的接口**：文件类方法已废弃，改用独立的 `fs` bridge（见 [接口清单 §3.2](script-api-reference.md#32-fsl0)，
> 本文 2.10 讲了它的路径白名单）；网络类已废弃，改用 `net`（见 [接口清单 §3.1](script-api-reference.md#31-netl0)，受 `network.allow` 约束，本文 2.4）。
> 旧方法保持历史行为不变，所以与 `fs` 有两点差异：① `tool.*` 按传入绝对路径操作、只受「所有文件访问」约束，
> `fs.*` 只允许卡片私有目录与 `permissions.fsRead/fsWrite` 声明的目录；② `tool.deletePath` **不**向用户确认，
> `fs.delete` 每次都确认。这条不一致是有意保留的（不改已发布卡片的脚本行为）。

| 方法（签名） | 参数 | 返回 | 说明 |
|---|---|---|---|
| `readText(path)` | path: string | string | 读文本文件。文件不存在或无权限时返回 `{__error}` 对象。共享存储路径需要「所有文件访问」。 |
| `writeText(path, content)` | path/content: string | 无 | 写文本，自动建父目录；返回值为 null。 |
| `readBase64(path)` | path: string | string | 读本地文件为 `data:<mime>;base64,...`，供 JSON 接口上传图片。 |
| `saveBase64(data, outputPath)` | data: data URL / 裸 base64；outputPath: string | string | 解码写入 `outputPath`，返回文件路径。 |
| `compressImage(path, quality)` | path: string；quality: 1–100 | string | 压缩为同目录 `<名字>_compressed.jpg`，返回新路径。 |
| ~~`mergePdf(paths, output)`~~ | — | — | **已移除**：PDFBox 不再进 APK。改用依赖包 `imageToolbox.pdfEdit("merge", src, params)`（见 `docs/dependency-system.md`），卡片需声明 `requires.dependencies`。 |
| `openDir(path)` | path: string | 无 | 调系统文件管理器打开目录（失败静默）。 |
| `listFiles(path)` | path: string | string | 返回 JSON 数组：`[{"name","path","is_dir","size","modified"}]`，按名字排序。 |
| `copyPath(src, dst)` | src/dst: string | 无 | 递归复制并覆盖。 |
| `deletePath(path, recursive)` | path: string；recursive: boolean | boolean | 删除文件/目录。 |
| `mkdir(path)` | path: string | 无 | 建目录，失败返回 `{__error}`。 |
| `renamePath(src, dst)` | src/dst: string | 无 | 重命名/移动。 |
| `zip(paths, output)` | paths: string[]；output: string | string | 压缩为 zip，返回输出路径。 |
| `unzip(zipPath, outputDir)` | zipPath/outputDir: string | string | 解压，带 zip-slip 校验，返回输出目录。 |
| `sleep(seconds)` | seconds: int | 无 | 阻塞脚本线程，取值被限制在 0–120 秒。 |
| `setClipboard(text)` | text: string | 无 | 写系统剪贴板（应用在前台时可用）。 |
| `getClipboard()` | 无 | string | 读剪贴板文本，无内容返回 `""`。 |
| `wakeScreen()` | 无 | string | 点亮屏幕；成功返回 `屏幕已点亮`，失败返回中文错误说明。 |
| `ocrText(path)` | path: string | string | 本地 ML Kit 中文 OCR（中文+拉丁），成功返回纯文本；失败返回**字符串** `{"error":"..."}`（是字符串不是对象）。 |
| `ocrBoxes(path)` | path: string | string | 带坐标 OCR，返回 **JSON 字符串**，需 `json.decode`：`[{"text","x","y","w","h"}]`，坐标为图片像素（已按 EXIF 转正）；失败返回 `{"error":"..."}`。 |

文件类方法（read/write/list/copy/delete/mkdir/rename/zip/unzip/compress/OCR/截屏落盘/模板图片）访问 `/sdcard`、`/storage`、`/mnt/sdcard` 时要求「所有文件访问」，否则返回带申请指引的中文错误。

Lua 片段：

```lua
local body = net.get("https://api.example.com/ping", {})
local text = tool.ocrText("/sdcard/Download/shot.png")

-- listFiles 返回 JSON 字符串，可整体回传或自行解析
local files = tool.listFiles("/sdcard/Download")
if type(files) == "table" and files.__error then
  return { error = files.__error }
end

local img = tool.readBase64("/sdcard/Download/a.png")
if type(img) == "table" and img.__error then return { error = img.__error } end
local saved = tool.saveBase64(img, "/sdcard/Download/copy.png")
```

### 4.2 ui（声明式表单与看板，L0）

新 Lua 卡片使用受限 Compose DSL，构造器只生成节点数据，不执行任意 UI 代码。
`local Column, TextField = ui.Column, ui.TextField` 按需取局部别名；
子节点放表的数组部分，命名键作为属性。布局为 Column/Row/Box/Spacer/Divider/Card/Section，
文本为 Text/Markdown/Image/Badge/ProgressBar，字段为 TextField/NumberField/Switch/
Checkbox/Slider/Select/RadioGroup/FilePicker/DirPicker，动作使用 Button。
完整字段、token 和 Modifier 白名单见 [接口清单 §9](script-api-reference.md#9-uiform-组件白名单)。
节点树最多 32 层、512 个节点；未知组件/属性、重复字段 id、非法 token 会在 Lua 和 Kotlin 两侧报错。
不提供响应式状态或 Lua 回调。

字段初始值用 `value`，必填用 `required=true`，以 `id` 收集结果。
`Text.style` 使用 title/subtitle/body/label/code；颜色优先使用各组件支持的语义 `tone`
或下文的主题色角色。局部 `color` / `size` 可按 §4.3 配置，不允许自选全局 theme 或字体。
文字与中性背景应跟随宿主 M3/Miuix 及明暗模式，避免固定浅底与深色字混用。

| 方法（签名） | 参数 | 返回 | 说明 |
|---|---|---|---|
| `form(title, root, options)` | title: string；root: 节点树；options: map 或 nil | map 或 nil | 阻塞表单；submit Button 提交，未声明则宿主追加提交栏。required 空值阻止提交；取消返回 nil；超时也返回 nil 但弹层保留，用户之后提交会续跑（见 3.5）。旧 items 数组已弃用，保留一个发布周期。 |
| `screen(title, root, options)` | title: string；root: 节点树；options: map 或 nil | map 或 nil | 阻塞屏幕，Button 的 action 作为 event 返回，结构为 `{event, values}`；取消或超时返回 nil（超时保留弹层，见 3.5）。 |
| `sheet(title, actions, options)` | title: string；actions: map[]；options: map 或 nil | map 或 nil | 声明式操作弹层，阻塞等待。actions 每项声明 `event`（回传的事件名）、`label`、`icon`、`placement`，摆放位置见下方「Sheet 动作」。用户取消或超时返回 nil（超时保留弹层，见 3.5）。 |
| `confirm(title, message, danger)` | title/message: string；danger: boolean | boolean | 二次确认弹窗；danger 时按钮文案为危险样式。取消或超时返回 false（超时保留弹层，见 3.5）。 |
| `progress(ratio, label)` | ratio: 0.0–1.0；label: string | 无 | 显示顶部进度；label 会同步到自动化看板。 |
| `show(root, options)` | root: 节点树；options: map 或 nil | 无 | 非阻塞结果展示；标题使用 options.title，尺寸选项同 form。旧 `{title,markdown}` 保持兼容。 |
| `automationStatus(label, detail)` | label/detail: string | 无 | 发布当前自动化步骤到悬浮看板；detail 可空。连续重复 label 会去重。 |
| `isCancelled()` | 无 | boolean | 用户在看板点过「停止」后返回 true；新一轮运行自动复位。 |

运行看板只用于设备自动化（`accessibility` / `root` / `shizuku`、提权或 command 卡片）及定时任务、事件触发、flow。普通查询、UI 卡片及聊天小组件不创建运行/完成提示；必要的授权确认仍按审批策略展示。`progress` / `automationStatus` 只更新已有自动化会话。应用内外共用随当前主题切换的紧凑胶囊，外部窗口按内容尺寸测量，定位留白不占用触摸区域。

无人值守（`HEADLESS`）运行时，上表所有阻塞方法立即返回 `nil` / `false`，`show` / `progress` / `automationStatus` 为 no-op；AI 也可用工具参数 `__khatkit_ui="headless"` 按次要求。完整规则见 3.5。

聊天页小组件（`2.12`）比 HEADLESS 更严：**只有 `ui.show` 可用**，`form` / `screen` / `sheet` / `webSheet` / `confirm`
直接抛 `WIDGET_MODAL_UNSUPPORTED`，`FilePicker` / `DirPicker` 抛 `WIDGET_PICKER_UNSUPPORTED`。

#### 弹层外观选项（`form` / `screen` / `sheet` / `show` 的 `options`）

Lua table / JS object 均可；键名接受下划线、驼峰、连字符三种写法
（`hide_topbar` / `hideTopBar` / `hide-topbar` 等价），非法值忽略不报错。

| 选项 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `fullscreen` | boolean | `false` | 强制全屏：铺满整个窗口（**含状态栏区域**，内容按系统栏 inset 内缩）、去掉圆角。仍可下滑/返回关闭（除非同时 `dismissable=false`）。 |
| `height` | number | `0.9` | 弹层高度占屏幕比例 `0.1–1.0`，超范围自动钳位，`fullscreen=true` 时忽略。 |
| `hide_topbar` | boolean | `false` | 隐藏顶栏（拖柄条 + 标题行都不画），内容直接顶到弹层上边缘。适合自带标题的界面或纯展示屏。 |
| `hide_bottombar` | boolean | `false` | 隐藏底栏（右侧的提交/确认/关闭按钮行）。**锁定态下宿主会忽略它**（见下）。 |
| `topbar` | string / boolean | 不设置 | 顶栏样式：`"large"`（或 `large_topbar = true`）= 换成 Kedge 的 `KedgeLargeTopAppBar`，大标题会随内容滚动折叠；`"hidden"` 等价 `hide_topbar=true`。 |
| `load_more` | string / boolean | 不设置 | 内容滚到距底部 64dp 内时回传一次该 event（`true` 等于 `"load_more"`），用于「滚动加载」；新内容到达后守卫自动复位。 |
| `top_actions` | table | 不设置 | 大顶栏右侧的图标动作：`{ { id/event, label, icon? }, … }`（最多 3 个），点击回传 event，和 `nav.items` 同一套写法。 |
| `nav` | table | 不设置 | 底部导航栏：`{ selected = "<当前项 id>", items = { { id/event, label, icon? }, … } }`，2–5 项。宿主用 Kedge 的 `KedgeNavigationBar` 绘制，固定在弹层底部、**不随内容滚动**，点击回传该项的 event；出现时操作底栏自动让位。少于 2 项、多于 5 项或缺 event/label 的条目会被丢弃；`icon` 不在图标名单里时退回圆点图标。 |
| `dismissable` | boolean | `true` | `false` = 锁定：点遮罩、返回键、下滑都关不掉，只能点弹层里的按钮。别名：`dismissible` / `closable`；也可反向写 `locked=true`。 |
| `orientation` | string | 不设置 | 弹层期间锁方向：`"landscape"`（横屏）/ `"portrait"`（竖屏）/ `"auto"`（跟随传感器，允许四个方向）。也接受 `"横屏"` / `"竖屏"` / `"sensor"`。关闭弹层后还原用户原本的旋转设置。 |
| `landscape` | boolean | `false` | **旧写法**，等价 `orientation="landscape"`；显式 `orientation` 优先。 |
| `title` | string | 无 | 仅 `ui.show` 认，弹层标题。 |
| `desktop` / `user_agent` | boolean / string | — | 仅 `web.openLogin` 认，见 §4.9。 |

**锁定态（`dismissable=false`）的三条行为约定**，避免把用户关在里面：

1. 遮罩点击、返回键、下拉手势全部禁用；
2. 底栏**强制保留**并保证有一个可点按钮 —— 有 `confirmText`（如 `ui.form` 的提交）就是提交，
   没有就用「关闭」直接返回；
3. 所以 `hide_bottombar=true` + `dismissable=false` 组合时，`hide_bottombar` 被忽略。

想完全自定义关闭时机（例如「必须填完才能走」），正确姿势是**不隐藏底栏**、
让 `ui.form` 的 `required=true` 拦住提交，而不是把底栏和关闭手势一起关掉。

> 实现位置：三条渲染路径 —— 默认 `PrimaryBottomSheet`（风格跟随宿主）、
> 顶栏动作版 `TopBarSheet`、以及新增的完全受控弹层
> `KhatKitBottomSheet`（`khatkit-ui`，从 `PrimaryBottomSheet` 的视觉拆出来的独立组件）。
> 只要用了 `fullscreen` / `height` / `hide_topbar` / `hide_bottombar` / `dismissable=false`
> 之一，就走独立的 `KhatKitBottomSheet`，两个 UI 风格行为一致；
> 只改 `orientation` 不影响外观，任何路径都生效。

各选项单独使用的效果：

```lua
local Column, Text, Markdown, TextField, Switch, Button =
  ui.Column, ui.Text, ui.Markdown, ui.TextField, ui.Switch, ui.Button

-- 1) 隐藏底栏：底部不留按钮行，内容自己排按钮（用 ui.screen + Button 回传 event）
local r = ui.screen("详情", Column {
  Text { text = "长文说明…", style = "body" },
  Button { label = "知道了", action = "ok", tone = "primary" },
}, { hide_bottombar = true, height = 0.7 })
if not r then return { cancelled = true } end
return { event = r.event }

-- 2) 隐藏顶栏：没有拖柄条与标题，纯内容屏
ui.show(Column { Markdown { text = "运行完成" } }, { hide_topbar = true, height = 0.5 })

-- 3) 全屏 + Kedge 大标题栏 + 底部导航：顶栏、底栏、导航条全交给宿主（Kedge 组件）
local r = ui.screen("看板", Column {
  Button { label = "刷新", action = "refresh" },
}, {
  fullscreen = true,       -- 铺满窗口（含状态栏区域；内容自动避开系统栏）
  topbar = "large",        -- KedgeLargeTopAppBar：大标题随滚动折叠
  top_actions = { { id = "refresh", label = "刷新", icon = "refresh" } },
  hide_bottombar = true,
  nav = {
    selected = "today",
    items = {
      { id = "today", label = "今日", icon = "calendar_month" },
      { id = "history", label = "历史", icon = "history" },
    },
  },
})
if not r then return { cancelled = true } end
return { event = r.event }

-- 4) 强制全屏 + 横屏：表格/多字段大表单
local v = ui.form("批量任务", Column {
  TextField { id = "pattern", label = "匹配规则", required = true },
  Switch { id = "dry", label = "只演练", value = true }
}, { fullscreen = true, orientation = "landscape" })

-- 5) 锁竖屏打开
ui.form("竖屏表单", Column { TextField { id = "q", label = "关键字" } },
  { orientation = "portrait" })

-- 6) 必须点按钮才能关闭（返回键/下滑/点遮罩都无效）
local r = ui.sheet("请确认升级", {
  { event = "upgrade", label = "立即升级" },
}, { dismissable = false })
-- 用户只能点「立即升级」；返回键与下滑都被吞掉
if not r then return { skipped = true } end
return { picked = r.event }
```

> 锁定态弹层**必须**在脚本侧有超时兜底：用户可能一直不点，而宿主不会替你关。
> `ui.*` 的等待上限（默认 300 秒）到点返回 `nil` 并保留弹层（见 3.5），
> 所以锁定弹层里不要写死循环，也不要假设一定有返回值。

新节点树按 Column/Row/Box 的嵌套关系排版；Row 子节点需要分配宽度时使用 `ui.Modifier.weight(n)`。
旧 items 兼容表单在宽度 ≥ 600dp 时仍自动排成两列。

#### 怎么写一个界面：节点树完整速查

**一句话模型**：`ui.Column` / `ui.Text` / `ui.TextField` 这些构造器只**生成数据**，不执行 UI 代码。
每个构造器产出一个节点 `{__ui = "类型", props = {属性...}, children = {子节点...}}`，
子节点写在表的**数组部分**，属性写成**命名键**。每次 screen / form / show 只能给**一个**根节点，
根一般是容器（Column / Row / Box / Card / Section）；根直接用 `Text` 这类叶子也允许，
宿主会把它放进弹层的内容列里。

```lua
local Column, Row, Text, TextField, Switch = ui.Column, ui.Row, ui.Text, ui.TextField, ui.Switch

local root = Column {            -- 子节点放数组部分
  Text { text = "账号设置", style = "title" },   -- 属性放命名键
  Row {
    TextField { id = "user", label = "用户名", required = true },
    TextField { id = "pass", label = "密码" },
  },
  Switch { id = "remember", label = "记住我", value = true },
}
```

**容器与展示组件**

| 组件 | 作用 | 可写属性 |
|---|---|---|
| `Column` | 纵向排列 | `spacing`(dp 数字) / `hAlign`(`start`\|`center`\|`end`) / `scrollable` / `modifier` |
| `Row` | 横向排列 | `spacing` / `vAlign`(`start`\|`center`\|`end`\|`space_between`) / `modifier` |
| `Box` | 叠放 | `hAlign` / `vAlign` / `modifier` |
| `Card` | 设置项风格容器（原生 `KedgeOptionItem`，随 MD3 / Miuix 切换底色、圆角和内边距；容器本身不可点击，子按钮照常响应） | `title` / `modifier` |
| `Section` | 带小标题的分组 | `title` / `modifier` |
| `Spacer` | 空白 | `width` / `height`（dp 数字） |
| `Divider` | 分割线 | — |
| `Text` | 纯文本 | `text` / `style`(`title`\|`subtitle`\|`body`\|`label`\|`code`) / `tone`(`default`\|`muted`\|`primary`\|`error`) / `bold` / `color`(`#RRGGBB` 或 `#AARRGGBB`) / `size`(sp，6–64) / `weight`(`normal`\|`medium`\|`semibold`\|`bold`) / `modifier` |
| `Markdown` | 富文本（复用宿主渲染） | `text` / `modifier` |
| `Image` | 图片 | `src`（本卡可读的本地绝对路径、可读 `content://`，或 `https://` 远程图；远程图域名必须在 `network.allow` 里） / `contentDescription` / `modifier` |
| `Icon` | 单色图标 | `name`(必填，见下表) / `tone`(`default`\|`muted`\|`primary`\|`error`\|`success`\|`warning`) / `color` / `size`(dp，6–64，缺省 20) / `contentDescription` / `modifier` |
| `Badge` | 小标签 | `text` / `tone`(`default`\|`primary`\|`success`\|`warning`\|`error`) / `color`(文字色，`#RRGGBB`) |
| `ProgressBar` | 只读进度条 | `ratio`(0–1) / `label` |
| `Button` | 可点按钮 | `label` / `action`(回传的 event 名) / `tone`(`primary`\|`default`\|`danger`) / `disabled` / `icon`(前置图标名) / `color`(文字色) / `modifier`(支持 `weight`，可直接均分宽度) |
| `IconButton` | 只有图标的按钮（顶栏刷新 / 外链之类） | `icon`(必填) / `action`(必填，回传的 event 名) / `tone`(`default`\|`muted`\|`primary`\|`error`\|`success`\|`warning`) / `color`(图标色，优先于 tone；禁用时降低透明度) / `disabled` / `contentDescription`(无障碍描述，缺省用 action) / `modifier` |
| `CounterButton` | 原生连点互动面板，含飘字、数字滚动、本机次数与排队提交 | `id` / `action`(必填) / `label` / `caption` / `count`(服务端总数，可省略显示 —) / `localCount` / `revision` / `tone`(`primary` 橙色，`default` 普通按钮) / `hint`(错误信息) / `disabled` / `modifier` |

`CounterButton` 用于 `ui.screen`：每次点击即时预览 +1，停顿 180ms 或累计 10 次后回传
`{event=action, values={[id]=n}}`，`n` 为 1..10 的整数。脚本完成一次提交后，无论成功或失败都须增加
`revision` 并再次调用 `ui.screen`；成功传入最新 `count` / `localCount`，失败保留已确认计数并传入 `hint`。
宿主在收到新 revision 后确认或回退上一批，再提交排队点击。状态由页面持有，懒列表回收不会丢失排队。
未提交状态的字段默认值为 0；普通字段校验允许 0..10，互动事件要求 1..10。
组件本身不联网、不写存储；`ui.show` 中只展示，互动入口使用 `ui.screen`。

**字段组件**（值只按 `id` 收集回脚本）

| 组件 | 取值类型 | 专属属性 | 公共属性 |
|---|---|---|---|
| `TextField` | string | `placeholder` / `multiline` / `lines` | 全部字段共有：`id`(必填且唯一) / `label` / `hint`(下方小字) / `required` / `value`(初始值) |
| `NumberField` | number 或原样字符串 | `min` / `max` / `step` | 同上 |
| `Switch` | boolean | — | 同上 |
| `Checkbox` | boolean | — | 同上 |
| `Slider` | number | `min` / `max` / `step` | 同上 |
| `Select` | string | `options`(字符串数组) | 同上 |
| `RadioGroup` | string | `options`(字符串数组) | 同上 |
| `FilePicker` | string（多选时换行分隔） | `filter`(`image`\|`video`\|`audio`\|`document`\|`any`) / `multiple` | 同上 |
| `DirPicker` | string | — | 同上 |

取值规则（`UiNode.initialValues` / `UiNode.errors` 的实际行为）：

- 初始值用 `value`；`Switch` / `Checkbox` 缺省 `false`，`Slider` 缺省取 `min`，其余缺省空串；
- `required = true` 且值为空（空串 / 空表 / null）时阻止提交，并把错误显示在该字段下方；
- `NumberField` / `Slider` 会校验 `min` / `max` / `step`（`step` 按 `min` 起算，误差 1e-6）；
- `Select` / `RadioGroup` 的值必须在 `options` 里，否则报错；
- `FilePicker` 支持多选：`multiple = true` 时值是多行字符串。

**图标名**（`Icon.name` / `Button.icon`，取自 Material 图标，运行时会校验；名单之外直接报 `ui.Icon.name: unknown icon`）

```
account_circle add analytics arrow_back arrow_downward arrow_forward arrow_upward bolt
block calendar_month cancel celebration check check_circle close delete edit email error
event expand_more favorite favorite_border history hourglass_top info insights link lock
more_vert notifications open_in_new paid people person psychology refresh remove
rocket_launch schedule search settings share star star_border sync thumb_down thumb_up
timer trending_down trending_up verified visibility warning
```

`color` 接受 6 位或 8 位十六进制，或以下主题角色：
`surface`、`on_surface`、`on_surface_variant`、`surface_container`、
`surface_container_high`、`surface_container_highest`、`outline_variant`、
`primary`、`on_primary`、`error`、`error_container`、`on_error_container`。
主题角色由宿主当前 M3/Miuix 配色解析，随明暗模式变化；`Modifier.background` 也接受同一名单。
`tone` 仍在，两个都给时 `color` 优先。自定义颜色/字号只影响这一处文本，不改主题。

全屏或自绘大弹层的根 `Column` 会按直接子节点分成原生懒加载列表项，只组合可见区域附近的节点。
节点可写 `key="稳定标识"`（同级非空且唯一，最多 128 字符）；根 Column 的直接子节点由此保持
懒列表身份，适合图表、按月记录和加载更多。列表更新不会因为插入记录而复用错行。
历史、每日记录应各自作为根 `Column` 的直接子节点；不要把整页记录再包进一个大 `Card` 或内层 `Column`。
该优化不改变脚本侧 512 节点上限，也不减少网络返回量：长历史仍应分批提交。
普通表单字段值由宿主持有，滚出可见区域不会清空输入；小组件保持原有完整展示方式。

`ui.screen` 还可在 `options.pages` 一次提供导航各页的节点树，实现原生横向分页：

```lua
ui.screen("看板", todayTree, {
  fullscreen = true,
  nav = { selected = "today", items = {
    { id = "today", label = "今日" }, { id = "history", label = "历史" },
  } },
  pages = {
    today = { tree = todayTree },
    history = { tree = historyTree, load_more = "more_history" },
  },
})
```

`pages` 的 key 必须与 2–5 个导航条目的事件名完全一致，每页只接受 `tree` 与可选的 `load_more` 事件字符串；
每棵树独立校验，仍最多 512 节点，所有页面（包括未显示的页面）均检查图片权限。
导航点击和横向滑动只在宿主执行，**不回传导航事件、不唤醒脚本**；每页各自懒加载并保留滚动位置。
切页动画不会临时禁用整页控件或切换其禁用配色；滑动中的普通按钮事件在提交处拦截，避免误触。
按钮、顶栏动作或触底事件才结束这次等待，返回 `{ event, values, page }`，其中 `page` 是事件所属页面。
脚本应先用 `response.page` 更新当前页面，再处理事件；回传只收集该页字段，其他页面的必填项不参与校验。
刷新或筛选后再次提交页面集合，宿主原地更新内容。该能力仅用于 `ui.screen`，小组件与 `ui.form` 不使用分页集合。

**Modifier**（`modifier = ui.Modifier.xxx()`，可链式）

| 操作 | 说明 |
|---|---|
| `fillMaxSize()` / `fillMaxWidth()` / `fillMaxHeight()` | 撑满 |
| `width(n)` / `height(n)` / `size(n)` | 固定尺寸（dp，有限非负数字） |
| `padding(n)` / `padding(h, v)` / `padding(start, top, end, bottom)` | 内边距 |
| `weight(n)` | 仅用于 `Row` / `Column` 的**直接子项**，n 为正数；Row 里按比例分宽 |
| `clip("rounded"[, r])` / `clip("circle")` | 圆角裁剪，`r` 缺省 12dp |
| `background("#RRGGBB")` / `background("#AARRGGBB")` | 给节点铺底色；**先 `clip` 再 `background`** 才有圆角 |
| `background("surface_container_high")` 等主题角色 | 随宿主主题变化的底色；搭配 `color="on_surface"` / `"on_surface_variant"` |
| `visible(false)` | 不渲染（仍占节点槽位） |
| `scrollable()` | 让该子树自己滚动（有界高，避免和弹层滚动打架） |

**三种交互形态**（同一个节点树，换入口就行）

```lua
-- A) 表单：拿回所有字段值；没有 submit Button 时宿主补提交底栏
local values = ui.form("登录", Column {
  TextField { id = "user", label = "用户名", required = true },
  TextField { id = "pass", label = "密码", required = true },
})
if not values then return { cancelled = true } end
return { user = values.user }

-- B) 屏幕：按钮的 action 作为事件回传，同时带回全部字段值
local r = ui.screen("选择操作", Column {
  TextField { id = "note", label = "备注" },
  Row {
    Button { label = "保存", action = "save", tone = "primary", modifier = ui.Modifier.weight(1) },
    Button { label = "丢弃", action = "discard", tone = "danger", modifier = ui.Modifier.weight(1) },
  },
})
if not r then return { cancelled = true } end
if r.event == "save" then return { note = r.values.note } end
return { discarded = true }

-- C) 展示：不阻塞，不返回值
ui.show(Column { Markdown { text = "**完成**：处理 12 个文件" } }, { title = "结果", height = 0.6 })
```

**校验红线**（Lua 侧与 Kotlin 侧各校验一次，违反直接报错，不会静默降级）：

- 未知组件名、未知属性名、属性类型不符 → 报错（拼错的属性不会「当作没写」）；
- 字段 `id` 缺失或重复 → 报错（`__ui` 与 `props` / `children` 结构也校验）；
- 节点树超过 **32 层**或 **512 个节点** → 报错，拆成多个 `ui.show` / 多个弹层；
- 局部颜色和字号按上述白名单使用；字体和全局 theme 不可写；
- `Image.src` 只能是本卡片文件权限内的本地路径或可读 `content://` URI。

**排版建议**：弹层宽度默认铺满、内容高度可滚动，所以别写死固定高的大表格；
`Row` 里靠 `Modifier.weight(n)` 分宽（如上例两个按钮各占 1/2）。

兼容 Sheet 动作（`ui.sheet` 与 `web.openLogin` 的 actions，共用一套字段；新普通屏幕优先用 `ui.screen`）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `event` | string | 点击后回传给脚本的事件名（`result.event`）。缺省时回落读 `id`。 |
| `id` | string | 动作标识，`event` 缺省时使用。 |
| `label` | string | 按钮文案 / 图标按钮的无障碍描述（tooltip）。缺省时回落读 `event`。 |
| `icon` | string | 图标名。`placement="top"` 时必填，缺省则退回内容区文字按钮。 |
| `placement` | string | `content`（默认，内容区文字按钮）/ `top`（BottomSheet 拖柄所在顶行右侧的图标按钮）/ `overflow`（顶行右侧溢出菜单）。 |

- 有 `placement="top"` 或 `overflow` 的动作时，弹层改为「拖柄顶行 + 标题」布局：图标按钮与溢出菜单入口在拖柄所在顶行右侧，底部只留关闭按钮；两种动作都不会再出现在内容区。
- 常用图标名：`key` / `vpn_key`（钥匙）、`save`、`info`、`delete`、`refresh`、`more`、`close`。
  `placement="top"` 但**没写 `icon`** 时该动作降级为内容区文字按钮；
  写了 `icon` 但**宿主认不出这个图标名**时，整条动作会被丢弃（既不显示图标按钮，也不会退回内容区），
  所以自定义图标名之前先按上面的常用名试，别依赖兜底。
- 表单弹层（`ui.form`）没有顶栏动作，只有 `ui.sheet` / `web.openLogin` 支持。

```lua
local r = ui.sheet("导出", {
  { event = "export_now", label = "立即导出", icon = "save", placement = "top" },
  { event = "clear_cache", label = "清除缓存", icon = "delete", placement = "overflow" },
  { event = "cancel_all", label = "全部取消" },
})
if not r then return { cancelled = true } end
return { picked = r.event }
```

```lua
-- 全屏 + 横屏的大表单
local Column, DirPicker, Switch, Markdown = ui.Column, ui.DirPicker, ui.Switch, ui.Markdown
local v = ui.form("批量处理", Column {
  DirPicker { id = "src", label = "源目录", required = true },
  DirPicker { id = "dst", label = "输出目录", required = true },
  Switch { id = "overwrite", label = "覆盖已有文件", value = false }
}, { fullscreen = true, landscape = true })
if not v then return { cancelled = true } end

-- 半屏结果卡片（高度 60%）
ui.show(Column { Markdown { text = "完成 12 个文件" } },
  { title = "处理结果", height = 0.6, landscape = true })
```

```js
const v = ui.form("批量处理", [
  { type: "input", id: "src", label: "源目录" }
], { fullscreen: true, landscape: true });
if (!v) return { cancelled: true };
```

以下 JS 和旧 items 词表属于 deprecated 兼容 API；JS 暂不注入 Lua 构造器。
旧表单组件白名单与真实渲染行为（`KhatKitForm`）：

| type | 渲染行为 | 取值 |
|---|---|---|
| `text` / `markdown` | 纯文本（`markdown` 与 `text` 相同，不渲染 Markdown） | 不参与返回值 |
| `divider` | 分割线 | 不参与 |
| `input` | 单行输入框 | string |
| `number` | 数字键盘输入框（非法输入保留原字符串） | number/string |
| `switch` | 开关 | boolean |
| `slider` | 滑杆（`min`/`max`/`default` 必须显式给） | number |
| `select` / `radio` | 单选列表（`options` 字符串数组） | string |
| `file_picker` / `dir_picker` | 路径文本框 + 「浏览」按钮（媒体走应用内媒体选择器，其余走系统选择器；目录走系统目录选择器） | string（`multiple` 时换行分隔多条） |
| `progress` | 只读进度条（取 `ratio` 或默认值） | 不参与 |
| `button` | 按钮（当前无点击回调） | 不参与 |
| `custom` | 按 `renderer` 找宿主注册的渲染器，缺省显示缺失提示 | 取决于渲染器 |

```lua
local Column, FilePicker, Slider, Switch = ui.Column, ui.FilePicker, ui.Slider, ui.Switch
local v = ui.form("压缩图片", Column {
  FilePicker { id = "path", label = "图片路径", filter = "image", required = true },
  Slider { id = "quality", label = "质量", min = 10, max = 100, value = 80 },
  Switch { id = "overwrite", label = "覆盖原文件", value = false }
})
if not v then return { cancelled = true } end

if not ui.confirm("确认压缩", "将对 " .. v.path .. " 执行有损压缩", false) then
  return { cancelled = true }
end
ui.progress(0.5, "压缩中…")
return { output = tool.compressImage(v.path, math.floor(v.quality or 80)) }
```

#### 新旧对照与风格扩展

| 旧 UI | 新 UI |
|---|---|
| items 中 `type="input"`，`default` | `TextField { value=... }` |
| switch / number / slider | Switch / NumberField / Slider |
| select / radio | Select / RadioGroup |
| file_picker / dir_picker | FilePicker / DirPicker |
| text / markdown 展示项 | Text / Markdown（后者复用宿主富文本） |
| `ui.show({title,markdown})` | `ui.show(Column { Markdown {text=...} }, {title=...})` |
| `ui.sheet` 普通动作 | `ui.screen` 节点树内 Button，读取返回的 event/values |

宿主扩展第三风格的接入面：先在 Kedge 增加 `KedgeStyle.X` 及控件，
在 khatkit-ui 实现 `XStyleResolver`，调用 `StyleResolvers.register` 注册，
在 `KhatKitUiStyle` 增加映射，再把新枚举加入组件渲染测试矩阵。
卡片节点协议和 Lua 构造器无需修改；未注册的风格回退 Material 并只记录一次 warning。
NodeTree 模型位于 khatkit 运行时模块以避免 khatkit→khatkit-ui 循环依赖；
渲染器留在 khatkit-ui，Markdown/Image 由 app 注入渲染槽位。

### 4.3 download（宿主后台下载，L0）

任务跑在 App 级下载服务里，脚本退出后继续；所有任务都出现在全局「下载中心」。

任务 Map 字段：`url`（必填）、`name`（可选，缺省从 URL 推断）、`headers`（可选 map）、`threads`（可选，分片线程数 1–32，默认 1）。保存目录为应用内部 `khatkit/downloads/files/`，完成后 `file` 字段给出绝对路径。

| 方法（签名） | 脚本可用 | 返回 | 说明 |
|---|---|---|---|
| `start(task)` | 是 | string | 入队并立即返回任务 id。 |
| `status(id, waitSeconds)` | 是 | map | 查询状态；`waitSeconds > 0` 时最多阻塞等待这么久。返回 `{id,name,state,progress,speed,file,error}`；`progress` 为 0.0–1.0，`speed` 为字节/秒，任务不存在时 `state="missing"`。 |
| `pause(id)` / `resume(id)` / `cancel(id)` | 是 | boolean | 暂停/恢复/取消；失败返回 false。 |
| `remove(id)` | 是 | boolean | 从下载中心删除记录（活动任务先取消）。 |
| `enqueue(task)` | 否 | DownloadHandle | 返回句柄对象，跨引擎会退化成无意义字符串，仅供宿主 Kotlin 使用。 |
| `observeTasks()` | 否 | StateFlow | 下载中心任务流，宿主 UI 用。 |
| `list(state)` / `query(id)` | 不建议 | Handle 列表/句柄 | 返回句柄对象，脚本无法消费；查询单个任务请用 `status(id, 0)`。 |

任务状态：`queued` `running` `paused` `done` `failed` `cancelled`（磁盘恢复时 `running` 会变为 `paused`）。同名同 URL 且已完成的任务会直接复用，不重复下载。

```lua
local id = download.start({ url = "https://example.com/a.zip", name = "a.zip", headers = {} })
local st = download.status(id, 5)
while st.state == "queued" or st.state == "running" do
  if ui.isCancelled() then download.cancel(id); return { cancelled = true } end
  ui.progress(tonumber(st.progress) or 0, "下载中…")
  st = download.status(id, 5)
end
if st.state ~= "done" then return { error = st.error or ("下载失败：" .. st.state) } end
return { file = st.file, state = st.state }
```

宿主侧 `DownloadHandle`（脚本拿不到，仅作说明）：`id`、`await(seconds)`、`progress()`、`speed()`、`pause()`、`resume()`、`cancel()`、`file()`。

### 4.4 store（卡片隔离存储，L0）

底层 KV key 自动加 `card_<name>_` 前缀，卡片改不到别人的数据；`quota_mb` 约束 file + JSONL + SQLite 合计大小。

| 方法（签名） | 返回 | 说明 |
|---|---|---|
| `kvGet(key, default)` | string 或 null | 读 KV（SharedPreferences）；缺省返回 default。 |
| `kvSet(key, value)` | 无 | 写 KV。 |
| `fileRead(name)` | string 或 null | 读卡片私有文件（`khatkit/store/<name>/files/` 下），路径逃逸会被拒绝。 |
| `fileWrite(name, content)` | 无 | 写私有文件；超配额返回 `{__error}`。 |
| `dbQuery(table, where, args)` | map[] | 查 JSONL 表。`where` 语法：`列 op ? [AND 列 op ?]*`，`op ∈ = != <> > < >= <= like`；`like` 为忽略大小写的包含。空 where 返回全表。 |
| `dbInsert(table, row)` | 无 | 追加一行（JSONL）。表名需匹配 `^[A-Za-z_][A-Za-z0-9_]{0,63}$`。 |
| `secretGet(key)` | string 或 null | 读密钥（Keystore AES-GCM 加密，独立于 KV）。 |
| `secretSet(key, value)` | 无 | 写密钥。 |
| `sharedWrite(name, content)` | 无 | 写跨卡片共享区，只进自己的命名空间 `shared/<card>/`。 |
| `sharedRead(name)` | string 或 null | 优先按 `<卡片名>/<文件名>` 精确读；传裸文件名时在所有卡片目录中找最新同名文件。 |
| `sharedList()` | string[] | 列出共享区所有文件（`<卡片名>/<文件名>`）。 |
| `sharedDelete(name)` | boolean | 只能删自己命名空间里的文件。 |
| `sql(query, args)` | map[] | 在卡片自己的 SQLite 库（`databases/cards/<卡片名>.db`）里执行一条 SQL，见下。 |
| `embedInsert(table, rowId, text)` | boolean | 向量化后写入卡片向量索引，见 4.4.2。 |
| `embedSearch(table, query, topK)` | map[] | 语义检索，返回 `{rowId, score, text}`，见 4.4.2。 |

#### 4.4.1 store.sql（卡片自管的 SQLite）

```lua
-- 建表（运行期 CREATE TABLE，宿主不预置 schema）
store.sql("CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY, title TEXT, body TEXT)", {})
store.sql("INSERT INTO notes(title, body) VALUES (?, ?)", { "标题", "正文" })

local rows = store.sql("SELECT id, title FROM notes ORDER BY id DESC LIMIT 10", {})
for _, row in ipairs(rows) do
  print(row.id, row.title)
end
```

- `args` 按 `?` 顺序绑定（number / string / boolean / nil 都行）。
- `SELECT` / `PRAGMA` / `WITH` / `VALUES` 返回行表，**最多 1000 行**，超出请自己加 `LIMIT`；
  其余语句返回空表。BLOB 列按 base64 字符串返回。
- **一次一条语句**；`ATTACH` / `DETACH` / `VACUUM` / `LOAD_EXTENSION` 一律拒绝——
  卡片只能操作自己的库文件，`ATTACH` 能挂上宿主聊天库，`VACUUM INTO` 能往任意路径落文件。
- 旧接口 `dbQuery` / `dbInsert`（JSONL）签名与行为不变，老卡片不受影响；
  新表一律用 `store.sql` 自建，两者互不干扰。
- **全文检索看能力位**：多数 ROM 的平台 SQLite 不带 FTS5，先 `host.health().fts5` 判断，
  为 `false` 时用普通表 + `LIKE`（详见 [script-api-reference.md](script-api-reference.md) §7.1）。
- 超配额（`store.quota_mb`）时写入被拒或事务回滚，返回中文错误。
- `fs.zip` / `fs.unzip` 的入参与输出都必须在沙箱内；`fs.unzip` 会逐条校验条目不越出目标目录
  （防 zip slip），越界条目直接报错而不是静默丢弃。

#### 4.4.2 store 向量检索（语义召回）

```lua
-- 写入：同一 (table, rowId) 重复写入会覆盖
store.embedInsert("notes", "n1", "今天在北京出差，酒店发票明天到期")
store.embedInsert("notes", "n2", "Lua 的 table 是混合类型数组")

-- 检索：score 是余弦相似度，越大越像
local hits = store.embedSearch("notes", "报销要用的凭证", 3)
for _, hit in ipairs(hits) do
  print(string.format("%.3f %s", hit.score, hit.text))
end
```

- **需要 embedding 模型**：用用户已配置供应商里的 embedding 类型模型，卡片不能自带 key、
  不能指定模型；没配就返回中文错误。
- **审批同 `ai.chat`**：默认每次询问用户，`permissions.methods["ai.chat"] = "allow"` 后免打扰。
- 索引表 `__khatkit_embeddings` 与 `store.sql` 共用同一个库文件，占用计入 `store.quota_mb`；
  检索是暴力余弦，单次最多扫描 2000 条，数据量大请分命名空间。
- 换了 embedding 模型后旧向量维度不同会被跳过（清库重建即可）。

```lua
store.kvSet("last_url", url)
local n = tonumber(store.kvGet("count", "0")) or 0
store.kvSet("count", tostring(n + 1))

store.dbInsert("runs", { at = os.time(), ok = true, url = url })
local rows = store.dbQuery("runs", "ok = ? AND at > ?", { true, os.time() - 86400 })

store.secretSet("token", args.token)
local token = store.secretGet("token")
```

共享区为应用私有目录（`filesDir/khatkit/shared/`），但明文保存，密钥请用 `secretSet`。

### 4.5 shizuku（L1，动作级 + shell）

需要 Shizuku 服务在线且已授权；卡片声明 `requires.bridges: ["shizuku"]`，`privilege: "elevated"`。返回值均为文本，但两类方法不一致：

- **动作级**（`setAppEnabled` / `settingsPut` / `pm`）：成功返回 stdout，空输出为 `[ok]`，退出码非 0 为 `[exit N] ...`，异常为 `[error] ...`。
- **`shell`**：**永远**返回 `[exit N]\n` 加合并后的 stdout/stderr，即使成功也不会给 `[ok]`；命令非 0 退出不会抛异常。

| 方法（签名） | 说明 |
|---|---|
| `setAppEnabled(pkg, enabled)` | `pm enable/disable --user 0 <pkg>`；包名需匹配 `^[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+$`。 |
| `settingsPut(namespace, key, value)` | `settings put <namespace> <key> <value>`；namespace 只能是 `system` / `secure` / `global`，key 限 `[A-Za-z0-9_.:-]{1,128}`。 |
| `pm(action, pkg)` | 白名单动作：`disable` `enable` `disable-user` `clear` `uninstall` `install-existing` `grant` `revoke` `path` `suspend` `unsuspend`。 |
| `shell(cmd)` | 以 shell 身份执行 `/system/bin/sh -c <cmd>`，支持管道/重定向，30 秒超时；返回 `[exit N]\n` + 合并的 stdout/stderr。高风险通用入口，见第 6 节。 |

```lua
local out = shizuku.pm("disable-user", args.pkg)
local ver = shizuku.shell("getprop ro.build.version.release")
if string.find(ver, "exit") and not string.find(ver, "^%[exit 0%]") then
  return { error = "shell 执行失败：" .. ver }
end
return { output = out, android = ver }
```

### 4.6 root（L2，默认禁用）

| 方法（签名） | 说明 |
|---|---|
| `shell(cmd)` | `su -c <cmd>`，30 秒超时，stdout/stderr 合并；退出码非 0 返回 `[exit N]\n输出`，超时返回 `[timeout] 命令超时`。 |

需要用户在权限面板显式开启「Root 提权」且 `su` 探测成功；卡片需声明 `requires.bridges: ["root"]` 与 `privilege: "elevated"`。

### 4.7 accessibility（L1，无障碍自动化）

需要用户在系统设置开启 KhatKit 的无障碍服务；卡片声明 `requires.bridges: ["accessibility"]`、`privilege: "elevated"`。节点查询统一用 Map：`text` `desc`（内容描述）`viewId` `className` 支持包含匹配（`exact=true` 时 text/desc 精确匹配）；布尔过滤支持 `clickable` `editable` `scrollable`。遍历上限 600 个节点、返回上限 80 条、单字段文本截断 512 字符。

返回的节点 Map 字段：`depth` `text` `desc` `viewId` `className` `packageName` `bounds`（`"left,top,right,bottom"`）`centerX` `centerY` `clickable` `longClickable` `editable` `scrollable` `enabled` `focused` `selected`。

| 方法（签名） | 返回 | 说明 |
|---|---|---|
| `isAvailable()` | boolean | 注入后恒为 true（服务在线才会挂 bridge）。 |
| `currentPackage()` | string 或 null | 当前前台包名。 |
| `dumpWindow()` | map[] | 当前活动窗口全部节点（扁平化，含 depth/bounds）。 |
| `findNodes(query)` | map[] | 按条件查找节点。 |
| `click(query)` | boolean | 点第一个匹配节点；节点不可点时向上最多 12 层找可点击祖先，再退化为坐标点击中心。 |
| `longClick(query)` | boolean | 长按第一个匹配节点（不可长按时用 600ms 手势）。 |
| `setText(query, text)` | boolean | 给第一个可编辑的匹配节点设文本（先聚焦，再 `ACTION_SET_TEXT`）。 |
| `tap(x, y)` | boolean | 坐标点击（60ms 手势）。 |
| `swipe(x1, y1, x2, y2, durationMs)` | boolean | 坐标滑动，时长限制 50–5000ms。 |
| `scroll(direction)` | boolean | `forward` / `backward` / `up` / `down` / `left` / `right`；优先对可滚动节点发滚动动作，`left`/`right` 与无滚动节点时退化为全屏滑动手势。 |
| `globalAction(action)` | boolean | `back` / `home` / `recents` / `notifications`。 |
| `openApp(packageName)` | boolean | 启动应用主界面。 |
| `waitForNode(query, timeoutMs)` | map 或 null | 每 150ms 轮询等待匹配节点，超时（上限 120s）返回 null。 |
| `press(x, y, durationMs)` | boolean | 坐标长按，时长限制 100–10000ms。 |
| `gesture(strokesJson)` | boolean | 多段手势，入参是 JSON 字符串：外层数组=手势段，内层数组=`[{"x","y","t"}]`，`t` 为段内毫秒偏移。段数上限取系统 `getMaxStrokeCount()`（API 30 以下按 10）；单段 50ms–60s。JSON 非法时返回 `{__error}`。 |
| `waitForIdle(timeoutMs)` | boolean | 等待窗口内容稳定（连续两次节点摘要一致）；每 200ms 检查，上限 120s。 |
| `waitForPackage(packageName, timeoutMs)` | boolean | 等待指定包名成为前台，每 200ms 轮询，上限 120s。 |
| `captureScreen(outputPath)` | string | 截屏保存 PNG，返回路径。`outputPath` 可空（默认 `/sdcard/Download/KhatKit/screenshot_<时间戳>.png`）。失败返回中文错误文本（**不抛异常**）。需要 Android 11（API 30）以上 + 「所有文件访问」。 |
| `findImage(templatePath, threshold)` | string | 在当前屏幕做多尺度灰度归一化互相关模板匹配。返回 **JSON 字符串**，需 `json.decode`：命中 `{"found":true,"x","y","score"}`（x/y 为屏幕像素中心），未命中 `{"found":false}`，参数/截图失败 `{"error":"..."}`。`threshold` 0–1，显式传 0 或省略时使用默认 0.9。 |
| `tapImage(templatePath, threshold, timeoutMs)` | boolean | 查找模板并点击中心；`timeoutMs > 0` 时每 300ms 轮询直到超时（上限 120s）。 |
| `findColor(colorHex, tolerance, region)` | string | 找第一个匹配颜色的像素，返回 **JSON 字符串**（需 `json.decode`）。`colorHex` 支持 `#RRGGBB`/`#AARRGGBB`；`tolerance` 为每通道容差（0–255，注意省略时为 0）；`region` 空串=全屏，或 `"x,y,w,h"`。命中 `{"found":true,"x","y","color":"#RRGGBB"}`。 |
| `paste()` | boolean | 对当前聚焦的输入框执行粘贴（剪贴板内容由 `tool.setClipboard` 或系统写入）。 |
| `addOverlay(view, params)` / `removeOverlay(view)` | boolean / 无 | 宿主内部 API（参数是 Android View 对象），脚本无法使用。 |

模板匹配说明：纯 Kotlin 实现（无 OpenCV）。屏幕缩到长边 ≤1280 先粗搜，再原分辨率局部精修；模板按 0.8 / 1.0 / 1.25 三个尺度匹配，返回的 x/y 是屏幕像素，可直接喂给 `tap`。模板图片建议裁剪成按钮/图标本体并留少量边距。

```lua
-- 在界面里点「确定」，没有就等它出现
if not accessibility.click({ text = "确定", exact = false }) then
  local node = accessibility.waitForNode({ text = "确定" }, 5000)
  if node then
    accessibility.tap(node.centerX, node.centerY)
  else
    return { found = false }
  end
end

-- 模板找图点击：findImage 返回 JSON 字符串，先 json.decode 再取字段
local hit = json.decode(accessibility.findImage("/sdcard/KhatKit/btn.png", 0.9))
if type(hit) == "table" and hit.found and not hit.error then
  accessibility.tap(hit.x, hit.y)
end

-- 坐标长按 + 多段手势
accessibility.press(540, 1200, 800)
accessibility.gesture('[ [ {"x":100,"y":200,"t":0}, {"x":300,"y":200,"t":500} ] ]')

-- OCR 找字再点击：captureScreen 失败时返回中文错误文本，先判断是否为路径
local shot = accessibility.captureScreen()
if string.sub(shot, 1, 1) == "/" then
  -- ocrBoxes 返回 JSON 字符串：[{text,x,y,w,h}]，失败是 {"error":...}
  local boxes = json.decode(tool.ocrBoxes(shot))
  if type(boxes) == "table" and not boxes.error then
    for _, box in ipairs(boxes) do
      if box.text and string.find(box.text, "领取", 1, true) then
        accessibility.tap(box.x + box.w / 2, box.y + box.h / 2)
        break
      end
    end
  end
end
```

### 4.8 imageToolbox（本地图像工具箱，L0）

本地静态图/PDF 处理，纯 Android SDK（`Bitmap`/`Canvas`/`ColorMatrix`/`PdfDocument`/`PdfRenderer`），不联网、不上传；`/sdcard` 等共享存储路径需要「所有文件访问」。每个方法读取源文件、写出新文件到源目录（或显式输出），返回输出路径；失败返回 `{__error}`。

| 方法（签名） | 返回 | 说明 |
|---|---|---|
| `resize(path, width, height, keepAspect)` | string | 缩放；`keepAspect=true` 时按比例适配（只给一边自动算另一边）。 |
| `crop(path, x, y, width, height)` | string | 裁剪，区域超出图片范围时报错。 |
| `rotate(path, degrees)` | string | 任意角度旋转，自动扩画布。 |
| `flip(path, horizontal)` | string | 翻转，`horizontal=true` 左右。 |
| `grayscale(path)` / `invert(path)` / `sepia(path)` | string | 灰度 / 反色 / 复古。 |
| `blur(path, radius)` | string | 方框模糊（三次分离卷积近似高斯）。 |
| `sharpen(path, amount)` | string | 3×3 锐化卷积。 |
| `pixelate(path, blockSize)` | string | 像素化（`blockSize>=2`）。 |
| `brightnessContrast(path, brightness, contrast)` | string | 亮度/对比度，各 -100..100。 |
| `saturation(path, factor)` | string | 饱和度，0=灰度 1=原图。 |
| `hue(path, degrees)` | string | 色相旋转。 |
| `autoContrast(path)` | string | 自动对比度（每通道 0.5% 截断拉伸）。 |
| `watermark(path, text, position, alpha, textSize, colorHex)` | string | 文字水印；`position` 为 top-left/top-right/bottom-left/bottom-right/center，`alpha` 0–255。 |
| `border(path, width, colorHex)` | string | 纯色边框。 |
| `roundCorners(path, radius)` | string | 圆角（输出默认 png 保留透明角）。 |
| `convert(path, format, quality)` | string | 格式转换，`format` 只支持 png/jpg/webp。 |
| `stripMetadata(path)` | string | 重编码丢弃 EXIF 等元数据。 |
| `imagesToPdf(paths, output)` | string | 多图合成 A4 PDF，`output` 可空。 |
| `pdfToImages(path, outputDir)` | string[] | PDF 逐页渲染 PNG，`outputDir` 可空（源目录）。 |
| `pdfPageCount(path)` | number | PDF 页数。 |
| `process(path, op, paramsJson)` | string | 单图扩展：31 种滤镜预设 + 20 种参数化滤镜 + 21 种效果 + 14 种几何版式，`op` 与 `paramsJson` 见 [image-toolbox.md](image-toolbox.md#12-单图扩展processpath-op-paramsjson)。 |
| `compose(op, inputsJson, paramsJson)` | string | 多图合成：grid/collage/stack_h/stack_v/blend/watermark_image；`inputsJson` 为路径 JSON 数组。 |
| `analyze(path, query, paramsJson)` | string(JSON) | 只读分析：info/histogram/dominant/palette/pick/color_at/average/exif/ascii，返回 JSON 字符串，不写文件。 |
| `pdfEdit(op, source, paramsJson)` | string | PDF 编辑：rotate/reorder/extract/delete/nup/compress/merge（重建为位图 PDF）。 |

> `compress(path, quality)` 质量压缩请直接用 `tool.compressImage`，不在 imageToolbox 里重复提供。图像工具箱卡片（`image_resize_crop` / `image_enhance` / `image_finish` / `image_compose` / `image_analyze` / `image_pdf`）已封装全部操作与参数解析，从卡片市场下载后可直接使用；`imageToolbox` 是随卡片从 Hub 下载的原生依赖包（`requires.dependencies`），不编译进 APK，见 [dependency-system.md](dependency-system.md)。

### 4.9 web（网页登录与站点 Cookie，L0）

WebView 登录弹层 + 按站点隔离的站点 Cookie。**Cookie 只加密保存在本机（`SecretRepository`），不上传服务端，也绝不返回给脚本内容。**

| 方法（签名） | 参数 | 返回 | 说明 |
|---|---|---|---|
| `openLogin(url, title, actions, options)` | url: string（http/https）；title: string；actions: map[]；options: map 或 nil | string(JSON) | 弹出网页登录弹层并阻塞等待。actions 字段见上方「Sheet 动作」，options 见下方「网页渲染选项」。**返回 JSON 字符串**（用 `json.decode` 解析），内容随事件变化：`save_cookie` → `{saved,host,length}`（没 Cookie 时 `{saved:false,host,reason}`）；`cookie_status` → `{host,saved,length}`；`clear_cookie` → `{cleared:true}`；取消 → `{event:"cancelled",cancelled:true,state:"login_cancelled"}`；UI 不可用 → `{error,state:"login_unavailable"}`。 |
| `savedCookie(url)` | url: string | string | 读取该 **host** 已保存的 Cookie，没有则返回空串。 |
| `cookieStatus(url)` | url: string | string(JSON) | `{host, saved, length}`，只给状态与长度，不含内容；同样是 JSON 字符串，需 `json.decode`。 |
| `clearCookie(url)` | url: string | boolean | 清除该 host 的已保存 Cookie。 |

网页渲染选项（`openLogin` 的 `options`；宿主不内置 UA，桌面模式要生效必须自己传 `user_agent`）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `desktop` | boolean | 按桌面布局渲染：宽视口 + overview（页面整体缩放到屏幕宽度）+ 缩放，并显式打开 JavaScript 与 DOM storage。 |
| `user_agent` | string | 自定义 User-Agent。要拿电脑版页面就传一个不含 `Android` / `Mobile` 标识的桌面 UA，例如 `Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36`。 |

```lua
web.openLogin(login_url, "云盘登录", actions, {
  desktop = true,
  -- 必须不含 Android / Mobile，否则站点仍会下发手机版页面
  user_agent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
})
```

弹层行为：

- **渲染方式由脚本声明**：宿主不内置任何浏览器 User-Agent，脚本不传 options 时 WebView 完全用默认设置；传了才生效，且只作用于该登录弹层（应用内其他 WebView 页面不受影响）。
- **顶栏 Cookie 操作**：`placement="top"` 的图标按钮显示在 BottomSheet 最上方拖柄所在行的右侧（推荐 `icon = "key"`、`label = "登录并保存 Cookie"`）。同一行支持多个 IconButton，卡片可声明多个 `placement="top"` 动作；状态/清除类动作建议放 `placement="overflow"`。
- **保存不需要无障碍权限**：Cookie 由 WebView 读取并由宿主加密保存，用户只需在网页中完成登录后点击保存图标，不依赖无障碍服务或自动点击。
- **按当前页面域名保存**：点击保存时读取的是 WebView **当前 URL** 对应的 Cookie，并按它的 host 单独加密保存；登录域与下载域不同则各存各的，不会互相套用。
- **失败与取消**：
  - 当前页面没有 Cookie → `{saved:false, host, reason}`，不误报成功；
  - 用户关闭弹层 → `{event:"cancelled", cancelled:true, state:"login_cancelled"}`；
  - UI 不可用 → `{error:"UI 不可用", state:"login_unavailable"}`。

```lua
-- 登录域与下载域不同的典型场景：直链域名上还没有 Cookie
local url = args.url
local login = args.login_url or url
local cookie = web.savedCookie(url)
if cookie == "" then
  local r = json.decode(web.openLogin(login, "云盘登录", {
    { event = "save_cookie", label = "登录并保存 Cookie", icon = "key", placement = "top" },
    { event = "cookie_status", label = "检查 Cookie 状态", icon = "info", placement = "overflow" },
  }) or "{}") or {}
  cookie = web.savedCookie(url)          -- 只认下载域自己的 Cookie
  if cookie == "" then
    if r.cancelled then return { state = "login_cancelled" } end
    return { state = "login_required", error = r.reason or "未获取到 Cookie" }
  end
end
return { ready = true }
```

### 4.9.1 browser（可编程浏览器，L0）

`web` 是「弹 WebView 让用户登录」，`browser` 是「让脚本自己驱动一个标签页」。两者不要混用。

```json
"requires": { "bridges": ["browser", "json"] },
"network": { "allow": ["example.com"] }
```

| 方法（签名） | 返回 | 说明 |
|---|---|---|
| `browser.open(url)` | string(JSON) | 打开标签，返回 `id` / `url` / `title` / `snapshot`。 |
| `browser.snapshot(sessionId, selector, offset)` | string(JSON) | 当前语义快照；`selector` 可传 null，`offset` 从 0 开始，翻页看 `next_offset`。 |
| `browser.act(sessionId, action, arguments)` | string(JSON) | 固定动作集合，见下表；不开放任意 JavaScript。 |
| `browser.close(sessionId)` | string | 关闭本轮标签。 |

`browser.act` 的 action：

| action | arguments |
|---|---|
| `navigate` | `{url}` |
| `click` / `hover` | `{selector}`，支持 CSS 或快照里的 `@b` 引用 |
| `type` | `{selector, text}` |
| `scroll` | `{x, y}`，整数 CSS 像素 |
| `press_key` | `{selector, key}` |
| `wait` | `{selector?}` / `{text?}` / `{timeout_ms?}`，至少一个条件；默认 10000ms、上限 30000ms |
| `snapshot` | `{selector?, offset?, since?}`，`since` 传上一次的 `snapshot_id` 可拿增量 |
| `read_element` | `{selector}`，只读该元素文本，最多 12000 字符 |
| `extract_text` / `extract_links` | `{}` |
| `screenshot` | `{}`，返回 `image_url` 与 capture 元数据，只截当前视口 |

要点：

- 返回值都是 **JSON 字符串**，用 `json.decode` 解析时要同时声明 `json` bridge。
- **每次卡片运行独占标签**：不能传聊天或其他卡片的 `sessionId`，运行结束自动销毁。
  标签隔离不等于登录身份隔离——Cookie 仍是 WebView 进程共享的。
- 默认逐次审批（审批类别是 `browser`，走 `AutomationBus` 的看板/前台提示），`permissions.methods` 里
  `browser.open` / `browser.snapshot` / `browser.act` / `browser.close` 可设 `allow`（不再问）/ `ask` / `deny`（调用前直接失败）；
  退出清理（`close()`）一律不问权限。
- 导航、主框架请求和可拦截的资源请求都会按 `network.allow` 校验 host 与子域（`*` 放行），
  但**不是完整沙箱**：WebSocket、service worker、WebView 未回调的重定向仍可能绕过。
  不要据此执行不可信脚本，页面内容也不能当作授权依据。
- 单次调用受卡片剩余预算与 30 秒上限约束。

```lua
local page = json.decode(browser.open("https://example.com/login")) or {}
browser.act(page.id, "type", { selector = "#user", text = args.user })
local next = json.decode(browser.act(page.id, "snapshot", { since = page.snapshot_id })) or {}
return { title = page.title, next_offset = next.next_offset }
```

完整可运行示例与适配边界见 [examples/README.md](examples/README.md)。

---

### 4.10 mediaPicker（媒体选择，L0）

让用户挑图片 / 视频，宿主把选中的文件复制进应用缓存后回传真实路径。

```lua
-- 单选一张图片；取消返回空表
local picked = mediaPicker.pickMedia({ media = "image", multiple = false })
if #picked == 0 then return { cancelled = true } end

-- 路径可直接交给 tool / net 使用（net 受 network.allow 域白名单约束）
ui.progress(0.3, "上传中…")
local resp = net.post("https://example.com/upload", tool.readBase64(picked[1]))
return { ok = true, resp = resp }
```

| options 字段 | 默认 | 说明 |
|---|---|---|
| `media` | `image` | `image` / `video` / `any`。 |
| `multiple` | `true` | `false` 时最多选 1 个。 |
| `max` | `9` | 上限 50。 |

坑：

- **阻塞调用**：与 `ui.form` 一样要等用户操作，取消 / 超时（300 秒）返回**空数组**而不报错；
  后台事件触发、无人值守场景不要调用。
- **返回的是缓存副本**：`cacheDir/cards/<卡片名>/picked/` 下的文件，会被系统按空间回收，
  且不落在 `fs` 的可访问根目录内。要长期保存就复制到 `permissions.fsWrite` 声明的目录，或直接上传。
- 表单里的 `file_picker` / `dir_picker` 是「文本框 + 浏览按钮」，适合让用户确认/微调路径；
  纯选图场景用 `mediaPicker.pickMedia` 更直接（不依赖表单是否弹出）。

### 4.11 ai（卡片调用模型，L0 + 敏感）

用**用户已配置的**模型跑一次非流式调用：卡片拿不到、也不能自带 key。

```lua
local text = ai.chat(
  "把这段话翻译成英文，只输出译文：" .. input,
  "你是翻译引擎，输出纯文本",
  "",            -- provider：空 = 当前聊天模型所在的供应商
  "",            -- model：空 = 当前聊天模型
  {},            -- imagePaths：多模态输入的本地文件路径
  0,             -- maxTokens：0 = 不限制
  0.0,           -- temperature：0 = 不覆盖用户配置
  60             -- timeoutSeconds
)
if type(text) == "table" and text.__error then return { error = text.__error } end
return { text = text }
```

要点：

- **非流式**：拿不到增量输出，一次性返回完整文本；要给用户反馈就分段调用 + `ui.progress`。
- **默认每次都要审批**（类别 `ai_invoke`）。不想被打断就在 manifest 里声明一次：
  ```json
  { "permissions": { "methods": { "ai.chat": "allow" } } }
  ```
  写 `"deny"` 则直接拒绝（Hub 审核时可见）。`ai.complete` 可单独声明。
- **超时**：`timeoutSeconds` 上限 600，实际取它与卡片运行剩余预算的较小值；超时返回中文错误，
  不会把引擎线程占死。经验值：短摘要 30s、长文 120s。
- **模型选择**：两个参数都留空就用当前聊天模型；只给 `model` 会在已配置的供应商里按模型 ID 匹配，
  匹配不到会返回带可用模型列表的中文错误（卡片拿不到用户的密钥，只能用已配置的）。
- **多模态**：`imagePaths` 传本地文件路径（`mediaPicker.pickMedia` 的返回值、`fs` 读到的缓存文件都行）。
- **计费**：`ai.chat` / `ai.complete` 本身不按 token 收费，每次调用都会上报 Hub 统计；卡片自身的 `pricing` 决定一次卡片运行的价格，见 2.1。

### 4.13 schedule（脚本自建定时任务，L0）

```lua
-- 每 10 分钟跑一次；jobId 由卡片名派生，跨卡片不会撞车
local job = schedule.every(10, "refresh", '{"url":"https://api.example.com/feed"}')

-- 每天 08:00 / 21:30，只在周一到周五
schedule.at({ "08:00", "21:30" }, { 1, 2, 3, 4, 5 }, "daily")

for _, t in ipairs(schedule.list()) do
  print(t.jobId, t.kind, t.nextRunAt)
end

schedule.cancel(job)
```

| 方法（签名） | 返回 | 说明 |
|---|---|---|
| `every(intervalMinutes, jobId, payloadJson)` | string | 每 N 分钟触发（1–10080）；`jobId` 留空自动生成；返回完整 jobId。 |
| `at(times, days, jobId)` | string | `times` 严格 `HH:mm`；`days` 为 1=周一…7=周日，空 = 每天。 |
| `cancel(jobId)` | boolean | 取消本卡片任务；`jobId` 可传完整值或卡片内自定义值。 |
| `list()` | map[] | `{ jobId, kind, intervalMinutes, times, days, nextRunAt, createdAt }`。 |

- **payloadJson 必须是 JSON 对象**，触发时作为 `args` 注入：
  ```lua
  local url = args.url
  ```
- **与 `schedule` 事件的区别**：事件是卡片声明的固定计划，走宿主精确闹钟（准点）；
  这里给的是脚本临时排的班，走 WorkManager，**可能延迟**到下一个维护窗口（省电 / 休眠时尤其明显）。
  要准点就写 manifest 事件。
- 同名任务重复 `every` / `at` 会覆盖（幂等）；卡片卸载时自动取消。
- 不受「自动化触发器」总开关约束，但每次触发仍走卡片自身的审批与计费链路。

### 4.12 宿主侧接口速览

| 接口 | 方法 | 说明 |
|---|---|---|
| `download.enqueue` / `observeTasks` | 返回 `DownloadHandle` / `StateFlow` | 仅宿主 Kotlin 可用。 |
| `download.list` / `download.query` | 返回句柄对象 | 脚本拿不到内容，改用 `status`。 |
| `accessibility.addOverlay` / `removeOverlay` | 参数是 Android `View` | 宿主悬浮窗内部使用。 |

---

## 5. 自动化专题

### 5.1 权限与风险分级

宿主把设备能力分为三级（能力声明，不是运行时沙箱）：

| 级别 | bridge | 获取方式 |
|---|---|---|
| L0 | `tool` `net` `fs` `json` `crypto` `time` `host` `system` `ai` `mediaPicker` `ui` `web` `browser` `download` `store` `schedule` `imageToolbox` | 无需特殊授权；`tool`/`imageToolbox` 访问共享存储时需要「所有文件访问」，`net` 受 `network.allow` 白名单约束。`ai` 默认逐次审批（敏感），`browser` 每个方法默认逐次审批；`imageToolbox` 需要对应依赖包已下载。 |
| L1 | `shizuku` `accessibility` | 用户在权限面板/系统设置中开启；Shizuku 需服务在线并授权，无障碍需系统设置里勾选。 |
| L2 | `root` | 用户显式打开「Root 提权」且 `su` 探测成功（默认禁用）。 |

- 能力的实际可用性由 `BridgeFactory` 在启动时探测，缺失的桥不注入，依赖它的卡片对 AI 不可见且执行时返回 `BRIDGE_UNAVAILABLE`。
- `privilege: "elevated"` 是声明性标签：Hub 过滤会要求设备至少具备 Shizuku / root / 无障碍之一；它不改变运行权限，实际能做什么由 `requires.bridges` 决定。审核与用户预期以它为准，**不要用 `privilege: none` 声明需要 L1/L2 能力的卡片**。
- 始终注入、不需要写进 `requires.bridges` 的只有 `i18n`（应用语言 + manifest 文案字典），见 2.11。

### 5.2 审批、悬浮看板与放手模式

卡片在任何入口运行（AI / 用户 / 小组件 / flow / 定时 / 事件）都会经过统一的执行流程；卡片级人工审批只保留给 AI 工具调用：

1. 若已请求取消，直接返回 `CARD_CANCELLED`。
2. 发布看板状态「正在运行卡片：<name>」。
3. 仅当触发来源是 `AI` 时，通过 `AutomationBus.requestApproval("运行卡片：<name>", "触发来源：AI")` 请求授权。
   - 放手模式开启，或本次运行已授权过 → 直接放行（一次运行内不再重复询问）。
   - 未授予悬浮窗权限（`SYSTEM_ALERT_WINDOW`）→ **审批直接失败**，卡片不会执行（错误 `CARD_DENIED`）。无障碍服务在线时看板走 `TYPE_ACCESSIBILITY_OVERLAY` 也能显示，但授权判断仍要求悬浮窗权限；建议授予悬浮窗权限或开启放手模式。
   - 否则在悬浮看板上显示允许/拒绝按钮，**60 秒未响应按拒绝处理**（看板显示「N 秒后自动拒绝」）；同一时刻只允许一个审批请求。
   用户页面、聊天小组件、flow 子步骤、定时任务和事件触发均不显示卡片级审批；这些入口的 bridge 内部审批点也按本地触发直接放行，但 manifest 显式 `deny` 仍然生效。
4. 执行卡片（并发上限 2）。
5. 运行结束（成功或失败）调用 `finish()`，看板显示「任务完成」约 3 秒后退场；期间新的运行会取消退场。

悬浮看板（`AutomationOverlayService`）行为：

- 显示当前步骤、最多 3 条历史步骤（内部缓存 4 条，重复 label 去重）、进度文字（`ui.progress` 的 label）与「停止」按钮。
- 可拖动；运行期间保持屏幕常亮（WakeLock）；空闲/结束约 3 秒后自动隐藏；同时有一个常驻前台服务通知。
- 无悬浮窗权限且无障碍离线时看板静默跳过；只有 AI 入口的卡片级审批会因此失败，其他本地入口不受影响。
- 点「停止」调用 `AutomationBus.requestCancel()`，脚本通过 `ui.isCancelled()` 感知；看板按钮变为「正在停止」。取消不会强杀脚本，需要脚本配合轮询。
- 「放手模式」在权限面板开启，语义是：AI 调用的高权限/高风险卡片不再逐条确认，全部交给 AI 执行。开启后 AI 审批一律放行。

提示位置自动切换：KhatKit 在应用前台时把自动化步骤显示为应用内底部 Toast 卡片；应用退到后台或切换到其他应用后，才启动悬浮看板服务继续显示。两种提示共用同一条 `AutomationBus` 状态，不会重复显示。Toast 动画与 Khromia/ImageToolbox 风格一致：进入为 `fadeIn(300ms) + scaleIn(spring, bottom-center) + slideInVertically(spring, half-height)`，退出为 `fadeOut(250ms) + scaleOut(spring, bottom-center) + slideOutVertically(500ms, half-height)`。点击应用内或悬浮的提示卡片可提前隐藏当前提示，自动化任务本身不会因此被强制终止；需要停止任务时使用看板的「停止」按钮。

### 5.3 事件触发的开启与配置

- 总开关：「设置 → 自动化触发器」，关闭时所有卡片不自动运行。
- 逐卡开关：可单独启用/停用某张卡片的事件触发。
- 事件覆盖：用户可为卡片改写 `events`（覆盖 manifest 声明，空列表 = 显式关闭）与失败重试（`max_retries` 0–3、`retry_delay_seconds` 0–3600）。
- 执行日志：最近 200 条（时间、卡片、事件类型、负载摘要、成功/失败、消息）。
- 冷却（同一卡片同类型事件的最小间隔）：

| 事件 | 冷却 |
|---|---|
| `schedule` | 无（靠同分钟去重与间隔锚点） |
| `notification` | 3 秒 |
| `notification_click` | 3 秒 |
| `notification_reply` | 3 秒 |
| `app_launch` | 60 秒 |
| `app_exit` | 15 秒 |
| `app_install` | 3 秒 |
| `app_uninstall` | 3 秒 |
| `charging` | 5 秒 |
| `wifi` | 15 秒 |
| `network` | 15 秒 |
| `battery` | 60 秒 |
| `screen` | 5 秒 |
| `clipboard` | 2 秒（轮询周期） |
| `bluetooth` | 30 秒 |
| `location` | 60 秒（轮询周期） |
| `shortcut` / `tile` | 无（一次性点击，天然不连续触发） |

- 失败重试：脚本返回 `{error=...}` 或运行时错误都算失败；配置了重试的卡片会按延迟重新派发，重试耗尽后才发「卡片自动触发失败」通知（需要通知权限）。重试沿用同一 `args.event`。
- 事件运行同样受审批与并发闸门约束；事件触发的审批弹窗可能出现在用户不在前台时，请注意脚本里用 `ui.isCancelled()` 并在无人值守场景避免依赖 `ui.form`（300 秒超时会返回 nil）。

### 5.4 事件来源与服务依赖

| 事件 | 依赖 |
|---|---|
| `schedule` | 自动化触发器前台服务 + **精确闹钟**（有 `SCHEDULE_EXACT_ALARM` 时按分钟精确唤醒，`times` 模式走这条）；无闹钟权限或 `intervalMinutes` 模式退回每 60 秒 tick，受省电策略影响。 |
| `notification` / `notification_click` / `notification_reply` | 通知使用权（NotificationListenerService）；跳过本应用自己的通知避免自触发。 |
| `app_launch` / `app_exit` | 无障碍服务在线（每秒轮询前台包名，`app_exit` 带去抖确认）。 |
| `app_install` / `app_uninstall` | 无额外权限（`PACKAGE_ADDED` / `PACKAGE_REMOVED` 广播；应用升级不算）。 |
| `shortcut` / `tile` | 无额外权限：宿主为每条声明分别发布桌面快捷方式 / 快捷设置磁贴，点击即运行。 |
| `charging` / `battery` / `screen` | 无额外权限（电量、亮屏/解锁广播）。 |
| `wifi` / `network` | 无额外权限。 |
| `clipboard` | 无额外权限；Android 10+ 后台读剪贴板被系统限制时会静默跳过。 |
| `bluetooth` | API 31+ 需要 `BLUETOOTH_CONNECT`（未授权时静默禁用该事件源）。 |
| `location` | 定位权限（粗/精至少一个）；未授权时跳过。 |

触发器前台服务在总开关打开后常驻，开机/应用升级后由 `TriggerBootReceiver` 自动拉起。脚本失败只记录日志并（在重试耗尽后）发通知，不会打断宿主。

### 5.5 AI 设备工具（宿主专用 + a11y 卡片）

无障碍服务在线时的设备能力分两层：

**宿主内置** `khatkit__device_act`（仅 4 个宿主动作，其余动作调用会被拒绝并提示改用卡片）：

- `overlay_hide` / `overlay_show`：临时隐藏/恢复自动化悬浮看板（`overlay_hide` 的 `duration_ms` 默认 5000、范围 1000..30000，到时自动恢复；用户授权请求会强制重新显示看板）。
- `screen_state`：只读返回屏幕是否点亮/锁定，无需授权。
- `unlock`：root/Shizuku 下 `KEYCODE_WAKEUP` + 上滑解锁；安全锁屏无法绕过，返回中文说明，需用户授权。

**a11y 卡片**（经 `accessibility` 桥，卡片级授权；经卡片市场安装/Hub 分发）：

- `a11y_screen`：截屏 PNG（随结果附图，模型可直接观察）+ 本地 OCR + 节点清单（`include_ocr` / `include_nodes` / `include_image` 可关）。
- `a11y_act`：`click_text`、`click_id`、`tap`、`swipe`、`press`、`set_text`、`back`、`home`、`recents`、`notifications`、`open_app`、`wait_text`、`wake`、`ui_snapshot`。
- `a11y_visual_act`：视觉 bbox 双通道定位 + 动作 + 轨迹落盘。
- `a11y_trace_replay`：轨迹列表 / 审计 / 重放。

**流步骤例外**：`flow.md` 里的 `device_screen` / `device_act` 步骤仍走宿主完整函数（全动作可用），与流的既有行为保持兼容。

自愈与屏幕处理（宿主 `deviceAct`，供流步骤使用；`a11y_act` 卡片内含同等重试逻辑）：

- **自动重试**：`click_text` / `click_id` / `set_text` 首次找不到目标会等待约 400ms 重试，最多 2 次（共 3 次尝试）；`wait_text` 保持自身超时语义，等待预算按 3 次尝试均分。仍失败时从当前窗口（`dumpWindow`）返回按文本相似度排序的 top 5 候选节点（含类名 / bounds / 中心坐标 / click、edit 标记），模型可据此改用 `click_id` 或 `tap` 坐标。
- **熄屏唤醒**：`tap` / `swipe` / `press` / `click_text` / `click_id` / `set_text` 执行前检查 `PowerManager.isInteractive`，屏幕熄灭时调用工具 bridge `wakeScreen()` 并重试一次，仍失败返回中文错误。
- **`wake`**：点亮屏幕并返回最新屏幕状态（`interactive` / `locked`）。
- **`screen_state`**：返回 `{"interactive":..,"locked":..,"secure":..,"text":"中文描述"}`。
- **`unlock`**：锁定时优先用 root shell、其次 Shizuku shell 执行 `input keyevent KEYCODE_WAKEUP` + `input swipe 540 1800 540 600` 解除普通锁屏；安全锁屏（PIN / 密码 / 图案，`KeyguardManager.isDeviceSecure`）无法用 input 绕过，会明确提示需手动解锁或在系统设置中关闭锁屏密码；无 root / Shizuku 时返回开启指引。归类为 `ui_action` 授权类别。

---

## 6. 安全与合规

### 6.1 能力声明与审核

- 卡片是审核制：manifest 声明什么能力，脚本就只能调用注入的那些 bridge；没声明就注入不了，调用会报错。
- `card-validator` 做确定性静态检查（字段、词表、bridge 调用、域名）；越权意图、破坏性副作用、与声明不符的高风险行为仍靠人工审核。
- 人工审核关注：是否越权、是否有破坏性副作用、是否与 `privilege` / `compliance` 描述相符。
- `privilege: "elevated"` 的卡片应显式写清 `compliance.note`。

### 6.2 网络白名单

- 所有网络访问（`net.get` / `net.post` / `net.multipart`）的域名必须写入 `network.allow`；CI 扫描脚本正文，子域规则见 2.4。
- 运行时宿主不逐请求拦截，白名单是发布约定，请勿从参数拼接任意域名去请求未声明的主机。
- 敏感数据（API Key、Token）不要写进脚本或日志：用 `store.secretSet` / `store.secretGet`（Keystore 加密）或跨卡片共享区（明文但应用私有，参考内置极客猫卡片的 `store.sharedRead("zenneko_key")` 模式）。
- 代码中禁止硬编码私钥/令牌；内置卡片默认 Key 只是计次演示，应让用户替换。

### 6.3 敏感操作

- `shizuku.shell` / `root.shell` 是通用命令入口：不要把用户输入直接拼进命令，优先使用动作级 API（`setAppEnabled` / `settingsPut` / `pm`）。
- `engine: command` 的占位符由宿主白名单转义，无法注入空格/管道；卡片模板本身仍应写成固定动作。
- 危险操作（删除、禁用应用、覆盖文件）应先 `ui.confirm(..., danger = true)`，并在 `compliance.note` 说明后果。
- 隐私相关（读取屏幕、剪贴板、通知、位置）卡片应使用 `device` / `system` 域并给出风险说明；无障碍/截屏类必须 `privilege: "elevated"`。

### 6.4 静态校验器（card-validator）

纯 JVM 模块，卡片仓库 CI 直接复用：

```bash
# 目录结构：cards/<card-dir>/card.json + 入口脚本
./gradlew :card-validator:run --args="/path/to/cards"
```

输出格式：

```
[WARN ] <card>: VERSION_NOT_SEMVER ...
[ERROR] <card>: NETWORK_UNDECLARED ...
[OK    ] <card> (lua, file/convert)

checked N card(s), M error(s)
```

只要有一个 ERROR 退出码为 1（cards 目录不存在退出码 2）。校验项：

| 检查 | 错误码 |
|---|---|
| name 格式 | `NAME_INVALID` |
| version 非 SemVer | `VERSION_NOT_SEMVER`（WARNING） |
| engine / privilege 取值 | `ENGINE_UNKNOWN` / `PRIVILEGE_UNKNOWN` |
| triggers 为空/未知/重复 | `TRIGGER_EMPTY` / `TRIGGER_UNKNOWN` / `TRIGGER_DUPLICATE` |
| events 类型与参数自洽 | `EVENT_*`（见 2.9） |
| bridge 白名单 | `BRIDGE_UNKNOWN` |
| engine 与 entry/command 一致性 | `ENTRY_MISSING` / `COMMAND_MISSING` |
| tags 必填与词表 | `TAGS_MISSING` / `TAG_DOMAIN_INVALID` / `TAG_ACTION_INVALID` / `TAG_SCENE_INVALID` |
| game 域缺 compliance | `GAME_COMPLIANCE_MISSING` |
| UI 组件/source 白名单 | `UI_WIDGET_UNKNOWN` / `UI_SOURCE_INVALID` |
| 脚本调用了未声明的 bridge | `BRIDGE_UNDECLARED` |
| 脚本访问了白名单外的域名 | `NETWORK_UNDECLARED` |

校验器会把 `entry.lua` / `entry.js` 的正文一起扫描；脚本里出现 `tool.`、`ui.` 等字面调用和 `https?://host` 都会被检查。

---

## 7. 调试与常见问题

**Q：卡片对 AI 不可见 / 调用返回 `BRIDGE_UNAVAILABLE`。**
检查 `requires.bridges` 与设备能力：Shizuku 是否在线授权、无障碍是否开启、root 是否显式启用、共享存储是否授予「所有文件访问」。能力不符时卡片会被 Hub 硬过滤，AI 也看不到。错误文案会列出缺失能力。

**Q：AI 看不到刚安装的卡片。**
AI 工具列表有 5 分钟索引缓存和最多 20 张候选卡片限制；重新进入聊天/重启生成会刷新。未声明 `triggers: ["ai"]` 的卡片不会暴露。

**Q：表单没弹出来。**
`ui.form` 由脚本主动调用；AI 已填参时应跳过表单。事件触发在后台运行时表单会等待用户回到应用（300 秒超时返回 nil），无人值守场景请勿依赖 UI。另外**表单等待计入超时预算**：设置了 `host.setTimeout(ms)` 的话，用户在表单上停留过久，提交后下一次 bridge 调用就会拿到「卡片运行超时」。`file_picker` / `dir_picker` 的「浏览」按钮同样是阻塞 UI：后台运行时用户看不到选择器，此时请给 `id` 一个 `default`，或改用 `mediaPicker.pickMedia` 之外的路径约定。

**Q：`tool.readText` 返回了 table 而不是字符串。**
说明调用失败，返回的是 `{__error = "..."}`。先 `type(res) == "table" and res.__error` 检查。共享存储路径需要「所有文件访问」。

**Q：OCR 不工作 / 很慢。**
`tool.ocrText` / `ocrBoxes` 用随 APK 打包的 ML Kit 中文模型（支持中文+拉丁），无需联网；大图会慢，建议先 `compressImage` 或裁剪。失败返回 JSON 字符串（不是对象），用字符串包含 `"error"` 判断。首次识别可能需要初始化时间。

**Q：截屏 / 找图 / 找色失败。**
`captureScreen`、`findImage`、`tapImage`、`findColor` 都依赖无障碍 `takeScreenshot`，需要 Android 11（API 30）及以上；低版本返回中文错误文本或 `{"error":...}`。`captureScreen` 落盘到共享存储还需要「所有文件访问」；`findImage` 只在内存中匹配，不需要存储权限。锁屏/息屏时截图可能失败，可先 `tool.wakeScreen()` 或 Shizuku/root 执行 `input keyevent KEYCODE_WAKEUP`。

**Q：模板匹配明明在屏幕上却找不到。**
默认阈值 0.9，可显式降到 0.8 左右试；模板裁剪要包含按钮/图标本体并留少量边距，避免跨尺度失真；确认截屏成功（`findImage` 返回 `{"error":...}` 表示截图/解码失败）。返回的 x/y 是屏幕像素，若卡片在别的分辨率上开发，请用当前截图重新裁剪模板。

**Q：Shizuku 方法返回 `[error]`。**
确认 Shizuku 服务在运行且已授权；某些 Shizuku 版本没有私有 `newProcess`，会返回「当前 Shizuku 版本不支持 newProcess」。`shell` 超时 30 秒，输出格式是 `[exit N]` + stdout/stderr。

**Q：root 卡片不工作。**
root 默认禁用，需要在权限面板打开且 `su` 探测成功；`requires.bridges` 里要写 `root`。root 命令超时 30 秒。

**Q：锁屏 / 息屏下自动化失败。**
点击、截屏、手势在锁屏下大多不可用；脚本里可先 `tool.wakeScreen()`，再用 `accessibility.waitForPackage` 等确认前台，或通过 Shizuku/root 解锁（`input keyevent`）。Android 的 `takeScreenshot` 在锁屏或安全窗口上可能被系统拒绝。

**Q：事件触发不生效。**
依次检查：总开关是否打开；卡片是否被单独停用；manifest/覆盖里是否有对应事件；权限（通知使用权、无障碍、定位、蓝牙）；冷却是否正在生效；日志里是否有失败记录。后台省电策略可能杀掉服务，建议关闭对 KhatKit 的电池优化（权限清单有入口）。

**Q：`download.status` 一直 `queued` / `running`。**
下载有全局并发上限（设置里 1–5，默认 3），排队属正常；`waitSeconds` 只是单次最长等待。完成后 `file` 才会非空。同名同 URL 已完成任务会复用。

**Q：`store` 写入报配额超限。**
`file` + `db` 合计不能超过 manifest 的 `store.quota_mb`（最小 1MB）。清理旧数据或调大配额（这是给用户的信任边界，不要滥用）。

**Q：脚本调用了方法但结果怪怪的（比如 `download.list`、`accessibility.addOverlay`）。**
这些返回宿主对象（句柄/View），跨引擎会退化成字符串。请使用文档标注为「脚本可用」的方法。

**Q：JS 里 `console.log` / `setTimeout` / `fetch` 报错。**
QuickJS 环境没有这些宿主 API，也没有事件循环；请写同步脚本，用返回值/`ui.show` 输出结果。

**Q：可选参数没传会怎样？**
Kotlin 默认参数不会通过反射生效：对象参数变 `null`，数字变 `0`，布尔变 `false`。所有可选参数请显式传值（`headers` 传 `{}`、`saveBinary` 传 `true`、`tolerance` 传 16 等）。

**Q：写中文文件乱码？**
`readText` / `writeText` 使用 UTF-8；确保路径与内容都是 UTF-8 字符串。Lua `string.len` 是字节数，长度按字节估算。

---

## 8. 完整示例卡片

以下示例均可直接放入 `khatkit/src/main/assets/cards/<name>/` 或本地缓存目录运行。

### 8.1 无障碍自动化：按文字点击并带重试

`a11y-click-text-retry/card.json`：

```json
{
  "name": "a11y_click_text_retry",
  "version": "1.0.0",
  "description": "等待指定文字出现并点击，支持重试与停止（无障碍）",
  "author": "you",
  "license": "MIT",
  "engine": "lua",
  "entry": { "lua": "main.lua" },
  "privilege": "elevated",
  "requires": { "bridges": ["accessibility", "ui"], "libs": [], "bins": [], "env": [] },
  "network": { "allow": [] },
  "parameters": {
    "type": "object",
    "properties": {
      "text": { "type": "string", "description": "要点击的控件文字" },
      "timeout_s": { "type": "integer", "description": "等待秒数，默认 10" },
      "exact": { "type": "boolean", "description": "是否精确匹配" }
    },
    "required": ["text"]
  },
  "ui": {
    "text": { "source": "ui", "widget": "input" },
    "timeout_s": { "source": "ui", "widget": "number" },
    "exact": { "source": "ui", "widget": "switch" }
  },
  "tags": { "domain": "device", "action": "control", "scene": "daily" },
  "compliance": { "risk": "medium", "note": "需要无障碍服务；请确认点击目标" }
}
```

`main.lua`：

```lua
local text = args.text
local timeoutS = tonumber(args.timeout_s) or 10
local exact = args.exact == true

if not text or text == "" then
  local Column, TextField, NumberField, Switch = ui.Column, ui.TextField, ui.NumberField, ui.Switch
  local v = ui.form("无障碍点击", Column {
    TextField { id = "text", label = "要点击的文字", required = true },
    NumberField { id = "timeout_s", label = "等待秒数", value = 10 },
    Switch { id = "exact", label = "精确匹配", value = false }
  })
  if not v then return { cancelled = true } end
  text = v.text
  timeoutS = tonumber(v.timeout_s) or 10
  exact = v.exact == true
end
if not text or text == "" then return { error = "缺少文字" } end

ui.automationStatus("等待「" .. text .. "」出现", timeoutS .. "s")

local deadline = os.time() + timeoutS
local node = nil
while os.time() <= deadline do
  if ui.isCancelled() then return { cancelled = true } end
  node = accessibility.waitForNode({ text = text, exact = exact }, 1000)
  if node then break end
  tool.sleep(1)
end

if not node then
  local pkg = accessibility.currentPackage()
  return { clicked = false, text = text, package = pkg, reason = "等待超时" }
end

ui.automationStatus("点击「" .. text .. "」")
local ok = accessibility.click({ text = text, exact = exact })
if not ok and node.centerX and node.centerY then
  ok = accessibility.tap(node.centerX, node.centerY)
end

return { clicked = ok == true, text = text, package = accessibility.currentPackage() }
```

要点：`elevated` + `accessibility` bridge；每次循环检查 `ui.isCancelled()`；优先节点点击，失败后坐标兜底；返回值保持精简。

### 8.2 定时 + 文件：每日检修记录归档

`daily_archive/card.json`：

```json
{
  "name": "daily_archive",
  "version": "1.0.0",
  "description": "每天 21:30 把当天追加的待办归档到月度文件",
  "author": "you",
  "license": "MIT",
  "engine": "lua",
  "entry": { "lua": "main.lua" },
  "privilege": "none",
  "requires": { "bridges": ["tool", "store"], "libs": [], "bins": [], "env": [] },
  "network": { "allow": [] },
  "parameters": { "type": "object", "properties": {} },
  "triggers": ["user"],
  "events": [
    { "type": "schedule", "times": ["21:30"], "days": [1, 2, 3, 4, 5] }
  ],
  "tags": { "domain": "file", "action": "batch", "scene": "work" },
  "store": { "quota_mb": 5, "secret": false }
}
```

`main.lua`：

```lua
-- 事件触发时 args.event.time 为 "21:30"；手动运行时时无 event
local event = args.event or {}
local now = event.time or "手动"
local day = os.date("%Y-%m-%d")
local month = os.date("%Y-%m")

local inbox = "/sdcard/Download/KhatKit/inbox-" .. day .. ".txt"
local archive = "/sdcard/Download/KhatKit/archive-" .. month .. ".txt"

ui.automationStatus("归档 " .. day)

local content = tool.readText(inbox)
if type(content) == "table" and content.__error then
  return { skipped = true, reason = "今日无待办", file = inbox }
end
if not content or content == "" then
  return { skipped = true, reason = "今日无待办" }
end

local old = tool.readText(archive)
if type(old) == "table" and old.__error then old = "" end

local entry = "== " .. day .. " (" .. now .. ") ==\n" .. content .. "\n"
tool.writeText(archive, (old or "") .. entry)
tool.writeText(inbox, "")

local count = tonumber(store.kvGet("archived_days", "0")) or 0
store.kvSet("archived_days", tostring(count + 1))
store.kvSet("last_archive", archive)

return { archived = true, file = archive, bytes = #entry, total_days = count + 1 }
```

要点：事件卡片不依赖 UI；`args.event` 缺省时兼容手动运行；`tool.readText` 失败用 `__error` 判断；归档后可清空 inbox。

### 8.3 找图点击 + 网络：下载模板、执行点击、记录结果

`find-and-tap/card.json`：

```json
{
  "name": "find_and_tap",
  "version": "1.0.0",
  "description": "从网络下载模板图，在屏幕上找到并点击，支持取消",
  "author": "you",
  "license": "MIT",
  "engine": "js",
  "entry": { "js": "main.js" },
  "privilege": "elevated",
  "requires": { "bridges": ["tool", "accessibility", "ui", "store"], "libs": [], "bins": [], "env": [] },
  "network": { "allow": ["raw.githubusercontent.com"] },
  "parameters": {
    "type": "object",
    "properties": {
      "template_url": { "type": "string", "description": "模板图 URL（PNG）" },
      "threshold": { "type": "number", "description": "匹配阈值 0~1，默认 0.88" },
      "timeout_s": { "type": "integer", "description": "等待秒数，默认 30" }
    },
    "required": ["template_url"]
  },
  "ui": {
    "template_url": { "source": "ui", "widget": "input" },
    "threshold": { "source": "ui", "widget": "number" }
  },
  "tags": { "domain": "device", "action": "control", "scene": "daily" },
  "compliance": { "risk": "medium", "note": "模板图访问网络，点击行为由用户自行确认" },
  "store": { "quota_mb": 5, "secret": false }
}
```

`main.js`：

```js
const url = args.template_url;
if (!url) return { error: "缺少 template_url" };

const threshold = Number(args.threshold) || 0.88;
const timeoutS = Number(args.timeout_s) || 30;
const fileName = "tpl-" + (url.split("/").pop() || "tpl.png");
const local = "/sdcard/Download/KhatKit/" + fileName;

tool.mkdir("/sdcard/Download/KhatKit");

// 1) 用 findImage 探测本地模板是否可用；不可用时用 download bridge 取回
let probe = accessibility.findImage(local, threshold);
if (probe.indexOf('"error"') !== -1) {
  ui.automationStatus("下载模板…");
  const id = download.start({ url: url, name: fileName });
  let st = download.status(id, 5);
  while (st.state === "queued" || st.state === "running") {
    if (ui.isCancelled()) { download.cancel(id); return { cancelled: true }; }
    st = download.status(id, 5);
  }
  if (st.state !== "done") return { error: st.error || ("模板下载失败：" + st.state) };
  tool.copyPath(st.file, local); // 从应用内部下载目录复制到共享目录，供 findImage 读取
  probe = accessibility.findImage(local, threshold);
  if (probe.indexOf('"error"') !== -1) return { error: "模板不可用：" + probe };
}

// 2) 找图并点击（每 300ms 轮询由 tapImage 内部完成）
ui.automationStatus("查找模板并点击", timeoutS + "s");
const ok = accessibility.tapImage(local, threshold, timeoutS * 1000);
if (!ok) {
  if (ui.isCancelled()) return { cancelled: true };
  return { clicked: false, template: local };
}

// 3) 记录一次成功（store 隔离存储）
const n = Number(store.kvGet("tap_count", "0")) + 1;
store.kvSet("tap_count", String(n));

return {
  clicked: true,
  template: local,
  threshold: threshold,
  total: n,
  package: accessibility.currentPackage()
};
```

要点：`network.allow` 只放了模板图 CDN 域名；用 `download` bridge 处理二进制文件，避免把图片当文本读；`tapImage` 自带轮询与取消窗口内的失败返回；`store` 记录累计次数。若模板已在本地，可去掉下载段并跳过 `download` 声明。

---

## 9. 附录

### 9.1 事件字段速查（args.event）

| 事件 | 键 |
|---|---|
| schedule | `type`, `time` |
| notification | `type`, `package`, `title`, `text` |
| app_launch | `type`, `package` |
| charging | `type`, `state`（connected/disconnected） |
| wifi | `type`, `ssid`, `state` |
| network | `type`, `state`（online/offline） |
| battery | `type`, `state`（charging/discharging）, `level` |
| screen | `type`, `state`（on/off/locked/unlocked） |
| clipboard | `type`, `text` |
| bluetooth | `type`, `state`, `device` |
| location | `type`, `state`（enter/exit）, `lat`, `lon` |
| notification_click | `type`, `package`, `title`, `text` |
| notification_reply | `type`, `package`, `title`, `text`（回复原文为启发式还原） |
| app_exit | `type`, `package` |
| app_install | `type`, `package` |
| app_uninstall | `type`, `package` |
| shortcut | `type`, `name` |
| tile | `type`, `name` |

空值字段不会出现在 `args.event` 里（例如通知没有标题时没有 `title` 键），脚本访问前先判空。

### 9.2 能力 / 权限对照

| 能力 | 权限或设置 | 相关 API 示例 |
|---|---|---|
| 共享存储读写 | 所有文件访问 | `tool.readText`、`captureScreen`、`ocrText` |
| 卡片私有存储 | 无（`store.quota_mb` 限额） | `store.kvGet/kvSet`、`store.sql` |
| 网络 | `network.allow` 白名单（运行时逐请求校验） | `net.get/net.post/net.multipart` |
| 剪贴板 | 应用前台时可用 | `tool.setClipboard/getClipboard`、`accessibility.paste` |
| 点亮屏幕 | `WAKE_LOCK`（部分 ROM 拦截） | `tool.wakeScreen` |
| 无障碍 | 系统设置开启服务 | `accessibility.*` |
| Shizuku | 服务在线 + 授权 | `shizuku.*` |
| root | 显式开启 + `su` 可用 | `root.shell` |
| 通知监听 | 通知使用权 | `notification` 事件 |
| 定位 | 位置权限 | `location` 事件 |
| 蓝牙 | `BLUETOOTH_CONNECT`（API 31+） | `bluetooth` 事件 |
| 悬浮看板审批 | 悬浮窗权限（或放手模式） | `ui.automationStatus` / 审批流程 |

### 9.3 返回 / 错误约定速查

| 场景 | 脚本侧表现 |
|---|---|
| 正常返回 | `return { ok = true, ... }` |
| 业务失败 | `return { error = "原因" }` |
| 用户取消 | `return { cancelled = true }` |
| 桥调用失败 | 收到 `{__error = "..."}`（table/object），需自行检查 |
| 脚本抛错/语法错误 | 引擎层 `Err("RUST_RUNTIME", ...)`，AI 看到 `{"error":"..."}` |
| 设备缺能力 | `Err("BRIDGE_UNAVAILABLE", ...)` |
| 用户拒绝审批 | `Err("CARD_DENIED", ...)` |
| 用户点停止 | 下一次 `ui.isCancelled()` 返回 true；新运行被拒为 `CARD_CANCELLED` |
| 小组件入口用弹层 / 选择器 | 抛 `WIDGET_MODAL_UNSUPPORTED` / `WIDGET_PICKER_UNSUPPORTED`（见 2.12） |
| 小组件没 `ui.show` / 节点超 64 / 超 30 秒 | `WIDGET_EMPTY` / `WIDGET_TOO_LARGE` / `WIDGET_TIMEOUT` |
