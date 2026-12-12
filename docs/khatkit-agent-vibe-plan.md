# KhatKit 编程 Agent 与 Vibe Coding · P0 实施计划

v1 · 2026-12-12 · 待用户确认。依据 `docs/khatkit-agent-vibe-coding.md` §3、§5–§8 和 [仓库约定](../AGENTS.md)。本次只提交计划。确认本版的拆分、依赖和验收范围后，才登记实施工单、分派写入者并改代码。

## 1. 交付顺序

第一条路径从普通单聊修复已有 MoonBit 项目的失败测试。第二条路径从空目录创建记账页，经过预览、自查、反馈、回退和两种交付，再用相同能力接收 GenUI 原型。保留普通问答、群聊、助手隔离、历史消息和原审批行为。仅在 Android 客户端施工，不新增 Gradle 模块，不改卡片仓、Hub、桌面端或插件。B12、B13、运行时插件、远程工作区及百题对比不在本轮。

| 序号 | 阶段与工单 | 阻塞依赖 | 可独立验收的结果 |
|---|---|---|---|
| 01 | M0 · VC10a | 计划确认 | B01 能复现失败、修复、独立判分并导出证据 |
| 02 | M0 · VC10b | VC10a | B02、B06、E05、E08 有可回放记录，本机 11 题有基线 |
| 03 | M1 · VC11a | M0 | 本轮结束与当前版本验收分开，旧任务可读 |
| 04 | M1 · VC11b | VC11a | 任务授权控制静默执行，修复可停止、可熔断 |
| 05 | M1 · VC12 | M0 | 搜索能越过单次预算并报告覆盖范围 |
| 06 | M2 · VC13 | M1 | 离线新建静态页和 MoonBit 工程，缺环境时有明确结果 |
| 07 | M2 · VC14a | VC13 | 本地预览独立存活，能刷新、反馈、停止和安全回退 |
| 08 | M2 · VC14b | VC14a | 视觉和运行错误可驱动有界修复，记账页完成第二轮修改 |
| 09 | M2 · VC14c | VC14a | 可按清单导出，在空目录独立运行 |
| 10 | M2 · VC14d | VC14c | 复用清单，经审批推送 GitHub 并拉取复验 |
| 11 | M2 · VC18 | VC13 | GenUI 可转独立源码，后续修改受保护 |
| 12 | M2 · P0 验收 | VC14b、VC14d、VC18 | 合并复验 B09、B10 和全套证据，决定能否进入 P1 |

M0 出口为 01–02，M1 为 03–05，M2 为 06–12。每阶段先冻结旧版、题集、判分器和配置，出口在相同条件重跑 B01–B11 并逐题比较。M0 先在未改变生产行为的版本采样。能力尚缺可记失败，环境或授权缺失记阻塞，不能把未跑写成通过。后续阶段才交付的功能不要求提前成功。各阶段须完成当期 AC、独立审查和适用人工核验。

VC11 与 VC12、VC14 与 VC18 只有逻辑上的并行关系，实际写入始终串行。VC18 用 VC13 模板独立验收，最终联调才依赖 VC14 的预览和交付。各 UI 步骤另依赖对应设计确认，见第 4 节。

## 2. 施工起点与检查约定

- 方案基线为 `e66b111c9`，规划时工作树为 `coding-agent/upgrade-p0` @ `b71e69955`。`GenerationLoop`、`ChatManager`、`ChatToolFactory`、测试目录 `eval/`、B01/B06 和旧计划已有未提交内容。开工时复查 `git status --short`、`git diff` 及未跟踪文件，隔离用户改动。不得整体暂存或覆盖。旧 Python 题、旧编号和历史测试统计不计入新基线。新夹具放在独立的 `F/vibe/`。
- 复用 [VC01–VC08 实施记录](coding-agent-optimization-plan.md)、[现有验收路径](coding-agent-verification.md) 与 [GenUI 联动样例](genui-live-prototype-verification.md)。`CodingRun.kt` 已有 `verificationCriteria`。`AppDatabase.kt` 当前版本为 40，开工按实际版本迁移。`CodingRecoveryTools.kt` 提供 `workspace_environment`。`WorkspaceReadTools.kt` 的预算为 8 MiB、10,000 条目。现有 JNI 执行样例不能证明手机已具备离线编译器。
- `A` = `app/src/main/java/heizige/kk/khatkit/app`，`C` = `A/feature/chat`，`G` = `A/feature/genui`，`T` = `A/core/data/ai/tools`，`D` = `A/core/data/db`，`W` = `workspace/src/main/java/heizige/kk/khatkit/workspace`，`E` = `app/src/test/java/heizige/kk/khatkit/app/feature/chat/eval`，`F` = `app/src/test/resources/coding-agent`。省略 `.kt`，带 `*` 的新文件族在派工时收窄到具体文件。每项含对应模块同包 `src/test` 测试。新增测试名是拟定名。
- 下文 `U` 仅授权外部 UI worker 写 `C/components/ui/CodingRunPanel`、该项点名的界面文件、`app/src/main/res/values/strings.xml` 和 `values-zh/strings.xml` 以及相应 UI 状态测试。接口由非 UI 写入者在交接前固定。跨包接线、依赖变更或未列出的文件先更新范围。一次仅交给一个写入者。

