# Generative UI 验收（待设备手动验收）

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/core/data/ai/tools/KhatKitTools.kt:1096`：注册内置 `render_generative_ui`，随助手工具列表下发；不要求安装市场卡片或开通 Hub 套餐。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/helper/GenerativeUiToolHelper.kt:22`：工具说明包含最小 DSL、属性规则、限额及 system prompt 提示；`:93` 从 assets 加载 wasm，`:103` 使用原有 `WasmScriptEngine`，`:106` 真实执行 `kk_handle`。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/data/GenerativeUiSpec.kt:26`：复用 `UiNodeParser` 的节点与属性白名单；`:16` 将 bridge 返回的规范化树、title、actions 存入普通工具输出，重进会话只重放数据，不重跑 wasm。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/GenerativeUiCard.kt:26`：已执行工具在消息正文内联渲染。`:34` 用 Mochi 列表行显示错误；`:47` 使用 `LocalKhatKitPageInline` + `NodeTreePage`，隐藏页面顶栏/底栏，聊天内视口最大 420dp，长内容在其中滚动。
- `app/src/main/java/heizige/kk/khatkit/app/feature/chat/ChatPage.kt:610`：只有当前可写、未生成中的会话安装动作回调；`ChatViewModel.kt:491` 再核对当前分支的工具调用与字段，把选择发为用户消息并继续生成。
- `app/src/main/assets/genui/manifest.json:1`：仅授予 `ui:render`；wasm 来源是 KhatKitCards 提交 `00937f4` 的 `moonbit/src/card_gen_ui/`，产物 SHA-256 为 `c3eea0999a1933f70eb5ccf965a427782c7555ed8f8590b2a21d661872aa6828`（82813 字节）。

内联入口使用消息 `ContentBlock`：现有 `ToolUIRegistry.Preview` 是 sheet 详情入口，
不适合作为这项功能的主体。待执行工具仍沿用现有思考步骤，已执行结果（含错误）才进入正文。

DSL 支持 29 种：Column、Row、Box、Spacer、Divider、Card、Section、Group、ListRow、Text、Icon、
Markdown、Image、Badge、ProgressBar、TextField、NumberField、Slider、Switch、Checkbox、Select、
RadioGroup、CounterButton、Button、IconButton、Stepper、Selector、ChipRow、Dropdown。
属性与字段类型沿用现有 DSL；拒绝 FilePicker/DirPicker、未知 kind/属性、modifier、自定义颜色、
Text/Icon 自定义字号、显式 scrollable Column。Image 仅接受 HTTPS。深度 ≤32、节点 ≤512、
spec ≤128 KiB、title ≤200 字符、actions ≤128；动作仅支持 `{message:string}`，不执行脚本。
不传 actions 时回传 action id。未提交的字段值是界面暂存状态；已提交值持久化在用户动作消息里。

## 复现路径

前置：安装包含本次提交的 APK，助手已有支持 tool calling 的可用模型；无需设备权限、市场卡片或联网获取 wasm。

启动 → 当前助手 → 新建会话，发送：
“请调用 render_generative_ui，生成一个行程选择表单：姓名必填、通知开关、交通方式下拉菜单和确认按钮；
点击确认后根据我的选择继续建议行程。不要输出代码块。”

可让模型按以下精确参数调用工具，以隔离模型生成 DSL 的差异：

```json
{
  "title": "行程选择",
  "tree": {
    "kind": "Column",
    "spacing": 8,
    "children": [
      {"kind": "TextField", "id": "name", "label": "姓名", "required": true},
      {"kind": "Switch", "id": "notify", "label": "通知", "value": true},
      {"kind": "Dropdown", "id": "transport", "label": "交通方式", "options": ["火车", "飞机"], "value": "火车"},
      {"kind": "Button", "label": "确认", "action": "confirm"}
    ]
  },
  "actions": {"confirm": {"message": "按这些选择继续规划行程"}}
}
```

模型调用完成后，先空着姓名点击确认，再填姓名、切换通知与交通方式并确认。退出会话、重进并重启应用，
检查历史结果；再进入消息预览、切换消息分支，检查回传归属。
错误路径：让模型分别调用未知 `WebView`、Text 的未知属性 `onclick`、空 Column、深度 33、
513 节点、重复字段 id；检查工具错误行。可用 JVM 测试稳定重现错误，避免模型自动纠正参数。

