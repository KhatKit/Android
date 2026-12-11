# AI 优先实施与验收记录

产品依据：`ai-first-design-resolution.md`（2026-12-11）。本地只编译与 JVM 测试，不组装 APK、不代操作设备。人工验收均待进行。

## A1：对话首页

- 改动点：`feature/chat/ChatWelcome.kt` 改为本地需求示例与连接模型入口，点击只追加可编辑草稿；文档和图片复用附件选择器。`ChatViewModel` 不再创建欢迎页执行管理器。
- 复现路径：新会话 → 点击文档、图片或文字示例 → 修改草稿 → 返回模型设置 → 回会话。
- 预期结果：不请求工具目录、不运行小组件；示例不自动发送；图片能力缺失时进入配置；已有输入和附件保留；模型未连接时仍能准备草稿。
- 边界：深浅色、玻璃开关、减弱动画、大字号、窄宽屏、配置页返回待人工验证。

首页继承根部 Mochi 主题、Overscroll 和导航；分组使用 MochiListSection/ListRow，列表使用库默认惯性与内容显隐。没有独立顶栏、标签栏或多页面板，不新增主题或玻璃分支。

### 前台删除清单

| 文件 | 原调用方 | 删除条件与数据归属 |
| --- | --- | --- |
| `feature/chat/WelcomeWidgetTile.kt` | 原 ChatWelcome | 看板不再展示，无其他调用方；安装包、KV、布局偏好不删除 |
| `feature/chat/WelcomeWidgetGrid.kt` | WelcomeWidgetTile | 仅服务旧看板 |
| `feature/chat/helper/ChatWelcomeManager.kt` | 原 ChatViewModel、看板 | 唯一管理实例移除，仅拥有欢迎页前台 Job；不涉及 CardRunManager、下载或自动化任务 |
| `feature/chat/data/ChatWelcomeState.kt` | 上述 manager、看板 | 仅内存状态，未承载用户持久化数据 |

编译和 JVM 测试结果随各批交付更新；不把自动检查当作视觉或手势验收。

## A3：助手扩展与普通对话解耦

`ChatToolFactory` 使用本轮助手的云端发现、卡片选择和 MCP 范围。新助手云端发现默认关；V8 迁移为旧安装和旧备份中缺失的字段补 `true`，显式开关不覆盖。V4 的旧对象重编码也先补迁移字段。

`AiCardCatalogueRepository` 只组装本地卡片与缓存；启用发现时安排索引后台刷新。管理页读取本地卡片不再隐式刷新或批量更新。已安装卡片以本轮 manifest、schema、脚本和 WASM 字节执行；云端调用锁定缓存条目的版本并检查实际 schema。Flow 只能调用本轮已启用的卡片，记录保留原会话。

自动测试覆盖禁用发现时零 Hub 读取/刷新、Hub 等待不阻塞组装、助手选择隔离、版本快照、新建/旧安装/旧备份/显式关闭的迁移。

## A2：侧栏和设置

- 改动点：`ChatDrawer.kt` 将市场与下载快捷入口收为任务记录；下载仍在设置的任务组。`SettingNavigation.kt` 定义六组固定归属，设置首页和设置搜索共用；旧关键词“工具箱、卡片、市场”指向扩展管理。MCP 连接与对外服务分别说明用途。添加 AI 扩展在扩展管理二级页。
- 复现路径：侧栏 → 任务；设置 → 各分组；搜索“工具箱”、通知或消息选项。
- 预期结果：侧栏无市场与下载入口；任务记录和下载数据保留；六组页面可达；搜索带新分组路径，原选项锚点仍定位。
- 边界：设置单栏/840dp 以上双栏、滚动遮挡、大字号、主题、返回待人工验收。继续使用根部主题、紧凑顶栏与稳定导航、Mochi 分组行、默认滚动惯性；没有新增标签页或玻璃分支。

## A4：欢迎、协议与草稿返回

