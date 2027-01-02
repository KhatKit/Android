# KhatKit 任务清单

更新：2027-01-02 新增 Android Agent 修复任务，原有条目保留 2026-11-23 的记录。按可独立验收的交付拆行；不把源码里的近似能力算成整个需求交付。

状态：**已完成**＝对应范围已合入或已有实现；**部分完成**＝有入口或子能力，还没满足完整需求；**待做**＝未确认有对应交付；**暂缓**＝已明确跳过。验收范围单独记在说明列。

按编号逐行计数。独立卡包已推送不等于正式市场已上架。

原有任务优先级（2026-11-23）：暂停所有工具卡片和插件开发，先做应用本身的功能和 UI 修复。下表保留各项真实交付状态，暂停开发不等于撤销已有实现。「角色管理 → 新建角色」是应用内表单，不是聊天顶栏的角色选择器或工具卡片。

| 范围 | 已完成 | 部分完成 | 待做 | 暂缓 | 合计 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 聊天、账号与代理 F01–F25 | 8 | 7 | 10 | 0 | 25 |
| 卡片与工具 C01–C40 | 4 | 5 | 30 | 1 | 40 |
| 插件 P01–P02 | 0 | 0 | 2 | 0 | 2 |
| 补充需求与报修 U01–U21 | 15 | 4 | 1 | 1 | 21 |
| Android Agent 能力修复 AG01–AG16 | 10 | 6 | 0 | 0 | 16 |
| **总计** | **37** | **22** | **43** | **2** | **104** |

## Android Agent 能力修复

见[修复方案与验收矩阵](android-agent-capability-upgrade.md)。AG 行只跟踪新增修复，按 M1–M8 实施。验收列列出主要用例，落地后分别附实现提交、自动检查结果与设备证据。