各卡「检查」引用以下完整命令。`J(类名)` 把 `TestName` 替换为该卡测试类名，确认命中用例数、跳过数和报告，零用例不能通过。`R` 用 VC10b 建立的固定题集，每次保留独立输出。候选文件暂存后再做缓存区检查。

```bash
# K · 每张编码卡，包含每次外部 worker 返回后的协调者独立复跑
./gradlew :app:compileDebugKotlin --max-workers=2
./gradlew :app:testDebugUnitTest --max-workers=2
./gradlew lint --max-workers=2
git diff --check
git diff --cached --check

# J · 定向 JVM 测试
./gradlew :app:testDebugUnitTest --tests '*TestName' --max-workers=2

# X · 跨模块和阶段出口
./gradlew :workspace:testDebugUnitTest :ai:testDebugUnitTest --max-workers=2

# W · 真实 WASM 及 GenUI 宿主相关回归
./gradlew :khatkit:testDebugUnitTest :khatkit-ui:testDebugUnitTest --max-workers=2

# R · 阶段出口及日常回归，强制产生本轮记录
./gradlew :app:testDebugUnitTest --tests '*VibeCoreSuiteTest' --rerun-tasks --max-workers=2
```

## 3. 工单与验收条件

### 01 · VC10a　先交 B01 的最小执行路径

**目标与范围**　沿 `C/helper/{ChatToolFactory,ChatManager}`、`A/core/data/ai/GenerationLoop` 只提取必要调用入口，测试驱动、事件导出与外部判分放在 `E/Vibe*`、`F/vibe/B01/`。首个实现提交只覆盖这个失败修复样本和所需证据。

- [ ] 仅测试可传任务、工作副本、模型配置引用、审批策略、预算、固定响应和时钟。走生产工具、变换与审批。同一输入重复两次，归一化后的决策序列相同，普通聊天审批不变。
- [ ] MoonBit 购物车先实测舍入边界失败，再跑公开与隔离隐藏断言，核对原测试哈希。模型只看到副本。即使自述成功，只要检查失败、测试被弱化或证据缺失就不能通过。
- [ ] 每次独立输出 `manifest.json`、`events.jsonl`、`changes.diff`、`checks.json`、`result.json`。核对事件序号严格递增、任务和轮次 ID、时间、类型、引用与替身标记。清除凭据、私有路径和无关聊天。注入非零退出、拒绝、超时、断网、缺日志，逐一定位停止点。

**检查**　`J(VibeEvaluationTest)`、`K`、`X`，在隔离 B01 工作副本执行 `moon test` 并记录修复前后退出码。

### 02 · VC10b　冻结本机题集和实模基线

**目标与范围**　`E/Vibe*`、`F/vibe/B02/` 至 `F/vibe/B11/`、`docs/eval/vibe/`。在相同生产调用路径增加可重置样本和逐题报告。外部实模只用已授权的配置及预算。

- [ ] B02 故意引入 MoonBit 类型错误，保留诊断、修复及 `wasmi` 对账单分组的边界断言。B06 初检失败后注入长日志并触发真实压缩，重建后核对目标、目录、失败、会话、变更和下一步，继续回归。仅生成日志文件不算压缩。
- [ ] 分开保存固定替身与实模 B01、B02、B06。补跑 E05 修改→失败→修复→通过，E08 压缩→中断→核对→继续，核查调用 ID 与副作用次数。失败尝试也归档，实模不可用时保留缺口。
- [ ] 11 题全部能独立重置和判分，含初始脏文件、题面、限制和预期产物。B03 对比定义和引用清单，B04 只用祖先规则且改后重读，B05 保留暂存、未暂存与未跟踪内容，B07 中断后唯一标记只写一次，B08 缺插件零写入，B09/B10 按下文交互验收，B11 用已知回归与正确重构核对命中、误报和只读哈希。核心无 Node/Python 依赖。

