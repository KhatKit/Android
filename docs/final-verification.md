# 本轮整体验收（12 项需求）

核对日期：2026-12-12；分支 `codex/verify`，功能基线 `c73cb0cb2`。
本轮只补验收与变更记录，不重做功能、不改 UI 或主逻辑、不推送、不触发 Actions、不生成 APK、不操作设备。
“已实现”表示代码路径存在且已静态核对；不表示视觉、触摸、读屏或远端服务验收通过。
当前任务只提供了 12 项需求摘要，没有更早的完整原始需求；以下按该摘要核对，不推定未提供的细节。
结论：9 项已实现、3 项部分（性能、搜索玻璃、GitHub Action），未发现整项没有代码落点的需求；各项未验边界仍保留。

## 1. 需求对照

代码路径约定：`app/` 代表 `app/src/main/java/heizige/kk/khatkit/app/`，
`uikit/` 代表 `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/`，
`picker/` 代表 `mediapicker/src/main/java/heizige/kk/khatkit/mediapicker/ui/`。
所有行号均对应上述功能基线；验证文档中的历史构建数字不代替本轮检查。

| # | 需求 | 状态 | 当前代码落点与行为 | 验证文档 / 缺口原因 |
|---|---|---|---|---|
| 1 | 长按正文引用 | 已实现 | `app/core/ui/components/message/ChatMessage.kt:635` 稳定正文安装选择容器；`ChatMessageSelection.kt:65` 接管正文菜单与本次复制；`app/feature/chat/ChatSelectionBar.kt:31` 引用/复制/全选；`app/feature/chat/hooks/ChatInputState.kt:70` 逐行 Markdown 引用与草稿合并 | [引用与首页 A](chat-quote-home-verification.md#a-长按选择引用)；代码块菜单、流式结束、选择柄及返回仍待设备验收 |
| 2 | 极简首页 | 已实现 | `app/feature/chat/ChatWelcome.kt:55` 问候资源、`:62` 懒列表、`:90` 居中主题文字、`:109` 建议 chip；`ChatPage.kt:698` 注入昵称/助手名及原回调 | [引用与首页 B](chat-quote-home-verification.md#b-极简首页)；超长昵称、IME、最大字号与横屏待验 |
| 3 | GenUI / MoonBit wasm | 已实现 | `app/core/data/ai/tools/KhatKitTools.kt:1096` 注册工具；`app/feature/genui/helper/GenerativeUiToolHelper.kt:93` 读 asset、`:100` 真实 WasmScriptEngine 执行并 finally 关闭；`app/core/ui/components/message/ChatMessage.kt:567` 内联；`app/feature/chat/ChatViewModel.kt:491` 当前分支动作回传 | [GenUI](genui-verification.md)；本轮额外运行真实 JNI 用例，结果见 §2；MoonBit 源码在卡片仓，本轮未改或重编该仓 |
| 4 | 性能 | 部分 | `app/core/ui/components/ui/ToolWaveLoadingIcon.kt:45` 缓存 Path、`:61` 仅运行态推进帧；`WobbleRing.kt:13` 无采样数组；`app/feature/genui/GenerativeUiCard.kt:27` remember 解析与 `:46` 420dp 视口；`uikit/NodeTreeRenderer.kt:119` 顶层块懒加载；`app/feature/backup/tabs/ImportExportTab.kt:71` 文件 IO 转后台 | [工具波浪](tool-wave-loading-verification.md)、[GenUI](genui-verification.md)、[备份](backup-avatar-shapes-verification.md)；没有本轮前后帧耗时、内存、功耗或长会话基准，不能宣称整体验收达标；嵌套在单个顶层节点内的子树并非逐节点懒加载 |
| 5 | 备份页 Mochi 化 | 已实现 | `app/feature/backup/BackupPage.kt:27` 四 tab 保活；`components/BackupTabScaffold.kt:21` 懒加载紧凑骨架；`tabs/ImportExportTab.kt:172` 分组行；`tabs/RemoteBackupTab.kt:123` state 驱动远端文件 sheet；WebDavTab/S3Tab/ReminderTab 保留配置与提醒 | [备份与形状](backup-avatar-shapes-verification.md)；WebDAV/S3 实际连接、恢复与删除未执行；Pager 减弱动效边界见 §5 |
| 6 | 35 形状库 | 已实现 | `app/core/ui/components/ui/RoleAvatarStyle.kt:52` 35 个稳定名称、`:67` 资源标签、`:109` 映射轮廓，未知值回 Circle；`app/feature/assistant/components/ui/AvatarShapeSheet.kt:52` 定位当前项、`:63` 自适应网格、`:75` 库选择框 | [备份与形状](backup-avatar-shapes-verification.md)；Circle 使用 MochiCapsule、Square 使用 MochiSuperellipse，其余目录轮廓复用已有 MaterialShapes；所有头像内容及按下裁切待验 |
| 7 | 媒体玻璃 | 已实现 | `picker/components/MediaPickerGridWithOverlays.kt:122` 单独录网格、浮层后绘制；`picker/components/MediaImagePager.kt:147` 独立图片来源、`:181` 控件取样；`app/core/ui/components/ui/ImagePreviewDialog.kt:78` 大图下载按钮取样 | [玻璃验收](glass-searchbar-verification.md)；异步图片、翻页/缩放、图形降级与真实取样效果待验 |
| 8 | 搜索玻璃 | 部分 | `app/core/ui/components/ui/KkSearchBarLayout.kt:24` 正文与栏分离；`ui/mochi/MochiSettingsPageScaffold.kt:73` 搜索槽；`app/feature/search/SearchPage.kt:169` 结果来源；`ui/KkSearchHost.kt:62` 展开浮层来源 | [完整入口表](glass-searchbar-verification.md#搜索栏改动点与覆盖范围)；助手折叠入口、侧栏固定标题区无滚动来源，保留库纯色回退；ChatPage 标题搜索被原工作包明确排除，不能声称所有搜索入口均玻璃化 |
| 9 | 工具水波加载 | 已实现 | `app/core/ui/components/ui/ToolWaveLoadingIcon.kt:38` 原图标 + 双环、固定 20dp、单一弹簧与减弱动效；`app/core/ui/components/message/ChatMessageTools.kt:85`、`:176` 本地/服务端工具；`app/feature/splash/SplashIntro.kt:326` 复用路径 | [工具波浪](tool-wave-loading-verification.md)；并行、短任务、取消/失败与退场需设备确认 |
| 10 | 长按预览 | 已实现 | `app/feature/chat/RoleDrawerList.kt:152`、`app/feature/history/HistoryPage.kt:229`、`app/feature/assistant/AssistantPage.kt:160`、`app/core/ui/components/ai/ModelList.kt:693`、`app/feature/explore/MarketListRows.kt:447` 共五处 ContextMenu | [效果验收 E1–E5](mochi-effects-verification.md)；抽屉当前只有角色，会话预览放历史页；收藏拖柄、文件批选不抢占；系统关动画时新增预览禁用，保留原操作入口 |
| 11 | Mochi 效果盘点 | 已实现 | [效果盘点](mochi-effects-audit.md) 记录 25 项及采用/跳过原因；E6 `app/core/ui/components/ai/ModelList.kt:555` 箭头 MorphIcon，E7 `RoleDrawerList.kt:208` BlurText，E8 `app/feature/workspace/WorkspaceDetailPage.kt:729`、`:744` CounterText | [效果验收 E6–E8](mochi-effects-verification.md)；不是强制使用全部效果，跳过项有业务理由；盘点内部分行号为改动前基线，以本表为准 |
| 12 | GitHub Action | 部分 | `.github/workflows/build-apk.yml:13` workflow_dispatch，`:48` debug job，`:77` CI 构建，`:89` 上传 artifact、`:96` 保留 14 天；`:98` release job 另有签名/JNI/Lua 检查 | 已具备构建流程；当前合并基线的远端运行结果与 APK 未验证，本任务禁止 push，因此未触发；配置存在不等于 CI 成功，手动交付路径见 §4 |

## 2. 自动检查

编译与 JVM 任务严格顺序执行，没有并发 Gradle。构建脚本统一锁及缓存位置，未直接执行 gradlew。

```bash
bash /home/heizige/文档/.codex-work/kkbuild.sh :app:compileDebugKotlin
KHATKIT_NATIVE_LIB=/home/heizige/文档/Android/Project/KhatKit/khatkit-core/target/debug/libkhatkit_core.so \
  bash /home/heizige/文档/.codex-work/kkbuild.sh :app:testDebugUnitTest
```

| 检查 | 本轮结果 |
|---|---|
| Kotlin 编译 | `BUILD SUCCESSFUL`，1m52s，145 个任务执行；非零告警，含 AGP/compileSdk 兼容提示、Android analytics 只读及既有弃用/opt-in 提示 |
| app JVM 单测 | `BUILD SUCCESSFUL`，34s，267 个任务（123 执行、144 up-to-date）；XML 汇总 193 类、1322 项，1319 通过、3 跳过、0 失败/错误；GenUI Spec 6/6、真实 JNI/Wasm 3/3、引用 4/4、LegacyImportGuard 5/5 通过 |
| `<string name>` 集合 | values 3253、values-zh 3253；英文独有 0、中文独有 0、重复 key 各 0；无需补资源 |
| RoundedCornerShape | grep 命中 1 行，仅 `app/themecompat/CompatMaterial3.kt:16` 注释；生产 import/调用 0 |
| 三库 import | 全仓 Kotlin（排除 build）Kedge 0、Miuix 0、Khromia 0 |
| 硬编码中文 `Text("…")` | 按仓库原正则命中 3 个文件、13 行，未增加；记录基线为 34 个文件，当前命中均为 Preview 或文档示例，见 §5 |
| 页面系统栏分支 | `isAppearanceLightStatusBars` 在 app/src/main 的 Kotlin 命中 0 |
| GenUI asset | card.wasm 82813 字节；SHA-256 `c3eea0999a1933f70eb5ccf965a427782c7555ed8f8590b2a21d661872aa6828`，与专项验收记录一致 |
| 补丁格式 | `git diff --check` 通过；本轮不修改 Kotlin、资源、版本目录或依赖 |

JVM 数字来自 `app/build/test-results/testDebugUnitTest/TEST-*.xml` 根属性 tests/failures/errors/skipped 求和，
不是从 Gradle task 数量推算；3 项跳过均在 BrowserExampleCardsTest，同级 KhatKitCards 的
browser_checkin/browser_compare_prices 缺 main.js（当前为 wasm 布局），非 GenUI native 跳过。
native 环境变量只读取既有 Linux JNI 产物，本轮未修改主仓工作树或重新构建该产物。

资源集合使用 Python 标准库 ElementTree 解析（不按行数估算），可复现：

```bash
python3 - <<'PY'
import xml.etree.ElementTree as E
from collections import Counter
keys = []
for locale in ("values", "values-zh"):
    names = [n.attrib["name"] for n in E.parse(f"app/src/main/res/{locale}/strings.xml").getroot().findall("string")]
    keys.append(set(names))
    print(locale, len(names), len(set(names)), "duplicates", sum(v - 1 for v in Counter(names).values()))
print("en-only", sorted(keys[0] - keys[1]))
print("zh-only", sorted(keys[1] - keys[0]))
PY
grep -rn 'RoundedCornerShape' app/src/main --include='*.kt'
for pattern in 'import heizige.kk.kedge' 'import top.yukonga.miuix' 'import heizige.kk.khromia'; do
  grep -rl "$pattern" . --include='*.kt' --exclude-dir=build | wc -l
done
grep -rlP 'Text\("(?![^"]*\$)[^"]*[\x{4e00}-\x{9fff}]' --include='*.kt' app/src/main | wc -l
grep -rnP 'Text\("(?![^"]*\$)[^"]*[\x{4e00}-\x{9fff}]' --include='*.kt' app/src/main | wc -l
```

## 3. 六个重点组件静态抽查

“继承库”仅指源码接法，没有替代深色、大字号、系统动画关闭的设备检查。已只读核对 Mochi llms.txt、
中文接入/设计规范及专项文档；没有修改 Mochi 或 Maven 产物。

| 文件（位置） | strings | 深色/玻璃 | 大字号 | 减弱动效 |
|---|---|---|---|---|
| ChatSelectionBar `:31` | 三个按钮均 R.string，英/中成对 | MochiGlassCapsule + 根主题，无页面外观分支 | 横向滚动 + 渐隐，按钮默认触摸高度；最大字号待验 | BlurVisibility/按钮继承库；无自建动画 |
| ChatWelcome `:55` | 问候/副标题/chip/草稿均资源 | MochiTheme 色与字阶，无页面玻璃分支 | 一行标题先缩再省略，超高可纵滚、chip 横滚；不保证长名全文展示 | `:65` 明确关 velocity blur；文本/显隐交库 |
| ToolWaveLoadingIcon `:38` | 无新增可见文案，沿用工具行标题语义 | 主题 primary/secondary/内容色 | 非点击固定 20dp 图标，不含文字；相邻长标题待验 | `:51` snapTo，`:61` 不订阅帧；MorphIcon 使用 snap |
| GenerativeUiCard `:26` | 宿主标题/错误 R.string；spec.title、模型字段属工具数据 | 标题主题字阶，现有 NodeTreePage/控件同源 | 420dp 最大视口与顶层懒加载；深层长内容、IME、字段提示待验 | 没有新动画，节点控件继承库；深层复用行为未做设备验证 |
| BackupPage `:27` | tab、子页字段/操作使用资源 | MochiTabRow、子页懒骨架/列表行，主题统一 | 横滚 tab、自然行高、远端文件 LazyColumn；密码/键盘待验 | 组件继承库，但 `:40` 直接 animateScrollToPage，无显式 KkReduceMotion 分支；风险待设备确认 |
| AvatarShapeSheet `:45` | 标题和 35 个标签资源化 | groupedContainer + SelectFrame/SelectionCheck，无外观分支 | `:49` 用 fontScale 增列宽、标签自然换行、网格懒加载 | 初始 scrollToItem 无动画；sheet/选择框交库，无第二套动效 |

没有发现本任务允许范围内的阻塞性资源、禁用 import 或圆角调用问题，因此未改生产源码。

## 4. 手动验收清单汇总（全部待验）

每行同时给改动点、复现路径、可勾选结果、边界；详细操作沿用链接专项文档，不把本轮自动成功写成已真机验证。

| 项目与改动点 | 复现路径/前置 | 预期结果（待逐项勾选） | 边界 |
|---|---|---|---|
| 引用：ChatSelectionBar `:31` / ChatMessage `:635` | 启动 → 已有含正文/代码的会话 → 等生成结束 → 长按拖选 | [ ] 引用/复制/全选只作用选区；[ ] 引用带发送者且发送后清除；[ ] 代码原菜单、编辑和草稿不受影响 | 流式/停止、纯引用/附件、多行、切会话、返回、最大字号 |
| 首页：ChatWelcome `:55` | 启动 → 新会话；分别配置有/无模型、图片能力与昵称 | [ ] 问候居中；[ ] 底部建议回调正确；[ ] 键盘/多行输入不遮 chip；[ ] 首消息后欢迎层退出 | 长名、窄/宽/横屏、IME、最大字号、三外观 |
| GenUI：GenerativeUiCard `:26` | 可 tool calling 模型 → 按专项 JSON 生成表单 → 提交 → 重进/切分支 | [ ] 正文内联；[ ] 必填错误阻止发送；[ ] 动作仅回传当前分支一次；[ ] 历史只重放；[ ] 无效 DSL 显示错误行 | 512 节点/32 层、深嵌套、长文本/图片失败、只读、键盘/返回、TalkBack |
| 性能：ToolWaveLoadingIcon `:45` / NodeTreeRenderer `:185` | 长会话、多个并行工具、大 GenUI、长备份文件列表；同设备同数据前后对比 | [ ] 记录帧耗时/卡顿/内存；[ ] 停止工具与退出后无常驻动画；[ ] 字段回收不丢值 | 玻璃开/关、低图形档、减弱动效、冷/热启动；仅观察流畅不能当量化结论 |
| 备份：BackupPage `:27` / RemoteBackupTab `:123` | 设置 → 数据备份四 tab；准备有效/损坏 ZIP 和 WebDAV/S3 测试端点 | [ ] 切 tab 保状态；[ ] 导入导出结果可恢复；[ ] 连接失败可重试；[ ] 删除/覆盖先确认；[ ] 提醒落盘 | 慢网/断网/取消/进程重建、长文件名、IME、返回/预测性返回、最大字号、动画关闭切 tab |
| 形状：AvatarShapeSheet `:46` | 侧栏 → 助手管理 → 助手基本设置 → 头像形状 | [ ] 35 项可选且立即更新；[ ] 重进定位当前；[ ] 未知值回 Circle；[ ] 图片/文字/图标轮廓与按钮按压一致 | 旧名称、英/中标签、窄/宽屏、最大字号、返回/预测性返回 |
| 媒体：MediaPickerGridWithOverlays `:122` | 聊天 → 附件 → 图片（已有权限和彩色多屏图片）→ 滚动/搜索/预览；聊天大图下载 | [ ] 玻璃跟图片变化；[ ] 翻页缩放持续更新；[ ] 关闭玻璃文字清晰；[ ] 选择顺序/下载反馈保留 | 无权限/空相册/异步加载、低档、IME、大字号、返回/预测性返回 |
| 搜索：KkSearchBarLayout `:24` | 设置/提供商/技能/市场/聊天记录/模型/表情/下载搜索；准备多屏结果 | [ ] 有来源时取样随滚动；[ ] 无来源纯色可编辑；[ ] 只有前景输入可聚焦；[ ] 取消清除筛选且返回不双退 | 空结果/长列表、重排、键盘、降级、最大字号、预测性返回 |
| 水波：ToolWaveLoadingIcon `:38` | 已配置工具的聊天 → 执行 → 完成/失败/停止 → 重试 | [ ] 槽位固定；[ ] 原图标仍可识别；[ ] 波纹连续进退；[ ] 审批/ask_user 不变；[ ] 关动画无波动 | 短/慢/并行、折叠回收、长标题、大字号、返回 |
| 预览：ContextMenu 五处（§1 #10） | 长按抽屉角色/历史会话/管理助手/普通模型/市场条目 | [ ] 只显示已加载信息；[ ] 取消不改状态；[ ] 快捷动作对应条目；[ ] 原点击/横滑/拖柄仍工作 | 无描述/长 ID/上下边缘/搜索/安装中、动画关闭替代路径、TalkBack、返回/预测性返回 |
| 效果：ModelList `:555` / RoleDrawerList `:208` / WorkspaceDetailPage `:729` | 模型分组折叠、回复时开侧栏、工作区批选/导出 | [ ] 箭头接续；[ ] 回复/时间不重叠；[ ] 计数跨位可读且读屏完整 | 快速反向、0/1/9/10、窄屏大字号、系统动画关闭、返回 |
| Actions：build-apk.yml `:13` | 后续由主代理按授权合并/推送后，Actions → Build APK → 对应分支 → debug/版本输入 | [ ] 对应提交运行成功；[ ] 下载 khatkit-apk-debug；[ ] 核对版本和包名；[ ] 再按上列设备清单验收 | 未推送提交不会进入 APK；release 另核对签名/JNI；artifact 14 天 |

共同边界：所有 UI 至少浅/深色、Mochi/iOS/Nothing、玻璃开/关、系统最大字号、减弱动效、窄/宽屏检查；
涉及面板/页面的项目覆盖返回提交与取消。此表没有一项设备结果被勾选。

## 5. 已知缺口与后续处理

- 性能只有代码层局部优化证据，缺量化目标与前后基准；大量深嵌套 GenUI 节点仍可能整块组合，不能把顶层 LazyColumn 说成 512 节点全懒加载。
- 搜索未达到“每一个入口都有玻璃”的字面覆盖：无背景来源的固定区按库退纯色，ChatPage 标题搜索沿用原实现；这是已知覆盖边界，详见专项入口表。
- 备份点击 tab 在 `app/feature/backup/BackupPage.kt:40` 直接启动 Pager 动画，没有显式读取统一减弱动效值；Compose 系统动画倍率是否足以覆盖该路径本轮未运行确认，作为真实待验风险保留，不在收尾包改交互。
- 新增长按预览在系统动画关闭时被禁用（专项验收明确如此）；常用操作有替代入口，但“减弱动效时仍可长按预览”未实现，不应当作完整无障碍验收通过。
- 本轮 JNI 用例只证明 Linux JNI + bundled wasm 路径；Android ABI、release R8、触摸/读屏、持久化重进 UI 与远端备份仍需对应构建/设备验收。
- 当前 Actions 结果未知，未触发构建；已有 workflow 不能证明本次合并 APK 成功。
- 中文 Text 正则命中保留存量：CardGroup.kt 4 行、Tag.kt 5 行均为 Preview；permission/RememberPermissionState.kt 4 行在注释示例；本轮未迁移这些无关文件。CompatMaterial3.kt 的圆角注释也未作为生产违规改写。
- 编译存在既有告警，本轮没有运行 Android Lint，也没有把编译/单测结论扩大为 lint、视觉或交互“全通过”。
