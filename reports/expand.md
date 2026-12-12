本次完成思考/正文分割线与展开动画统一。

- 分割线：`ChatMessage.kt:500-650`，仅助手可见思考后、正文/媒体前显示一次。
- 高度动画：翻译、TTS、HTML、代码、主题、技能、提示词、JSON、关于彩蛋、媒体相册均改为 Mochi 高度。
- `MochiExpandableOptionItem` 保留 demo 一致的 `mochiAnimateHeight`，新增内容模糊显隐。
- 加载、流式文字、弹层、横向滑入和错误提示的 `AnimatedVisibility` 按要求跳过。
- 盘点与手动验收清单：`docs/expand-animation-verification.md`。
- `bash /home/heizige/文档/.codex-work/kkbuild.sh :app:compileDebugKotlin` 通过。
- `bash /home/heizige/文档/.codex-work/kkbuild.sh :app:testDebugUnitTest` 通过；未操作设备，待主人按四段清单手动验收。