- 改动点：`GreetingPage.kt:34` 仅保留欢迎和协议；返回欢迎页会退出 Activity，不能绕过协议。`RouteActivity.kt` 串行处理协议与待处理入口，保存未消费的分享/通知路由，并正确读取分享的 Parcelable URI。`ChatViewModel.kt:245` 在会话生命周期内完成附件导入，跳转模型配置不中断复制。提供商、主题和权限不再在引导中配置。
- 复现路径：首次安装从文字/文件分享或会话通知进入 → 确认协议 → 修改材料草稿 → 连接模型 → 返回。
- 预期结果：协议前不消费外部入口；完成后只导航一次；模型使用原设置表单；返回不重置文字、不重复复制附件、不发送。`IncomingDraftGate` 属于会话 ViewModel，不随页面重挂载重放；普通文件分享作为 Document 保留。部分 URI 失效时保留草稿、提示重选，成功附件的 MIME 不会错位。麦克风、相机、设备操作继续在实际使用处请求权限。
- 边界：主动重看、进程重建待处理入口、拒绝协议退出、取消附件、主题/字号/预测返回待人工验收。沿用根主题、Mochi 标题、分组与按钮、默认列表惯性，不新增玻璃或权限分支。

JVM 测试覆盖协议门控、重看不循环、消费后不重复导航，以及连接返回时已编辑的草稿和附件引用保持；另以挂起的复制任务验证页面取消不取消会话导入、返回也不重复复制。

## A5：能力配置与旧入口

- 改动点：助手能力扩展默认打开“能力”标签，汇集本地能力、MCP、工作区、云端发现与已安装 AI 卡片开关；技能保留独立标签。安装版本、助手开关、缺少的 bridge/依赖及可选 Lua 准备情况分别展示，执行仍检查配置与审批。所有助手详情使用带助手 ID 的 ViewModel key，防止不同助手共用编辑实例。
- 复现路径：助手 → 能力扩展 → 切换卡片/发现；扩展管理 → 仅手动卡片 → 查看/卸载；点击旧桌面工具或恢复 `tool-catalogue` 路由。
- 预期结果：开关限定当前助手；添加页只列 AI 卡片；管理页保留所有安装包，打开详情不运行。旧入口展示迁移说明；原 `CardWidget`/`CardInteraction` 路由保留，AI 真实交互继续使用统一宿主。移除失效的终端首页快捷开关，偏好键和已有数据保留。
- 边界：旧包无远端索引、离线管理、多个助手连续编辑、空选择/旧默认全选、授权失败、Mochi 标签页滑动/返回/大字号待人工验收。沿用现有标签页与 Mochi 分组、按钮、弹窗，未添加主题或执行器。

路由往返测试加入迁移页，选择测试覆盖旧默认全选转显式选择及助手间隔离。界面统一“助手”，角色卡导入导出和序列化契约不改。

## A6：执行状态、结果与会话来源

- 改动点：Room 39→40 只为 `card_runs` 添加可空的会话来源及索引，历史无来源记录保持原样。当前对话从同一 DAO 观察状态；已有消息工具步骤与按需展开的参数/响应继续使用。参数表单、运行时 UI 等待映射到等待状态，终态不会被异步 UI 观察覆盖。
- 复现路径：在会话调用扩展 → 等待/提交/取消 → 查看任务记录 → 打开或分享文件、复制文本 → 回到会话。空任务页也可进入下载中心。
- 预期结果：任务来源可返回；源会话已删时明确提示；记录可展开运行 ID、关联重试 ID、输入/输出摘要和错误码。现有手动重试需确认且创建 parent 关联的新记录；AI 任务不从历史自动重试。进程启动仍统一把未完成记录标记中断。
- 边界：交互超时后禁止自动重跑脚本或自动生成下一轮。迟到提交仅向原会话报告上下文失效；之前的副作用可能已发生，用户检查后明确继续。活动上下文中的正常提交和审批仍沿原机制恢复。文件丢失、原会话删除、并发不同会话、取消与进程重建、主题/字号/返回待人工验收。

保留 `CardRunManager`、`CardExecutor`、`CardArtifactEntity` 和原文件分享实现，没有新建执行器或结果数据库。JVM 检查验证迁移列可空、索引与 Room schema 一致，之前的手动输入重试、结果索引及运行时交互并发测试继续保留。

## A7：前台清理与职责拆分

