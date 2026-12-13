# KhatKit 编程 Agent 与 Vibe Coding 交接

2026-12-13 · 代码快照 `58a2e9ae2` · Agent Team `vibe-p0`

**P0 已验收 3/12，下一项是 VC11a 的设备与界面验收。** VC11b 已推送审批、修复轮次和用量三个专项，父工单仍等待 VC11a。接手时保留这些实现与退回记录。P0 全部通过后才能进入 P1。

## 从哪里接手

用户已确认 [实施计划 v1](khatkit-agent-vibe-plan.md)，后续常规实施无需重复确认。计划首页保留了起草时的“待用户确认”，看板 `PLAN` 已完成。先读 [AGENTS.md](../AGENTS.md)，再看原工作树 `docs/khatkit-agent-vibe-coding.md` §3、§5–§8 及计划中对应工单。

| 本机目录 | 用途 |
| --- | --- |
| `KhatKit` | 原工作树，保留用户在做的改动。需求原文、`.agent-team/` 证据、看板脚本和 qbot 都在这里。不要切换分支或恢复旧 stash。 |
| `KhatKit-vibe-m0` | 同级隔离工作树，分支 `coding-agent/vibe-m0`。在这里修改源码、检查、提交。交接文档写入前，HEAD、main 与远端 main 均为 `58a2e9ae2`。 |

若只有远端检出，需另取原工作树的需求原文与本地证据归档。下列只读命令在原工作树执行。不要直接运行 `.agent-team/vibe.cjs` 的主程序，它含初始化逻辑。

```bash
git worktree list
git -C ../KhatKit-vibe-m0 status --short --branch
git -C ../KhatKit-vibe-m0 log -5 --oneline
git ls-remote origin refs/heads/main
node -e 'const d = require("./.agent-team/vibe.cjs").sync("read"); console.table(d.tasks.map(t => [t.taskId,t.status,t.acceptance.agentPassed,t.acceptance.agentTotal,t.blockedReason]))'
```

## 工单和证据

以下证据文件均相对原工作树 `.agent-team/`。进度按实施计划第 01–12 项计数，计划和交接文档单独跟踪。

| 工单 | 看板状态 | 已交付与证据 |
| --- | --- | --- |
| VC10a | 完成，4/4 | `465a26afb`、`4d8a2f537`，B01 回放、MoonBit 独立判分与脱敏。`VC10a-r2.md` |
| VC10b | 完成，4/4 | `20d8e65a8`、`948d0d06c`，11 题本机基线、压缩恢复和 WASM。`VC10b-r2.md` |
| VC12 | 完成，4/4 | `63a65f3b4`、`a2ac4bba0`、`e11d3291a`，大仓库续扫、分页和队列修复。`VC12-r3.md` |
| VC11a | 阻塞，4/5 | `1f84ffc48`，验收结果绑定版本、分支审批隔离、Room 40 → 41。`VC11a-r7.md` |
| VC11b | 排队，父卡 0/5 | 三个专项已分别复审，详见下表。界面与完整修复流程仍待验收。 |
| VC13、VC14a–d、VC18、P0 总验收 | 排队 | 等待前置工单，按计划第 06–12 项实施。 |

M0 的 11 个回放测试均执行成功，业务判分为 **8/11**。B03 搜索不完整，B09 缺预览，B10 缺转换。VC12 的 B03 已复测命中定义和调用，记录在隔离树 `app/build/reports/vibe/B03/91391cf2-5516-4553-9ace-25605d0966f9/`。M1 出口仍需在同一候选版本完整重跑 11 题。脚本回放与真实模型 E05/E08 分开记证据。

## 下一步

### 1. 补齐 VC11a 的 UI Check

