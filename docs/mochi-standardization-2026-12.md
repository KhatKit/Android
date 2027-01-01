# Khatkit UI 变更文档 · Mochi 规范化

> 适用范围：具盒 Android 端，Kotlin / Jetpack Compose。日期：2026-12。
> 设计基线：[Mochi Design Spec](https://github.com/feice11/mochi-compose/blob/4f6b286569cf5019f4b7af9f9c3d777880e26034/docs/zh_CN/guide/design-principles.md)，
> 组件版本 `0.8.8-khatkit.1`。按本仓 `AGENTS.md`，Mochi 是唯一外观来源，Material 3 通过既有桥接承载兼容插槽，不恢复 Khromia。

## 2026-12-31 补充：聊天与多 Agent

### 改动点

下表以 `app/src/main/java/heizige/kk/khatkit/app` 为根目录。原有 CLI 传输、工具执行、模型调用与 `ChatManager` 不变。

| # | 入口 | 此次交互变化 |
| --- | --- | --- |
| 1 | `feature/chat/ChatWelcome.kt:174` | 两种欢迎布局都去掉文档、图片和写作建议及草稿回调。无模型时只留连接按钮；独立的小组件与市场推荐不受影响。 |
| 2 | `feature/chat/ComposerOptions.kt:64`、`:169` | 单个「选择模型」入口；用 `MochiPopoverButton` 的起始侧锚点、120ms 动效和 6.5 × 44dp 的限高滚动列表，模型名下一行显示服务商，当前项右侧打勾。 |
| 3 | `feature/chat/ChatPage.kt:527`、`ComposerOptions.kt:91`、`core/ui/components/permission/PermissionChecklist.kt:621` | 模型、思考、权限按序排列；从两个附件入口移除重复操作。普通聊天仍有多种附件、语音及搜索动作，保留加号。 |
| 4 | `feature/chat/ChatTitleBar.kt:40`、`ChatPage.kt:352` | 64dp 通栏和滚动收放；标题打开输入栏的同一菜单，右侧可新建和进入更多。CLI 保留终端与搜索快捷操作，不把终端输入转交聊天模型。 |
| 5 | `feature/chat/DrawerControls.kt:37`、`:71`、`ChatTabsMenu.kt:29` | 统一侧栏行、选中态和按压；子项展开用 Mochi 弹簧，箭头旋转，首次进入直接显示已保存的状态。 |
| 6 | `feature/chat/ChatDrawer.kt:266`、`DrawerControls.kt:61` | `workflow` 与聊天图标交叉淡化并轻旋，共用导航栈的侧推与返回。 |
| 7 | `navigation/ScreenRoutes.kt:130`、`feature/agents/MultiAgentPage.kt:139` | 使用 `multi-agent` 路由，合并原来的并行任务页；外部终端工作区与历史保留独立入口。 |
| 8 | `feature/agents/MultiAgentPage.kt:41`、`AgentPlan.kt:11`、`AgentBoardViewModel.kt:43`、`feature/chat/ChatPage.kt:227` | 角色卡、协作模式、输入、运行/停止、可折叠结果与采纳。采纳只回填草稿，不自动发送。 |

### 复现路径

1. 普通聊天 → 新会话。分别打开和关闭欢迎页小组件。配置支持及不支持推理的模型，准备列表长度大于七项、含同名模型的两个服务商。
2. 点击标题和输入栏「选择模型」；滑动 Chip 行 → 思考程度、权限；检查「＋」和「＋ → 更多」。再长列表上下滚动，打开更多 → 搜索或切换角色。
3. 打开侧栏 → 展开、折叠工作区，切换和关闭会话。先写一段未发送的草稿，再点侧栏底部工作流按钮。
4. 多 Agent → 新建两个测试角色 → 选择各自模型 → 勾选角色 → 输入不含私密信息的任务。分别试运行、停止、进入待审批会话、返回和采纳。真实任务会调用已配置的服务商，可能计费。

### 预期结果（待手动验收）

- [ ] 无建议输入行、无残留空位；无模型时仍能连接服务商。
- [ ] 模型按钮始终只有一个；两处入口指向同一列表。菜单靠起始边展开，空间不足时避让屏幕边界和键盘；能选最后一项，选完收起。
- [ ] 不支持推理时思考入口仍在、不可点击。取消权限提升不改变设置，确认后仅改变选中的角色。
- [ ] 顶栏无中心胶囊；收放无列表跳动。新建、搜索、切换角色和终端快捷操作均可达。
- [ ] 侧栏子项首次不闪动，快速反向点击不会留白。点关闭或加号不会误选会话。
- [ ] 侧栏工作流按钮平滑切换到「多 Agent」，返回时原会话和草稿仍在。
- [ ] 卡片的创建、复制、编辑、删除确认和单独选模型均可用。三种模式运行时有状态，停止后不再追加下一轮。
- [ ] 单条结果可独立折叠、采纳后追加到原草稿一次。320dp 浅色与深色均能触达全部操作。

### 边界

- 数据源仅含启用服务商的聊天模型。回环端点归入本地；分组支持已下载 ID，但现有聊天目录没有下载清单，不根据模型名伪造下载状态。
- 权限预设针对角色的内置工具，关闭、只读（时间和屏幕使用情况）或全部；不等于全局沙箱，不覆盖工作区、卡片、MCP。系统设置独立，开启高危权限或将审批改为允许需要确认，关闭无需确认。
- 并行独立回答；串行按列表顺序引用上一份完成的回答；辩论至少两位，先独立回答，再各自评议其他人的答案。串行、辩论先确认跨角色共享，失败或中断不传播半成品。页面层调用现有独立会话接口，不改变底层工具审批。
- Agent 对应真实助手。删除将删除关联对话和记忆，只用测试数据验收。系统通常会保留默认助手，空态仅在没有任何助手时出现。
- 同时覆盖大字号、玻璃开关、动效减弱、预测返回取消、横屏和输入法弹出。自动测试使用本地替身验证协调顺序，不代表已调用真实服务商或完成验机。

## 改动点

文件名相对于 `app/src/main/java/heizige/kk/khatkit/app`；卡片宿主和媒体选择器分别在 `khatkit-ui` 和 `mediapicker`。

| 入口 | 变化 |
| --- | --- |
| `core/ui/theme/Theme.kt:308`、`MochiContainers.kt:26`、`:51` | 桥接内提供 Mochi 按压指示；表面、卡片、分隔线交给 Mochi。嵌套 Material 文字和图标继承相同前景色，卡片只有一处高度动画。 |
| `feature/backup/BackupPage.kt:30`、`feature/assistant/components/ui/ExtensionSelector.kt:76`、`core/ui/components/ai/mcp/McpConfigModal.kt:142`、`MochiTabPageScaffold.kt:43` | 原生页签与内容共用 PagerState；横滑由同一进度驱动。 |
| `McpCommonOptions.kt:30`、`BackgroundPicker.kt:40` | MCP 按组和请求头懒加载，值默认隐藏；助手背景直接列出图库和网址入口。 |
| `ModelList.kt:616`、`Emoji.kt:170`、`ChartCard.kt:87` | 收藏图标原位切换；表情分类改为本地化页签；图表/表格用分段选择器。 |
| `AttachmentChips.kt:153`、`KkCompat.kt:193`、`ChatFloatingContent.kt:64` | 附件移除键扩大并报告文件名；多选工具栏接入导航遮挡；浮窗使用状态图标和排队计数。 |
| `WorkspaceTerminalPage.kt:287`、`:433` | 会话选择与关闭为独立热区；终端输出保留黑底，工具栏和快捷键跟随根主题。 |
| `WebViewPage.kt:138`、`HistoryPage.kt:86`、`RoleMemoryPanel.kt:171` | 相邻顶栏操作共享胶囊；网页菜单从组内展开。 |
| `KhatKitPage.kt:57`、`CardWidgetPage.kt:194`、`khatkit` 的 `UiBridgeHost.kt:240` | 卡片顶栏单项独立，多项成组；保留事件标识，支持 `top_actions` 中的 `enabled` 和 `disabled`。 |
| `StatsPage.kt:611`、`:773`、`MediaBadges.kt:39`、`SplashIntro.kt:192` | 统计图直接显示数据，加载复用骨架；媒体角标用遮罩保证对比度；减弱动画时结束启动交接。 |
| `MarketListRows.kt:358`、`WorkspaceDetailPage.kt:998`、`CliCardAccess.kt:52`、`ToolApiHealthPage.kt:118` | 文件大小、版本和响应状态独立显示，不与名称拼接。 |

旧版页签适配器、无调用方的 `ExpressivePopup` 和 `GlassPopup` 已移除。独立媒体 Dialog 的系统栏与返回分发只作用于它自己的 Window，不向 Activity 注册页面级处理器。

## 复现路径

1. 启动 → 聊天侧栏 → 设置 → 备份；助手 → 编辑 → 扩展、聊天背景；设置 → MCP → 编辑。准备多条仅含测试值的请求头。
2. 聊天 → 模型列表、附件选择器、表情面板；打开带图表的消息，进入消息多选和导出。开启浮窗权限后检查生成中及排队状态。
3. 工作区 → 已安装运行环境的项目 → 终端；新建多个会话，其中一个带长标题。文件列表准备长文件名和文件夹。
4. 探索市场 → 本地依赖；卡片 → 运行记录和接口状态；侧栏 → 用量统计。另检查关于页、语音输入、自动化提示和搜索返回。
5. 聊天 → 打开网页 → 更多；侧栏 → 历史记录；助手 → 角色记忆。准备带单个、多个及禁用顶栏操作的卡片。

## 预期结果（待手动验收）

- [ ] 横滑半页并反向拖动时，下划线随手指返回，点击标签只切换一次。
- [ ] MCP 请求头滚出屏幕后再返回，输入仍在；删除前一条不会让下一条自动明文显示。
- [ ] 背景可从图库或网址设置，已有背景可直接移除。
- [ ] 模型短按选中，长按保留原操作；切换收藏不会误选模型。
- [ ] 纯白和深色缩略图的角标均可读；附件移除按钮读出文件名，仅移除指定项。
- [ ] 表情分类可横滑，长按仍可选肤色；图表与表格显示同一份数据。
- [ ] 未选消息时不能确认导出；选中、全选和取消时不重复触发，原提示可用。
- [ ] 终端切换标签不会关闭会话；关闭未选中的会话需确认，取消后仍留在当前会话。
- [ ] 大字号时可横滑到 End，Ctrl 和 Alt 分别显示选择状态，键盘弹起不遮住快捷键。
- [ ] 文件大小不被长路径挤掉，接口状态和日期可以区分；统计图没有反复从零绘入。
- [ ] 关闭动画后冷启动不滞留，语音与自动化状态仍刷新，搜索返回取消后恢复原状态。
- [ ] 网页前进不可用时仍可刷新和展开菜单；历史清空仍需确认，角色记忆忙碌时两个动作均禁用。
- [ ] 卡片顶栏只有一个按钮时呈圆形；多项时共用胶囊，禁用项不触发事件，可用项一次点击只回传一个事件。

## 边界

浅色 / 深色，Mochi / iOS / Nothing，玻璃开关，中英文、RTL、系统大字号，窄屏和横屏、平板；
系统动画关闭及中途关闭，低版本材质回退，快速连点后转滚动，软键盘显示、返回手势取消和提交。
保留嵌套分组的业务层次，但每个列表分组只用一层卡片；多分组页需要在小屏逐页检查密度。

## 自动检查

仓库只允许本地编译和 JVM 测试，不从编译结果推断真机交互。运行完整应用测试前需使 `moon` 在 `PATH` 中。

```sh
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :khatkit-ui:testDebugUnitTest :khatkit:testDebugUnitTest :mediapicker:testDebugUnitTest :search:testDebugUnitTest
```

`TerminalExtraKeysBarTest` 在 240dp 宽、1.5 倍字号下检查按钮实际点击节点的尺寸、横滑、切换主题及输入序列。
`MochiButtonContentTest` 检查禁用语义、卡片顶栏分组前后的事件和跨主题插槽；`MochiDesignSourceGuardTest` 检查命名导入、别名及全限定控件调用。
`UiIconVectorsTest` 从锁定版本的 Android AAR 校验图标名。

使用锁定版本提供的 18 条 Mochi 规则单独检查 UI。此命令只对本次调用筛选规则，不修改默认 Android Lint 配置，也不代表全量 Lint 通过。

```sh
./gradlew -I scripts/mochi-lint.gradle :app:lintDebug :khatkit-ui:lintDebug :mediapicker:lintDebug :search:lintDebug
```

专项检查为 0 错误、0 警告。`MochiTooManyCards` 的 7 条密度提示分布在助手基础设置、提示词、代码运行面板、探索市场（两处）、MCP 通用选项和角色记忆。
同一滚动列表包含多个独立编辑区或条件展示的分组，并非全部同时出现在首屏。保留这些分组，不屏蔽提示；手动验收时检查窄屏下的首屏密度。