- 改动点：目录/推荐/网格编辑不再保留前台实现。`ExploreMarketFilters.kt`、`MarketListRows.kt`、`MarketResourceDetail.kt` 分别承接筛选、列表与资源详情，卡片整页详情继续在 `ExploreCardDetailPage.kt`。安装后的 AI 扩展进入当前助手能力配置；仅手动卡片可查看和卸载，不提供独立运行按钮。终端移除失效的欢迎页快捷开关和多余主题，继承根主题。
- 复现路径：扩展管理 → 添加 AI 扩展 → 安装/更新 → 能力扩展；离线查看已装包 → 卸载；打开终端、旧桌面快捷方式及执行审计。
- 预期结果：市场列表、详情和安装状态一致；助手开关限定后续对话；旧入口迁移不运行；AI 表单/审批、MCP、触发器和下载继续使用原执行层。终端无欢迎页设置，已有终端偏好不被改写。
- 边界：无市场网络、旧手动包、卡片无详情、模型切换、卸载正在使用的包、Mochi 标签切换/返回、主题/字号/窄宽屏待人工验收。没有新增导航主机、弹层或主题分支；列表惯性、稳定标题 ID 和来源跳转保持原接入。

目录快照由 `AiCardCatalogueRepository` 提供；`CardPackageRepository` 承接 AI 与扩展管理共用的安装/版本/解析/卸载入口，仍使用 `CardCache` 和 `HubClient`。`CardToolSchema.kt` 承接工具描述与 schema。Provider 保留 AI/MCP/自动化/下载的原接口与执行编排。

### 引用与数据归属核对

以下路径相对 `app/src/main/java/heizige/kk/khatkit/app/`。删除仅涉及版本控制中的代码，可由 Git 恢复；不清理任何设备用户数据。

| 删除文件 | 原调用方与本次核对 | 数据处理 |
| --- | --- | --- |
| `feature/tools/ToolCataloguePage.kt` | 原 `ToolCatalogue` 路由；该路由已改为迁移页 | 收藏、最近使用、目录缓存偏好保留 |
| `feature/tools/ToolCatalogueViewModel.kt` | 原目录页与旧欢迎页；均无引用 | 仅派生内存状态 |
| `feature/tools/ToolCatalogueWidget.kt` | 原目录页 | 不涉及卡片包和运行时 widget 协议 |
| `feature/tools/ToolEntryIcon.kt` | 原目录页 | 市场仍用共享分类图标 |
| `feature/tools/data/ToolCatalogueRepository.kt` | 原目录 ViewModel | 原 SharedPreferences 不删除 |
| `feature/tools/data/ToolCatalogueState.kt` | 原目录仓库与页面 | 仅前台派生状态 |
| `feature/tools/helper/ToolGridZoomManager.kt` | 原目录网格 | 缩放偏好保留 |
| `feature/chat/helper/WidgetResizeManager.kt` | 原欢迎页 Tile | 大小偏好保留 |
| `feature/chat/helper/WidgetGridExtensions.kt` | 原欢迎页网格与尺寸编辑 | 布局偏好保留 |
| `feature/chat/data/WidgetGridModels.kt` | 上述网格/尺寸计算 | 仅前台计算模型 |
| `feature/tools/data/ToolIconRepository.kt` | 原目录读取、CardWidget 写入；目录删除后无读方 | 原图标缓存偏好保留，停止无用写入 |
| `feature/chat/helper/ToolHeaderExtensions.kt` | 上述图标缓存唯一生产者 | 仅节点树图标推断 |

`ToolCatalogueExtensions.kt` 移为 `CardIdentityExtensions.kt`，保留市场实际使用的标题、描述和分类；删除推荐/手动工具查询函数。旧网格及头图提取测试随被删除功能移除，共享分类测试保留。`ToolShortcutHelper` 只保留带原 token 校验的迁移解析，不再新建桌面工具快捷方式。

| 保留实现 | 当前调用方 | 数据归属 |
| --- | --- | --- |
| `CardInteractionPage`、`CardWidgetPage`、`UiBridgeHost` | AI 真实交互、兼容路由、运行时页面请求 | 活动执行上下文，不统一拦截 |
| `CardRunManager`、`CardExecutor`、Provider | AI、MCP、触发器、定时任务、下载与手动确认重试 | 同一运行时、审批和取消流程 |
| `ToolApiHealthRepository`、`ToolApiHealthPage` | Provider 记录实际网络请求，设置中查看 | 原执行观测数据；行点击去扩展管理 |
| `CardCache`、依赖缓存、卡片 store、数据库 | AI、MCP 与已配置自动化 | 安装包/KV/数据库/文件保留 |
| widget 加载/偏好接口、`CardManifest.widget` | 已发布卡片协议与兼容调用方 | 仅删除首页消费，不改协议 |
| 触发器、下载中心、工作区与终端 | 原 AI 与自动化调用方、管理入口 | 不暂停、不重放、不删除现有任务 |
