# 存储管理 Mochi 验收（2026-11-29）

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingFilesPage.kt:69`：
  区分首次读取与空文件夹，用生命周期感知的数据流更新页面。
- `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingFilesPage.kt:87`：
  清理面板直连 `MochiSheet`、`MochiSheetHeader` 和 `MochiSheetContent`，
  正文先让出顶栏高度，不重复添加导航栏或横向内缩。
- `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingFilesPage.kt:135`：
  设置页紧凑顶栏、Mochi 清理按钮与整页面板背景转场；文件逐行懒加载为一张分组卡片。
- `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingFilesPage.kt:220`：
  新增存储用量分组，空间与数量通过 `MochiCounterText` 更新。
- `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingFilesPage.kt:258`：
  四种清理范围使用 Mochi 整行勾选；选择可跨配置变化保存。
- `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingFilesPage.kt:287`：
  文件行显示缩略图或类型图标、名称、大小与 MIME；删除确认从行尾按钮弹出。
  清理与删除期间禁用操作，异常反馈沿用全局胶囊提示。

## 复现路径

启动 KhatKit → 设置 → 存储管理。准备上传过图片、视频、音频和文档的会话，
以及 7 / 14 / 30 天前的文件；先核对显示，再使用可删除的测试附件验收清理。
设置搜索「存储管理」也应能进入同一页。

## 预期结果

- [ ] 顶栏显示「存储管理」，正文保留「存储用量」「上传」分组标题，没有重复大标题或单选筛选条。
- [ ] 空间、文件数量与上传文件记录一致；删除后数字平滑更新。
- [ ] 每行显示文件名、大小和类型；图片有缩略图，视频、音频、文档使用各自 Ionicon。
- [ ] 图片加载失败仍有类型图标；首末行与中间行的文字、缩略图、删除按钮均在行内对齐。
- [ ] 读取期间有加载行；读取到空文件夹后显示空状态、数量和空间为零，清理按钮不可点击。
- [ ] 文件多时只组合屏幕附近的行；连续滚动没有一行一张独立卡片或分组之间的异常空隙。
- [ ] 点删除按钮从该按钮弹出确认，包含完整文件名；点外部或返回取消，确认才删除。
- [ ] 点右上清理按钮打开 Mochi 面板，范围可整行选择，仅一项有勾。
- [ ] 7 / 14 / 30 天和全部文件沿用原有删除范围；点取消、拖下面板或返回均不清理文件。
- [ ] 面板操作区与正文边距同心，末项和永久删除说明均可滚动查看。
- [ ] 操作期间不能重复提交，完成或失败后可再次操作；成功和失败显示相应胶囊提示。

## 边界

- 浅色 / 深色 / AMOLED，Mochi / iOS / Nothing，玻璃开 / 关：核对分组层次、图标、红色删除操作及文字对比度。
- 系统动画为 0 / 减弱动画、低版本图形降级：统计、弹层、确认和按钮仍可使用。
- 大字号、长文件名 / MIME、窄屏 / 宽屏、横屏：行自然增高，标题按库规则省略，完整名称仍可在删除确认中读取。
- 配置变化后保留清理范围和列表位置；首次读取不先闪「无文件」。
- 普通返回 / 预测性返回：先收起删除确认或清理面板，再退出页面，取消不删除数据。
- 删除最后一项、清理后为空、文件已从磁盘消失、删除异常：列表和用量能更新，失败后操作状态释放。

以上为待主人执行的设备验收；没有操作手机、模拟器或组装 APK。

## Mochi 接入核对

- 已沿用根部 `Theme.kt`、`RouteActivity.kt` 的主题、导航和 Overscroll；页面无外观或玻璃分支。
- 已接入紧凑标题与系统安全区（`:135`）、共享顶栏按钮稳定 `navId = "storage.clean"` 和图标 key（`:141`）。
  从设置行普通侧推进入，不需要来源卡片 morph。
- 分组列表、逐行懒加载与单一高度所有者（`:155`）、统计内容变换（`:220`）、
  主题字阶和连续圆角（`:332`）、至少 44dp 的可点区域（`:303`）均复用库能力。
- 自定义 LazyColumn 使用 `MochiScrollDefaults.flingBehavior()`（`:161`），未另造滚动、按压或弹簧。
- 单页清理面板不需要内部导航；本页没有新增标签栏、搜索、刷新、HDR 或 WebView。
- 英文与简体中文资源同步；没有新增硬编码文案、渐变、emoji 图标或废弃共享元素接口。

## 自动检查

已在使用 Mochi `0.4.0-khatkit.9` 的工作区执行：

```text
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain --max-workers=2 --quiet
```

- App 编译通过；JVM 共 1,226 项，1,223 项通过，3 项跳过，无失败和错误。
  跳过项为 `BrowserExampleCardsTest`，缺少同级 KhatKitCards JavaScript 夹具。
- 现有两项面板调用点扫描基线随本页迁移由 50 更新为 49，滚动与图标的实际检查仍执行。
- 本次改动的 `git diff --check` 通过；新增的 7 个文案 key 均有英文与简体中文。

视觉、手势与设备交互仍按上面清单验收。
