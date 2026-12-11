# Mochi 设计规范集中修复验收（2026-12-11）

本次覆盖上一轮确认的 333 处调用：176 处普通圆角、137 处缺少 Mochi 惯性的滚动容器、
20 处存在 Mochi 等价组件的 Material 按钮。迁移同时覆盖预览中的同类调用，并补齐横向渐隐、
主题字阶、弹簧预设、减弱动效、G2 描边与绘制、重复触感和顶栏共享标识。

设备、视觉和交互项目均待手动验收。没有操作设备或在本地组装 APK。

## 改动点

以下路径均相对仓库根目录。

| 位置 | 改动 |
| --- | --- |
| `.github/scripts/patch-mochi.py:946`、`gradle/libs.versions.toml` | Mochi 升至 `0.4.0-khatkit.12`；通过带唯一锚点断言的补丁公开库内 G2 绘图原语，增加逻辑四角和百分比圆角重载。 |
| `app/src/main/java/heizige/kk/khatkit/app/core/ui/theme/ListCardStyle.kt:29` | 分组卡片改用连续圆角，保留自定义半径、首尾项、独立卡片和 RTL 语义；标准半径在各页面改用主题形状 token。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkModifiers.kt:29` | 高度动画委托 `mochiAnimateHeight`，避免嵌套动画；`fadingEdge` 改用库内隔离透明蒙版，正确处理左右边和 RTL。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkInteraction.kt:109`、`khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkGroupedList.kt:175` | 按压形变与行显隐委托 Mochi；按压遵循滚动让行，关闭动效后不添加形变。 |
| `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/Emoji.kt:157`、`app/src/main/java/heizige/kk/khatkit/app/core/ui/components/table/DataTable.kt:45` | 自研纵横滚动容器显式接 Mochi 惯性；横滑使用同一状态驱动滚动与两端渐隐。覆盖代码、公式、表格、日志树、图片条、筛选项、终端和编辑器工具栏。 |
| `search/src/main/java/heizige/kk/khatkit/search/*SearchRepository.kt`、`search/src/main/java/heizige/kk/khatkit/search/LinkUpRepository.kt`、`app/src/main/java/heizige/kk/khatkit/app/feature/chat/floating/ChatFloatingContent.kt` | 搜索说明按钮和悬浮聊天按钮改用 Mochi 实现；search 模块显式声明 Mochi 依赖。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkCompat.kt:127` | 多选改用库内多选 Chip，浮动操作入口改用 Mochi 按钮并登记导航遮挡；删除没有调用者的旧 RadioButton 实现。 |
| `app/src/main/java/heizige/kk/khatkit/app/feature/chat/components/ai/ChatInput.kt:983` | 普通与全屏编辑共用原生状态输入骨架，外观由 Mochi 提供；保留输入法组合、选区、草稿和行数策略。编辑工具按钮改用库内按压与取消行为。 |
| 同文件 `:1238`、`app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ai/MochiRichTextEditor.kt`、`mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/components/MediaPickerSupport.kt:40` | 编辑器面板、光标、用量条、引导示意和媒体投影使用库内 G2 路径；圆角描边改用 `mochiBorder`。 |
| `app/src/main/java/heizige/kk/khatkit/app/feature/chat/ChatPage.kt:1072`、`app/src/main/java/heizige/kk/khatkit/app/feature/explore/ExploreMarketPage.kt:1084` | 顶栏按钮补稳定的 `navId`，会变换的图标补 `contentKey`；市场海报与推荐卡片改用主题纯色。 |
| `mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/components/MediaPickerGrid.kt:76`、`mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/components/MediaPickerSupport.kt`、`mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/components/DragHandler.kt` | 选择、点击与长按使用 Mochi 触感接口；移除图片点击重复震动。助手、正则和搜索服务拖拽排序也接统一触感。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/CounterButton.kt` | 计数按钮沿用库自带触感及主题色；减弱动效时停止粒子，达到待发送上限时禁用按钮。 |
| `app/src/test/java/heizige/kk/khatkit/app/core/ui/guards/MochiDesignSourceGuardTest.kt` | 四类源码回归检查覆盖 app、khatkit-ui、mediapicker、search；忽略注释和字符串，并检查源目录实际存在。分组卡片原有测试更新为 G2 形状断言。 |

## 复现路径

1. 启动 → 设置及各子页；打开提供商、模型、搜索服务说明、网络、备份和日志详情。
2. 聊天 → 打开模型/助手筛选、表情、附件与工具结果；发送带长代码、宽表格、公式、Diff 的消息，
   在内容溢出时左右拖动并快速甩动。
3. 聊天 → 打开全屏编辑器；输入中文拼音组合、换行、移动选区、粘贴和使用格式工具；
   横滑工具栏时从按钮上起手，快速连续切换格式。
4. 聊天附件 → 媒体选择器；单选、多选、按日期全选、长按预览和拖动批选；
   打开全屏预览后返回。准备至少一个有多张图片的相册。
5. 助手管理 → 新建助手；打开带自定义卡片圆角的列表，长按标签和正则拖动排序；
   设置 → 搜索服务，拖动调整顺序。
6. 探索 → 市场/本地内容 → 详情 → 返回；聊天页在侧栏按钮与搜索关闭按钮之间切换。
7. 打开含多选、浮动操作按钮及计数按钮的卡片；连续计数、等待返回结果，再重试。
8. 首次引导、主题选择、语音识别和玻璃弹窗各打开一次；动效运行时切换系统动画开关。

## 预期结果

