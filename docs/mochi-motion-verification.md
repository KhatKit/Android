# Mochi 内容动效验收

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/feature/explore/ExploreMarketPage.kt:544`：精选骨架与轮播用 `MochiBlurCrossfade` 替换。
- `app/src/main/java/heizige/kk/khatkit/app/feature/translator/TranslatorPage.kt:161`：进度条切换用 `MochiBlurCrossfade`，等待译文的骨架用 `MochiBlurVisibility`。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ai/McpPicker.kt:126`：两处 MCP 同步提示用 `MochiBlurVisibility`。
- `app/src/main/java/heizige/kk/khatkit/app/feature/extensions/skills/SkillDetailPage.kt:93`：新增文件浮动按钮用 `MochiBlurVisibility`。
- `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/MochiLists.kt:375`：通用下拉刷新提示用 `MochiBlurVisibility`。

复用库内的过渡与系统动画时长设置；内容尺寸由 Mochi 处理，不另叠高度动画。流式译文本身不做逐字替换动效。

## 复现路径

1. 首页 → 市场：首次打开有精选内容的市场，观察加载结束。
2. 首页 → 翻译：配置可用模型，输入文本后翻译，观察开始、首段结果和结束。
3. 聊天 → MCP 选择面板：触发服务同步；同时检查服务列表中的同步状态。
4. 设置 → 扩展 / 技能 → 可编辑技能详情：上下滚动，切换只读技能详情对照。
5. 打开使用通用下拉刷新容器的列表，向下拉动触发刷新，等待完成。

## 预期结果

- [ ] 精选骨架平滑模糊淡出，实际轮播清晰出现，轮播仍可横滑和点击。
- [ ] 翻译进度与分隔线平滑替换，等待骨架出现和消失时后续内容平滑移动。
- [ ] 译文持续更新时可直接阅读，复制按钮功能正常。
- [ ] MCP 同步提示平滑出现和退出，快速重试不残留旧提示。
- [ ] 技能新增按钮随滚动平滑显隐；只读模式始终没有新增按钮。
- [ ] 刷新提示平滑显隐，刷新期间仍能滚动；重复刷新不叠加提示。

## 边界

- [ ] 浅色、深色和玻璃开关两种状态下，内容在过渡完成后清晰可读。
- [ ] 系统关闭动画 / 减弱动效时，操作和终态不受动画影响。
- [ ] 大字号、窄屏 / 宽屏下，提示和按钮不裁切、不遮住主要内容。
- [ ] 快速开始 / 停止翻译、连续同步、滚动中改变方向时，过渡可打断并到达正确终态。
- [ ] 加载期间返回及预测性返回仍正常，不留下可交互的透明内容。

仅完成编译和 JVM 测试不代表以上视觉与设备交互已验收。