**检查**　`J(VibeBaselineTest)`、`K`、`X`、`W`、`R`。B02 副本执行 `moon check`、`moon build --target wasm`，另核对宿主执行结果。原生进程回收和手机编译耗时单列设备证据。

### 03 · VC11a　按版本记录真实验收

**目标与范围**　`C/data/{CodingRun,CodingRunRepository,CodingVerification*}`、`C/helper/{CodingRunManager,CodingVerification*}`、`T/{CodingTaskTools,WorkspaceCommandTools}`、`D/{entity/CodingRunEntity,dao/CodingRunDAO,AppDatabase,AppDatabaseFactory,migrations/Migration_*}`、对应 `app/schemas/`。`U` 接任务行与详情，数据由 `C/ChatViewModel` 提供。

- [ ] 依据用户要求、项目说明及脚本填充必需与可选的编译、单测、交互和人工检查。保留 `COMPLETED` 为本轮结束，单列 `NOT_RUN / RUNNING / PASSED / FAILED / PARTIAL / BLOCKED`。解释类请求不强制构建。
- [ ] 绑定目标修订、执行端、目录、输入与工具链指纹、会话、退出码、断言和日志。必需清单非空且当前结果全部通过才可通过。进程未结束、零退出零用例、跳过、缺日志或未知退出码都不能误判。脏文件改动即使 HEAD 相同也使相关证据过期，影响不明则全量重验。
- [ ] 先兼容读再写。旧任务默认 `NOT_RUN`，显式迁移保留原 ID、分支、工具名和审批归属。覆盖旧库、切分支、历史审批、备份缺日志与快照。读取异常停止新格式写入，保留原库。

**检查**　`J(CodingVerificationTest)`、`J(CodingRunSchemaTest)`、`K`、UI Check。设备升级另记，SQL 对比仅作 JVM 证据。

### 04 · VC11b　按任务授权和自动修复

**目标与范围**　`C/helper/{CodingRunManager,ChatManager,ChatToolFactory,CodingRepair*,CodingApproval*}`、`C/data/CodingRun*`、`A/core/data/ai/GenerationLoop`、`T/{WorkspaceTools,WorkspaceCommandTools,CodingTaskTools}`，`U` 接授权、停止与阻塞原因。

- [ ] 默认沿用原审批。用户按任务开启后，只放行绑定范围内的受控读写、可信离线 MoonBit 检查、本地测试和静态预览。跨界、联网、推送、破坏性动作必须审批。无法确认隔离的命令继续审批，禁止按 Shell 前缀放行。撤销、换项目和切分支后不继承。
- [ ] 先复现故障、单列无关失败，修改后等最小相关检查真实结束，将首个可操作错误、代码及上次尝试交回模型，最后跑必需回归。覆盖失败后通过、MoonBit 报错自愈和模型请求删除失败测试。未经用户确认不得删减标准，保留失败历史。
- [ ] 同一问题最多 3 轮，无有效修改且同错连续 2 次即停，A/B 震荡也受任务默认总上限 6 轮约束。Token、费用任一达限即停。审批拒绝、环境缺项、未知副作用先阻塞，不空耗轮次。保留文件、最后失败和已用预算，待用户决定继续。

**检查**　`J(CodingRepairTest)`、`J(CodingApprovalTest)`、`K`、`X`、UI Check。复跑 B01、B02、B05、B06，与 03 合查原方案的八种情形。

### 05 · VC12　续扫大仓库

**目标与范围**　`T/{WorkspaceReadTools,WorkspaceSearch*}`、`WorkspaceReadToolsTest` 与 `WorkspaceSearchCursorTest`。保留 Kotlin 路径，无需安装 `rg`。

