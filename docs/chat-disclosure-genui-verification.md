# ChatPage 工具 Sheet 与 GenUI 修复（2026-12-13）

> 后续已新增 `bindings` 本地计算与字段联动，见
> [实时原型验收](genui-live-prototype-verification.md)。下面“字段仅本地改值、提交后模型计算”
> 是该次修复的能力边界，实时绑定的当前行为以上述文档为准。

## 改动点

- `ChatMessageDisclosure.kt:29`、`ChatMessage.kt:355`：助手整条消息使用实际的 `MochiListCard`，思考、工具入口、正文、引用和翻译作为卡片内的兄弟项。工具入口是可点击的 Mochi 行，详情另在 Mochi sheet 中展示。移除聊天路径中的自定义 `ChainOfThought` / `MochiExpandableOptionItem` 和额外的整卡 padding；分隔线、首末留白、按压高亮和高度变化交给库。
- `ChatMessageDisclosure.kt:46`：复用 `MochiListDisclosure`，与 Mochi demo 关于页的“其他开源项目”相同；展开内容立即组合，仅父卡片拥有高度动画。保留独立的 `ChainOfThought` 导出路径。
- `ChatMessageReasoning.kt:191`：思考项在生成中可真正收起，新流式内容不会覆盖手动选择；自动收起只在本次思考完成时处理一次。展开状态通过 `rememberSaveable` 保存，步骤移入“更多步骤”后仍可恢复。
- `ChatMessageTools.kt`：思考步骤仍使用 Mochi disclosure；客户端工具、服务端工具和 `ask_user` 行改为点击即打开 Mochi sheet，不再在消息内展开。客户端工具详情复用注册渲染器，服务端工具展示输入/输出，待审批工具把批准/拒绝放在面板顶栏，拒绝原因继续由 MochiDialog 收集。
- `ChatMessageTools.kt`：`ask_user` 的选项、补充输入、跳过和提交表单移入 Mochi sheet；答案仍在原调用项中更新。
- `ChatMessageTranslation.kt:105`、`ChatMessage.kt` 的引用分组：翻译和引用同样使用 disclosure；引用项为可打开链接的 `MochiListRow`。
- `ChatMessageEditedFiles.kt`：消息后的已修改文件列表使用分组行，前三个文件之后的更多项可用同一 disclosure 展开和收起，导出/分享入口保留原弹层。
- `GenerativeUiToolHelper.kt:22`：补全真实图标白名单、字段 ID / 值类型、Stepper / CounterButton 必填项与小费分账示例；说明仅字段状态在本地变化，按钮提交后模型计算，不承诺未实现的本地实时表达式；工具返回失败时要求模型根据诊断修正参数重试。
- `GenerativeUiResult.kt:19`、`GenerativeUiCard.kt:36`：区分等待、成功、生成参数失败和运行时不可用；失败项可展开诊断。失败数据不能因为附带树而被渲染成成功界面，也不会退回未经过 WASM 验证的输入。
- `ChatViewModel.kt:506`、`ChatPage.kt`：失败项可点击“修复并重新生成”，只查找当前会话当前分支的失败调用；归档、预览和生成中不安装重试回调。
- `ChatMessageCot.kt`：普通 GenUI 调用从等待到结果始终保留正文内联位置，待批准或被拒绝调用保留原工具交互。

