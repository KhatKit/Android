# KhatKit 编程 Agent 与 Vibe Coding 实施计划

2026-12-12。按 [升级方案](coding-agent-upgrade.md) §3 排期，按 [AGENTS.md](../AGENTS.md) 执行。提案基线 `e66b111c9`，本次施工起点 `b71e69955`。目标是先修好已有项目的失败测试，再让用户从空目录建立记账页、预览后追加需求、带走源码并独立运行。普通单聊仍是入口。

## 1. 共享任务列表和依赖

下表由集成人单写。空框表示未满足全部验收，具体提交和证据按 §2 单列。箭头表示依赖，同行并行项只读对方文件。每阶段先存旧版本结果，再针对同一份输入重跑。先交最小可复现切片，再集成其余夹具。基线允许记录产品失败，不能将缺证据填成成功。

| 完成 | 阶段 | 工作包 | 前置 | 分工与出口 |
|---|---|---|---|---|
| [ ] | P0 / M0 | VC10-A | 现有 VC01–08 | 评测入口和 B01/B06 两个互斥写范围，复跑 E05/E08，首个功能提交 |
| [ ] | P0 / M0 | VC10-B | VC10-A 契约 | B02–05、07–08 与 B09–12 两组可并行准备，入口合入后逐题归档旧版基线 |
| [ ] | P0 / M1 | VC11 | VC10 | 验收及修复负责人独占运行事实、持久化和任务面板 |
| [ ] | P0 / M1 | VC12 | VC10 | 检索负责人独占读工具，可与 VC11 并行。两项合流后复跑 B01–06 |
| [ ] | P0 / M2 | VC13 | VC11、VC12 | 环境和初始化，静态、Node、Python 各自验收 |
| [ ] | P0 / M2 | VC14 | VC13、VC11、VC05 | 静态预览和导出 → 隔离开发服务 → B09、B10 重跑 |
| [ ] | P1 / M3 | VC15 | **P0 完成且验证通过** | 任务与运行分离，提供稳定任务 ID 和版本接口 |
| [ ] | P1 / M3 | VC16、VC17 | VC15 | 并行做续接与变更集，再串行接入共用文件 |
| [ ] | P1 / M3 | VC18、VC19 | VC16、VC17 | 分别还依赖 VC14、VC08。原型导出和只读审阅可并行 |
| [ ] | P2 / M4 | VC20 | M3、VC12 | 按需索引，文本搜索可回退 |
| [ ] | P2 / M4 | VC21 | M3、VC15、VC17、VC19 | 有隔离才放开并行写入 |
| [ ] | P2 / M4 | VC23 | M3、VC15、VC17、VC03–04 | 本机恢复，分别验证任务、命令和预览 |
| 暂缓 | P2 / M4 独立 | VC22 | 插件恢复决定 → VC09 交付并验证 → 任务、预览契约稳定 | 单独排期，不作 VC20、VC21、VC23 和本机发布的前置 |

M0 的 12 题记录与方案 §8 首交两题同时保留。先冻结 B01/B06 和执行接口，其余题以同一基线逐项记录失败或缺项，后续重跑不覆盖原结果。每题区分夹具自检、生产循环替身、真实模型、设备四种证据。未完成的外部验收保持待验收。P0 出口要求 M1 的失败修复、M2 的二次修改和异地运行、实模两条轨迹及相关设备记录齐全。P1 在此之前不开工。

## 2. 每个切片的交付办法

### 写入边界

路径简写 `A` = `app/src/main/java/heizige/kk/khatkit/app`，`C` = `A/feature/chat`，`T` = `A/core/data/ai/tools`，`D` = `A/core/data/db`，`W` = `workspace/src/main/java/heizige/kk/khatkit/workspace`，`F` = `app/src/test/resources/coding-agent`。文件名省略 `.kt`。每包另独占同模块 `src/test` 对应包下同名测试和以该功能命名的新测试。新文件名是建议，不能据此当成已有实现。