- [ ] 生成超 8 MiB 和超 10,000 条目的两组固定仓库。修复前后均从根查 `class WorkspaceCommandManager(`，过滤 `**/*.kt`、区分大小写、`offset=0`、`limit=20`。续扫最终命中定义，再核对调用位置、无重漏及前后文件哈希。
- [ ] 兼容匹配行 `offset`，另给 `scan_cursor`、`complete`、跳过摘要及 `stop_reason`。绑定根、查询、过滤及索引版本，目录变动或条件不符要求重查。未扫完明确提示范围，禁止据此断言全仓不存在。
- [ ] 优先规则、构建文件与源码，遵守忽略配置并保留显式读取。覆盖中文名、超大单文件分段或明确跳过、无 `rg`、字面默认与显式正则。记录首命中、完整耗时、扫描字节及峰值内存。失效时退回有界搜索并保留诊断。

**检查**　`J(WorkspaceReadToolsTest)`、`J(WorkspaceSearchCursorTest)`、`K`、`X`、`R`。M1 出口对照 B03、B04 和 VC11 修复轨迹。

### 06 · VC13　离线初始化与缺项降级

**目标与范围**　`T/{CodingRecoveryTools,WorkspaceTools}`、`C/data/CodingEnvironment*`、`C/helper/{CodingProject*,ChatToolFactory}`、`app/src/main/assets/coding-projects/`，`U` 接任务详情的环境、步骤和初始化确认。静态模板前端交外部 worker。沿用现有工作区和 WASM 宿主。

- [ ] 探测架构、空间、版本、缓存、`moon`、`wasmi` 和项目清单。分别显示程序存在、缓存可用、示例成功、目标可构建。先核对 Android ABI 对应的离线工具链来源和宿主接口，缺失即列阻塞项，不能用桌面已有产物代验。
- [ ] 在离线、无 Node/Python 的新工作区，分别生成最小静态项目和 MoonBit 源码、启动说明与重复检查，能打开前者并编译执行后者。写入走已有哈希校验与编辑日志。拒绝、断网、取消、空间不足、同名目录均保留原文件，恢复时只补缺失步骤。
- [ ] B08 缺外部运行时时显示缺项、可做的静态检查、未验证范围及插件或远程选项。不得擅自安装、切主机或写入。

**检查**　`J(CodingProjectInitTest)`、`K`、`X`、`W`、UI Check。在新建 MoonBit 副本执行 `moon check`、`moon test`、`moon build --target wasm`，核对 `wasmi` 断言并记录设备离线过程。

### 07 · VC14a　预览、反馈与上一版恢复

**目标与范围**　`W/WorkspacePreview*`、`C/data/{CodingPreview*,CodingChangeFileRepository,CodingChangeRepository}`、`C/helper/{CodingPreview*,CodingRunManager}`、`C/ChatViewModel`，`U` 加 `C/components/ui/CodingPreview*`。参考 `WorkspaceCommandManager` 和 `WorkspaceFileEditorPage`，不放宽普通命令锁。

- [ ] 会话绑定任务、分支、执行端、工作区和项目根。记录 `STARTING → READY → STOPPED / FAILED`，启动也可失败。只加载确认的本机资源，不继承特权桥。加载成功且无致命异常才能就绪，记录控制台、版本、耗时。页面就绪与交互断言独立。
- [ ] 生成结束、关面板、切日志、后台返回不误停或重启预览。刷新只用当前版本，主动停止释放资源。用户可附截图或一句话继续当前任务，核对项目身份和原分支，重试不重复提交。
- [ ] B09 在第一版验收时记录受控文本快照和清单。第二版可一步恢复上一版并刷新预览，保留账目数据。写前核对整组哈希，用户后改、缺快照、空间不足或归属不明时停止并提示，写入中断可核对恢复。P0 仅覆盖该受控范围，跨轮版本胶囊、Shell 与二进制差异由 P1 的 VC17 承接。

**检查**　`J(CodingPreviewSessionTest)`、`J(CodingPreviewRestoreTest)`、`K`、`X`、UI Check。实际操作关面板、重进、回退、冲突、停止。

### 08 · VC14b　视觉自查和报错自愈

**目标与范围**　`C/helper/{CodingPreview*,CodingRepair*,ChatManager}`、`C/data/CodingPreview*`、`F/vibe/B09/`，`U` 加 `C/components/ui/CodingPreview*`，前端样例由外部 worker 处理。

