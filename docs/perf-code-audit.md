# 性能与代码精简审计

日期：2026-12-12。工作树：`wt-perf`，分支：`codex/perf`。
基线：`c73cb0cb2ae05041fd6753455286efddef2206da`。范围为聊天渲染与列表；
不改变 UI 结构、文字、资源、依赖、持久化、导航及业务动作。

## 基线与统计口径

```bash
git ls-files '*.kt' | wc -l
# 1843
git ls-files -z '*.kt' | xargs -0 cat | wc -l
# 修改前 309408，修改后 309384
```

仅统计 Git 跟踪的 Kotlin 源码，包含测试，不递归进入 submodule，不计生成源码。
`xargs wc -l | tail -1` 在分批执行时只代表最后一批，不能当全仓总行数。
本轮未增删 Kotlin 文件，修改后仍为 1843 个。

修改前连续执行两次，期间没有源码改动，没有 clean。统一使用：

```bash
/usr/bin/time -p bash /home/heizige/文档/.codex-work/kkbuild.sh :app:compileDebugKotlin
```

| 阶段 | 包装脚本 real | Gradle 自报 | 结果 |
|---|---:|---:|---|
| 基线第 1 次 | 168.36 s | 1m 9s | 成功；145 个任务执行，建立本工作树输出与配置缓存 |
| 基线第 2 次 | 11.68 s | 889 ms | 成功；140 个任务最新，`:app:compileDebugKotlin UP-TO-DATE` |
| 修改后编译 | 17.23 s | 17 s | 成功；3 个执行、138 个最新，含修改后的 app 编译 |

日志分别位于 `/tmp/khatkit-perf-baseline-1.log`、`/tmp/khatkit-perf-baseline-2.log`、
`/tmp/khatkit-perf-after-compile.log`。real 包含共享构建锁等待、启动等开销，
不等于 Kotlin 编译耗时；首次与第二次的差值来自缓存/构建状态，不能归因于本轮优化。
没有采集真机帧时间、分配量、重组次数或 Compose compiler stability report，
下面均为源码可确认的重复工作与稳定性风险，不声称量化运行时收益。

## Compose 稳定性与重组风险

路径前缀均为 `app/src/main/java/heizige/kk/khatkit/app/`。

| 文件 | 基线发现 | 处理 |
|---|---|---|
| `core/ui/components/message/ChatMessage.kt` | 操作区每次重组执行全文拼接/正则替换；正文三个分支重复正则调用 | 按 parts/role/regexes、text/role/regexes 分别缓存，合并正文转换 |
| `core/ui/components/message/ChatMessageTools.kt` | 整个 tool 或 loading 变更触发输入/输出重解析；图片每次筛选；每道已回答问题重复解析同一答案 | 解析按 input/output/answer 缓存；图片按 output 缓存 |
| `core/ui/components/message/ChatMessageCot.kt` | 分组含 chart JSON 解析，但调用方已 `remember(parts)` | 保留；parts 更新时重新分组才能保留流式内容顺序 |
| `core/ui/components/message/ChatMessageSelection.kt` | 菜单筛选发生在 snapshotFlow 更新中；不是每次 Compose 重组；toolbar/contextMenu 已 remember | 保留现有会话与协程清理，不改选择时序 |
| `feature/genui/GenerativeUiCard.kt` | spec 已按 output 缓存；配置重复构造，回调捕获整个 tool | 配置 remember；回调只捕获 toolCallId 和当前 action host |
| `feature/chat/ChatList.kt` | 正常列表已有 node.id key、role contentType；预览已有 id key，缺 contentType；预览过滤已后台 produceState | 仅补预览 role contentType，不重复拷贝消息列表 |
| `feature/chat/ChatDrawer.kt` | hits 已 remember/groupBy；搜索列表已有复合 key，命中/标题行共用默认 null 类型 | 补 message-hit/title-fallback contentType |
| `feature/chat/ChatPage.kt` | completionProviders 已 remember；messageNodes.map 位于用户更新回调内，不在重组时执行；存在零引用旧包装 | 删除死代码，不缓存事件内的列表映射 |
| `feature/chat/ChatWelcome.kt` | 单个短 welcome lazy item；依赖实时 viewport、语言资源、模型能力；没有 JSON/大列表转换 | 保留；字符串、主题、布局不能冻结成仅首次读取 |
| `feature/chat/components/ai/ChatInput.kt` | quickMessages 已 remember；命令提示直接读取 TextFieldState 并每次构造列表 | derivedStateOf + structuralEqualityPolicy，使相同提示结果不传播文本/光标变化 |

