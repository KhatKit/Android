# BottomSheet Mochi 化验收（2026-12-11）

本轮将应用、卡片宿主和媒体选择器的面板统一到 Mochi 阅读标题栏：
左侧关闭或返回，标题居中，保存、确认、复制等操作在右侧。
普通正文由 `MochiSheetScaffold` 管理滚动、顶部边缘模糊和同心内边距；
懒列表、编辑器、相机和分页表单保留标题栏下方的有限视口，只有一个纵向滚动容器。

## 改动点

下表路径省略 `app/src/main/java/heizige/kk/khatkit/app/` 前缀，另列模块使用完整路径。

| 文件与位置 | 改动 |
|---|---|
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/MochiSheets.kt:26` | `KkSheetHeader` 转发库标题栏，默认关闭按钮与右侧确认使用稳定 `navId`；`KkSheetScaffold` 统一阅读正文与自滚动视口。 |
| `core/ui/components/ui/PrimaryBottomSheet.kt:119` | Boolean、state 两种入口共用骨架；关闭先经过 `state.hide()`，保留 dismissible、导航与回调契约。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkCompat2.kt:28`、`MochiLists.kt:117` | 旧兼容入口接入相同骨架，移除底部面板的 Popup 实现。 |
| `core/ui/components/message/ChatMessageActions.kt:360` | 消息操作改为原生分组行，时间与模型信息放组说明，删除单独危险色分组。 |
| `core/ui/components/message/ChatMessageCopySheet.kt:35`、`ChatMessageTranslation.kt:91`、`ChatMessageEditedFiles.kt:136` | 文本阅读、语言选择、文件导出/分享接入统一标题栏及原生分组。 |
| `core/ui/components/ai/AssistantRow.kt:23`、`AssistantPicker.kt:168`、`core/ui/activity/SafeModeActivity.kt:391`、`feature/chat/ChatDrawer.kt:273` | 助手选择共用原生行、头像和勾选态，保留标签筛选、编辑入口和安全模式多选。 |
| `core/ui/components/ai/ModelList.kt` 的 `ModelList`、`ModelItem`，`feature/chat/ChatSkillSheet.kt:55` | 模型选择、供应商折叠和空态改原生行，保留能力标签、收藏排序及长按配置；技能懒加载组内移除额外间距。 |
| `feature/chat/components/ai/SearchPicker.kt:135` | 搜索模式与服务商改原生行；独立导航器负责子页返回，重新打开回根页。 |
| `feature/chat/components/ai/FilesPicker.kt:78`、`WorkspaceCwdPicker.kt:77`、`WorkspaceSelectSheet.kt:37` | 附件工具、扩展快捷设置、工作区与目录选择统一原生分组；懒加载分组显式隔离/提供项间距。 |
| `core/ui/components/ui/AvatarEditSheet.kt:76`、`feature/assistant/components/ui/AvatarShapeSheet.kt:54`、`TextArea.kt:210` | 头像多页、形状网格、长文本编辑接入共享标题；保留草稿、保存和多页返回。 |
| `core/ui/components/ai/ReasoningPicker.kt:131`、`core/ui/components/permission/PermissionChecklist.kt:531` | 保留原生分档滑杆和权限策略分组，接入阅读骨架。 |
| `feature/assistant/AssistantPage.kt` 的 `AssistantCreationSheet` | 名称、职责、模型与思考设置改为原生表单分组。 |
| `core/ui/components/ai/mcp/McpCommonOptions.kt:39`、`McpToolsConfigure.kt` | MCP 名称、传输类型、URL、请求头与工具开关改原生分组；导入文本使用阅读正文。 |
| `feature/extensions/PromptPage.kt` 的 `ModeInjectionFields`、`LorebookFields` | 注入位置/角色选择与字段分组，世界书条目懒加载成一组，移除多余自滚动。 |
| `feature/automation/TriggerCardEditor.kt` 的 `TriggerCardEditorSheet`、`EventCard` | 重试设置、事件展开、启用及删除使用原生分组/展开行，保留校验与保存。 |
| `feature/backup/tabs/S3Tab.kt:386`、`WebDavTab.kt:363` | 文件信息、恢复和删除分行；恢复中显示加载态，操作禁用逻辑不变。 |
| `feature/chat/components/ui/UpdateCard.kt:105`、`CodingRunPanel.kt:109` | 更新说明使用阅读正文；编码任务详情使用统一标题与有限懒列表，去除固定 600dp 高度。 |
| `feature/settings/SettingPreferencesThemePage.kt:383`、`SettingModelPromptPage.kt:120`、`feature/imggen/ImgGenPage.kt:853` | 主题、提示词、图片参数表单分组，去除重复边距及嵌套滚动。 |
| `feature/log/LogPage.kt:254`、`components/ui/JsonTree.kt:65`、`feature/webview/WebViewPage.kt:175`、`feature/settings/components/ProviderConnectionTester.kt:258` | 请求信息、请求头与控制台分组；长文本由阅读骨架滚动，保留复制、JSON 展开和诊断内容。 |
| `feature/explore/ExploreMarketPage.kt:1889`、`feature/settings/SettingFilesPage.kt:87`、`SettingDonatePage.kt:222` | 详情、清理和二维码面板接入统一标题/正文，消除重复关闭按钮。 |
| `feature/settings/SettingSearchPage.kt:353`、`SettingPage.kt:182`、`feature/extensions/skills/SkillsPage.kt:479`、`TerminalPluginPage.kt:105` | 搜索源、交流群、技能导入、终端设置使用原生分组行。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/KhatKitDialogs.kt:32` | 卡片密钥和宿主设置使用同一标题、原生字段/开关/滑杆分组。 |
| `mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/components/MediaFilterSheet.kt:44` | 原生阅读骨架、分组与选中态；保留分组/排序两页和即时设置回写。 |

覆盖检查还包含共享入口下已有原生布局的会话导出、
服务商/TTS/ASR 配置、扫码、Emoji、二维码、工具结果预览与权限说明。
系统分享、颜色选择与内置浏览器继续使用库的原生实现；分享和颜色面板内部已使用
`MochiSheetScaffold`。合并最新主线后，欢迎页小组件和强制引导表单入口已移除，
搜索选择器改为直接使用原生多页面板；扫描得到 46 个 `PrimaryBottomSheet` 业务调用点，
两个源码守卫同步维护。模型收藏排序仍需 `LazyItemScope`，原生分组 API 未提供此槽，
因此该组保留现有分段容器，内部行和选中态使用 `MochiListRow`。

## 复现路径

| 从哪里进入 | 前置状态及操作 |
|---|---|
| 聊天 → 消息更多 | 准备文字、可翻译消息、包含 HTML 的消息和工具修改文件；打开操作、选择复制、翻译语言、文件详情。 |
| 聊天 → 输入栏功能 | 打开助手、模型、思考、搜索、本地服务商子页、MCP、更多选项、扩展、工作区及工作目录；准备多个助手/模型/工作区。 |
| 聊天抽屉 → 会话操作 / 输入栏 → 技能 | 移动到助手、导出；已安装技能 → 选择技能并载入草稿。 |
| 聊天 → 模型选择 | 准备多个供应商和收藏模型；搜索、折叠供应商、切换筛选条、收藏/取消收藏、拖动排序、长按模型配置。 |
| 聊天 → 编码任务行 / 更新卡片 | 有任务计划、命令日志和文件改动时打开详情；存在更新信息时打开长更新说明。 |
| 助手管理 → 新建 / 助手详情 | 新建助手；点头像进入 URL 子页、Emoji 和形状网格；展开多行文本编辑。 |
| 设置 → 模型与连接 → 服务商 / 默认模型 / 语音 / 搜索 | 分别新增和编辑服务商、模型、TTS、ASR；模型服务商覆盖、连接失败详情；添加搜索源并搜索。 |
| 设置 → 界面与交互 / 数据与存储 | 进入主题、文件、赞助；创建与编辑主题、选色、清理上传文件、放大二维码；设置 → 交流群。模型设置内打开提示词编辑。 |
| 设置 → 助手与扩展 → MCP / 扩展 / 技能 | 编辑 MCP 名称/传输/请求头与工具审批，导入错误 JSON；扩展 → 提示注入编辑模式和世界书；技能三种导入入口；扩展 → 终端插件设置。 |
| 设置 → 任务与工作区 → 触发器编辑 | 准备多类事件；展开、禁用、删除、加事件、重试、非法字段保存、恢复默认。 |
| 设置 → 数据与存储 → 备份 → WebDAV / S3 → 备份文件 | 已配置测试存储并有多个文件，覆盖加载/失败/恢复中；恢复与删除仅使用可丢弃的测试备份。 |
| 设置 → 高级 → 请求日志 → 请求详情 → JSON 字符串 | 准备带请求头、请求体、响应头及错误的日志；复制请求体，展开 JSON 和长字符串。 |
| HTML 预览 → 更多 → 控制台 | 空日志、一般/警告/错误消息与大量日志分别打开；长文本可选择复制。 |
| 图片生成 → 参数 / 媒体选择器 → 筛选 | 切图片数量、预设/自定义尺寸；媒体分组、时间粒度、排序与升降序。 |
| 探索 → 各类资源详情 / 卡片设置与密钥 | 打开技能、MCP、模型、卡片等详情；校验安装/配置动作与密钥撤销。 |
| 其它共享入口 | 安全模式助手多选、输入栏权限说明、扫码、二维码分享、系统分享、工具预览分别打开。 |

## 预期结果

- [ ] 所有业务面板标题使用同一 Mochi 阅读式栏，标题居中且只有一个关闭入口；有保存、确认或复制操作时显示在右侧。
- [ ] 普通长正文滚入标题栏下方，顶部边缘按库效果模糊/渐隐，标题和操作留在顶部；首段不被遮挡。
- [ ] 懒列表、网格、相机、分页表单的正文限制在标题栏下；长列表滚到底不崩溃，底部最后一项可触达。
- [ ] 同组行相连且文字起点对齐，不因底层页面间距出现断缝；组间保留统一间距。
- [ ] 选择态为原生勾选/开关；多选助手、语言、目录、搜索源选择正确回写；标签筛选和编辑入口可用。
- [ ] 模型收藏可拖动排序，松手后保存；供应商折叠、搜索、底部筛选条和长按进入配置仍可用。
- [ ] 保存、确认、复制、导出、分享、安装、恢复、删除、取消的业务行为与原入口一致；取消不会保存草稿。
- [ ] 搜索服务商子页和头像 URL 子页先返回面板根页，再返回关闭；关闭后重新打开搜索从根页开始。
- [ ] MCP 工具描述可展开，审批/启用分行可拨；非法名称、错误 JSON 和触发器非法事件保留校验提示。
- [ ] 长文本复制、JSON 展开与日志颜色保留，空态、错误态、加载态都有可读内容。
- [ ] 短面板与长面板的下拉、档位和返回仍由 Mochi 处理；快速开关不会出现两层面板或点击穿透。
- [ ] 键盘弹出时可继续读写最后一个输入框及触达保存，收键盘后无双重底部留白。

## 边界与验证状态

以下均待手动视觉/交互验收，编译与 JVM 测试不能代替验机：

- [ ] 浅色、深色、AMOLED，以及 Mochi / iOS / Nothing 三档外观。
- [ ] 玻璃开/关、系统减弱动效；行展开与面板收起不闪烁。
- [ ] 系统大字号及长中英文标题、长助手名、长文件名、长 URL；关键操作不裁字。
- [ ] 窄屏、宽屏和横屏；网格自适应，表单不超宽，日志和编辑器不超出面板。
- [ ] 手势导航/三键导航、软键盘、连续点按关闭/确认、预测性返回完成及取消。
- [ ] 列表为空、单项、大量条目；网络失败、恢复中、权限未授予、强制更新等受限状态。

Mochi 接入检查：

- [x] 根主题和 `MochiTheme` / `MochiDefaults` 保持为唯一外观来源，没有新增外观分支或第二套动画。
- [x] 标题和滚动骨架转发库实现；兼容壳不复制材质、圆角或手势算法。
- [x] 原生分组行、表单行、展开行和选中态；图标使用项目的 Mochi 图标转发。
- [x] 顶栏按钮使用库的 44dp 操作尺寸；共享左右槽有稳定 `navId`。
- [x] 面板内独立导航保留先退子页；每块正文只有一个纵向滚动所有者。
- [x] 系统栏、IME 和导航底部安全区由 `MochiSheet` 负责，壳不叠加 Insets。
- [x] 新增标题/模板文案同时提供默认英文与中文资源。
- [ ] TalkBack 焦点顺序、系统字号与上述视觉边界仍需人工检查。

自动检查命令（不生成 APK）：

```bash
./gradlew :app:compileDebugKotlin :khatkit-ui:compileDebugKotlin :mediapicker:compileDebugKotlin \
  :app:testDebugUnitTest :khatkit-ui:testDebugUnitTest :mediapicker:testDebugUnitTest --console=plain
```

三模块检查通过：app 1327 项（3 跳过）、khatkit-ui 32 项、mediapicker 9 项，
合计 1368 项、0 失败。保留并更新共享壳的有限视口、单滚动、Insets、导航/关闭与扫描覆盖守卫。
本次未组装 APK、未操作设备，以上手动项目尚未验证。