来源：本地 `../Mochi/example/.../about/AboutPage.kt`，以及
[上游关于页](https://github.com/feice11/mochi-compose/blob/main/example/src/main/java/ui/feice/mochi/demo/about/AboutPage.kt)。
使用仓库版本目录指定的 Mochi API，未改库产物或引入新的动画引擎。

截图只包含通用错误行，没有那次工具调用的原始参数、诊断或设备日志，不能据此确定历史失败的唯一原因。
代码检查可以确认原说明未提供图标白名单、未讲清计算能力边界，且 UI 丢弃了失败诊断。
本次保留失败记录并提供修复入口；旧失败不会在重放时自动执行或被伪装成成功。

## 复现路径

启动 → 已配置模型的助手 → 会话，生成含思考、至少三个工具步骤及正文的回复。
分别展开/收起思考和更多步骤；点击客户端工具、服务端工具与询问用户行打开详情 sheet。测试待审批工具的批准、拒绝及拒绝原因输入。
为同一条消息添加翻译，使用含引用的搜索回复。
让助手修改至少四个工作区文件，展开/收起更多文件并检查文件详情、导出和分享入口。

新建会话，要求调用 `render_generative_ui` 生成小费分账表单：
NumberField 的 `id=bill`、`min=0`、`step=0.01`；
Slider 的 `id=tip`、范围 0–30、`step=1`；
Select 的 `id=people`、选项为字符串 `"1"` / `"2"` / `"3"` / `"4"`；
Button 的 `action=calculate`。
金额输入 268、小费设为 18%、人数选 `"3"`，点击计算。

失败复现：生成 `{"tree":{"kind":"Icon","name":"calculator"}}`，
或 `{"tree":{"kind":"Text","text":"Test","fontSize":24}}`。
展开失败项查看诊断，点击“修复并重新生成”。再切换分支、进入只读预览和归档会话检查重试限制。

## 预期结果

- [ ] 所有展开标题为真实 Mochi 列表行，箭头从右转向下；标题和内容属于同一张卡，没有嵌套的圆角行底块。
- [ ] 连续快速点按时卡片从当前高度接续，正文没有另一套高度动画追赶；收起后没有残余空白。
- [ ] 思考生成中手动收起后保持收起；默认预览和完成后自动收起仍服从设置。
- [ ] 滚动离开再回来、步骤进入更多步骤后，已保存的展开选择能恢复。
- [ ] 点击客户端工具行直接打开 Mochi sheet，参数和结果由对应渲染器展示；消息内没有工具展开内容或“查看工具详情”按钮。
- [ ] 点击服务端工具行直接打开 Mochi sheet，输入、输出和执行中状态可查看。
- [ ] 待审批工具的批准和拒绝位于 sheet 顶栏；批准继续执行，拒绝可填写原因。
- [ ] 点击 `ask_user` 行打开 Mochi sheet，选项、补充输入、跳过、提交及答案状态均可用。
- [ ] 普通思考步骤仍由 Mochi disclosure 展开；详情 sheet 关闭后留在当前对话。
- [ ] 翻译、引用与正文共享分组结构；引用项可以打开对应来源。
- [ ] 修改文件列表前三项直接可见，更多项可反复展开/收起，点击文件仍进入原详情。
- [ ] GenUI 等待时显示正在生成；停止且无结果时说明未生成，不提前显示格式错误。
- [ ] 小费表单能修改并提交全部字段，模型收到 268、18、`"3"` 后计算：小费 48.24、合计 316.24；均分按货币精度处理，不能承诺所有人四舍五入后仍精确相加。
- [ ] 错误项能显示具体节点/属性诊断；“修复并重新生成”发送对应调用的修复请求并继续对话。
- [ ] 预览、归档和生成期间不显示可点击重试；切换分支不能修复其他分支中的旧调用。
- [ ] 重进会话重放成功结果和失败记录，不重新运行 WASM 或自动发送消息。

## 边界

浅色/深色、Mochi/iOS/Nothing、玻璃开/关、系统关闭动画、系统大字号、窄屏/宽屏均待设备手动验收。
覆盖无思考、单步、多步骤、长工具名、待批准、拒绝、多问题表单、长引用标题、翻译生成中、快速反复展开。
GenUI 覆盖字段校验失败、无效 JSON、缺失树、`success=false` 携带树、运行时缺失、历史结果、长表单滚动与键盘遮挡。
系统返回和预测性返回沿用页面与详情弹层的既有宿主，本次未增加页面返回处理器。

Mochi 接入核对：

| 要求 | 本次落地 |
|---|---|
| 主题、外观、颜色、字阶 | 已接入：沿用根主题，消息卡颜色来自既有设置与主题，行使用库字阶；无外观/玻璃分支 |
| 连续圆角、间距、分隔线 | 已接入：消息卡片与思考 disclosure 使用 `MochiListCard` / `MochiListDisclosure`；工具入口使用可点击 `MochiListRow`，详情使用 `MochiSheet` + `KkSheetScaffold` |
| 内容变换、单一高度所有者 | 已接入：思考 disclosure 的箭头与卡片高度由 Mochi 管理；工具详情由 Mochi sheet 管理开合，不再改变消息卡片高度 |
| 按压、禁用、语义、大字号、减弱动画 | 已接入：库列表行、sheet 顶栏按钮、MochiDialog 和表单控件；系统字号及减弱动画待设备验收 |
| 滚动与惯性 | 已接入：思考预览、工具图片和 GenUI 视口保留 Mochi 惯性；页面消息列表仍是原 LazyColumn |
| 标题骨架、导航、顶栏 ID、来源 morph、标签栏、多页面板 | 不适用：没有新页面、导航栏或多页面板 |
| 文案、图标、可选效果 | 已接入：宿主新增文案为英/中资源，图标来自 Mochi；没有新增 HDR、玻璃开关或废弃接口 |
| 验证边界 | 本地仅编译和 JVM / JNI 测试；未组装 APK、未操作设备，视觉、触摸与 TalkBack 待主人验收 |

## 自动检查

使用隔离工作树，合并最新思考图标、媒体动效和存储页改动，使用当前 Mochi `0.4.0-khatkit.13`，
执行 `:app:compileDebugKotlin :app:testDebugUnitTest --offline`，编译通过。
JVM 单测 196 个套件、1,342 项：1,339 项通过、3 项跳过、0 失败。
跳过项均为 `BrowserExampleCardsTest`，原因是既有同级示例夹具缺失。
GenUI 的 7 项规范解析、4 项结果/修复请求和 5 项 WASM/JNI 集成测试全部通过；
WASM 测试显式加载本项目已构建的宿主 JNI，包含小费字段持久化与提交（268、18、`"3"`）。
媒体分组测试已更新为等待中 GenUI 保持内联位置，并通过。
`git diff --check` 通过。未组装 APK，未进行设备视觉或交互验收。
