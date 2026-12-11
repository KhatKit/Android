# 聊天引用与极简首页验收

## A. 长按选择引用

**改动点**（路径前缀：`app/src/main/java/heizige/kk/khatkit/app/`）：

- `core/ui/components/message/ChatMessage.kt:635`：只在稳定消息正文安装选择容器。
- `core/ui/components/message/ChatMessageSelection.kt:32`：作用域内替换 TextToolbar，新版文本菜单转发到同一底栏；通过本次平台复制的 Clipboard 写入取得选中文字，不读取旧剪贴板。
- `core/ui/components/richtext/HighlightCodeBlock.kt:110`：嵌套代码选择恢复平台菜单，不继承引用工具栏。
- `feature/chat/ChatSelectionBar.kt:27`、`feature/chat/ChatPage.kt:426`：输入栏上方的引用 / 复制 / 全选胶囊；高度纳入原输入栏实测。
- `feature/chat/hooks/ChatInputState.kt:15`、`feature/chat/components/ai/ChatInput.kt:295`：引用状态、回复横幅、关闭、发送时逐行 Markdown 引用与发送后清除。

**复现路径**：启动 → 聊天 → 已有含多段文字与代码的会话 → 等待生成结束 → 长按普通正文 → 拖动选取部分文字。

**预期结果**：

- [ ] 不出现系统正文文本工具栏；输入栏上方出现「引用」「复制」「全选」。
- [ ] 复制只复制选中范围；全选扩大到当前正文选择容器，已全选时按钮禁用。
- [ ] 引用横幅显示「我」或该消息助手名及选中文字，未选内容不混入引用；只有选中空白时不创建引用。
- [ ] 关闭横幅只清除引用，草稿、附件与语音转写仍保留。
- [ ] 普通发送 / 长按发送 / 排队发送包含逐行 `> 发送者: 引用内容`、空行、正文；发送后横幅清除。
- [ ] 编辑历史消息清除待引用内容，继续使用原编辑横幅，原附件、多个文本 part 的顺序保持。
- [ ] 消息复制 sheet、历史预览、代码块/代码预览保留原菜单，不出现引用底栏。
- [ ] 拖动选择柄、滚动、切会话或打开侧栏后，底栏按选择生命周期隐藏，无残留回调。

**边界**：浅色 / 深色，玻璃开 / 关，Mochi / iOS / Nothing，系统大字号，窄屏 / 宽屏，
减弱动效；空会话、纯引用、仅附件、语音转写、多行与空行引用、旧消息编辑、流式生成 / 停止后选择。
返回 / 预测性返回沿用现有导航与选择处理，检查没有双重返回或底栏残留。

**自动检查**：指定 `kkbuild.sh :app:compileDebugKotlin` 与 `:app:testDebugUnitTest` 通过；
新增 4 个引用状态测试通过。未生成 APK、未操作设备，视觉与交互待手动验收。

**Mochi 接入核对**：

| 要求 | 本次接入 |
|---|---|
| 根主题、材质与颜色 | 已接入：`ChatSelectionBar.kt:36` 使用主题驱动的 MochiGlassCapsule，无外观分支 |
| 连续圆角、安全区与遮挡 | 已接入：库胶囊、按钮默认触摸高度；`ChatPage.kt:596` 原输入栏高度计算；底栏登记 mochiNavOccluder |
| 禁用、触感、减弱动效与显隐 | 已接入：MochiButton 真 enabled、默认按压触感；MochiBlurVisibility 管显隐 |
| 标题、侧推、顶栏 ID、标签栏、多页面板 | 不适用：引用为正文上下文操作，没有新增导航或面板 |
| 分组卡片、状态 chip、高度动画 | 不适用：无新增卡片；占位显隐由库单独管理 |
| Overscroll、刷新与搜索 | 不适用：未更改消息列表滚动与搜索 |
| 可选效果、废弃接口 | 无新增 HDR、共享元素、依赖或绘制原语 |
| 文案与验证 | 英文 / 简中文成对资源化；无渐变、emoji 或口号；设备项未验证 |
