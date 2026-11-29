# 顶栏背景模糊修复与全量排查（2026-11-29）

## 改动点

- `app/.../core/ui/shell/MochiShell.kt:330`、两份 `MochiSettingsPageScaffold.kt`：
  滚动页面默认让正文经过顶栏背后，先量栏高，再把高度作为滚动内容的顶部留白。
  正文依次接 `mochiBackdropSource` 和 `mochiScrollEdgeBlur`，顶栏在正文之后绘制。
- `khatkit-ui/.../mochi/MochiTitleScroll.kt:31`、`MochiTopBars.kt:42`、
  `app/.../core/ui/components/ui/MochiPageBars.kt`：
  标题折叠与背景进度分开；紧凑栏也读取正文滚动，不再把 `backgroundProgress` 写死为零，
  不再在栏外铺不透明底色。现有独立滚动状态直接用 `MochiScrollEdgeDefaults.progress`；
  其他页面用正文实际消费的纵向滚动量，并保存该位置对应的背景进度。
- `app/.../core/ui/shell/MochiNavPages.kt:30`：
  根滚动容器登记自己的进度读取器，外层只读取当前标签；
  标签保留位置、切换和重复点击回顶不再沿用上一页的模糊进度。
- `app/.../feature/chat/ChatPage.kt:358`：
  去掉覆盖正文的不透明外壳；将主题页面色交给 Mochi 的滚动边缘层，
  欢迎页、聊天记录与搜索预览分别读取自己的列表位置。
- `khatkit-ui/.../KhatKitPage.kt:73`、`PagedNodeTreePage.kt`、
  `app/.../feature/chat/CardWidgetPage.kt`：
  独立卡片与内联卡片都把实际栏高交给正文；背景使用当前卡片页的滚动进度，
  与标题淡入距离独立。内联内容由外层统一模糊，避免重复处理。
- `mediapicker/.../ui/KhatKitMediaPicker.kt:117`、`components/MediaPickerGrid*.kt`：
  网格状态提升至选择器，顶栏与网格共用同一个背景进度；
  网格自身处理栏下模糊，相册切换或搜索回顶后同步清除。

参考项目要求的 `../Mochi` 接入指南、示例以及实际依赖
`mochi-compose-0.4.0-khatkit.7-sources.jar`。
库中两种模糊样式需要 Android 13+；更早系统由库回退到实心渐隐。
「实心渐隐」「半透明渐隐」本来不做模糊，应检查其遮罩与滚动联动。

### 顶栏调用范围与处理结果

路径省略公共前缀 `app/src/main/java/heizige/kk/khatkit/app/feature/`。
本表是源码排查结果，视觉与触摸结果仍需按下文手动验收。