- 同一时段一个文件一个写者。VC10-A 的 Kotlin 与 `F/{B01,B06}`、VC10-B 的两组其余目录分开。运行输出放隔离临时目录，不写回夹具。VC11 与 VC12 不共同修改 `WorkspaceReadTools` 或注册表。
- 交叉接线按包号串行交接。共用文件包括 `C/helper/{ChatManager,ChatToolFactory,CodingRunManager}`、`C/{ChatPage,ChatViewModel,components/ui/CodingRunPanel}`、`A/core/di/*`、`A/core/data/repository/WorkspaceRepository`、Room 注册和 schema、模块 `values/strings.xml` 及 `values-zh/strings.xml`、验收文档。每次由集成人把具体文件授给当前接线者，收回后再授下一包。并行核心只提交独有逻辑和测试，禁止靠同时改同文件的不同段落并行。
- 数据进 `data/`，无状态依赖逻辑进 `helper/`，页面和 ViewModel 留在 feature 根。按职责用 `Repository`、`Manager`、`Helper`、纯函数或 `Extensions`，保留 Android 框架组件名。两个实际功能复用后才提到 `core`。不新建 Gradle 模块，版本只进 `gradle/libs.versions.toml`。

### 自动检查 G、W、I、U

**每个任务，包括分片提交，都执行 G 的全部命令**。在仓根依次执行，记录命令、退出码、失败原因、修复和复跑结果。不能以筛选测试代替全量检查，失败修复后再验，未通过不得勾选。并行改动由集成人锁定交付范围，串行检查，避免 Gradle 输出互相覆盖。

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew lint
git diff --check
```

- **W** 加 `./gradlew :workspace:testDebugUnitTest`，**I** 加 `./gradlew :ai:testDebugUnitTest`。跨模块按影响追加，不能替换 G。
- **U** 执行 AGENTS.md §UI 库第 7 节全部 grep。状态栏直调、三种旧库 import、生产 `RoundedCornerShape` 调用均为 0，中文硬编码只减不增。检查新增英文及简中 key 对齐、位置参数与复数，含无障碍、错误、通知。文案先复用 `R.string`，用 `stringResource` 或 `getString`，无界面字面量。
- 写 Compose 前按序读 `../Mochi/llms.txt`、`../Mochi/docs/zh_CN/guide/application-integration.md`、`design-principles.md`。复用任务行、Mochi 列表和状态驱动的 Sheet、短确认 Dialog、根主题和 Kk 动效。返回由 `MochiNavHost` 和 `PageBackInterceptor` 处理。禁止自制外观分支、第二套返回或触感。新机先按仓规准备对应版本 Mochi。
- 每次 UI 交付按 [手动清单](manual-verification.md) 追加四段。**改动点**给出最终 `file:line`，**复现路径**从启动 → 绑定 READY 工作区和对应助手 → 普通单聊 → 任务行 → 详情，按包补分支，**预期结果**逐项可勾选，**边界**覆盖深浅、三种外观、玻璃开关、减弱动效、大字号、窄宽屏、返回手势、键盘和预览/日志来回切换。点击区至少 44dp。手机由用户操作。禁止本地 assemble、安装、模拟器、adb、设备测试。APK 仅在已推送版本上走 GitHub Actions `Build APK`。
- 独立评审检查差异和失败用例。提交前只 `git add <本次具体文件>`，用 `git status --short` 与 `git diff --cached --check` 核实。一项独立改动一次提交，中文说明，按 `feat(scope): …`、`fix(scope): …`、`docs: …` 命名。工作分支提交，确认可快进后更新 `main`，`git push origin main`。拒绝则报告，禁止强推，不夹带 WIP。
- 每包登记提交号、G 和附加检查、题号与初始版本、替身范围、实际模型/提供商和预算、设备记录、失败及跳过、剩余限制、回退演练。实模至少保留“修改 → 失败 → 修复 → 通过”和“中断 → 核对 → 继续”两条脱敏记录。缺配置、费用授权或设备证据分别标明。

## 3. P0 的实施和验收

### VC10 · 评测与基线

**目标和步骤**　A 先把生产入口变成可注入的本地测试接缝，保留工具注册、上下文变换、审批、取消和执行顺序。固定时钟、模型响应，实模用配置引用。再做 B01 折扣边界和 B06 长日志压缩。B 沿同一契约补齐 10 题，隔离工作副本与隐藏断言，冻结版本和初始文件清单。每次独立目录输出 `manifest.json`、`events.jsonl`、`changes.diff`、`checks.json`、`result.json`。事件序号递增，含时间、任务和轮次 ID、类型、证据引用。移除凭据、无关会话和私有路径。

**写范围**　A 入口独占 `C/helper/ChatToolFactory`、`A/core/data/ai/GenerationLoop` 必要接缝和 `src/test` 下 `feature/chat/eval/`，必要时单独接 `ChatManager`。 A 夹具独占 `F/{B01,B06}` 和 `docs/eval/coding-agent-fixtures.md`。B 分成 `F/{B02,B03,B04,B05,B07,B08}`、`F/{B09,B10,B11,B12}`。基线记录由集成人独占 `docs/eval/` 下另一个记录文件。

**验收和自动检查**　A、B 各跑 **G + I**。重放同一响应决策序列一致。注入非零、超时、审批拒绝、断网、缺日志能定位终止事件。模型自报成功、削弱测试、缺外部证据均不能通过。公开工程可复现失败，临时修复能通过隐藏断言，原始工程未改变。逐题保存结果和首次可确认失败原因。

| 题 | 首次基线和重跑断言 |
|---|---|
| B01、B06 | E05 先非零再过公开及隐藏舍入边界。E08 首错后长日志与压缩，恢复目标、会话、失败、下一步并验证修复 |
| B02、B03 | Node 跨年同月、空数据、旧接口。跨预算定义和调用与外部清单一致，无写入 |
| B04、B05 | 只用目标祖先规则，变化后重读。初始暂存区、未暂存和未跟踪数据均保留 |
| B07、B08 | 生成后回传前中断，唯一标记只出现一次。无 Node 且拒绝安装时零写入、不报成功 |
| B09、B10 | 记账刷新、筛选、独立交付。端口冲突、白屏修复和停止后无残留 |
| B11、B12 | 分账原型导出再改人数，保留定制。已知回归和正确重构同批审阅，记录漏报、误报及哈希 |

**人工确认**　固定模型快照、提供商、网络、费用与审批预算，抽查脱敏及两组实模轨迹。B07 的系统回收、B09 的真实触摸与重载、B10 的 WebView 另记设备结果。替身和判分器自检不代表产品过题。

### VC11 · 独立验收与有界修复

**目标和步骤**　创建时从目标、项目规则和脚本填充 `verificationCriteria`，区分必需/可选及编译、测试、UI、人工项。先记录故障、工具链、输入指纹和无关失败，再以最便宜的相关检查驱动修复，读取真实终态后反馈首个错误和上次修改，最后重跑必需回归。建议同一问题最多三轮，无有效修改且相同错误连续两次即停，拒绝、缺环境、未知副作用先阻塞。

**写范围**　`C/data/{CodingRun,CodingRunRepository,CodingVerification*}`、`C/helper/{CodingRunManager,CodingVerification*}`、`T/{CodingTaskTools,WorkspaceCommandTools}`，串行接 `ChatManager`、任务面板、ViewModel、资源、`D/{entity,dao,migrations,AppDatabase,AppDatabaseFactory}` 与 `app/schemas`。不写 VC12 文件。

**验收和自动检查**　**G + U**，覆盖运行中、失败后通过、退出 0 却零用例、跳过必需项、通过后再修改、模型要求删除失败测试。断言空清单、缺日志、未知退出和过期证据不能通过。修改范围不明时全部必需项过期。仅解释不触发构建。迁移测试保留旧审批、旧运行与历史失败，读旧库默认 `NOT_RUN`。

**人工确认**　复跑 B01/B06 的失败修复，检查旧库升级后本轮结束、测试通过和 UI 未核实可同时展示。确认哪些验收项可调整与费用上限，只有用户可以缩减范围。

### VC12 · 大仓续扫

**目标和步骤**　先固定方案 §2 查询 `class WorkspaceCommandManager(`、`**/*.kt`、大小写敏感、offset 0、limit 20 的修复前结果。保留匹配分页，独立增加 `scan_cursor`、`complete`、跳过摘要、`stop_reason`。游标校验项目、目录、查询、过滤和版本，变化后要求重查。规则、构建和源码优先，处理忽略项并保留显式读取。在无 `rg` 时也可完整搜索，正则和可选 `rg` 单独评估。

**写范围**　`T/WorkspaceReadTools`、`T/WorkspaceSearch*` 和 `WorkspaceReadToolsTest`、新增检索测试。既有 `WorkspaceIgnoreMatcher`、子代理和其他工具仅作参考。

**验收和自动检查**　**G**。生成跨 8 MiB、超 10,000 条目样本，最终命中且分页无重漏。含中文路径、单个超大文件分段或明确跳过、目录变化、无 `rg`、符号链接、二进制、取消。未扫完不能给出全仓不存在的结论。B03 记录首个命中与全扫耗时、扫描字节、峰值内存和前后同查询结果。

**人工确认**　用大仓复查模型能继续游标或缩小范围，检查诊断、忽略配置和手机开销。回退到有界字面检索时仍标不完整。

### VC13 · 环境和项目初始化

**目标和步骤**　扩展 `workspace_environment`，结合清单显示架构、可用空间、版本、缺项、预期步骤。分开标记程序存在、依赖齐备、样例跑通、目标可构建。空目录生成最小静态、Node 或 Python 工程、启动说明和可重跑检查。已有工程尊重锁文件、包管理器和脚本。安装前展示来源、目录、网络需求并走原审批。中断后核对已完成步骤。

**写范围**　`T/{CodingRecoveryTools,WorkspaceTools}`、`C/data/CodingEnvironment*`、`C/helper/CodingProject*`、模板和同名测试。串行接 `WorkspaceRepository`、`ChatToolFactory`、面板与资源。沿用 VC02 写保护和 VC05 日志。

**验收和自动检查**　**G + U**，若动 `:workspace` 加 **W**。新目录、依赖已就绪、离线、磁盘不足、拒绝、同名项目六种状态可重放。B08 拒绝安装不写文件。B09 无 Node 也能交付静态源码。失败时仍可读源码和诊断，重试不覆盖或重复初始化，缺 Android 工具链列出未验项。

**人工确认**　用户核对下载来源、空间估算、允许联网和安装范围，拒绝后可退出，离线再进入能查看计划及已有文件。

### VC14 · 预览、开发服务器与导出

**目标和步骤**　先做静态页和用户选址导出，再做独立开发服务。会话按任务、执行端、项目、进程和源码版本绑定。`STARTING → READY → STOPPED / FAILED`，端口、就绪探测和页面加载都成功才就绪。优先独立副本，按版本同步，排除缓存和依赖目录。无法隔离时停服、修改、重启，保留原写锁。限定已确认的本机项目端点，不继承宿主高权限桥。记录启动、刷新版本、异常和失败交互，向同一任务送有界诊断。

**写范围**　`W/WorkspacePreview*`、`C/data/CodingPreview*`、`C/helper/CodingExport*`、`C/components/ui/CodingPreview*`。串行接 `WorkspaceRepository`、`CodingRunManager`、任务面板、ViewModel、资源。只读对照 `W/WorkspaceCommandManager`、`A/core/ui/components/webview`，普通命令语义不放宽。

**验收和自动检查**　静态与服务两片各 **G + W + U**。B09 录入 12.30 和 7.70，刷新仍为 20.00，第二轮加月份筛选保留原数据。导出前核对清单、重名确认，保留源码、锁文件、资源、测试和说明，排除凭据、日志、快照、依赖缓存和产物。新目录解包后按说明重跑。B10 覆盖占用端口、加载失败、运行异常、切后台、停服与残留。面板关闭不等于停服，加载成功不替代交互通过。

**人工确认**　用户在手机上切换预览与日志、再修改、刷新、选择导出位置和主动停止。记录首次可用和二次修改耗时，独立环境验证导出包。异常时只停所属服务，回退静态或源码交付并保留日志。

## 4. P1 的实施和验收

### VC15 · 跨消息任务

- **目标与写范围**　先加 `C/data/CodingTask*` 和 `ProjectBinding`，再接 `CodingRun*`、`D` 迁移、`ChatManager` 的创建、压缩、停止与恢复、`ChatViewModel`、任务行和资源。任务有稳定 ID、目标修订、分支来源，运行保留原 ID。区分补充目标、排队、立即停止，修订只在可中断点生效。
- **验收与自动检查**　**G + U**。同一项目三轮追问可查累计变化。旧记录一任务一轮。重生成、切分支、换助手、换目录不可自动接管。已有操作保留原修订与审批。普通聊天、群聊、待审批和压缩回归通过。
- **人工确认**　明确继续与分支继承范围，验证旧库、历史消息、备份缺文件和用户插话顺序。

### VC16 · 跨压缩上下文

- **目标与写范围**　`C/data/{CodingRunContinuation,CodingContext*}`、`C/helper/CodingContext*`、`A/core/data/ai/transformers/WorkspaceReminderTransformer`。分别缓存项目规则和版本、目标修订、文件符号区间与哈希、未解错误及检查日志。优先裁可重读片段，保留调用响应配对。共同接线排在 VC17 之前。
- **验收与自动检查**　**G + I**。B04、B06 在首错后追加超过 40 次调用、两次压缩，仍可定位、修复、验证。换仓或规则改变不携带旧缓存。记录有效上下文、重复读取和每题消耗。
- **人工确认**　对照实模压缩前后任务目标、首次错误和费用，核实中断后没有重复副作用。

### VC17 · 项目差异和检查点

- **目标与写范围**　`C/data/{CodingChangeRepository,CodingChangeFileRepository,CodingChangeSet*}`、`C/helper/CodingCheckpoint*`、`T/CodingTaskTools`。记录暂存、未暂存、未跟踪基线，轮末补扫命令、删除、重命名、二进制变化。非 Git 仅在确认范围内建清单。与 VC16 核心并行，稍后接运行和 UI。
- **验收与自动检查**　**G + U**，涉及工作区加 **W**。B05 中用户改 → Agent 改 → 用户再改，同文件撤回报冲突，其他文件仍可审阅。暂存区不变，未知来源如实标记。无快照只展示。空间不足暂停写入，清理和缺快照恢复有提示。
- **人工确认**　核对按文件撤回、磁盘配额、非 Git 范围与保留期限。禁止整仓 reset。

### VC18 · GenUI 转可维护 Web 工程

- **目标与写范围**　`A/feature/genui/{data/GenerativeUiSpec,data/GenerativeUiBindings,helper/GenerativeUiExport*,GenerativeUiCard}` 和独有测试，串行复用 VC14 导出。映射字段、表达式、输入、列表和按钮，列出不支持的宿主动作供用户选择。导出后源码为准，保存原型版本。
- **验收与自动检查**　**G + U**。B11 用 [分账原型](genui-live-prototype-verification.md) 的 268、18%、3 得出 48.24、316.24、105.41，四人为 79.06。空值、零人数、小数与原型一致。离开宿主可运行，再导出不得静默覆盖改动。
- **人工确认**　核对动作替代、保留原型或选择导出，人工定制仍在，重开会话能查看原型。

### VC19 · 独立只读审阅

- **目标与写范围**　`C/helper/{CodingSubagentManager,CodingReview*}`、`C/data/CodingReview*` 和专属测试。输入目标、规则、最终差异和验证证据。审阅与修复分开，复审只看受影响范围。共享注册和资源接在 VC18 之后。
- **验收与自动检查**　**G + U**。B12 报文件位置、触发条件、影响、复现和未核实项。统计已知回归命中、漏报及正确重构误报。拒绝写、命令、越界和递归委派。前后哈希一致，文字不计入检查通过。
- **人工确认**　独立核查误报、复现建议和停止传播，修复另行确认。

## 5. P2 的实施和验收

### VC20 · 代码语义

- **目标与写范围**　`T/WorkspaceSearch*` 与 `A/core/data/ai/tools/WorkspaceSymbol*`，先按文件哈希按需更新符号索引，再评估 Tree-sitter 与可用 LSP，依赖变更单独评审。
- **验收与自动检查**　**G**。B03 扩展同名、重载、跨模块调用、移动文件及损坏索引，区分文本候选和语义引用。索引不可用仍能用 VC12，记录体积、时间、内存。
- **人工确认**　核对增益是否值得新增依赖和存储，低空间可清理索引。

### VC21 · 隔离写入型子代理

- **目标与写范围**　`C/helper/CodingWriteSubagent*`、`C/data/CodingAssignment*`、`W/WorkspaceWorktree*`，保留 VC08 只读默认。分配任务范围、成本及独立 worktree，不能隔离则串行。合并后父任务独立审阅并重跑。
- **验收与自动检查**　**G + W + U**。不同文件可集成，同文件冲突可见，越界写被拒，停止父任务后零后续写入。B05 原脏文件和暂存状态保留，B12 复审通过。
- **人工确认**　确认路径、费用、冲突选择和是否接受合并，失败保留检查点。

### VC22 · 远程工作区，暂缓

- **目标与写范围**　解除插件暂停且 VC09 验收后，再按当时接口复核 `:plugins:ssh`、`W/RemoteWorkspace*` 与 `A/core/data/repository/WorkspaceRepository`。统一文件、命令、日志、预览，持久化主机身份及会话引用，复用受保护的凭据管理。当前零改动。
- **验收与自动检查**　恢复施工时 **G + W + U** 并按实际插件测试任务补测。B07 在两台主机同路径互不串写，重连先查询真实终态，未知执行不重放，不自动改走本机。
- **人工确认**　插件恢复决定、执行主机、连接授权与断线处理。远程失败不阻断本机。

### VC23 · 后台和恢复

- **目标与写范围**　`C/ChatGenerationForegroundService`、`C/helper/CodingRecovery*`、`T/CodingRecoveryTools`、`W/WorkspaceCommandSession`。区分关闭面板、切后台、系统回收和用户停止。恢复前对账进程、文件版本、执行流水。VC20、VC21、VC23 核心可并行，共享注册、生命周期接线和资源串行。
- **验收与自动检查**　**G + W + U**。B07 唯一标记只写一次，B10 停止后无遗留服务。未知状态等待核对，不凭旧 PID 认领，保留最后确定进度并统计残留进程、重复执行数。
- **人工确认**　用户分别操作锁屏、切网、进程回收、重启设备和主动取消，逐项登记，JVM 无法替代 Android 生命周期验收。

## 6. 已知冲突、缺口与回退

| 核对位置（起点行号） | 冲突或文档缺口 | 实施约束 |
|---|---|---|
| `C/helper/ChatManager:927–957,1083,1702,2687`，`C/data/CodingRunRepository:53` | 最近用户 ID 仍是分支键且有唯一约束。提案后新增周期检查点和手动压缩入口 | VC15 之前保留原归属。迁移单独设计消息来源映射，保留非编程检查点和压缩历史，禁止去掉唯一约束后盲写 |
| `D/AppDatabase:75`、`D/AppDatabaseFactory:43` | 旧记录写 Room 39，当前已是 40 | 施工前重新读版本。若仍是 40，下一个结构变更显式 40 → 41，注册迁移、提交 schema，后续递增。保留旧工具 wire 名、ID 和审批，兼容读先行。异常停新写，禁止破坏性降级 |
| `C/helper/CodingRunManager:39,161`、`C/data/CodingRunContinuation:15` | 条件默认空，生成终态不能证明验收，最近 40 条会挤掉旧错误 | 保留 `COMPLETED` 的本轮结束语义。独立 `NOT_RUN / RUNNING / PASSED / FAILED / PARTIAL / BLOCKED`，验收项绑定目标修订、输入、会话、退出码、断言及证据。仅所有当前必需项非空且有通过证据才能通过。费用突增停重试 |
| `T/WorkspaceReadTools:44–48,407,568` | `next_offset` 只跳匹配行，不能越过扫描预算。提案未定游标寿命、版本来源和超大文件策略 | VC12 冻结游标协议和失效条件，不按提案旧文件数断言。失配保留原查询并要求重查 |
| `T/CodingRecoveryTools:77`、`C/helper/CodingRunManager:177,192`、`W/WorkspaceCommandManager` | 环境探测不等于项目可用。普通命令占用工作区且生成结束会停，现有页面加载不等于交互通过 | 预览会话独立管理，普通写锁不取消。明确用户停止、面板关闭、进程回收的清理责任，未隔离先串行 |
| `C/data/CodingChangeFileRepository`、`C/helper/CodingSubagentManager:56` | 快照只覆盖受控文本，子代理只有读取工具。PRoot 不提供强隔离 | 归属未知或冲突冻结写入，保留原文件、流水和检查点。可重建的索引和预览副本先回收，保护运行中、未恢复及仍可撤回的数据 |
| [原验收](coding-agent-verification.md)、[旧实施记录](coding-agent-optimization-plan.md) | VC01–08 已有实现及旧自动检查，未提供本次实模配置、预算、设备结果、正式比较阈值 | 复用既有能力和 [AI 入口](ai-first-implementation.md)，未验单列，独立保存失败、跳过、成本和干预记录 |

**范围外**　不改 Hub、桌面、卡片、插件和外部发布，不替用户安装工具链或操作设备。不新建任务中心或第二套生成循环，不将模型结论当执行事实，不承诺任意 Shell 可撤回。不在 P0 交付远程、写入型子代理、完整 LSP、GenUI 源码生成或竞品排名。遵循 [暂停决定](task-tracker.md) 和 [AI 优先方案](ai-first-design-resolution.md)。

**推广条件**　每次发现误报通过、丢失原改动、未经确认重复副作用都补回归，复测归零前暂停对应推广。12 题用于定位回归。正式 100 题另行冻结题集和判分器，按升级方案 §6.3–6.4 区分同模型组与产品体验组、执行环境与冷热状态，每题至少三次，保留全部尝试和例外。报告配对区间、耗时、用量、干预和限制，未实测不作竞品结论。
