# Mochi 效果盘点

2026-12-12，范围为 `codex/effects`。下表位置以本次修改前基线为准，路径前缀
`app/src/main/java/heizige/kk/khatkit/app/` 简写为 `app/`。
「已用」是源码接入证据，不代表已通过设备验收。

核对来源：

- Mochi `llms.txt`、中文接入/设计规范、`docs/zh_CN/components/*.md`。
- `mochi-compose/src/main/java/ui/feice/mochi/effect/**`、`basic/**` 的组件接口、手势与降级实现。
- 本仓 app 与 khatkit-ui 的组件调用点，检索包含 import 与实际调用，以下只引用实际调用。
- 本仓锁定 `0.4.0-khatkit.12`。本地 Mochi 源树的 ContextMenu 文档/API 较旧；
  已只读核对该版本 sources.jar：公开 `preview`、`onPreviewClick`、`blurBackdrop`、
  `MochiItem.onClick/enabled`。以实际依赖接口为准，不修改库或 Maven 产物。

| Mochi 效果/组件 | 作用 | 本仓适用页面（基线 file:line） | 状态 |
|---|---|---|---|
| MochiContextMenu | 长按浮起预览、快捷菜单 | `app/feature/chat/RoleDrawerList.kt:151`；`app/feature/history/HistoryPage.kt:199`；`app/feature/assistant/AssistantPage.kt:153`；`app/core/ui/components/ai/ModelList.kt:686`；`app/feature/explore/MarketListRows.kt:422` | 本次应用 E1–E5；`StorageImages.kt:109` 已用；不改消息正文 |
| MochiMorphIcon | 图标状态原位变形 | `app/core/ui/components/ai/ModelList.kt:556`；`app/feature/download/DownloadCenterPage.kt:146` | 本次应用 E6；下载中心已用 |
| MochiBlurText | 状态文字替换 | `app/feature/chat/RoleDrawerList.kt:187`；`app/feature/settings/SettingAboutUpdate.kt:126` | 本次应用 E7；关于页已用 |
| MochiBlurVisibility | 显隐及占位过渡 | `app/feature/automation/TriggerCardEditor.kt:138`；`app/feature/extensions/PromptPage.kt:431` | 已用；本次不改表单与其它任务负责的文件 |
| MochiBlurCrossfade | 不同内容的原位替换 | `app/feature/chat/RoleDrawerList.kt:186`；`app/feature/assistant/AssistantRoleNameplate.kt:124` | 本次应用 E7；角色铭牌已用 |
| MochiCounterText | 数字逐位滚动，保留整串读屏语义 | `app/feature/workspace/WorkspaceDetailPage.kt:727`；`app/feature/stats/StatsPage.kt:160` | 本次应用 E8；统计已用 |
| MochiDigitWheel | CounterText 的内部数字滚轮实现 | `app/feature/stats/StatsPage.kt:160` | 跳过直接调用：源码无名为 MochiDigitWheel 的公开组件，CounterWheel 是 internal；选择数字应使用 WheelPicker/Stepper |
| mochiPressGlow / mochiPressDeform | 按压光与跟手形变，滚动让行 | `app/feature/explore/ExploreMarketPage.kt:1580`；`khatkit-ui/.../mochi/KkInteraction.kt:117` | 已用；不叠加第二套按压/触感 |
| MochiGlassBlobs | 多个动态玻璃块融合 | `app/feature/explore/ExploreMarketPage.kt:561`（轮播候选） | 跳过：内容列表没有需要相互融合的浮动控件，常驻装饰会增加 GPU 开销 |
| MochiEdgeBlur / mochiScrollEdgeBlur | 顶栏下方滚动边缘渐进模糊 | `app/core/ui/shell/MochiShell.kt:306`；`khatkit-ui/.../KhatKitPage.kt:217` | 已用公开 modifier；不在页面再盖一层，也不臆造同名 composable |
| MochiPullRefresh | 下拉刷新状态、指示器与回弹占位 | `app/feature/settings/SettingMcpPage.kt:169` | 已用 Scaffold 的 onRefresh；公开 API 是 rememberMochiRefreshState/RefreshIndicator，不改现有刷新生命周期 |
| MochiOverscroll | 越界橡皮筋与惯性 | `app/RouteActivity.kt:264` | 已用根 ProvideMochiOverscroll；不重复包页面 |
| MochiSwipeRow | 左右滑快捷操作 | `app/feature/history/HistoryPage.kt:221`；`app/feature/assistant/AssistantRoleNameplate.kt:69` | 已用；长按预览保留横滑，由移动阈值取消长按 |
| MochiReorder | 长按排序、浮起让位 | `app/feature/settings/SettingSpeechPage.kt:269` | 已用 rememberMochiReorderState；模型收藏仍保留独立拖拽手柄，不给手柄增加预览 |
| MochiSelectFrame | 带预览的选择卡片 | `app/feature/settings/MochiThemePreviews.kt:52`；`app/feature/assistant/components/ui/AvatarShapeSheet.kt:75` | 已用；本次不改外观设置 |
| MochiTip | 页内提示卡/按钮提示气泡 | `khatkit-ui/.../mochi/MochiLists.kt:331` | 已用 TipPopover；跳过新增首次提示持久化，当前任务没有新的首次引导需求 |
| MochiGauge | 有明确上下限的容量仪表 | `app/feature/settings/SettingFilesPage.kt:325`（容量候选） | 跳过：现有空间统计不是本次范围，未知上限不能伪装成百分比 |
| MochiStepSlider | 离散档位选择 | `app/core/ui/components/ai/ReasoningPicker.kt:162` | 已用；本次不改推理设置 |
| MochiHoldButton | 按住填满才提交危险动作 | `app/feature/history/HistoryPage.kt:180` | 已用 DialogAction.holdToConfirm；预览菜单不新加不可撤销删除 |
| MochiCarousel | 露出邻项的卡片轮播 | `app/feature/explore/ExploreMarketPage.kt:561` | 已用；不额外添加轮播 |
| MochiIndexBar | 字母快速定位 | `app/feature/assistant/AssistantPage.kt:143`（列表候选） | 跳过：助手与模型按业务顺序/供应商分组，并非 A–Z；索引会破坏原顺序 |
| MochiThemeReveal | 明暗揭开、整套外观模糊替换 | `app/core/ui/theme/Theme.kt:332` | 已用根 Host；页面不另起主题过渡 |
| MochiBounce | 状态改变后图标轻弹 | `app/feature/settings/SettingAboutUpdate.kt:118` | 已用 mochiBounce；本次不叠加到已有按压/计数上 |
| MochiMiniature | 实际界面的缩小预览 | `app/feature/settings/MochiThemePreviews.kt:52`（选择框候选） | 跳过：外观预览由其它任务负责，本文只记录，不改现有实现 |
| MochiPager | 分页/指示器能力 | `app/feature/settings/provider/ProviderModelList.kt:416` | 已用 HorizontalPager 骨架；源码无 MochiPager 公开组件，库公开 MochiCarousel/MochiPageControl；非本次改造范围 |

