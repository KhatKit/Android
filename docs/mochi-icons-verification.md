# Mochi 图标统一验收

本次把功能界面的图标统一到当前固定版本的 `mochi-icons`。应用标识、提供商标识、用户头像、
付款二维码及其他图片内容仍属于内容资源；通知栏的应用身份图标也保留。
设备视觉和交互项目尚未手动验收，本地不组装 APK、不操作设备。

## 改动点

- `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkIcon.kt:11`：
  为现有 `ImageVector` 槽位转发到 Mochi Lucide，样式、字重与光学校正由库提供。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/icons/ai/AutoAwesome.kt:7` 等共享图标文件：
  153 个文件中的 155 个语义图标入口全部改为组合时读取 Mochi，删除本地路径与全局矢量缓存。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/theme/Theme.kt:270`：
  根主题提供 Mochi Lucide 图标源，库控件内的箭头、勾选等也使用同一图标库。
- `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/UiIconVectors.kt:13`：
  卡片 DSL 的 86 个图标名称映射到 Mochi；保留协议名称，收藏/星标保留实心与描边的区别。
  历史 `brand_*` 名称映射为对应功能的 Mochi 图形。
- `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/MochiControls.kt:662`：
  行尾箭头直接使用 `MochiLucideIcon`，移除手画折线的回退。
- `app/src/main/java/heizige/kk/khatkit/app/feature/chat/components/ai/completion/ChatCompletionProvider.kt:19`：
  后台补全数据保存图标名称，由聊天输入框在组合时解析；工具调用、市场筛选、设置列表同样延迟到组合时读取。
- `mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/KhatKitMediaPicker.kt:202`、
  `mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/components/MediaImagePager.kt:178`：
  媒体选择器使用 Mochi 图标，返回箭头保留 RTL 方向适配。
- `app/build.gradle.kts:18`：
  桌面拍照、翻译、图片生成快捷方式及自动化快捷开关的四个 Drawable，
  在构建时从所声明的 Mochi AAR 资源生成；不另存一套图标路径。
- `khatkit-ui/build.gradle.kts:35`、`mediapicker/build.gradle.kts:24`、`gradle/libs.versions.toml:123`：
  删除 Material Icons Extended 依赖。删除 `UiIconsSymbols*.kt`、`UiIconsBrands.kt`、
  `UiIconFoldedHands.kt` 旧图标集和四份静态 Drawable 源文件；旧文件可从 Git 历史恢复。
- `khatkit-ui/src/test/java/heizige/kk/khatkit/uikit/UiIconVectorsTest.kt:11`：
  校验卡片协议名称集合、图标是否存在于固定版本的 Mochi 目录，并防止旧图标集重新进入生产代码。

## 复现路径

1. 启动应用 → 聊天首页 → 输入框功能菜单 → 创建会话、发送消息、展开工具执行步骤；
   有工作区时输入文件补全前缀，查看文件与目录候选。
2. 设置 → 各分类和子页 → 检查更新、备份、助手、提供商、关于与赞助；
   打开带返回、展开、关闭、删除、复制和分享操作的页面或弹层。
3. 探索市场 → 逐个选择筛选标签 → 工具/卡片详情 → 本地工具列表。
4. 打开已安装的卡片 → 查看含图标的行、按钮、菜单、分页和表单；
   对比 `favorite` / `favorite_border`、`star` / `star_border`。
5. 聊天 → 添加图片 → 相册选择、网格勾选、图片预览 → 返回。
6. 桌面长按应用图标 → 拍照、翻译、图片生成；系统快捷设置 → 添加应用的自动化快捷开关。

前置条件：卡片已安装、媒体权限已授权、有图片可预览；工具步骤需要一条工具调用消息。
由 GitHub Actions 的 `Build APK` 工作流生成 APK 后再进行以下手动检查。

## 预期结果（待手动验收）

- [ ] 聊天、设置、市场、工具详情与卡片操作的功能图标均呈现 Mochi 图形，无旧 Material 图形混用。
- [ ] 返回、关闭、复制、分享、更多、展开和删除图标存在且仍可完成原操作；TalkBack 描述未丢失。
- [ ] 文件补全中的文件/目录图标可见，展开工具步骤不崩溃，市场筛选项可反复切换。
- [ ] 卡片历史图标名称仍可使用；实心/描边收藏和星标可区分；未知名称保留原先的空值处理。
- [ ] 图标颜色跟随所在组件的主题语义色；浅色与深色下无固定黑色图形导致看不清的问题。
- [ ] 三种 Mochi 外观中图标与库控件使用同一图标来源，切换外观后不残留旧全局图标缓存。
- [ ] 媒体选择和图片预览中的勾选、相机、图片、视频与返回图标存在，勾选与取消选择可操作。
- [ ] 阿拉伯语等 RTL 布局中，媒体选择和图片预览的返回箭头朝向右侧。
- [ ] 桌面三个快捷方式和自动化快捷开关显示 Mochi 图形，原有跳转与开关行为保持可用。

## 边界

- 浅色 / 深色 / 跟随系统，三种外观（含单色），玻璃开 / 关；
  覆盖设置后立即切换及退出应用后重开。
- 动效减弱、系统大字号、窄屏 / 宽屏：图标不挤压文字或缩小原来的点击区域。
- 返回手势 / 预测性返回：设置子页和图片预览逐层退出，打开弹层时先关闭弹层。
- 桌面快捷方式和快捷设置图标由系统着色，使用静态 Mochi 描边资源，不依赖 Compose 环境。
  新旧 Android 桌面与快捷设置的实际对比度仍需设备验收。

## 自动检查与接入核对

本地只运行 Kotlin 编译和 JVM 单测；视觉、触控和系统入口未作设备验证。

- 已通过 `:app:compileDebugKotlin`、`:app:testDebugUnitTest`、
  `:khatkit-ui:testDebugUnitTest`、`:mediapicker:testDebugUnitTest`。
  应用 1237 个用例（3 个跳过），界面模块 32 个，媒体选择器 9 个，共 1278 个，0 失败。
- 已通过 `:app:generateMochiSystemIcons`：四份系统 Drawable 从当前依赖生成；
  图标不存在或数据格式不支持时构建失败，避免生成空图标。
- 已通过固定版本图标目录校验及旧图标来源扫描。
  `app`、`khatkit-ui`、`mediapicker` 生产代码中 Material Icons 引用及本地图标 `ImageVector.Builder` 均为 0。
- 独立工作区使用已提交的 Mochi `.10` 检查；当前工作区的并行 WIP 使用 `.11`，
  上述完整检查也已通过。只提交本次图标改动，并行 WIP 保留为未提交状态。

Mochi 接入核对：

- [x] 图形来自 `mochi-icons`，保留的 `ImageVector` 接口仅转发到 Mochi。
- [x] 根主题统一图标源；没有增加页面外观或明暗分支。
- [x] 没有新增手画 Path、emoji 图标、图标库依赖或复制 Mochi 实现。
- [x] 页面仍使用现有语义色，图标兼容当前 Mochi 样式与字重。
- [x] 卡片协议白名单、操作事件和图标内容描述保持兼容。
- [ ] 真机视觉、操作、无障碍及系统入口验收。