- [ ] 仅视觉模型、用户已开启并授权发送时，提交项目首屏低清图、视口和有限控制台摘要。关闭、纯文本或资源不足时说明跳过，继续提供源码与导出。注入白屏、遮挡、截断与窄屏溢出，自动布局修复最多 2 轮，同时服从 VC11 总预算。过期截图不能判新版本通过。
- [ ] 未捕获异常、白屏和交互断言失败回到同一任务，记录诊断、修复和复验。持续失败能停止、保留源码和日志。用真实视觉模型留存故障前后对照。
- [ ] B09 空目录建记账页，跨月录入 12.30、7.70，刷新合计 20.00。预览反馈要求按月筛选，检查月内金额、切回全部及旧数据。验证回退再恢复交付版本。记录首次可交互和第二轮修改耗时、审批次数。

**检查**　`J(CodingPreviewRepairTest)`、`K`、UI Check。设备实际触摸、重载、错误注入及视觉自查逐项记录。

### 09 · VC14c　按清单导出

**目标与范围**　`C/helper/CodingExport*`、`C/data/CodingExport*`、`C/ChatViewModel`，`U` 加 `C/components/ui/CodingExport*` 和 `CodingPreview*` 的导出入口。

- [ ] 用户预览源码、资源、测试和说明清单，自选目标并确认重名。默认排除凭据、日志、缓存、内部快照与项目外文件。清单与写入之间源文件变化要求重审，取消或失败保留原目标。
- [ ] B09 在另一空目录解包，按说明直接离线打开，重新录入、刷新、筛选并对照清单。能脱离宿主运行，无需开发服务器。

**检查**　`J(CodingExportTest)`、`K`、UI Check。对照解包前后相对路径与哈希，附独立浏览器交互记录。

### 10 · VC14d　GitHub 接力

**目标与范围**　`C/data/CodingGitHub*`、`C/helper/CodingGitHub*`、`C/ChatViewModel`，`U` 加 `C/components/ui/CodingGitHub*` 和 `CodingPreview*` 的推送入口。先核对现有受保护存储的宿主访问范围。`khatkit` 的 `SecretRepository` 为卡片内部实现，禁止借用卡片身份。若需扩展共享存储接口，先列明具体范围。

- [ ] 支持新建私有或公开仓库、推送到指定分支。展示目标、可见性、分支和 VC14c 清单，每次外部写入须显式批准。拒绝零写入，清单变化重新确认。仅使用受保护凭据引用，模型、日志、导出包及提交内容无 Token。
- [ ] 覆盖权限不足、分支冲突、断网及结果未知。禁止强推，重试先查远端。另经用户授权后，仅向指定测试仓库分支推送，从新目录拉取，对比提交与清单，按说明运行 B09。模拟响应和本仓文档推送均不能代验。

**检查**　`J(CodingGitHubDeliveryTest)`、`K`、UI Check。获授权后执行 `git ls-remote --heads <测试仓库URL> <分支>`、`git clone --single-branch --branch <分支> <测试仓库URL> <新目录>`，留存脱敏结果。

### 11 · VC18　从分账原型转成可维护项目

**目标与范围**　`G/data/{GenerativeUiBindings,GenerativeUiSpec,GenerativeUiExport*}`、`G/helper/GenerativeUiExport*`、`F/vibe/B10/`。`U` 加 `G/GenerativeUiCard`、`G/GenerativeUiExport*` 和 `app/src/main/assets/coding-projects/genui/` 前端模板。只消费既有节点、字段和表达式。

- [ ] 输入、计算、列表和按钮可生成 HTML/CSS/JS、样例测试与启动说明。先列不支持的宿主动作，由用户选择替代或保留原型。取消无写入，历史只读状态不变。保留来源版本，转换后以工作区源码为准，二次转换不得覆盖手改。
- [ ] B10 比较原型和独立页面。268、18%、3 人得到小费 48.24、总计 316.24、人均 105.41。再改四人得到 79.06，保留自定义项。核对空值、零人数、小数输入与原型两位小数规则，无旧值残留、NaN 或 Infinity。

**检查**　`J(GenerativeUiBindingsTest)`、`J(GenerativeUiExportTest)`、`K`、`W`、UI Check。离开宿主演算同组输入，最终联调再接预览、导出和 GitHub 清单。

### 12 · P0 联合验收

**目标与范围**　验收候选提交，仅读实现和测试，写 `docs/eval/vibe/` 的脱敏报告及 `docs/manual-verification.md` 对应章节。发现缺陷退回所属卡。