## 预期结果

- [ ] 工具结果在聊天正文中显示 Mochi 控件，不自动打开全屏页或 sheet，也不只出现在折叠思考链里。
- [ ] 空姓名确认时出现现有字段校验提示，不发送消息；输入、开关与下拉选择都能修改。
- [ ] 确认后只发出包含 `type=generative_ui_action`、对应 `tool_call_id`、`action=confirm` 和当前 values 的用户消息，模型继续回复。
- [ ] 生成中、消息预览及归档会话的控件只读；切换消息分支后，动作只关联当前分支中的有效工具调用。
- [ ] 退出再进、重启后原 UI 仍渲染；已经发出的选择仍在用户消息中，重放不会再次执行 wasm 或自动发消息。
- [ ] 未知/空/超限的 spec 显示本地化 Mochi 错误行；模型可读取诊断重试，聊天和其它工具不崩溃。
- [ ] 长 Column 在受限视口中可滚到最后一个控件；消息列表仍可滚动，键盘出现后可看到并提交字段。

## 边界

浅色/深色、Mochi/iOS/Nothing、玻璃开/关、减弱动效、系统大字号、窄屏/宽屏均待手动检查。
长文本、512 节点、32 层、图片失败、多字段验证错误及连续点击均需关注可读性、滚动与回传次数。
系统返回/预测性返回沿用聊天页：无新增导航栈；菜单打开时先关菜单，键盘打开时先收键盘。
设备视觉、触摸与 TalkBack 未验证；本地编译和 JVM 结果不能替代这部分验收。

Mochi 接入核对：

| 要求 | 落地 |
|---|---|
| 主题、颜色、字阶、形状、外观 | 沿用根主题与 `NodeTreePage`；标题用 `MochiTheme.textStyles`，错误用 `MochiListSection/Row`；无页面级外观/玻璃分支 |
| 控件、按压、触感、禁用与减弱动效 | 复用现有节点渲染器，不另建 spring/scale/haptics；只读通过 `NodeTreePage(readOnly)` 下传 |
| 长内容、Overscroll、惯性 | 沿用节点宿主受限视口、LazyColumn 与 Mochi 滚动惯性；不接受模型自定义 modifier 或滚动容器 |
| 内容变换、卡片高度动画 | 沿用节点渲染器与 Mochi 行/卡片控件；没有第二个高度动画所有者 |
| 标题骨架、共享顶栏 ID、来源 morph、标签栏、sheet 返回 | 不适用：只新增消息内联内容，未增加页面、顶栏、标签栏或 sheet |
| 文案、图标、安全区、可选能力 | 宿主文案为英/中资源；模型内容属于工具数据；图标经原白名单；安全区沿用聊天页；未新增可选视觉能力或依赖 |

自动检查（2026-12-12，Android 功能提交 `37d9bd109`）：

```bash
KHATKIT_NATIVE_LIB=/home/heizige/文档/Android/Project/KhatKit/khatkit-core/target/debug/libkhatkit_core.so \
  bash /home/heizige/文档/.codex-work/kkbuild.sh :app:compileDebugKotlin :app:testDebugUnitTest
```

编译与 JVM 单测成功：192 个测试类、1318 个用例，1315 通过、3 跳过、0 失败/错误。
其中 `GenerativeUiSpecTest` 6/6、`GenerativeUiWasmTest` 3/3 通过，JNI 用例无跳过；
实际加载本仓 asset 并经既有 `WasmScriptEngine` 执行，验证 bridge 输出重放、动作值回传、
MoonBit 未知 kind 拒绝、Rust 未知属性拒绝、缺失能力和损坏 wasm 不回退到原始输入。
未设置 `KHATKIT_NATIVE_LIB` 的普通 JVM 环境会明确跳过 3 个 native 用例，不会假报执行成功。

MoonBit 在卡片仓库 `moonbit/` 执行
`MOON_HOME=/home/heizige/文档/Android/KhatKitCards/.toolchain/moon ../.toolchain/moon/bin/moon build --target wasm --release`
成功；构建产物与 asset 的 SHA-256 一致，manifest 也一致。`git diff --check` 通过。
未本地组装 APK、未操作设备、未推送；上面的设备验收项仍保持未勾选。
