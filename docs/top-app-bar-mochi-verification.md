# TopAppBar 迁移为 Mochi demo 的验收清单

本次参考 [MochiAppStarter.kt](../../Mochi/example/src/main/java/ui/feice/mochi/starter/MochiAppStarter.kt)、[DemoApp.kt](../../Mochi/example/src/main/java/ui/feice/mochi/demo/DemoApp.kt)、[DemoWidgets.kt](../../Mochi/example/src/main/java/ui/feice/mochi/demo/common/DemoWidgets.kt)。编译和 JVM 测试不能代替设备上的视觉与交互验收；以下设备项待手动勾选。

## 改动点

- [MochiShell.kt:318](../app/src/main/java/heizige/kk/khatkit/app/core/ui/shell/MochiShell.kt#L318)：自持滚动容器与固定库顶栏作为兄弟节点；栏后取样、渐进模糊共用正文进度。短正文的大标题/紧凑页面直接交给库标题骨架。
- [MochiSettingsPageScaffold.kt:83](../app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/mochi/MochiSettingsPageScaffold.kt#L83)：分组设置页默认固定紧凑顶栏，不生成独立大标题，也不消费正文手势；保留设置搜索定位。
- [AssistantPage.kt:191](../app/src/main/java/heizige/kk/khatkit/app/feature/assistant/AssistantPage.kt#L191)：目录大标题位于懒加载正文，按实际列表位置与固定顶栏交接。
- [ChatPage.kt:993](../app/src/main/java/heizige/kk/khatkit/app/feature/chat/ChatPage.kt#L993)：聊天固定库顶栏，保留问候语、角色/模型、点击角色与搜索替换；消息列表保留唯一滚动所有者。
- [KhatKitPage.kt](../khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/KhatKitPage.kt)：DSL 自持短正文使用库标题骨架；自有懒列表的大标题在正文首项；inline 模式只保留外层路由顶栏，继续登记正文标题与边缘进度。
- [FavoritePage.kt:71](../app/src/main/java/heizige/kk/khatkit/app/feature/favorite/FavoritePage.kt#L71)、[QuickMessagesPage.kt:83](../app/src/main/java/heizige/kk/khatkit/app/feature/extensions/QuickMessagesPage.kt#L83)、[WorkspacePage.kt:100](../app/src/main/java/heizige/kk/khatkit/app/feature/workspace/WorkspacePage.kt#L100)：目录大标题由库懒列表拥有，浮动操作保留，底部留白使用库 inset。
- [NodeTreeRenderer.kt:143](../khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/NodeTreeRenderer.kt#L143)：显式 scrollable 根也使用页面懒列表；其它根关闭重复滚动，内部嵌套滚动区保留独立视口。
- 删除旧大标题高度裁切、手写折叠/吸附和 Material3 TopAppBar 滚动连接；WebView 保持独立原生视口。

## 复现路径

1. 启动 → 聊天：先看空会话，再打开已有长会话；点击标题选角色，进入/退出消息搜索，点击侧栏按钮。
2. 聊天侧栏 → 管理角色：滚动目录、搜索与清空、筛选标签、新建角色、进入详情后返回。
3. 设置 → 网络、搜索服务、服务商详情、语音、关于；设置搜索定位一个下方设置项。
4. 探索 → 卡片市场 → 卡片详情；切换列表筛选、搜索和刷新，再逐层返回。
5. 打开卡片页面：覆盖普通 DSL 正文、显式 scrollable 根、内部嵌套滚动区、懒列表、分页、有/无顶部栏、有/无大标题配置、顶部操作、底部确认以及加载更多。
6. 打开图片生成：切换生成/图库；打开网页：滚动、刷新、前进和更多菜单。

## 预期结果

- [ ] 分组设置页开头没有独立大标题和它的空占位；固定顶栏标题一直可见，分组小标题保留。
- [ ] 目录首次进入展示正文大标题；上滑时大标题随列表移动，进入栏后小标题渐显；回到顶部后展开。
- [ ] 标题不折叠时列表仍可滚动；手指滑动不会被另一套 TopAppBar 手势吞掉。
- [ ] 列表在顶部时栏后渐隐/阴影为零，滚动后逐渐出现；清空缓存或筛选使列表缩短后，回顶的渐隐/模糊恢复为零；玻璃开关改变材质，不改变页面结构。
- [ ] 搜索框可输入、清空和退出；聊天搜索按钮与标题点击区均可点击；退出后恢复角色名/模型名。
- [ ] 返回一次只退一层；侧推时库返回按钮与已登记的同语义操作共享；从来源卡片打开时整页一起变形。
- [ ] 图片生成新会话、网页刷新/前进/更多菜单与原有业务行为一致；网页没有新增外层滚动或折叠触摸监听。
- [ ] 卡片 inline 页只有一个顶栏，显式 scrollable 根使用整页唯一滚动容器；内部嵌套滚动区保留独立视口，分页位置、顶部操作、确认动作、加载更多与各页滚动位置保持有效。
- [ ] 首项不会被状态栏或顶栏遮住，末项可滚到浮动输入栏/底栏上方，固定工具栏不会被顶端渐隐糊掉。

## 边界

- 浅色/深色；Mochi/iOS/Nothing；玻璃开/关与滚动边缘模糊开/关分别组合。
- 系统大字号、TalkBack、减弱动效、窄屏/宽屏与横屏：不裁文字，按钮可点击范围至少 44dp。
- 系统返回、预测返回提交/取消、搜索展开时返回、卡片分页返回；空列表、短列表、长列表、重建后恢复。
- WebView 不纳入玻璃实时取样；原生视图与 Compose 正文不共享折叠手势。

## 静态接入核对

| 项目 | 本次处理 |
|---|---|
| 根主题与材质 | 沿用根部唯一 MochiTheme，页面不新增外观分支或新玻璃开关。 |
| 系统栏与安全区 | 沿用 RouteActivity 的 mochiEnableEdgeToEdge；库顶栏自带状态栏安全区，正文只让出一次栏高。 |
| 标题 | 设置紧凑；目录/DSL 需要的大标题放正文；不再自写高度裁切。 |
| 导航与返回 | 沿用 MochiNavHost、来源登记、PageBackInterceptor 与库 MochiBackButton。 |
| 顶栏操作 | 库 BarIconButton/BarIconDropdown 使用稳定语义 navId 与图标 contentKey。 |
| 标签与面板 | 保留现有导航/面板，不新增导航层级；DSL 分页/底部栏继续使用原业务状态。 |
| 内容变换 | 库标题接管文字模糊交接；正文卡片和已有内容变换沿用。 |
| 滚动/刷新/搜索 | 正文滚动拥有者唯一；保留业务搜索与刷新，使用 Mochi 默认惯性。 |
| 无障碍与动效 | 复用库语义/按压/减弱动画；设备行为待上方手动验收。 |
| 可选能力 | 不新增 HDR 或主题能力；不使用已废弃共享元素 API。 |
| 文案 | 沿用资源文案，无新增可见硬编码文案或装饰。 |

## 本地自动检查

已执行 `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :khatkit-ui:testDebugUnitTest --console=plain`，退出码 0，最终构建 31 秒。

- app：190 个测试套件，1308 例；1305 通过、3 跳过、0 失败/错误。跳过的是既有浏览器示例卡测试，因同级卡片夹具已转 WASM、缺少旧 JS 源文件。
- khatkit-ui：8 个测试套件，37 例全部通过；包含 [PageScrollRootTest.kt](../khatkit-ui/src/test/java/heizige/kk/khatkit/uikit/PageScrollRootTest.kt) 的 3 例真实 DSL 根滚动回归，以及 [MochiPageScrollStateTest.kt](../khatkit-ui/src/test/java/heizige/kk/khatkit/uikit/mochi/MochiPageScrollStateTest.kt) 的 7 例观察/触顶重同步回归。
- `git diff --check`：退出码 0；app/khatkit-ui 旧顶栏适配、Material3 TopAppBar 滚动状态与自制折叠引擎符号：0 处。
- 未在本地组装 APK，未操作手机；视觉、手势和大字号以本清单手动验收为准。
