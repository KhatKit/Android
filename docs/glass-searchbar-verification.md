# 玻璃材质与搜索栏验收

本清单为待手动验收项；没有操作设备，编译与 JVM 单测不能替代视觉验收。

## 改动点

- `mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/KhatKitMediaPicker.kt:179`：顶栏与相册控件共享网格背景来源。
- 同目录 `components/MediaPickerGridWithOverlays.kt:122`：完整网格独立录制，浮层在录制外后绘制；底部工具栏移除遮住图片的页面色渐隐，玻璃关闭由 Mochi 按钮回退纯色。
- 同目录 `components/MediaImagePager.kt:147`：大图登记独立来源，关闭和选择改用 Mochi 栏按钮；文件信息与页码放入玻璃表面，保留选择语义与图标变换。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/ImagePreviewDialog.kt:78`：聊天大图下载按钮取样图片本身，保留保存行为。

## 复现路径

启动 → 聊天 → 附件 → 图片（需媒体权限、超过一屏且颜色差异明显的图片）→ 滚动 → 搜索 / 筛选 → 选择图片；
长按进入全屏预览 → 左右翻页 / 缩放 / 选择 / 关闭。聊天中点已发送图片进入大图，点击下载。

## 预期结果

- [ ] 网格上下滚动时，顶部与底部按钮的玻璃随其后图片颜色和结构变化。
- [ ] 搜索栏不被底栏近不透明的页面色遮住；打开键盘后工具栏仍可操作。
- [ ] 图片预览的关闭、选择与信息表面反映当前图片；翻页、缩放后持续更新。
- [ ] 单选替换、多选顺序、取消选择、返回搜索 / 相册 / 选择 / 关闭的顺序不变。
- [ ] 大图下载按钮反映图片背景；保存进度、成功和错误提示仍出现。
- [ ] 关闭玻璃后按钮有纯色背景、文字清晰，不出现黑块或图片文字穿透。

## 边界

浅色 / 深色、三种外观、玻璃开 / 关、低图形档位、减弱动效、系统大字号、窄屏 / 宽屏、
空相册 / 无权限 / 加载与搜索空结果、图片异步加载、返回提交 / 取消均待验收。
图片没有覆盖到控件背后的区域时，取样的就是预览画布底色；这属于真实背景。

## 搜索栏改动点与覆盖范围

以下 app 文件均相对 `app/src/main/java/heizige/kk/khatkit/app/`。表中“玻璃”须同时满足主题启用
`controlGlass` 和库图形档位支持；其余情况统一由 Mochi 组件回退，不在页面分支判断。

| 页面 / 入口 | 接入位置 | 背景与回退 |
|---|---|---|
| 设置首页 | `feature/settings/SettingPage.kt:81` | 骨架搜索槽，列表在栏后滚动；有来源时为玻璃 |
| 设置项搜索 | `feature/settings/SettingFeatureSearchPage.kt:58` | 同上，搜索结果用 contentPadding 预留栏高 |
| 搜索服务设置 | `feature/settings/SettingSearchPage.kt:161` | 同上，保留服务重排；展开浮层共享独立页面录制 |
| 提供商 | `feature/settings/SettingProviderPage.kt:203` | 同上，保留重排与搜索浮层 |
| 技能 | `feature/extensions/skills/SkillsPage.kt:185` | 同上，空列表仍回退页面底色 |
| 探索市场 | `feature/explore/ExploreMarketPage.kt:1020` | 现有紧凑栏下提供正文来源，搜索框移出滚动列表 |
| 聊天记录搜索 | `feature/search/SearchPage.kt:169` | `KkSearchBarLayout` 独立录结果列表，搜索与筛选在来源外后绘制 |
| 切换模型面板 | `core/ui/components/ai/ModelList.kt:625` | 同一小壳，模型列表可滚过搜索框背后 |
| 提供商可用模型面板 | `feature/settings/provider/ProviderModelSelectors.kt:148` | 同一小壳，筛选从面板底部移到列表上方；保留全选、重试与选择结果 |
| 添加搜索引擎面板 | `feature/settings/SettingSearchPage.kt:413` | 同一小壳，候选列表作为来源 |
| 表情面板 | `core/ui/components/ui/Emoji.kt:126` | 同一小壳，表情网格作为来源；分类行与搜索框在来源外 |
| 下载中心 | `feature/download/DownloadCenterPage.kt:166` | 自绘标题输入框改为 Mochi 搜索槽；保留搜索开关、自动聚焦、取消及返回收起 |
| 助手页 | `feature/assistant/AssistantPage.kt:223` | 折叠入口沿用库大标题 searchBar 槽；它在正文标题区，没有内容从后方经过，保持纯色回退；展开浮层提供独立页面来源，允许玻璃 |
| 各页展开搜索 | `core/ui/components/ui/KkSearchHost.kt:62` | 仅给浮层下发页面来源；正文搜索框不接收包含自己的录制，避免自取样 |
| 媒体选择器 | `MediaPickerGridWithOverlays.kt:246`（mediapicker 模块） | 底部搜索复用网格来源，与玻璃按钮一致 |
| 聊天侧栏 | `feature/chat/ChatDrawer.kt:158` | 已使用库 `MochiSidebarHeader` 的搜索设计；固定标题区域未提供滚动来源，保持库纯色回退 |
| Kk 兼容壳 | `khatkit-ui/.../mochi/MochiSearchAndBar.kt:31` | `Md3SearchBar` 已转发 Mochi；全仓没有业务调用，没有来源时保持库回退 |

统一小壳在 `core/ui/components/ui/KkSearchBarLayout.kt:24`；紧凑骨架搜索槽在
`core/ui/components/ui/mochi/MochiSettingsPageScaffold.kt:73`，兼容入口同步转发。
本次改动的搜索框保留原资源占位文案和 44dp 高度，库原生侧栏保持自身尺寸；页内返回清空继续由 `KkSearchBar` /
`SearchBackInterceptor` 处理，展开浮层与下载中心沿用自己的返回归属。
`SearchView`、Material3 搜索栏和 OutlinedTextField + search 组合未发现额外业务入口；
搜索服务“测试查询”是表单字段，保留表单控件。
`ChatPage.kt` 的标题搜索属于本任务明确禁止修改的文件，保留现状；未触及 ChatMessage 系列。

## 搜索栏复现路径

- 启动 → 设置 → 首页搜索 / 设置项搜索 / 提供商 / 搜索服务；每页准备超过一屏的数据。
- 设置 → 提供商 → 编辑提供商 → 可用模型；聊天 → 切换模型；设置 → 搜索服务 → 添加。
- 启动 → 助手 / 技能 / 探索市场 → 搜索；探索市场建议准备有图片的条目。
- 聊天 → 聊天记录搜索 → 输入关键词 → 切换模式、范围、排序（需已有可命中消息）。
- 聊天 → 表情面板 → 搜索 / 切分类；侧栏 → 下载中心 → 搜索（需已有下载任务）。
- 聊天 → 打开侧栏搜索；聊天 → 附件 → 图片 → 底部搜索。

## 搜索栏预期结果

- [ ] 有内容滚到搜索框后面时，玻璃随滚动内容改变；表情、模型、引擎面板首行初始位置不被搜索栏遮住。
- [ ] 助手正文标题区和侧栏固定标题区仍为库设计的纯色；无来源或关闭玻璃时全部搜索可编辑、文字清晰。
- [ ] 聚焦后保留 Mochi 取消按钮与焦点动效；展开搜索后只有前景输入框接受焦点，底层禁用输入和操作。
- [ ] 清除、取消、系统返回会清空筛选；展开搜索先关闭前景，保留原列表滚动位置，再次返回才离页。
- [ ] 搜索词实时更新结果，空词 / 空结果 / 加载与错误均有原来的状态；结果可以点击进入详情并返回。
- [ ] 模型选择、全选、下载暂停 / 恢复、服务重排和探索搜索提交继续工作；打开键盘不挡住必要操作。

## 搜索栏边界

浅色 / 深色、三种外观、玻璃开 / 关、图形降级、减弱动效、系统大字号、窄屏 / 宽屏、横竖屏、
空结果 / 超长列表、IME 打开 / 关闭、预测性返回提交 / 取消均待手动验收。
重点检查图片异步加载与列表滚动时背景持续刷新，以及筛选栏背后滚动内容的可读性。

## 自动检查

使用 `bash /home/heizige/文档/.codex-work/kkbuild.sh :app:compileDebugKotlin :app:testDebugUnitTest`，
最终代码的编译和 JVM 单测均通过（2026-12-12，`BUILD SUCCESSFUL`）。
未新增 JVM 测试：此次没有改变查询状态机或筛选算法，主要是 Compose 图层 / 来源接线；
新增纯源码匹配测试不能证明取样、实时刷新或焦点行为。视觉与交互以以上清单待验收项为准。
未生成 APK、未操作设备。