- [ ] 卡片、图片、输入框、徽标的裁剪与描边贴合连续圆角；列表首项仅上角大、末项仅下角大，中间项遵循设置。
- [ ] 改变列表圆角、间距和独立卡片设置后，分组和自定义半径仍生效。
- [ ] 各滚动页甩动减速一致；横滑首端只在仍有隐藏内容的一侧渐隐，末端反之；不溢出的短内容不被淡掉。
- [ ] RTL 下左右渐隐和逻辑圆角随方向正确映射，表格、代码和终端内容均能滚到末端。
- [ ] 搜索说明链接和悬浮聊天按钮可点击，禁用态不能触发，按压外观沿用当前主题。
- [ ] 多选 Chip 可以分别选中/取消，禁用项不响应，窄屏可换行；浮动按钮不会穿过导航转场。
- [ ] 多行编辑没有额外的 Material 容器或底线；中文组合输入、换行、选区和粘贴不丢失。
- [ ] 从编辑按钮起手横滑会交给工具栏滚动，取消按压不执行格式命令；点击时每次只执行一次。
- [ ] 插入/删除附件、提示行和工具结果时，容器只进行一套高度动画，没有宽度反复追赶或双重弹跳。
- [ ] 图片选中、全选、长按和拖拽均正常；一次点击不出现叠加的两次震动。
- [ ] 助手标签、正则和搜索服务排序在起拖、落位时遵循统一触感设置，关闭触感后不再使用系统旁路震动。
- [ ] 计数结果和批量发送行为保持一致；关闭动画后没有飘字粒子，计数达到上限时不能继续累计。
- [ ] 字阶随主题与系统字号变化，按钮、筛选标签、日志、消息和导出水印没有意外截断。
- [ ] 市场卡片使用主题纯色；顶栏入口切换与详情返回时保持正确的来源和目标。
- [ ] 系统关闭动画后，引导、录音、主题预览、弹窗和自绘光标不再播放弹性动画。
- [ ] 搜索、键盘、下拉菜单、弹层和详情页的返回顺序正确；一次返回只消费当前最上层状态。

## 边界

- 浅色 / 深色、Mochi / iOS / Nothing、玻璃开 / 关；系统触感开 / 关及应用效果总开关。
- 系统动画开 / 关，并在动画中途切换；系统大字号、RTL、窄屏 / 宽屏和横屏。
- 长列表 / 空列表、无横向溢出 / 大幅溢出、首尾位置、快速反向甩动、点击后转为滚动。
- 输入法组合未提交时展开/收起编辑器，键盘显示时关闭菜单或弹层；返回键及预测性返回取消/提交。
- 计数请求等待、失败、重试和最大待发送数量；媒体访问未授权、空相册及图片加载失败。

图表系列色、代码语法色、用户提供的内容颜色和图片遮罩属于内容表达，保留原有语义。
`LetterGlyphImage` 的 `100.sp` 是字形测量基准，`ViewText` 的 `39.sp` 仅在预览中；
原生 `BasicTextField` 负责状态编辑骨架。`DataTable` 对外接受自定义 Brush 描边，保留该兼容入口，
默认主题纯色描边使用 Mochi。以上不作为本轮普通控件或排版违规计数。

## 自动检查

- Mochi `.12` 补丁构建及发布到 mavenLocal：通过，所有锚点匹配。
- 首轮 app 编译：通过；完整测试发现的 6 个旧形状类型断言已更新为 G2 断言。
- 最终独立工作树以 `5cf630cfe` 加本次暂存内容验证，执行：

  ```bash
  ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest \
      :khatkit-ui:testDebugUnitTest :mediapicker:testDebugUnitTest \
      :search:testDebugUnitTest --console=plain
  ```

  结果 `BUILD SUCCESSFUL`；共 1301 个 JVM 用例，1298 个通过、3 个跳过、0 个失败。
  app 1245 个、khatkit-ui 32 个、mediapicker 9 个、search 15 个。
  四类新增源码检查全部通过，原有六类分组卡片形状测试全部通过。
- 迁移脚本只读复查：普通圆角、遗漏惯性、待替换按钮、字体字阶、手写弹簧、
  横向列表渐隐和标准半径 token 的待迁移数量均为 0。
- `git diff --cached --check` 通过；提交前逐文件确认 171 个源码/配置文件与独立验证内容一致。

## 接入规范核对

| 要求 | 本次处理 |
| --- | --- |
| 唯一主题与外观源 | 沿用根 `MochiTheme` 与 Material 桥接，形状、字阶和普通控件外观读取 Mochi；没有新增页面外观分支。 |
| 系统栏与安全区 | 沿用根 edge-to-edge 和页面/弹层骨架；新浮动操作入口登记 `mochiNavOccluder`。 |
| 导航、来源与返回 | 顶栏补语义共享标识；沿用根导航和页面浮层拦截，没有增加页面返回处理器。 |
| 标题与长列表 | 沿用现有标题层级及懒加载容器，本轮修改其滚动惯性，不新增另一套页面布局。 |
| 分组与连续圆角 | 默认半径用主题 token，自定义半径仍通过库内 G2 形状；保留首末项与逻辑四角映射。 |
| 弹层生命周期 | 沿用已有状态宿主与菜单引擎；调整圆角、惯性、按压和减弱动效，没有另建弹层窗口。 |
| 触感与按压 | 使用库内按钮和按压原语、统一触感接口；清除生产代码中的系统触感旁路。 |
| 文案、图标与无障碍 | 复用已有本地化资源；终端操作使用库图标，编辑按钮最小 44dp 并带语义名称。大字号仍需手动检查。 |
| HDR | 本轮没有 HDR 行为变更，保留既有默认关闭设置。 |