| 范围 | 页面 / 文件 | 结果 |
|---|---|---|
| 设置首页 | `settings/SettingPage.kt` | 紧凑标题与实际网格进度独立，已接正文取样与模糊 |
| 设置常规子页 | `SettingPreferencesUIPage`、`SettingPreferencesGeneralPage`、`SettingPreferencesNetworkPage`、`SettingPreferencesNotificationPage`、`SettingPreferencesUICodePage`、`SettingPreferencesUIMessagePage` | 复用修复后的设置骨架，列表已把栏高放进 `contentPadding` |
| 主题子页 | `SettingPreferencesThemePage`、`SettingPreferencesUIFontPage`、`SettingThemeSubPages` 的配色、材质、列表卡片、导航栏 | 复用骨架；已有列表状态的页面直接读取状态 |
| 服务商 | `SettingProviderPage`、`SettingProviderDetailPage`、`provider/ProviderModelList` | 列表与三个详情标签接正文进度；配置表单、模型列表、浮动工具条补实际栏高 |
| 模型 / 语音 | `SettingModelPage`、`SettingModelPromptPage`、`SettingSpeechPage` | 各标签独立读取位置并补顶部内容留白 |
| 其他设置列表 | `SettingMcpPage`、`SettingWebPage`、`SettingMemoryPage`、`SettingTriggersPage`、`SettingAboutPage`、`SettingFeatureSearchPage`、`SettingSearchDetailPage` | 内容留白已在列表内，统一骨架修复生效 |
| 权限设置 | `SettingPermissionsPage` | 补紧凑栏的顶部内容留白 |
| 聊天 | `chat/ChatPage`、`chat/ChatRolePanelPage` | 聊天去除实底遮挡；角色面板复用骨架与列表内容留白 |
| 卡片 | `chat/CardWidgetPage`、`khatkit-ui/KhatKitPage`、`PagedNodeTreePage` | 独立 / 内联、普通 / 懒加载 / 分页均接当前正文位置 |
| 工具台 | `tools/ToolCataloguePage`、`ToolApiHealthPage` | 列表与网格切换读取各自位置；API 状态页改用列表内容留白 |
| 市场 | `explore/ExploreMarketPage` 的市场、卡片目录、本地页；`ExploreCardDetailPage` | 各滚动页经过栏下，已有列表状态直接读取 |
| 扩展列表 | `extensions/ExtensionsPage`、`QuickMessagesPage`、`SshPluginPage`、`skills/SkillDetailPage` | 列表 / 表单已有内部留白，骨架统一接通 |
| 提示词 | `extensions/PromptPage` 的注入与世界书 | 两页分别接位置和实际栏高 |
| 工作区 | `workspace/WorkspacePage`、`WorkspaceDetailPage` 的基本与文件页 | 详情补顶部内容留白，各标签保留独立位置 |
| 历史 / 收藏 / 下载 | `history/HistoryPage`、`favorite/FavoritePage`、`download/DownloadCenterPage` | 已有内容留白；历史与下载直接读取列表位置 |
| 其他工具页 | `lanshare/LanSharePage`、`translator/TranslatorPage`、`log/LogPage`、`stats/StatsPage`、`workflow/CreateWorkflowPage` | 将外部留白移到滚动内容内，或补齐遗漏的栏高 |
| 自动化 / 分享 | `automation/TraceAuditPage`、`tasks/CardRunsPage`、`share/handler/ShareHandlerPage` | 列表已有内部留白，复用统一骨架 |
| 图片生成 / 图库 | `imggen/ImgGenPage` | 图片滚动区经过顶栏；保留底部输入栏，多选时固定工具条保留独立布局 |
| 媒体选择器 | `mediapicker/ui/KhatKitMediaPicker` | 顶栏与网格共用状态，网格补模糊处理 |
| Mochi 滚动骨架 | 助手详情、基础、提示词、请求、MCP、本地工具、记忆；赞助三个标签 | 统一滚动骨架或库的 `MochiLazyLargeTitleScaffold` / `MochiLazyCompactTitleScaffold` 均接栏下处理 |
| 固定搜索 / 路径栏 | 助手管理、聊天搜索、搜索服务设置、技能目录、文件管理 | 明确保留固定表头；列表在表头下面滚动，不把固定搜索 / 路径控件录成栏下模糊内容 |
| 固定标签行 | `MochiTabPageScaffold` 的备份与调试页；助手扩展的标签行 | 标签行固定在顶栏下面，保留非穿透布局 |
| 原生视图 / 编辑器 | WebView、终端插件、关于页终端演示、工作区文件编辑 | 保留独立视口，避免遮挡编辑控件或将原生渲染录进 Compose 模糊层 |
| 非滚动外壳 | 安全模式、插件加载 / 不可用状态、首次引导、工作区终端 | 没有经过顶栏的正文滚动，不额外接栏下模糊 |
| 预览 | `CardGroup`、`ChainOfThought` 中的 Material 顶栏 | 仅 `@Preview`，不属于运行时页面入口 |

## 复现路径

1. 启动 → 设置 → 界面 → 主题 → 材质，分别选择「渐变模糊」「毛玻璃」「实心渐隐」「半透明渐隐」。
2. 返回设置首页，滚动列表；进入权限、主题、网络、服务商、日志、统计等子页重复操作。
3. 设置 → 模型 / 语音，或扩展 → 提示词 / 工作区详情：
   第一页滚动后切换到停在顶部的第二页，再切回，重复点击当前标签回顶。
4. 聊天中准备足够多消息，滚动记录、跳到末尾、展开搜索预览并回顶；
   同时检查普通助手与有自定义背景的助手。
5. 工具台切换列表 / 网格、点分类跳转；市场进入卡片目录与详情；
   运行普通卡片、懒加载卡片、带标签的分页卡片。
6. 图片生成 → 图库，准备足够多图片；滚动、切页、进入 / 退出多选；
   聊天附件 → 媒体选择器，滚动、切相册、搜索并清空搜索。
