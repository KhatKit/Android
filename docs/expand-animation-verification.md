# 展开动画核对（2026-12-12）

> ChatPage 已进一步改为直接使用 `MochiListCard` / `MochiListDisclosure`，覆盖思考、工具、问答、
> 引用和翻译；聊天路径不再使用下面记录的自定义展开行。最新结构、复现步骤与验证结果见
> [ChatPage 展开结构与 GenUI 修复](chat-disclosure-genui-verification.md)。下面保留同日其它展开项的记录。

## 改动点

- `ChatMessage.kt:500-650`：助手消息中，非空思考链与后续非空文本/媒体/GenUI Tool 之间始终插入一次 Mochi 分割线，不判断思考内容是否展开。
- `ChainOfThought.kt:159`、`MochiControls.kt:700-750`：chevron 使用 Mochi 官方 `spring(dampingRatio = 0.8f, stiffness = 500f)`（减弱动效时直接切换）。
- `MochiControls.kt:700-750`：可展开项恢复 Mochi 官方 disclosure 结构：`if (expanded) { Box { content } }`，外层 `clip(shape)` + `mochiAnimateHeight` 负责裁切和高度弹簧；无淡入、模糊或第二套尺寸动画。
- `ChatMessageTranslation.kt:178`、`TTSController.kt:82`、`SimpleHtmlBlock.kt:241`、`HighlightCodeBlock.kt:153`、`ThemePickers.kt:120`、`SkillDetailPage.kt:269`、`PromptPage.kt:870`、`JsonTree.kt:113/176`、`SettingAboutPage.kt:314`、`MediaAlbumRow.kt:90`：条件内容改为同一容器 + `if` + Mochi 高度动画；主题卡片标签仍是非高度显隐，可保留 `MochiBlurVisibility`。

## 复现路径

聊天页发送含思考的助手消息；展开代码块、HTML details、翻译结果、TTS 控制器、技能目录、JSON 节点、提示词高级字段和主题模式卡；媒体选择器上下滚动收起相册行；设置 → 关于页触发彩蛋。

## 预期结果

- 展开/收起时父容器高度由单一 `mochiAnimateHeight` 弹簧连续变化，连续点击从当前高度接续。
- 内容在展开状态立即组合，由外层形状裁切后随高度变化显示；不淡入、不模糊、不滑入。减弱动效时直接切换；父卡已有高度 owner 时子项不重复追赶。
- 分割线仅出现在助手消息中、非空思考链之后且紧邻非空正文/媒体/GenUI Tool 之前；不受思考展开状态影响，用户消息、纯思考仍无分割线。

## 边界

浅色/深色、Mochi/iOS/Nothing、玻璃开关、减弱动效、系统大字号、窄/宽屏及返回手势由主人手动验收；本次未操作设备。

## 全仓盘点表（`rg`，排除 `build/` 与 material3 子模块）

| 文件:行 | 用途 | 分类/处理 |
|---|---|---|
| `ChatMessage.kt:218,367,638,658,714` | 消息气泡、助手整卡、流式正文 | 已有 Mochi 高度；父 owner 防重复 |
| `ChainOfThought.kt:139,159` | 思考链折叠与 chevron | 高度由 `kkAnimateContentSize`；chevron 为 0.8/500 spring |
| `MochiControls.kt:700-750` | 可展开选项 | `MochiListDisclosure` 同款 chevron；外层 `clip` + `mochiAnimateHeight`，内容直接 `if (expanded)` |
| `MochiContainers.kt:92`、`KkGroupedList.kt:121` | 卡片尺寸 | Mochi 卡片 owner，保留 |
| `NodeTreeRenderer.kt:357,556` | 卡片节点/卡片树布局 | 宿主布局尺寸，保留 |
| `ChatMessageTranslation.kt:178` | 翻译正文折叠 | 改为 Mochi 高度 |
| `TTSController.kt:82` | TTS 速度与快进展开 | 改为 Mochi 高度 |
| `SimpleHtmlBlock.kt:241` | HTML details | 改为 Mochi 高度 |
| `HighlightCodeBlock.kt:153` | 代码块展开 | 改为 Mochi 高度 |
| `ThemePickers.kt:120` | 未选主题标签显隐 | `MochiBlurVisibility`，非高度展开 |
| `SkillDetailPage.kt:269` | 技能目录展开 | 改为 Mochi 高度 |
| `McpToolsConfigure.kt:103` | MCP 工具详情展开 | 已是 `MochiListDisclosure`（其内部高度 owner），无需重复动画 |
| `PromptPage.kt:870` | 高级字段条件显隐 | 外层 Mochi 高度 + 直接 `if` 组合 |
| `JsonTree.kt:113,176` | JSON 对象/数组展开 | 改为 Mochi 高度 |
| `SettingAboutPage.kt:314` | 关于页彩蛋内容 | 改为 Mochi 高度 |
| `MediaAlbumRow.kt:90` | 媒体相册行收起 | 改为 `mochiAnimateHeight` |
| `TranslatorPage.kt:192` | 翻译复制按钮出现 | `MochiBlurVisibility`，非高度展开 |
| `ProviderConnectionTester.kt:201`、`SettingAboutUpdate.kt:88`、`SliderValueDialog.kt:182`、`AsrButton.kt:97` | 状态/文本尺寸变化 | 已有 `kkAnimateContentSize`，非本次展开 |
| `MochiLists.kt:93,257,374,429` | 菜单、刷新、Snackbar、列表显隐 | 非展开：弹层/加载/出现消失，保留 |
| `McpPicker.kt:126,214` | MCP 加载指示 | 加载显隐，跳过 |
| `ChatList.kt:592,632,901` | 流式状态、选择工具栏、跳转按钮 | 流式/横向滑入，跳过 |
| `GlassPopup.kt:169,217` | 弹窗出现与玻璃半径 | 弹层/横向几何，跳过 |
| `ErrorCard.kt:91`、`RouteActivity.kt:571`、`SettingAboutEgg.kt:449` | 错误提示、迁移遮罩、连击角标 | 出现消失/反馈，跳过 |
| `MediaStickyHeader.kt:66`、`MediaImagePager.kt:168,210` | 媒体工具栏/分页控件 | 浮层/控件出现，跳过 |
| `AutomationOverlayService.kt:508` | 自动化悬浮提示 | `AnimatedContent` 自有尺寸变换，非展开 |

官方参考：`MochiListDisclosure`（`MochiListExtras.kt:56-79`）使用 chevron 的 `animateFloatAsState(..., spring(dampingRatio = 0.8f, stiffness = 500f))`，并在 `if (expanded)` 中立即组合内容；外层 `MochiListCard/MochiListSection` 的 `MochiList.kt:331` 使用 `mochiAnimateHeight(shape)`。本次展开项遵循同一结构。

跳过项均不是“展开/收起内容高度”：加载 spinner、流式文字、弹层进退场、横向滑入和错误提示保留其既有 Mochi 动效。