| 编号 | 阶段 | 任务 | 状态 | 自动检查 | 真机 | 验收 |
| --- | --- | --- | --- | --- | --- | --- |
| AG01 | M2 | `82ab9a32f` [单聊动态环境摘要与无工具模型降级](android-agent-capability-upgrade.md#当前实现与手测)，按候选模型过滤工具和工作区提示，切换后按实际响应模型处理输出 | 已完成 | AgentProviderRequestTest 1/1，AgentFailoverTest 2/2，ProviderFailoverTest 6/6；离线请求序列化及双向切换 | 未验 | T03、T16、T23 |
| AG02 | M1 | `5789539f6` 只读状态、服务授权与连接、剪贴板条件、目录权限和扩展统计；按字段查询、单项失败隔离、[按调用者过滤卡片后端](android-agent-capability-upgrade.md#ag02ag03-状态对照手测)及[运行环境对照](android-agent-capability-upgrade.md#ag02-运行环境手测) | 已完成 | AgentDeviceToolsTest 16/16、AgentCapabilityReportTest 5/5、RunDeadlineTest 9/9、AssistantDeviceStatusTest 4/4 | 未验 | T01、T03、T04 |
| AG03 | M1 | `5789539f6` Root 确认复查、后台过期和动态 Bridge、撤权后刷新目录；过期保留历史结论但不放行。同批及跨轮复查去重，运行时查询和 Root 复查中途变更授权丢弃旧结果。[助手开关与手机状态对照](android-agent-capability-upgrade.md#ag02ag03-状态对照手测)。前台外部撤权不能保证即时感知 | 部分完成 | RootChecksTest 5/5、AgentTaskManagerTest 22/22、AssistantDeviceStatusTest 4/4、AgentDeviceToolsTest 16/16 | 未验 | T01、T02、T14、T23 |
| AG04 | M2 | `3bfebfc34` [中文检索、参数类型、重绑定和单聊配置入口](android-agent-capability-upgrade.md#ag04-配置提示与手测)、按语言授权下发脚本参数、区分安装/授权/服务状态 | 已完成 | AgentToolRegistryTest 9/9、AgentDeviceToolsTest 9/9 | 未验 | T05、T10、T17 |
| AG05 | M3 | `a503ae5fa` 审批绑定、[本机来源与迁移](android-agent-capability-upgrade.md#ag05-本机来源与迁移手测)及 `89a82517b` [单应用启动例外](android-agent-capability-upgrade.md#ag05-长期例外手测)；`f8766ac09` 同 ID 恢复和目录授权隔离；[卡片内部单次审批](android-agent-capability-upgrade.md#ag05-卡片内部单次审批手测)及恢复时复核卡片、流程和后端，跨入口迁移真机矩阵待验 | 部分完成 | AgentDeviceToolsTest 15/15、ApprovalButtonsTest 8/8、AgentApprovalsTest 2/2、AgentLocalOwnerTest 5/5 | 未验 | T14、T15、T18、T19、T24 |
| AG06 | M3 | `82ab9a32f` 按动作拆分设备工具依赖 | 已完成 | AgentDeviceToolsTest | 未验 | T07、T14 |
| AG07 | M3 | `43648c22f` [项目自主执行](android-agent-capability-upgrade.md#项目自主执行与手测)、[单聊配置工作区并继续任务](android-agent-capability-upgrade.md#从单聊配置工作区并继续任务)；一键创建绑定、校验 Ubuntu 镜像、暂存区环境配置、Shell 探针、取消及中断后复查，排队后复核授权版本 | 已完成 | ProjectAutonomyTest 4/4、ProjectSetupRecoveryTest 4/4、LinuxSetupTest 3/3、RootfsInstallerTest 5/5 | 未验 | T04、T10 |
| AG08 | M4 | `82ab9a32f` 设备动作与卡片授权复核；[应用目标与安装身份复核](android-agent-capability-upgrade.md#ag08-应用目标复核手测)，`cf48a56b2` 卡片及后端绑定，设备查询和即时脚本撤权后丢弃结果。JS、Lua 和新编译 WASM 支持独立授权的[单次导航](android-agent-capability-upgrade.md#ag08-脚本导航手测)及只读信息 | 部分完成 | AgentDeviceToolsTest、MoonBitToolsTest 3/3、ScriptNavigationTest 4/4、RustEngineTest 7/7 | 未验 | T08、T14、T15、T19 |
| AG09 | M5 | `ae2573023` 即时 JS 与纯计算兼容、结果分页 | 已完成 | RustEngineTest、NativeRuntimeSafetyTest、AgentToolRegistryTest | 未验 | T05、T20、T22 |
| AG10 | M5 | `ae2573023` 即时 Lua、安装缓存校验、运行状态与结果分页 | 已完成 | LuaRuntimePackageTest、LuaPluginNativeIntegrationTest、NativeRuntimeSafetyTest | 未验 | T06、T20、T22 |
| AG11 | M4 | `e0f7490f8` [绝对路径只读](android-agent-capability-upgrade.md#ag11-只读实现与手测)、`6833efed5` [授权目录](android-agent-capability-upgrade.md#ag11-授权目录与手测)搜索、写入、移动/复制、回收、版本复核及 `318371dc4` 批量预览；已选手机目录的中文检索、缺授权引导及双版本校验恢复 | 已完成 | DeviceFileToolsTest 5/5、FolderFileToolsTest 15/15 | 未验 | T09、T14 |
| AG12 | M4 | `82ab9a32f` 电量等设备信息、可见应用查找/检查/启动、导航动作 | 已完成 | 编译；系统 API 待验 | 未验 | T07、T08 |
| AG13 | M6 | [离线双包安装、验证后启用、停用及卸载](android-agent-capability-upgrade.md#ag13-实施与验证)；工作区 shell 与终端共用选择状态，中断后可确认清理未完成的安装，保留原工具链；自动下载安装仍待目标设备验收 | 部分完成 | MoonBitToolsTest 3/3、MoonBitSetupTest 3/3、WorkspaceShellLaunchTest 6/6，桌面 JNI | 未验 | T11、T20、T21 |
| AG14 | M7 | `544d2b629` [单助手私有工具保存、复用、回退和卸载](android-agent-capability-upgrade.md#ag14-私有工具与手测)；新增设置页单项停用/恢复及旧版本审批失效；复核宿主试运行来源，仅保存不继承设备权限的纯计算工具 | 已完成 | GeneratedCardRepositoryTest 5/5、MoonBitToolsTest 2/2、AgentTaskManagerTest 17/17 | 未验 | T12、T13、T21 |
| AG15 | M8 | `3bfebfc34` 新工具结构化错误、[任务配置入口](android-agent-capability-upgrade.md#ag15-任务配置入口手测)、拒绝停批及后续跨轮重试限制；`3c4732e04` Root 去重，卡片断连停止换卡并刷新目录；`3390cb3cc` [混合审批恢复](android-agent-capability-upgrade.md#ag15-混合审批恢复手测)，嵌套拒绝、撤权及超时保留首次中止码，父脚本忽略错误也停止后续调用；文件批次中断后防止重放；待真机复核 | 部分完成 | CardCallHostTest 10/10、AgentToolRegistryTest 11/11、AgentTaskManagerTest 23/23、ChatTaskVisibilityTest 3/3、AgentApprovalsTest 3/3、CodingApprovalTest 18/18 | 未验 | T02、T15、T16、T22 |
| AG16 | M8 | `e2f35eb47` 分支调用索引、审批与验证证据；已关联流和子卡片运行记录，[任务面板区分本次断言、Root 检查与未验证结果](android-agent-capability-upgrade.md#ag15ag16-实施与验证)，Room 重开复核未开始及失败状态，待矩阵验收 | 部分完成 | AgentTaskManagerTest 22/22、CardCallHostTest 10/10、CodingApprovalTest 18/18 | 未验 | T01–T24 |

2027-01-02 Root 历史结论（`7ebab06de`）、已选目录（`4e9d5ff6d`）和嵌套调用中止修复后，Linux JVM，使用本机 MoonBit、工具台 WASM 与 Rust JS/Lua 动态库，`:app:compileDebugKotlin` 及五模块测试退出码 0。当前工作区 app 1794 项跳过 4、khatkit 338 项跳过 5，workspace 51、ai 264、card-validator 94 无跳过，共 2541 项，2532 通过，零失败。未加载 Lua 的独立进程此前补跑 `OptionalLuaExecutionTest` 3/3，覆盖其中两个跳过项。另七项未执行：浏览器样例 3、内置卡片样例 1、daily_note WASM 夹具 2、需显式授权的在线模型对比 1。此前以五项[发布开关](android-agent-capability-upgrade.md#发布回退)全关编译通过，并核对全关和默认配置生成值。该结果不代替手机 T01–T24。

2027-01-02 一键配置 Linux 后，五模块 JVM 回归及追加 `:workspace:testDebugUnitTest` 退出码 0。app 1797、workspace 52、其余模块数量不变，合计 2545 项、2536 通过、9 跳过、零失败。临时 HTTP 服务验证下载、摘要不符、成功解压和禁止覆盖；Room 与模拟 Shell 验证中断恢复，未在手机上安装 Ubuntu。

2027-01-02 MoonBit 管理接入后，`KHATKIT_MOON_PACKAGES` 指向含 `core.tar.gz` 和 `x86.tar.gz` 的本地包目录，`KHATKIT_UBUNTU_AMD64` 指向 Ubuntu Base 24.04.3 原包，沿用上述原生库环境。五模块 JVM 共 2549 项，2540 通过，9 跳过，零失败。`RootfsInstallerTest` 4/4 含真实镜像解压，`MoonBitSetupTest` 2/2 含真实离线安装、双构建、WASM 中文计数、停用和卸载。这不是 Android PRoot 验收。

2027-01-02 脚本受控导航、文件恢复和批次中断保护接入后，沿用上述环境，编译及五模块 JVM 退出码 0。app 1808、khatkit 339、workspace 54、ai 264、card-validator 94，共 2559 项，2550 通过、9 跳过、零失败。设备导航使用模拟分发器，文件操作使用模拟文档提供器。

2027-01-02 增加项目命令排队撤权测试及 `WasmNavigationIntegrationTest` 后，沿用上述环境，编译及五模块 JVM 退出码 0。app 1810、其余模块不变，共 2561 项，2552 通过、9 跳过、零失败。桌面 MoonBit 实际构建并通过 JNI 运行，`wasm_validate` 与 `wasm_run` 覆盖输出不符、缺少审批、正常分发及拒绝复用；最终无障碍动作仅由记录器接收，手机待验。

2027-01-02 MoonBit 中断清理（`5007b8a5f`）与 Linux 环境配置失败重试：编译及五模块 JVM 退出码 0。app 1811、workspace 55、khatkit 339、ai 264、card-validator 94，共 2563 项，2554 通过、9 跳过、零失败。重开安装快照验证禁止启用半成品、清理不跟随链接；本地 HTTP 测试验证 DNS 配置失败不发布系统，修复后同一工作区可重新安装。Android 进程回收和真机 PRoot 仍待验。

## 聊天、账号与代理

| 编号 | 任务 | 状态 | 已有 / 还差什么 |
| --- | --- | --- | --- |
| F01 | 复制整段对话、从某条消息分叉 | 已完成 | 逐消息分叉原有；整段复制 `cdc0bdfa6`，Debug / R8 Release 真机通过。 |
| F02 | 上下文使用进度 | 已完成 | `cdc0bdfa6`，显示最近请求用量；有定向单测，未用真实模型回复验收。 |
| F03 | 低余额告警 | 已完成 | OpenAI 兼容提供商可设置阈值，余额低于阈值时按提供商提醒并抑制重复提示；Debug / R8 Release 在隔离包真机通过边界值、HTTP 错误、非数字、恢复后再告警及阈值编辑。查询只在页面展示或手动刷新时发生，非后台监控。 |
| F04 | DeepSeek 登录 | 待做 | `c8b71b228` 是导出 ZIP 导入，不是登录。 |
| F05 | 查看账号订阅额度 | 待做 | 与已移除的旧订阅入口分开记；没有确认个人套餐额度对接。 |
| F06 | `/` 斜杠指令 | 已完成 | `/compress` 压缩、`/skills` 管理、`/skill` 载入到当前草稿。`6e1577583`、`aff74008b`，两个技能命令有精确匹配测试和两种构建的真机验收。 |
| F07 | 子代理团队 | 部分完成 | `7283525e5` 支持经确认的委派，Debug 真机验证；Release 只验收开关，团队完整协作未验收。 |
| F08 | 上下文压缩 | 已完成 | 已有手动和自动压缩；新增指令只复验到确认框，未触发真实模型。 |
| F09 | 对话内目标 | 待做 | 没有确认可设置、持续跟踪和结束的目标功能。 |
| F10 | 加载 Skills | 已完成 | `/skill` 载入已安装技能到可编辑草稿，不发送或执行脚本；`aff74008b` 在 Debug / R8 Release 均验到 5,876 字符。`/skills` 管理入口：`67c91f98e` 恢复三种来源，`91eaec214` 给手动添加、GitHub 导入表单补 Mochi 退场。Release 真机验过取消后重开为空、无效 URL 保留可改可重试；未联网导入、未调用真实模型。 |
| F11 | API 池、账号池（CPA） | 待做 | 原名称是 OCR 误识别。参考 [EasyCLIProxyAPI](https://github.com/router-for-me/EasyCLIProxyAPI) 的多上游 API 配置、已授权账号管理和统一请求入口；现有单提供商多 Key 不等于账号池。尚未接入或实现，不按免费 token 贡献池开发。 |
| F12 | AI 回答时推荐所需卡片 | 部分完成 | 有 AI 工具候选和市场卡片搜索，也有首页推荐；未确认聊天回答内的意图推荐交互。 |
| F13 | 搜索：独立正则与多文本 | 已完成 | `d9f5bf85f`，多文本为 OR，不是叠加筛选；Debug / R8 Release 真机通过。 |
| F14 | 消息通知系统 | 部分完成 | 有生成进度、生成完成和自动化通知；未确认统一的消息收件箱。 |
| F15 | AI 自有邮箱收发 | 待做 | 未接入收发与授权流程。 |
| F16 | 卡片输入数据历史 | 部分完成 | `a3ec75dfc`，可查看和复用手动运行的已过滤宿主参数，Debug / R8 Release 真机通过；脚本 `ui.form` 的业务输入不记录。 |
| F17 | 工具仓卡片拖入输入框，由 AI 分析作用和用法 | 待做 | 未接入拖入、附件引用和解释流程。 |
| F18 | 探索市场卡片拖入输入框，由 AI 分析作用和用法 | 待做 | 同上，市场侧入口也未交付。 |
| F19 | 服务端代代理发起 API 请求 | 待做 | 本地 API 及卡片 API 状态页不算服务端请求代理。 |
| F20 | 服务端提供更多角色预设 | 待做 | 没有确认服务端新增并交付到客户端的预设范围。 |
| F21 | AI 调整设置：先备份、禁止改权限 | 待做 | 未交付受控写入、事前备份和权限项隔离。 |
| F22 | 状态栏 AI 状态 | 部分完成 | 已有生成通知，支持系统版本上的状态栏实时通知；独立词幕插件未做。 |
| F23 | Openit 式不占屏操作软件 | 部分完成 | 已有需授权的 Phone Use 和后台执行基础；未确认完整的无占屏体验。 |
| F24 | Toast 软弹窗 Mochi 风格 | 已完成 | `b1c27348a` 移除 Sonner，前台统一走 Mochi 胶囊（含卡片 `system.toast`）。R8 Release 真机实测设置页「群号已复制」。无前台窗口、启动前恢复备份保留系统提示；未逐个触发错误分支。 |
| F25 | Toast 式权限审批弹出 Mochi 风格 | 部分完成 | `9badfdc3e`：应用内 Mochi 审批胶囊，外部触摸可传给底层。vivo Debug / R8 Release 验过拒绝、仅本次、十分钟记忆、长按不误放行、点外和返回只关菜单；Debug 两项定向仪器测试覆盖卡片对话框上方审批、过期决定不生效及胶囊外触摸。跨应用悬浮审批未启用、未验收。 |

## 卡片、工具与插件

| 编号 | 任务 | 状态 | 已有 / 还差什么 |
| --- | --- | --- | --- |
| C01 | AI 资讯卡片 | 待做 | 未确认交付。 |
| C02 | AI 能力排名、排行榜 | 待做 | 未确认榜单来源、排序和展示。 |
| C03 | 模型卡片 | 待做 | 现有模型设置不算独立模型卡片。 |
| C04 | API 请求测试 | 部分完成 | `bb0d2af67` 已有卡片 API 状态和失败查看，不是通用 API 请求测试器。 |
| C05 | 中转站模型可用性测试 | 待做 | 卡片 API 状态不等于逐中转站、逐模型测试。 |
| C06 | 小说阅读 | 待做 | 未交付。 |
| C07 | 小说源质量评分、按评分排序 | 待做 | 未交付书源评分与排序。 |
| C08 | 漫画阅读 | 待做 | 未交付。 |
| C09 | 聚合视频、番剧及 Mochi 玻璃播放按钮 | 待做 | 现有解析与下载不算完整的播放页。 |
| C10 | 红豆等短剧 | 待做 | 未交付；与红果分开。 |
| C11 | 红果短剧 | 暂缓 | 按用户要求先做其他项；没有接入 `红果.py`。 |
| C12 | 电子课本、教材 | 待做 | 文档解析不算教材内容库。 |
| C13 | 多设备同步一起看 | 待做 | 数据同步不算同步播放。 |
| C14 | 壁纸 | 待做 | 未确认独立壁纸卡片；助手背景设置不算。 |
| C15 | 米家智能家居 | 待做 | 未接入设备与账号。 |
| C16 | 监控接入、YOLO 动物识别和通知 | 待做 | 未交付端到端流程。 |
| C17 | 屏幕取色 | 待做 | 现有颜色转换不算屏幕取色。 |
| C18 | 图片取色 | 待做 | 现有颜色转换和调色板不算图片取色。 |
| C19 | 屏幕放大镜 | 待做 | 未确认。 |
| C20 | 3D 模型查看 | 待做 | 未确认。 |
| C21 | 域名查询 | 待做 | 未确认有符合此需求的卡片。 |
| C22 | 文档扫描提取 | 部分完成 | 已有文档解析和聊天 OCR 基础；独立扫描、提取流程未交付。 |
| C23 | RustDesk 或 UU 核心远程控制 | 待做 | Phone Use 不算远程桌面核心集成。 |
| C24 | 共享屏幕 | 待做 | 未交付直播式屏幕共享。 |
| C25 | 局域网共享、文件与文本互传 | 已完成 | `8dcbd6d75` 已有局域网目录共享和跨设备文本 / 文件入口。 |
| C26 | 接入 LocalSend | 待做 | 已有局域网共享是独立实现。 |
| C27 | Tailscale 内网穿透 | 待做 | 未接入。 |
| C28 | 网盘挂载 | 待做 | 聚合解析不是挂载。 |
| C29 | 文件分享 | 部分完成 | 已有系统分享与局域网分享；未确认独立的外网文件分享能力。 |
| C30 | 社交软件消息聚合收发 | 待做 | 通知读取不等于跨平台收发。 |
| C31 | 邮箱聚合 | 待做 | 未确认多邮箱统一收发。 |
| C32 | 聚合解析 | 部分完成 | 已有 YunX 解析与下载接入；没有把所有来源和真实可用性标为通过。 |
| C33 | 拼多多、京东、淘宝同款比价 | 待做 | 示例不算正式三平台比价交付。 |
| C34 | 家常菜谱 | 已完成 | `ac5f5dbf0`：[独立 WASM 卡包和源码](../docscard-runtime-wasm/examples/recipe_book/)。10 道菜，支持按菜名、别名或食材搜索、1–4 人用量、步骤和无界面查询。vivo Debug / R8 Release 均从本地测试 Hub 安装，实测人数换算、空结果恢复、返回保留搜索及退出回工具台。7 项菜谱单测和 75 项运行时测试通过；正式市场未上架。 |
| C35 | 懂车帝车辆价格 | 待做 | 未确认。 |
| C36 | 文件转码与压缩 | 部分完成 | 有基础压缩能力；独立文件转码 / 压缩卡片未确认完整。 |
| C37 | DEX 反编译 | 待做 | 未确认。 |
| C38 | Small 转 Java（按清单原文） | 待做 | 未确认。 |
| C39 | Unicode 编码工具 | 已完成 | `f741b34c7`、`a9b514fcb`：[独立 WASM 卡包](../docscard-runtime-wasm/examples/unicode_tool/)，不加原生页面或固定栏。vivo 工具台经本地测试 Hub 下载 1.1.0：Debug 解码 `1F600`，R8 Release 编码 `Az`，码点与 UTF-16 结果正确。正式 Hub 未上架。 |
| C40 | 查看 Unicode 字形 | 已完成 | `a9b514fcb`：同一卡片逐码点显示字形、名称和特殊字符类别，24 项一页；9 项 Rust 测试含换页与退栈。两种构建真机验证了字形名、返回保留输入及退出回工具台。 |
| P01 | 状态栏词幕插件 | 待做 | 通知能力见 F22，不算插件完成。 |
| P02 | Clash 代理插件 | 待做 | 现有代理配置不算 Clash 插件。 |

## 聊天记录和后续报修

| 编号 | 任务 | 状态 | 已有 / 还差什么 |
| --- | --- | --- | --- |
| U01 | 媒体选择器顶栏：滚动下方渐进模糊 | 已完成 | `5dc0f0236` 已合入。 |
| U02 | 首页输入框和 `+` FAB 背景玻璃 | 已完成 | `5dc0f0236` 已接入，进一步去阴影见 U03。 |
| U03 | 首页输入栏和 `+` FAB 去投影、改无阴影液态玻璃 | 已完成 | 共用 Mochi 页面背景取样、去除外投影。`6f33832f8` 修复长草稿被文字动效撑满屏幕：同一份文本在 vivo 上由 2,318px 降至 372px，两种构建均保留全文，Debug 验证全屏编辑往返。 |
| U04 | 移除旧订阅页、按钮及入口 | 已完成 | `0c3e1e3d7`；不等于取消账号额度查询需求。 |
| U05 | 工具台列表图标与卡片内部顶部一致 | 已完成 | `844270f24` 已同步图标。 |
| U06 | 工具台滑动只折叠「全部 / 近期 / 收藏」，下方分类保持 | 已完成 | `0c3e1e3d7`。 |
| U07 | 工具台网格双指调整卡片大小 | 部分完成 | 已有网格缩放，用户实测反馈切换不流畅并接受回到上一版手感；不标记为灵敏度已达标。 |
| U08 | 卡片添加到设备桌面，独立图标直达 | 已完成 | `844270f24`。 |
| U09 | 首页「试试这些」改成卡片推荐 | 已完成 | `844270f24`。 |
| U10 | 卡片可嵌套调用其他卡片 | 已完成 | `1fecb046d`，限显式授权的本地 Lua / JS 互调，Debug 真机通过。 |
| U11 | 有 Mochi 对应图标的地方优先使用 Mochi | 部分完成 | 已有 Mochi 图标库及多处替换，未确认全应用逐项映射。 |
| U12 | 卡片 PopMenu 无法选中 | 已完成 | `6c9e78595` 已修。 |
| U13 | 从功能卡片返回时误弹「无法打开卡片」 | 已完成 | `6c9e78595` 已修。 |
| U14 | 宿主参数表单无法弹出、运行卡在「处理中」 | 已完成 | `a3ec75dfc`，两种构建验证表单、保存和复用。 |
| U15 | 参考 Voyage 远航工具箱的影音体验 | 待做 | 设计参照项；拆分交付见 C06–C14，没有复刻完成。 |
| U16 | 服务端联调 | 暂缓 | 聊天记录中约定先等服务恢复；不把客户端或本地测试当成服务端联调。 |
| U17 | Debug → R8 Release 真机验收后推送 | 已完成 | 按批次执行；已推送的功能和验收边界见各行，不等于发布正式版。 |
| U18 | 工具台更多菜单开合、顶栏标题遮挡 | 已完成 | `34a9f876e` 换原生 Mochi 下拉；Debug 真机通过两项跳转及关闭，Release 复测 API 状态。卡片收藏和添加桌面也已迁移，未单独实测。 |
| U19 | 全应用 Mochi 适配 | 部分完成 | 已迁移菜单、前台提示、图标长按和多类编辑表单；本轮补了技能表单退场（F10）与应用内审批胶囊（F25）。设置页单栏、导航轨、双栏已用 R8 Release 真机验证。其他弹层、宽屏页面和跨应用审批尚未逐项验收，见 [Mochi 迁移台账](mochi-migration-plan.md#15-遗留清单下一会话按此接)。 |
| U20 | 角色管理 → 新建角色：半屏 / 拉满时底部遮挡表单 | 已完成 | `ae3375b3e`。半屏可直接点名称和职责；拉满后导入 PNG、JSON 两个按钮均完整显示。vivo V2166BA 上隔离 Debug 与 R8 Release 均从「新建角色」验证了半屏输入、键盘避让、收键盘保留草稿、拉满和保存到列表；临时角色已删除。6 项 Sheet 护栏通过。[半屏修复前后](img/qa-2026-11-23/new-role-half-before-after.png) |
| U21 | 应用顶栏：让滚过栏后的正文渐进模糊，标题和操作保持清晰 | 部分完成 | `8df465588` 已接入聊天（含搜索预览）、设置首页、聊天历史和下载中心。设置首页两种构建均验证滚动、回顶、标题与搜索框位置；Debug 另用 36 条本地消息验证聊天滚动、查询第 17 条及退出搜索。Release 验了历史、下载入口，未验这两页的长列表；固定搜索栏、Tab 页没有统一改成悬浮顶栏。媒体选择器独立计入 U01。[滚动前后](img/qa-2026-11-23/mochi-topbar-scroll.png) · [ADB 回归脚本](../scripts/check-mochi-topbar.py) |
