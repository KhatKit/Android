# Mochi 组件统一验收

本轮覆盖侧栏浮动样式、头像、活动指示器、网络内容骨架、提供商排序和动态尺寸动画。
实现参考本地 Mochi 的接入规范、设计规范及 Sidebar / Avatar / Progress / Skeleton demo。
以下视觉与操作项目待主人手动验收；本轮不操作设备、不在本地组装 APK。

## 改动点

| 入口文件 | 改动 |
| --- | --- |
| `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingThemeSubPages.kt:544` | 导航设置增加「侧边栏样式」；默认推开，浮动选项直接使用 Mochi Floating，包括宽屏。 |
| `app/src/main/java/heizige/kk/khatkit/app/feature/chat/ChatPage.kt:205` | 把保存的样式传给 Mochi 侧栏；角色标题使用骨架等待。 |
| `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/UIAvatar.kt:111` | Mochi 官方头像和编辑按钮，保留文字、图片、颜色和裁剪；旧头像形状数据仍可读取。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkCompat.kt:41` | 不确定进度统一为 Mochi 活动指示器；有限的真实进度使用 Mochi 环/条。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkLoadingSkeleton.kt:31` | 统一行、列表和图片占位；减弱动效时静止；辅助功能可感知正在加载，不朗读假的占位内容。 |
| `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/SkeletonAsyncImage.kt:24` | 共享图片加载占位，模型变化重置，成功和失败均结束占位。 |
| `app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingProviderPage.kt:65` | 原生 Mochi 分组行，长按拖柄排序和无障碍上下移动，持久化顺序。 |
| `app/src/main/java/heizige/kk/khatkit/app/feature/settings/helper/ProviderOrderExtensions.kt:8` | 搜索排序只调整匹配项；隐藏项保留槽位；更新使用最新设置，保留并发更新的凭据。 |
| `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ai/McpPicker.kt:302`、`McpPickerSection.kt:53` | 聊天选择器与角色设置两个入口共用连接等待判断；首次工具列表显示骨架，重连保留缓存计数。 |
| `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/webview/WebView.kt:327` | 远程主文档首次可见前显示骨架，已显示页面后保留正文；错误、停止和释放结束等待。 |
| `app/src/main/java/heizige/kk/khatkit/app/feature/settings/components/ASRProviderConfigure.kt:661` | 下载等待响应时显示占位，接入真实下载任务进度，未知总量使用统一活动指示器。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkModifiers.kt:42` | 共用尺寸动画尊重减弱动效与祖先动画归属。 |
| `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/MochiContainers.kt:74`、`MochiControls.kt:272`、`KkGroupedList.kt:114`、`NodeTreeRenderer.kt:340` | 卡片与分组沿用 Mochi 原生高度动画，动态内容只有一层尺寸动画；视口、滚动与导航保持独立。 |

网络骨架接入了提供商模型/账户/连接测试、MCP、市场、工具目录/健康检查、搜索、翻译、图片生成、
欢迎小组件、备份列表、工作区/文件、技能 URL 导入、更新检查、赞助信息、远程图片和浏览器。
已有缓存和流式正文保持可读；实际上传/下载继续显示真实进度。没有可见输出的后台请求不添加占位 UI。

## 复现路径

1. 聊天 → 设置 → 主题 → 导航 → 侧边栏样式；分别选推开、浮动，返回聊天打开侧栏，重启后再次检查。
2. 侧栏 → 角色 → 编辑角色 → 基础设置；编辑头像文字、图片和颜色；返回聊天、角色列表检查同一头像。
3. 设置 → 提供商；准备至少四个提供商，其中两个名字能被同一搜索词命中；拖柄排序后进入详情并返回，
   再搜索、拖动匹配项、清空搜索、重启。另用 TalkBack 的「上移 / 下移」操作。
4. 用慢网或无缓存的账号依次打开提供商模型/连接测试/OAuth、MCP、市场详情、工具目录/健康检查、
   搜索、赞助、WebDAV/S3 备份列表、工作区文件和浏览器远程链接；再断网、重试、取消或返回。
5. 聊天发起翻译、压缩上下文、带推理和工具调用的请求、图片生成；观察首个结果前与流式内容到达后的切换。
6. 设置 → 语音识别 → 本地 Sherpa；分别下载引擎与模型，覆盖等待响应、收到总量、完成、失败和取消。
7. 展开/收起设置条件行、工具结果、卡片 DSL 动态分组；连续操作中断动画，修改多行输入和错误文案。
8. 打开远程图片预览、聊天背景、欢迎小组件图片和网站图标；覆盖正常、缓存命中、失效 URL。

## 预期结果

- [ ] 默认推开保留原有行为；浮动样式和 Mochi demo 一样覆盖正文，窄屏和宽屏都可开关，返回先收侧栏。
- [ ] 所有角色头像使用官方 Mochi 组件；编辑/裁剪、默认图标、图片失败回退、文字与颜色正常。
- [ ] 不确定等待呈现同一 Mochi 活动指示器；已知下载百分比持续前进，不伪造百分比或卡在 0%。
- [ ] 首次请求出现相应内容占位；成功替换为内容，失败退出骨架并显示原有错误/重试入口。
- [ ] 再次刷新保留缓存，流式内容到达后保持可读；取消、返回或失败后不残留永久骨架。
- [ ] 远程网页出现第一帧后撤下骨架；点击站内链接不会被自动导航回最初 URL；浏览器返回/停止可用。
- [ ] 提供商拖动有完整分组外观与边缘滚动，松手后顺序持久；搜索时隐藏项位置不变。
- [ ] 排序期间其他设置更新不会丢失凭据/模型；详情入口、空列表和无搜索结果状态可用。
- [ ] TalkBack 可执行提供商上下移动；拖柄至少 44dp；不朗读假的骨架标题/头像。
- [ ] 卡片、条件行与动态内容改变尺寸时连续过渡，快速反向操作不跳到旧高度；没有两层尺寸动画互相拉扯。
- [ ] 系统关闭动画后，尺寸动画直接到终态、骨架静止；运行中切换系统动画设置也生效。

## 边界

- 浅色 / 深色、Mochi / iOS / Nothing、玻璃开 / 关。
- 窄屏 / 840dp 以上宽屏，打开侧栏期间旋转或改变窗口宽度。
- 系统大字号、RTL、TalkBack；长提供商名称、长角色名、纯文字与失效图片头像。
- 无缓存首屏、缓存刷新、空结果、离线、HTTP 错误、SSL 错误、任务取消与连续重试。
- 提供商搜索期间拖动、拖到视口边缘、拖动中列表被更新或移除条目。
- 返回手势 / 预测性返回、键盘弹出、卡片展开后返回；不改变 Mochi 导航宿主与返回单点。
- 滚动视口、导航与手势不附加全屏尺寸动画；卡片由 Mochi 高度动画独占，普通动态内容使用共享尺寸动画。

## 自动检查记录

2026-11-29，在独立工作树整合主分支 `e63875090` 后执行：

- `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --offline --console=plain`：通过。
- JVM 报告共 169 个测试套件、1206 项测试，失败 0、错误 0、跳过 3。
- 本轮新增 5 项测试，覆盖侧栏样式默认值与序列化兼容、完整列表排序、搜索排序保留隐藏项位置和使用最新条目数据。
- `git diff --check`：通过。
- 未组装 APK，未操作设备；上述手动验收项目尚未执行。

排序适配集中依赖 Mochi 当前 lazy section 的稳定 key 格式，升级 Mochi 后需回归拖动排序。