按 [手动验收清单](manual-verification.md#vc11a任务检查与审批归属待手动验收) 进入绑定就绪工作区的助手 → 普通单聊 → MoonBit 修复任务 → 编程任务行 → 任务检查。准备升级前的旧记录和待审批消息。

- 收集确认图、`ux.md`、`design.md`、同一候选版本的运行截图、操作记录及设备升级结果。为每份证据记录提交号、设备、主题和视口。复用新版本时重新核对受影响的状态。
- 核对旧任务打开、未运行与本轮结束、日志缺失、进程未结束、文件变化导致结果过期，以及切换分支后审批归属。覆盖清单中的主题、字体、返回和屏幕边界。
- 默认由用户提供设备证据。仅在明确授权后代操作设备。APK 只用 GitHub Actions 的 `Build APK`。缺失项保留待验，由独立 Reviewer 核对后逐项更新看板。

### 2. 接续 VC11b

| 已推送提交 | 行为与验证范围 | 证据 |
| --- | --- | --- |
| `a17345ae7` | 按顺序恢复工具批次，拒绝时整批暂停，重开后恢复审批归属。 | `VC11b-approval-r3.md` |
| `a8da9e101` | 同输入连续同错 2 次、单问题 3 轮、任务 6 轮时停止。复核跨命令切换、丢失会话、同批写入与队列暂停。 | `VC11b-repair-r4.md` |
| `58a2e9ae2` | 逐请求计量，异常断流保留已知 Token。设置预算后停用未计量的自动记忆提取、压缩和标题生成。 | `VC11b-usage-r2.md` |

先从 `app/src/main/java/heizige/kk/khatkit/app/` 下的 `feature/chat/helper/ChatToolFactory.kt`、`ChatManager.kt`、`CodingRunManager.kt` 及 `core/data/ai/tools/WorkspaceTools.kt` 核对审批入口。按计划第 04 项继续。

1. **任务授权**。默认沿用原审批。显式开启后只放行任务绑定目录内的受控操作。验证撤销、换项目、切分支和旧审批恢复。无法证明隔离的命令继续审批，禁止按 Shell 前缀放行。联网、推送、破坏性操作和降低测试标准须经确认。
2. **修复循环**。先复现，区分无关失败。等待最小相关检查退出，再把首个可操作错误、相关代码和上次修改交回模型。最后复跑全部必需检查。补齐删除失败测试、用户决定继续、失败历史和预算保留等场景。
3. **预算与界面**。在 `feature/chat/data/CodingRunRepair.kt` 和 `CodingRunRepository.kt` 核对上限设置与恢复，再接授权、撤销、停止及阻塞原因。当前缺权威模型费用来源，启用费用上限而费用未知时暂停。异常断流已测，缺 `Finish` 帧但流正常结束尚未测。模型切换和自动记忆提取仅做过静态复核。
4. **验收**。复跑 B01、B02、B05、B06 和计划要求的八种情形，再执行 M1 全套对照。VC11b、VC12 通过后进入 VC13。VC13 完成后可安排 VC14a 和 VC18，VC14a 后接 VC14b 与 VC14c，VC14c 后接 VC14d。最终汇合 VC14b、VC14d、VC18。

## 复跑和交付

在隔离工作树根目录运行。定向与全量测试会更新同一报告目录，每轮先保存 XML 再切换范围。

```bash
export KHATKIT_NATIVE_LIB="$PWD/khatkit-core/target/debug/libkhatkit_core.so"
./gradlew :app:testDebugUnitTest --tests '*CodingApprovalTest' --tests '*CodingRepairTest' --tests '*CodingVerification*Test' --tests '*CodingRunRepositoryTest' --max-workers=2 --offline --quiet
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :workspace:testDebugUnitTest :ai:testDebugUnitTest lint --continue --max-workers=2 --offline --quiet
./gradlew :app:testDebugUnitTest --tests '*VibeCoreSuiteTest' --rerun-tasks --max-workers=2 --offline --quiet
git diff --check
git diff --cached --check
```

`58a2e9ae2` 的编译通过，app 1,438 项中跳过 3 项，workspace 32 项、ai 260 项，合计 **1,727 通过、3 跳过、0 失败**。组合命令因 lint 退出 1。五个模块的既有错误共 222 项，app 175、oauth 3、khatkit-ui 14、search 23、yunx-parser 7。按模块核对 `build/test-results/testDebugUnitTest/` 与 `build/reports/lint-results-debug.xml`，新增错误单独追踪。涉及 WASM 或 GenUI 宿主时按计划补 `:khatkit:testDebugUnitTest` 和 `:khatkit-ui:testDebugUnitTest`。

- 单写入者，其他成员可并行只读分析和复审。非 UI 优先按用户指定的 `gpt-6.1-sol / xingchi / max` 配置。前序会话已允许使用 `gpt-6.3-astra`。UI 仅交外部 `claude-ui`，复杂交互或视觉用 `claude-ui-pro`，禁止通过 `spawn_agent` 指定 Claude。
- 每次只派一个自包含的 UI 任务，写清目标、文件范围、验收条件、必跑命令和禁止项，要求返回改动文件与验证结果。协调者复核差异和新文件，独立复跑编译、单测和 lint。遵守 Mochi 规范和英中资源要求，补四段手测清单。
- 原工作树的 `.agents/skills/team-sync/scripts/sync.mjs` 使用 `team-id=vibe-p0` 和原工作树的 `.agent-team`。先登记任务与执行，再绑定版本、产物摘要和各项证据。独立复审退回后保留原记录，返工并复审。专项完成不自动关闭父工单。
- 每个独立改动只暂存具体路径，检查暂存区，中文提交并推送 `origin/main`。如远端有分歧，停止推送并报告，禁止强推。禁止本地组装 APK。
- 每个业务工单完成后在原工作树调用一次 `sh .agent-team/qbot.sh 'KhatKit 工单号、完成结果、提交号'`。VC10a、VC10b、VC12 已通知。VC11a 和 VC11b 尚未发送完成通知。