- [ ] 用同一候选版本重跑 11 题，逐题对照 M0、M1，记录失败原因、退化与缺项。B09 从空目录到两种交付均能运行，B10 从转换到再次修改、预览和导出均保留自定义项。覆盖普通问答、群聊、旧消息、审批和分支切换回归。
- [ ] 汇总提交、真实单测、lint、实模 E05/E08、设备交互、GitHub 拉取以及回退记录。每次尝试保留版本、预算、退出原因、证据引用、哈希、耗时、费用、Token、审批与额外干预次数。缺测量标缺失。误报通过、用户修改丢失或未经确认重复副作用必须加回归并复测。
- [ ] 卡 01–11 的 P0 条件均通过，Reviewer 复查通过，适用的人工结果均已确认才进入 P1。B07、B11 等后续增强场景仍须实跑并公开失败原因，不能借后续排期豁免 P0 已承诺的保护。任何 P0 必需证据缺失时停在相应卡。

**检查**　`K`、`X`、`W`、`R`，核对原始结果与报告一致性。验证停止重试、检索降级、关闭预览、冻结冲突写入及兼容读，均能保留原文件与历史证据。

## 4. 执行、审查与交接

1. **派工**　确认后按表在 `team-sync` 登记依赖、目标、文件、独立 AC 和命令。每次启动前核对可写清单、工作树和前置状态。非 UI 工作与独立 Reviewer 沿用会话模型配置 `gpt-6.1-sol / xingchi / max`，不指定其他模型替代。界面、前端、视觉交外部 `claude-ui "<单项任务>"`，复杂预览、交互和视觉用 `claude-ui-pro "<单项任务>"`。禁止通过 `spawn_agent` 指定 Claude。
2. **单写入者**　混合卡先完成非 UI 接口与测试，交回写权限后再派一个 UI 子任务。每次传入一个完整目标、限定文件、当前版本、确认图与规范、逐项 AC、必须执行的具体命令和禁止项。要求 worker 自行修改文件并返回改动文件清单、检查结果和未验项，不得自行提交、推送或操作设备。协调者和其他 worker 同期只读。
3. **UI Check**　卡 03、04、06–11 及相关执行卡分别登记。实施前确认对应页面和状态图、归档 `ux.md` 和确认记录，生成并校验 `design.md`。依次读 `../Mochi/llms.txt`、`../Mochi/docs/zh_CN/guide/application-integration.md`、`design-principles.md`。沿用 Mochi 任务行、详情和 GenUI 入口，英文与简中资源同步。每次按 AGENTS.md §7 检查禁用导入、系统栏、圆角和硬编码。
4. **复核与证据**　worker 返回后协调者核对 `git status --short`、`git diff`、新增文件全文及基线差异，独立复跑 `K` 和所属卡的定向检查。每卡及每个 run 用 `team-sync` 关联产物、版本、SHA-256、命令、退出码、测试文件和实际通过/失败/跳过数，逐 AC 回报并读回核对。任何未执行项保持待验。独立 Reviewer 对冻结差异、测试、UI Check 和逐项证据审查。拒绝时记录位置、复现和影响，原卡返工后绑定新版本，重跑受影响检查并复审，保留历次结论。
5. **提交**　每个可独立说明的改动仅暂存具体文件，检查暂存区后中文提交，按仓库规则推送 `origin/main`。推送被拒即报告，不强推。APK 只走 GitHub Actions `Build APK`，本地禁止 assemble。不代操作设备，除非用户明确授权。真实模型、截图外发、测试仓库写入分别核对授权。

### UI 手动验收与证据

- **改动点**　交付时按 [手动验收规范](manual-verification.md) 补最终 `file:line`、对应卡号、改动行为和候选提交。
- **复现路径**　启动 → 已绑定 READY 工作区的助手 → 普通单聊 → 编程任务行 → 详情，依次进入检查、环境、预览、导出与推送。VC18 从分账原型的转换入口进入。另用未绑定助手、历史只读消息和群聊核对入口隔离。
- **预期结果**　逐项勾选卡内可观察行为。03–04 查未运行、执行中、通过、过期、拒绝与熔断。06 查空目录、离线、缺项、冲突。07–08 查加载、异常、反馈、日志切换、回退和停止。09–10 查清单、取消、重名、失败重试和成功。11 查转换、替代选择、输入联动与手改保护。
- **边界**　覆盖窄宽屏、深浅色、三种外观、玻璃开关、大字号、减弱动效、键盘、预测性返回和后台恢复。由用户提供本版运行截图和操作记录，Reviewer 按同状态、视口与主题逐对比对确认图和实际图，核对 `design.md`、`ux.md`、交互与差异复测。缺图或未操作的行保持待验。