`app/compose_compiler_config.conf` 已声明 UIMessage/MessageNode 等稳定性契约；
本轮没有扩大白名单，也没有给含普通 List、可变 metadata 的类型添加 `@Immutable`。
普通 List/Map 与大模型作为参数仍可能触发重组，本轮只减少实际重复计算。
`ToolUIContext` 仍按 tool/loading 更新，因为 renderer 需要批准状态、耗时等最新字段；
耗时的 JSON 解析已独立，不再随这些无关字段重做。

## 应用与行为保持依据

1. 操作区文本仅依赖 `message.parts`、role、assistant.regexes；正文只依赖原文、role、regexes。
   `replaceRegexes` 实现只读取 assistant.regexes。三条正文分支沿用原先 USER/ASSISTANT scope，
   空行分隔、正则失败回退、流式尾部动画和段落拆分均保留。
2. 工具入参只依赖 input，输出内容/图片只依赖 output；loading、时间戳和批准状态不参与解析。
   `UIMessagePart.Tool.merge` 及 `StreamChunkHandler` 通过 copy/新列表更新输入、输出和正文，
   内容变化会使相应 remember 失效。未执行仍为 null，解析失败仍回落空 JsonObject。
3. ask_user 的 questions 直接按 input 缓存，避免先造 JSON 再作为下一层 key；
   已答 JSON 按 answer 缓存一次供所有问题读取，问题顺序、空答案回退、提交 payload 不变。
4. Generative UI 的 spec 仍按 output 缓存，NodeTreePage 的 root、只读判定和 420dp 视口不变；
   action host 或 toolCallId 改变会替换回调，配置值与原先逐次创建完全相同。
5. 命令提示的派生状态只依赖 draft、selection、editing 和 commands；
   失焦仍不展示命令提示，点击时仍对当前文本重新校验后执行，既有 120ms 异步补全流程不变。
6. 列表 key、排序、数据源与点击回调未改；contentType 仅限制可复用的组合槽类型，
   不参与消息身份或筛选。首页/设置/备份没有新的滚动容器或状态持有者。

## 代码精简与零引用证据

修改前使用 `git grep`；以下每个命令均只有定义一条命中，没有调用/读取：

```bash
git grep -n -w RoleTitlePlaceholder c73cb0cb2 -- '*.kt'
# ChatPage.kt:858，仅 private fun 定义
git grep -n -w MiuixMorphingBarSurface c73cb0cb2 -- '*.kt'
# ChatPage.kt:890，仅 private fun 定义
git grep -n -w TAG c73cb0cb2 -- app/src/main/java/heizige/kk/khatkit/app/feature/chat/ChatList.kt
# ChatList.kt:127，仅 private const val 定义（文件私有）
```

删除上述两个私有函数、常量及仅供死函数使用的两个 import；
另把 ChatMessage 三份正文正则替换合并成一个计算点。未删除公共 API、资源 key 或测试。
`git grep` 只用于确认私有符号；保留有 IDE `@Preview` 入口的函数，不把文本零引用等同死代码。

| 本轮修改的 Kotlin 文件 | 修改前行数 | 修改后行数 |
|---|---:|---:|
| ChatMessage.kt | 790 | 791 |
| ChatMessageTools.kt | 566 | 568 |
| ChatDrawer.kt | 630 | 639 |
| ChatList.kt | 987 | 987 |
| ChatPage.kt | 1070 | 1019 |
| ChatInput.kt | 944 | 951 |
| GenerativeUiCard.kt | 63 | 71 |
| 合计 | 5050 | 5026 |

## 已有实现与未做事项

- 备份：`BackupTabScaffold.kt:21` 已用 `MochiLazyCompactTitleScaffold`；
  ImportExportTab、ReminderTab 和 RemoteBackupTab 都是每个分组一个 item。
  WebDavTab/S3Tab 传入的 configuration、backupItems 在各自 item 内，
  远程文件 sheet 用独立 LazyColumn，文件名为 key；没有整页 Column + verticalScroll。
  静态分组数量少、顺序固定；远程文件行同构，默认 contentType 已可复用。不改 UI 结构。
- 不给所有函数机械添加 remember：字符串资源必须随 locale 变化，主题 token 必须实时读取，
  点击时才执行的预览 HTML、引用查找与更新消息列表无需在每个流式 chunk 提前计算。
