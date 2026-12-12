# 同步 RikkaHub 3.3.2–3.3.4

## 范围

来源为 `rikkahub/rikkahub` 的 `3.3.1..3.3.4`，目标固定在
`4a05c4087`（3.3.4）。3.3.2、3.3.3 的更新内容相同，不重复移植。
沿用本仓选择性同步方式，保留 KhatKit 包结构、Mochi UI、版本号和发布流程。

## 对照

| 上游功能或修复 | 来源提交 | 本仓落地 |
|---|---|---|
| Gemini 更高推理强度 | `6e709e04a` | Google 与 Interactions 的 XHIGH / MAX 映射到 `xhigh`；旧模型仍使用原有 thinkingBudget。 |
| 泰语 | `702ee1c14` | 迁入 app、oauth、search 中实际存在的资源键，加入语言选择器和打包语言列表。KhatKit 独有文案仍回退默认语言。 |
| 会话草稿 | `463ac23c7` | 独立原子文件保存文字、附件、编辑状态及引用；300ms 防抖、页面销毁时补写；会话令牌防止旧页面覆盖新页面。删除会话清理草稿，历史消息仍引用的附件不删除。 |
| 发送后滚动方式及连续发送修复 | `2afc907d2`、`27f123daf`、`17739023e`、`dfcf07dcb` | 默认跟随回复；可选置顶用户消息。长消息最多露出底部 120dp，回复向下展开；键盘收起不破坏锚点；每次发送重新请求滚动；减弱动效时直接定位。 |
| 后台手动压缩 | `7f11a5f15` | 使用已有会话任务与前台保活，关闭表单或切换会话后继续；聊天内显示处理状态，错误回到对应会话。 |
| APIMart 媒体生成 | `22b3473db`、`e258d9de2` | 在现有生成页接入 GPT-Image-2.6 Flare / Sunburst 与 MiniMax-H3，默认禁用提供商。异步提交后每 5 秒查询，最长 15 分钟；取消退出轮询。图片参考图编码为 data URI，视频结果经现有下载中心保存，不把视频载入 Base64 内存。 |
| 忽略电池优化入口 | `eb417de21` | 通知设置显示当前状态，跳转系统授权页，返回时刷新；加入设置搜索锚点。 |
| 录音保持亮屏 | `cc8735431` | 连接、录音及收尾期间保持亮屏。 |
| 图片大小及 OOM | `f37f66b31`、`a45e43674` | 限制 400 万像素及 8000px 长边，按需采样并精确缩放，保留 EXIF 方向修正和 GIF 行为；生成内存不足显示提示。 |
| 长工具调用中途落库 | `3aade2e59` | 复用本仓检查点回调，普通会话满 30 秒存已到达的步骤；编码任务保持原有每步保存。持久化失败记录日志，最终仍尝试保存。 |
| 连接测试使用模型重写配置 | `1fb091529` | 流式、非流式和工具测试统一使用模型解析后的提供商，包含地址、鉴权、协议及路径。 |
| 实时听写停止丢最后一段 | `7f0a05043` | 先停止采集并等待录音任务结束，再提交音频；等待最后转写或空缓冲确认，最多 5 秒；区分 VAD 自动提交与停止提交。 |
| Shell 步骤说明 | `55a0631fe` | `workspace_shell` 支持可选 description，展示时优先使用，完整命令仍留在详情。 |

视频每任务生成一段，现有设置表单保留图片数量与尺寸选项；视频的 `resolution`、
`duration`、`aspect_ratio`、`image_with_roles`、`video_urls`、`audio_urls` 等通过模型自定义
参数传入。添加本地图片时作为 `reference_image`，高级首尾帧角色使用自定义参数。
结果复用生成历史，点击视频用系统播放器，保存用系统文档导出。

### 已有行为与不适用项

- `conversation_search` 已向仓库传入当前 `assistantId`，角色记忆工具另有角色隔离，本次保留。
- KhatKit 悬浮球使用普通 Surface，没有上游导致 OOM 的变形阴影缓存；不迁入另一套悬浮球实现。
- 本仓没有上游快速入门卡片，无需删除。
- README 赞助商排序、上游技能删除、版本号和 APK 产物不迁入。
- 为完成应用检查，补齐主分支现有 Mochi API 适配：历史/收藏撤销改用现有全局 Toast，
  搜索/MCP 下拉刷新使用新版参数；保持原有删除、撤销、刷新动作。

## 自动检查

在隔离工作树完成，未操作手机、未本地打包 APK，未调用真实计费 API。

- `:app:compileDebugKotlin` 通过。
- `:app:testDebugUnitTest`：1368 项，0 失败，9 项既有跳过。
- `:ai:testDebugUnitTest`：260 项，0 失败、0 跳过。
- `:speech:testDebugUnitTest`：46 项，0 失败、0 跳过。
- `git diff --check` 通过。

