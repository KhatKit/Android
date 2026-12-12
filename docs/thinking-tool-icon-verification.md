# 思考与工具调用图标验收

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/message/ChatMessageReasoning.kt:204`：
  思考中显示主题强调色灯泡，使用 Mochi `Pulse` 循环改变亮度；结束后停下并恢复次要文字色。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/ToolWaveLoadingIcon.kt:27`：
  调用中图标由 20dp 放大到 24dp，32dp 连续圆角背景淡入；完成后图标缩回、背景淡出。
  同一进度控制大小与背景，标题的占位保持不动，移除原先的波浪环和常驻帧时钟。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/message/ChatMessageTools.kt:182`：
  待授权或已拒绝的工具不显示执行中高亮。行号以当前工作区为准。

## 复现路径

启动 → 聊天 → 选择支持思考与工具调用的模型 → 发送需要思考并调用工具的问题。
同时检查本地工具、服务端工具、多次连续调用及历史消息，展开 / 折叠思考或工具详情。

## 预期结果

- [ ] 思考期间始终为灯泡，亮度平缓循环，结束后为静态灯泡。
- [ ] 正在调用的工具图标放大并出现主题色背景，已完成的工具图标为普通大小且无背景。
- [ ] 完成、停止和取消调用后，大小与背景从当前状态恢复；连续调用不会跳回错误状态。
- [ ] 图标变化不会推动标题或遮挡相邻行，已有展开 / 折叠及结果操作仍可使用。
- [ ] 打开历史会话后，已完成工具不会继续显示调用中效果。
- [ ] 工具等待授权或已被拒绝时，没有执行中的放大和背景。

## 边界

浅色 / 深色、Mochi / iOS / Nothing、玻璃开 / 关、大字号、窄屏。
减弱动效或系统关闭动画时灯泡保持静态，工具仍通过放大和背景表示调用中，状态变化直接完成。
本地仅做编译与 JVM 单测，未组装 APK，未操作设备；视觉与交互待手动验收。

独立工作树执行 `:app:compileDebugKotlin :app:testDebugUnitTest` 通过：
1334 项测试，0 失败、0 错误、7 跳过；未包含主工作区其它卡片布局的并行修改。
