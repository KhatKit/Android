# 聊天编辑窗长文本回归（2026-11-29）

## 改动点

`app/src/main/java/heizige/kk/khatkit/app/feature/chat/components/ai/ChatInput.kt:1709`：
编辑和预览分别保存滚动位置，切换模式时不共用全文滚动偏移。

`app/src/main/java/heizige/kk/khatkit/app/feature/chat/components/ai/ChatInput.kt:1880`：
将滚动区域移到编辑 / 预览切换动画内部。动画图层按可见区域测量，不再随全文增高；
正文超出时在各自区域内滚动，继续保留底部格式工具栏的避让空间。

## 复现路径

启动 KhatKit → 进入任意聊天 → 点击输入栏的全屏编辑按钮（或上滑输入栏）。
分别测试打开空草稿后连续输入，以及先在输入栏粘贴长文再打开编辑窗。
准备至少一万字、含上百行换行及标题 / 列表 / 代码段的文本，再试无换行的长段落。
不需要配置模型或实际发送消息。

## 预期结果（待手动验收）

- [ ] **E1** 连续输入或粘贴长文后，编辑区域宽度和窗口边界保持稳定，文字不被拉伸或挤成窄列。
- [ ] **E2** 能滚动到全文首尾，在末尾继续输入、换行、删除和选择文字；光标及选区对应当前文字。
- [ ] **E3** 顶部取消 / 预览 / 保存操作仍可点击，最后一行能滚动到格式工具栏上方。
- [ ] **E4** 在编辑模式滚到中部，切到预览并滚动，再切回编辑，恢复编辑模式原有滚动位置。
- [ ] **E5** 长文切换预览时只在可见区域过渡；切回后内容及富文本格式保留，窗口没有缩放变形。
- [ ] **E6** 保存后正文完整回到聊天输入栏，再次打开内容完整；取消不覆盖原草稿。

## 边界

浅色 / 深色、玻璃开 / 关、系统减弱动效和大字号各检查编辑及预览；
窄屏 / 宽屏、横屏和键盘展开 / 收起时检查正文滚动与工具栏避让。
系统返回、预测性返回提交及取消时，检查窗口原路收起或恢复，长文不影响轮廓。
以上设备与交互项目由主人验收，本次未操作手机。

## Mochi 接入核对

- 已接入：`ChatInput.kt:1880` 的切换动画只负责可见区域；内部滚动使用 `MochiScrollDefaults`，
  不增加第二套高度或缩放动画，正文使用既有 Mochi 主题字阶与颜色。
- 已接入：沿用 `FullScreenEditor` 的系统栏 / IME 安全区、底部工具栏避让、
  `rememberKkReduceMotion` 与既有按压 / 触感处理；本次不新增外观或玻璃分支。
- 不适用：本次未新增页面、导航入口、共享顶栏、标签栏、多页面板、列表分组、
  状态标记、刷新、搜索或 HDR；这些场景的接入不在本次改动范围。
- 不适用：本次无新增界面文案、图标或形状；本地化及相应视觉资源无需变更。

## 自动检查

- `:app:compileDebugKotlin` 通过。
- `:app:testDebugUnitTest` 运行 1206 项：1201 通过、2 失败、3 跳过；
  其中 `EditorComposerMotionTest` 的 8 项现有编辑窗动画测试全部通过。
- 两项失败分别是 `BottomSheetScrollSourceGuardTest.scan_stillFindsSelfScrollingCallSites` 和
  `PrimaryBottomSheetIconSourceGuardTest.callSiteScan_stillCoversTheWholeRepo`：
  均为全仓 `PrimaryBottomSheet` 调用数量断言预期 52、实际 50。
  本次未增删任何 `PrimaryBottomSheet` 调用；同组的滚动嵌套与图标参数检查通过。
- `git diff --check` 通过；以上自动检查不代替设备上的布局和交互验收。