新增回归覆盖 Gemini 新旧推理协议、图片尺寸/采样、VAD 提交顺序、连续发送锚点、
草稿序列化/历史附件所有权/编辑恢复、APIMart 提交轮询下载、视频结果、失败与取消。
APIMart 流程测试使用本地 HTTP 服务，验证下载请求不会携带提供商密钥。
测试通过不代表实机滚动、视觉、系统授权或真实提供商兼容性已验证。

## 手动验收

### 改动点

- `feature/settings/SettingPreferencesGeneralPage.kt:124`、`feature/chat/ChatScrollAnchor.kt:41`：
  滚动方式选择、发送及重新生成锚点。
- `core/data/files/ChatDraftRepository.kt:23`、`feature/chat/ChatViewModel.kt:368`：
  会话草稿恢复与保存。
- `feature/chat/helper/ChatManager.kt:1569`、`feature/chat/components/ai/CompressContextDialog.kt:32`：
  压缩转后台，复用会话任务状态。
- `feature/settings/SettingPreferencesNotificationPage.kt:166`：
  电池优化状态及系统入口。
- `feature/settings/MochiDemoSettings.kt:62`：泰语语言选项。
- `feature/imggen/ImgGenPage.kt:898`、`feature/imggen/ImgGenViewModel.kt:285`、
  `feature/settings/components/ProviderConfigure.kt:283`：
  APIMart 图片/视频生成、下载、播放及导出。
- `feature/favorite/FavoritePage.kt:92`、`feature/history/HistoryPage.kt:148`、
  `feature/search/SearchPage.kt:307`、`feature/settings/SettingMcpPage.kt:161`：
  现有 Mochi API 适配。

以上路径相对 `app/src/main/java/heizige/kk/khatkit/app/`。

### 复现路径

1. 设置 → 界面 → 通用 → 发送后滚动方式；各选一种，回聊天连续发送至少三轮，
   再上滑看历史、发送新消息、重新生成，包含很长的用户消息及折叠思考。
2. 聊天 A 输入文字、附件、引用，切到 B 输入不同草稿，再返回 A；编辑一条带附件的历史消息，
   切换并重启应用；另测发送后立即切换及删除含草稿的会话。
3. 已配置摘要模型且消息数足够的聊天 → 压缩上下文 → 确认 → 返回/切换会话。
4. 设置 → 通知 → 忽略电池优化，授权后返回；搜索“电池”定位该行。
5. 设置 → 语言 → ไทย，再切回中文。长按发送进行实时听写，立即停止，
   包含多段 VAD 分句和无有效音频两种情况。
6. 设置 → 提供商 → APIMart，填写自己的密钥并启用；生成页选择 Flare / Sunburst，
   分别测试纯文字、参考图、取消。选择 MiniMax H3，测试生成、图库播放、保存、取消保存及删除。
   高级视频参数在模型编辑页配置。
7. 历史/收藏左滑删除后点提示撤销；搜索结果和 MCP 列表下拉刷新。

### 预期结果

- [ ] 跟随模式每轮都跟随输出，上滑后允许阅读历史；再次发送恢复跟随。
- [ ] 置顶模式停在本轮用户消息，输出往下长；长消息只露出尾部，收起键盘不跳位。
- [ ] A/B 草稿相互独立，重启可恢复；编辑附件不误删历史文件，发送后不恢复旧稿。
- [ ] 压缩不占用弹窗等待，切换会话后继续；结束更新原会话，失败提示归属正确。
- [ ] 电池入口可打开系统页面，返回后状态更新。
- [ ] 泰语可选择，已有译文显示；实时听写停止后最后一段仍补到输入框，录音中屏幕保持亮。
- [ ] APIMart 图片进入图库；视频下载后可播放和导出，取消导出无成功提示。
- [ ] 失败和取消不显示空成功结果，提供商密钥不传给结果 CDN。
- [ ] 删除撤销仍生效，搜索与 MCP 刷新可完成，内容不被刷新指示遮挡。

### 边界与 Mochi 接入

- 浅色/深色、三种外观、玻璃开关、大字号、窄屏/横屏均待手测；本次新控件继续由主题取色和形状。
- 置顶滚动已接减弱动效；长消息、键盘开合、流式 Markdown 高度回缩和手动跳转待实机核对。
- 选择入口复用 Mochi 下拉、语言选择复用 MochiListPickerRow；新增通知行复用 CardGroup/MochiListRow。
  压缩确认使用 MochiDialog，视频图标来自 MochiLucideIcon。
- 生成页保留现有 Mochi 导航、返回拦截、顶栏 ID、列表惯性和安全区；不新增导航宿主或外观分支。
- 本批没有新标签栏、多级面板、HDR 或来源卡片转场，这些新增接入项不适用。
- 系统授权页面、系统视频播放器、文档导出页面由 Android 负责；无播放器时显示提示。
- 网络错误、无余额、超时、后台运行以及真实 APIMart 格式支持待有凭据的手动验收。
