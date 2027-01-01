# Khatkit UI 变更文档 · Mochi 规范化

> 适用范围：具盒 Android 端，Kotlin / Jetpack Compose。日期：2026-12。
> 设计基线：[Mochi Design Spec](https://github.com/feice11/mochi-compose/blob/4f6b286569cf5019f4b7af9f9c3d777880e26034/docs/zh_CN/guide/design-principles.md)，
> 组件版本 `0.8.8-khatkit.1`。按本仓 `AGENTS.md`，Mochi 是唯一外观来源，Material 3 通过既有桥接承载兼容插槽，不恢复 Khromia。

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
