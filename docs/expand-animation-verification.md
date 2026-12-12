# 展开动画核对（2026-12-12）

## 改动点

- `ChatMessage.kt:500-650`：思考链与后续正文之间增加一次 Mochi 分割线，并以实际可见的思考内容为条件。
- `MochiControls.kt:700-780`：可展开项统一由 `mochiAnimateHeight` 承担高度，新增 `KkExpandedContent` 仅负责 Mochi 模糊出现。
- `ChatMessageTranslation.kt:178`、`TTSController.kt:82`、`SimpleHtmlBlock.kt:241`、`HighlightCodeBlock.kt:153`、`ThemePickers.kt:120`、`SkillDetailPage.kt:269`、`PromptPage.kt:870`、`JsonTree.kt:113/176`、`SettingAboutPage.kt:314`、`MediaAlbumRow.kt:90`：条件内容改为同一容器 + `if` + Mochi 高度动画。

## 复现路径

聊天页发送含思考的助手消息；展开代码块、HTML details、翻译结果、TTS 控制器、技能目录、JSON 节点、提示词高级字段和主题模式卡；媒体选择器上下滚动收起相册行；设置 → 关于页触发彩蛋。

## 预期结果

- 展开/收起时父容器高度由单一 `mochiAnimateHeight` 弹簧连续变化，连续点击从当前高度接续。
- 内容出现使用 Mochi 模糊显隐；减弱动效时不播放弹簧；父卡已有高度 owner 时子项不重复追赶。
- 分割线仅出现在助手消息中、可见思考之后且紧邻正文/媒体之前；用户消息、纯思考、折叠思考均无分割线。

## 边界

浅色/深色、Mochi/iOS/Nothing、玻璃开关、减弱动效、系统大字号、窄/宽屏及返回手势由主人手动验收；本次未操作设备。

## 全仓盘点表（`rg`，排除 `build/` 与 material3 子模块）

| 文件:行 | 用途 | 分类/处理 |
|---|---|---|
| `ChatMessage.kt:218,367,638,658,714` | 消息气泡、助手整卡、流式正文 | 已有 Mochi 高度；父 owner 防重复 |
| `ChainOfThought.kt:139` | 思考链折叠 | 已是 `kkAnimateContentSize`，保留 |
| `MochiControls.kt:292,609,719` | 壳控件/可展开选项 | 既有高度；719 为规范实现 |
| `MochiContainers.kt:92`、`KkGroupedList.kt:121` | 卡片尺寸 | Mochi 卡片 owner，保留 |
| `NodeTreeRenderer.kt:357,556` | 卡片节点/卡片树布局 | 宿主布局尺寸，保留 |
| `ChatMessageTranslation.kt:178` | 翻译正文折叠 | 改为 Mochi 高度 |
| `TTSController.kt:82` | TTS 速度与快进展开 | 改为 Mochi 高度 |
| `SimpleHtmlBlock.kt:241` | HTML details | 改为 Mochi 高度 |
| `HighlightCodeBlock.kt:153` | 代码块展开 | 改为 Mochi 高度 |
| `ThemePickers.kt:120` | 未选主题标签显隐 | `MochiBlurVisibility`，非高度展开 |
| `SkillDetailPage.kt:269` | 技能目录展开 | 改为 Mochi 高度 |
| `McpToolsConfigure.kt:103` | MCP 工具详情展开 | 已是 `MochiListDisclosure`（其内部高度 owner），无需重复动画 |
| `PromptPage.kt:870` | 高级字段条件显隐 | 外层 Mochi 高度 + 模糊显隐 |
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

跳过项均不是“展开/收起内容高度”：加载 spinner、流式文字、弹层进退场、横向滑入和错误提示保留其既有 Mochi 动效。