7. 助手管理、搜索、技能目录、备份、文件管理、终端、WebView、文件编辑各进入一次，
   确认固定控件与原生内容仍占用各自视口。

## 预期结果（待手动验收）

- [ ] **B1** 停在顶部时首行位于顶栏下面；滚动后正文确实经过顶栏背后。
- [ ] **B2** 渐变模糊与毛玻璃能处理栏后正文，返回按钮、标题、动作按钮保持清晰可点。
- [ ] **B3** 实心 / 半透明渐隐按所选样式盖住正文，不因透明底色而失效。
- [ ] **B4** 紧凑标题常显时，背景仍随正文从透明到可见，回顶后消退。
- [ ] **B5** 只折叠大标题、正文尚未滚动时，不提前把首行模糊。
- [ ] **B6** 切换标签、列表 / 网格、聊天预览后，背景对应当前内容的位置。
- [ ] **B7** 重复点击标签回顶、程序跳转、页面恢复后，背景与实际位置同步。
- [ ] **B8** 卡片正文只有一份顶部留白；独立页与内联页都能滚入栏后，分页切换无残留。
- [ ] **B9** 媒体选择器滚动与相册芯片收起衔接连续；搜索 / 换相册回顶后恢复初始背景。
- [ ] **B10** 固定搜索框、标签行、文件路径、终端和编辑器未被标题遮挡。
- [ ] **B11** 图片生成的底部输入栏保持清晰，图库多选工具条不被顶栏遮挡。

## 边界

浅色 / 深色、三种外观、四种顶栏样式、栏按钮玻璃开 / 关、减弱动效、
系统大字号、空列表 / 短列表 / 长列表分别检查。
检查窄屏、600dp 侧轨、840dp 侧栏，以及标签切换、系统返回 / 预测性返回、
页面重建后恢复滚动位置。Android 12 及以下检查库的实心渐隐回退。
以上视觉与设备项目未代操作，由主人验收；本次不在本地组装 APK。

## Mochi 接入核对

| 项目 | 本次处理 |
|---|---|
| 根主题与材质 | 已接入：`core/ui/theme/Theme.kt` 汇总外观与 `MochiScrollEdge.of`；页面使用同一套组件与材质 |
| 系统栏 / 安全区 | 已接入：库顶栏处理状态栏，`PageTopBarLayout` 实测栏高，正文只补一次内部留白 |
| 标题结构 | 已接入：现有大标题折叠与紧凑标题通过 `MochiPageTitleBar`，背景进度单独读取 |
| 导航 / 返回 / 来源转场 | 已接入：现有 `RouteActivity` / `MochiNavHost`、`BackButton`、来源登记；本次未新增路由 |
| 共享顶栏控件 | 已接入：使用 `MochiTitleBar` / `MochiBackButton` / `KkBarIconScope`，沿用既有稳定登记 |
| 标签覆盖 / 多页面板 | 已接入：`MochiNavPages` 按当前标签读取滚动，沿用浮动底栏内容留白；未新增面板 |
| 分组 / 内容变换 / 高度 | 已接入：沿用页面的 Mochi 列表、状态与内容变换，没有新增高度动画 |
| Overscroll / 惯性 / 刷新 / 搜索 | 已接入：保留已有根 overscroll、列表惯性、刷新与搜索；不重复包装滚动容器 |
| 按压 / 无障碍 / 触感 / 减弱动效 | 已接入：继续使用库控件与原有交互，没有新增手势或动效；设备表现待上述验收 |
| 可选能力 / 文案 | 不适用：未新增 HDR、图标、用户文案、形状或可选效果 |
| 验证边界 | 只做源码核对、Kotlin 编译和 JVM 测试；不把自动检查当成设备视觉验收 |

## 自动检查

- 新增 `MochiTitleScrollTest`：验证紧凑栏跟随正文、标题折叠不冒充正文滚动、
  横向 / 未消费滚动不激活背景、回顶渐隐与保存位置恢复。
- 基于 `2d06ee4a4`、只包含本次修复的独立检出运行
  `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :khatkit-ui:testDebugUnitTest` 成功。
  应用共 1206 项测试：1203 通过、3 跳过；UI 模块 18 项全部通过（包含新增 5 项）。
- 初始工作区的两项弹层数量护栏曾报告 `expected 52 / actual 50`，改动前快照也能复现。
  并行助手页面提交更新护栏后，最终独立检出中两项均通过；本次修复未修改这些护栏。