- 不建立全局工具 JSON 缓存，不改分组 API 或消息模型，不增加跨消息生命周期的缓存。
  chart 分组在 parts 改变时仍重解析，若需继续优化，应先获得真实 profile 与专门的缓存边界。
- 欢迎页只有四个固定芯片；不为其廉价布尔判断添加状态。输入栏其他发送/ASR 状态仍按原路径读取，
  本轮没有调整业务事件、动画或焦点生命周期。

## 验证

- 修改前两次编译与修改后编译均成功，命令与耗时见上表。
- JVM 单测：`bash /home/heizige/文档/.codex-work/kkbuild.sh :app:testDebugUnitTest` 重跑成功，
  real 19.53 s；193 个 suite、1322 个用例，1316 通过、6 跳过、0 失败/错误。
  日志：`/tmp/khatkit-perf-unit-test-retry.log`；XML：`app/build/test-results/testDebugUnitTest/`。
  首次运行在启动 test 任务时 daemon 意外退出，未产生完整结果；日志没有确认退出原因。
  使用完全相同的包装命令串行重跑，没有修改源码、测试、堆大小或跳过失败用例。
- `git diff --check`：通过；没有改资源、版本目录、Mochi 或媒体选择器。
- 不执行本地 APK 打包、设备操作或推送；编译/单测不代表视觉与交互验证。

## 手动回归清单（待主人验收）

**改动点**：`ChatMessage.kt:250` 缓存预览、`:574` 复用正文转换；
`ChatMessageTools.kt:149` 缓存工具解析、`:325` 缓存问答；
`GenerativeUiCard.kt:33` 稳定参数；`ChatInput.kt:612` 派生命令提示；
`ChatList.kt:817`、`ChatDrawer.kt:498` 补列表内容类型。没有视觉/交互设计调整。

**复现路径**：启动 → 聊天首页 → 发送带正文、思考、工具结果及图片的回复 →
停止/完成生成 → 消息更多与文本选择；另打开 ask_user 多问题记录、Generative UI 交互卡；
输入 `/`、命令前缀、普通文本，移动光标并切换焦点；打开对话地图及抽屉消息搜索。
前提：有可用模型、上述工具记录及多个搜索命中；只读历史/分享中也查看生成卡。

**预期结果**：

- [ ] 流式正文、正则替换、段落气泡、最终全文预览与引用选择保持一致。
- [ ] 工具批准/拒绝、等待/完成、图片和耗时显示仍更新；多问题历史答案正确对应。
- [ ] 生成卡的表单、动作与只读限制一致，切换会话后动作归属正确。
- [ ] 命令提示随文本/光标/编辑模式变化；失焦不显示命令提示；点击执行前仍校验当前输入。
- [ ] 地图和抽屉搜索滚动、命中排序、点击跳转正确，标题兜底与正文命中不混淆。

**边界**：深/浅色、玻璃开/关、减弱动效、系统大字号、窄/宽屏；
展开工具、选择文字及打开动作 sheet 后做系统返回/预测性返回。
语言切换、助手正则修改、无效工具 JSON、无模型空会话、长回复与长搜索列表均需覆盖。
以上视觉与交互项未操作设备验证。

## Mochi 接入核对

| 接入项 | 本轮结论 |
|---|---|
| 单根主题、外观/玻璃分支 | 已接入的主题继续使用；修改处没有新增主题、外观或玻璃分支 |
| 系统栏、安全区、连续圆角、同心间距 | 不适用：仅计算缓存/槽复用/死代码删除，未改容器几何 |
| 标题、导航根、来源/侧推、系统返回 | 不适用：未调整页面、标题或导航行为 |
| 顶栏控件、navId/contentKey、按钮组 | 不适用：删除的是零调用私有函数，实际顶栏保持原实现 |
| 标签栏、多页面板返回 | 不适用：未改变面板或返回处理 |
| 分组、状态 chip、内容变换、高度动画 | 已接入的正文和工具组件继续原调用；未新增/替换任何动画所有者 |
| Overscroll、惯性、刷新、搜索 | 已接入：ChatList/ChatDrawer 原 MochiScrollDefaults 与滚动效果不变，只补 contentType |
| 按压、禁用、大字号、语义、触感、减弱动效 | 继续原组件，未修改交互参数；视觉/设备验收待上述清单 |
| 可选能力、废弃 API | 不适用：未启用 HDR、玻璃或引入废弃 API |
| 文案、视觉检查 | 没有改文案、图标、颜色、字阶或装饰 |
| 验证方式与未验证项 | 本地编译/JVM 单测按上节登记；没有设备与视觉验证 |