## 本次应用与价值

| 编号 | 文件/改动 | 为什么值得 | 如何验证 |
|---|---|---|---|
| E1 | `RoleDrawerList.kt`：角色行预览名称、描述、最近会话标题；切换/编辑菜单，`ChatDrawer.kt` 只补编辑回调 | 当前抽屉只有角色，不能按旧需求虚构会话列表；不需进入设置即可查看完整描述 | 长按显示摘要，松手不切角色；点击仍切角色；编辑进入对应角色 |
| E2 | `HistoryPage.kt`：会话摘要预览，打开/置顶菜单 | 历史页才是真实会话列表；只用现有标题和更新时间，不把摘要的空 messageNodes 显示为 0 条消息 | 长按不导航；打开进入同一会话；置顶改变状态；横滑删除/撤销保留 |
| E3 | `AssistantPage.kt`：管理条目预览与编辑/设当前/复制快捷操作 | 复用已有业务回调，预览不重复组合铭牌操作菜单或查询记忆 | 轻点保留来源转场；长按取消不改变助手；菜单调用已有动作 |
| E4 | `ModelList.kt`：模型 ID、供应商、能力标签预览，复制 ID/供应商设置 | 区分显示名与真实请求 ID；原长按跳设置仍可从菜单到达；不展示 API Key/自定义请求体 | 复制得到完整 modelId；轻点仍选模型；收藏手柄仍排序 |
| E5 | `MarketListRows.kt`：目录条目详情摘要与详情/复制名称菜单 | 一级市场和全量目录共用行，长描述可在进入详情前查看；预览不发起安装 | 长按显示本地化简介/版本；详情跳原页面；行尾安装与 busy 行为保留 |
| E6 | `ModelList.kt`：供应商折叠箭头使用 MorphIcon | 折叠方向有连续状态反馈，不增加额外动效容器 | 连点展开/折叠时从当前形状继续，分组数量与定位不变 |
| E7 | `RoleDrawerList.kt`：回复中/最近时间共用 BlurCrossfade，时间使用 BlurText | 流程结束和跨日期更新时文字不瞬切；避免同排同时堆回复与时间 | 回复开始/结束只显示对应状态，时间变化过渡，无双份清晰文字 |
| E8 | `WorkspaceDetailPage.kt`：已选择数量与导出进度文字使用 CounterText | 离散选择和导出完成数变化有反馈；不是连续拖动读数 | 增减选择/批量导出数字改变，按钮仍按原条件启用，整数读屏完整 |

共享只读预览放 `core/ui/components/ui/ItemContextPreview.kt`，因为至少五个功能复用。
预览只接收已加载字符串与展示槽，不查询数据库、不读文件、不启动网络、不暴露秘密配置。
`rememberKkReduceMotion` 禁用新的长按预览形变，保留轻点与原有可见操作入口；系统减弱动效的长按降级边界在验收单明确列出。
工作区文件长按已有批量选择（`WorkspaceDetailPage.kt:768`），本次不抢占；存储图片
（`StorageImages.kt:109`）已有独立预览，均不重复改造。

## 验收与接入边界

沿用根 MochiTheme、现有安全区/导航/顶栏 ID/分组/回弹；本次没有新页面、标签栏、多页面板或共享顶栏控件。
预览用主题 token，菜单复用 MochiContextMenu，不另写浮层、动画或触感。
详细人工步骤见 [mochi-effects-verification.md](mochi-effects-verification.md)。
编译/JVM 结果在交付时记入该验收单；未操作设备，视觉、手势和无障碍尚待人工验收。
