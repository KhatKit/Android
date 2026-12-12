# Generative UI 验收（待设备手动验收）

> 实时计算、字段联动与输入状态保存已新增，见 [Vibe coding 本地联动验收](genui-live-prototype-verification.md)。
> 本文保留基础表单、Canvas 和既有版本的验收记录。

> 最新的生成说明、等待/错误状态、诊断与重试修复，以及小费分账的真实 JNI 回归，见
> [ChatPage 展开结构与 GenUI 修复](chat-disclosure-genui-verification.md)。

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/core/data/ai/tools/KhatKitTools.kt:1096`：注册内置 `render_generative_ui`，随助手工具列表下发；不要求安装市场卡片或开通 Hub 套餐。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/helper/GenerativeUiToolHelper.kt:22`：工具说明包含最小 DSL、属性规则、限额及 system prompt 提示；`:93` 从 assets 加载 wasm，`:103` 使用原有 `WasmScriptEngine`，`:106` 真实执行 `kk_handle`。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/data/GenerativeUiSpec.kt:26`：复用 `UiNodeParser` 的节点与属性白名单；`:16` 将 bridge 返回的规范化树、title、actions 存入普通工具输出，重进会话只重放数据，不重跑 wasm。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/GenerativeUiCard.kt:26`：已执行工具在消息正文内联渲染。`:34` 用 Mochi 列表行显示错误；`:47` 使用 `LocalKhatKitPageInline` + `NodeTreePage`，隐藏页面顶栏/底栏，聊天内视口最大 420dp，长内容在其中滚动。
- `app/src/main/java/heizige/kk/khatkit/app/feature/chat/ChatPage.kt:610`：只有当前可写、未生成中的会话安装动作回调；`ChatViewModel.kt:491` 再核对当前分支的工具调用与字段，把选择发为用户消息并继续生成。
- `app/src/main/assets/genui/manifest.json:1`：仅授予 `ui:render`；wasm 来源是 KhatKitCards 提交 `8a677f8` 的 `moonbit/src/card_gen_ui/`，产物 SHA-256 为 `0155889c17299b9303440854be813798aec8de364cbfa548997666a71b22fadd`（82848 字节）。

圆角在 `GenerativeUiCard.kt:58` 使用 `MochiTheme.shapes.extraLarge`（已是 Mochi 连续圆角 Shape）；
背景通过 `KhatKitPage.kt:56` 的 `LocalKhatKitPageBackground` 传入并由实际页面绘制，不会被内层默认底色覆盖。
Canvas 节点由 `UiCanvas.kt:41` 校验、`NodeCanvas.kt:37` 原生绘制；Lua 构造器和卡片发布词表同步支持。
完整 bridge 绘图协议及五种命令见 `script-api-reference.md:573`。Rust 的 WASM 前置校验同步支持
Canvas（`docscard-runtime-wasm/src/ui_canvas.rs:91`），两种 Android ABI 的内置库随本次源码重建。

内联入口使用消息 `ContentBlock`：现有 `ToolUIRegistry.Preview` 是 sheet 详情入口，
不适合作为这项功能的主体。普通调用从等待到已执行结果（含错误）保留在正文内联位置；
待用户批准或被拒绝的调用仍保留工具步骤的批准/拒绝交互。

DSL 支持 30 种：Column、Row、Box、Spacer、Divider、Card、Section、Group、ListRow、Text、Icon、
Markdown、Image、Badge、ProgressBar、TextField、NumberField、Slider、Switch、Checkbox、Select、
RadioGroup、CounterButton、Button、IconButton、Stepper、Selector、ChipRow、Dropdown、Canvas。
属性与字段类型沿用现有 DSL；拒绝 FilePicker/DirPicker、未知 kind/属性、modifier、控件自定义颜色、
Text/Icon 自定义字号、显式 scrollable Column。Image 仅接受 HTTPS。深度 ≤32、节点 ≤512、
spec ≤128 KiB、title ≤200 字符、actions ≤128；动作仅支持 `{message:string}`，不执行脚本。
不传 actions 时回传 action id。未提交的字段值是界面暂存状态；已提交值持久化在用户动作消息里。

顶层可选 `backgroundColor` 设置整个内联视口底色，支持既有主题角色（如 `surface_container`、
`primary_container`）以及 `#RRGGBB` / `#AARRGGBB`；省略时沿用 Mochi 分组底色。
底色与规范化节点树一起持久化；旧消息没有该属性仍可重放。视口使用主题 extraLarge 连续圆角裁切。
Canvas 的自定义颜色属于绘图内容，普通控件仍使用主题。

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

## 圆角、背景与 Canvas 复现

启动 → 助手 → 会话，请模型调用 render_generative_ui，传入下面参数：

~~~json
{
  "title": "Canvas 示例",
  "backgroundColor": "primary_container",
  "tree": {
    "kind": "Canvas",
    "height": 240,
    "viewBoxWidth": 100,
    "viewBoxHeight": 100,
    "contentDescription": "矩形、蓝色圆形、曲线与文字",
    "commands": [
      {"op":"rect","x":5,"y":5,"width":90,"height":90,"color":"#FFF4D8"},
      {"op":"circle","cx":50,"cy":45,"radius":22,"color":"#3366FF"},
      {"op":"path","style":"stroke","strokeWidth":2,"color":"#202020","segments":[
        {"op":"moveTo","x":10,"y":72},
        {"op":"quadraticTo","x1":50,"y1":50,"x":90,"y":72}
      ]},
      {"op":"text","x":30,"y":88,"text":"Canvas","fontSize":12,"color":"#202020"}
    ]
  }
}
~~~

再将背景改为 #FFE8F0，检查自定义颜色；省略背景对比主题默认值；退出重进和重启后检查图形与颜色。
限制：Canvas 高度 1–420dp（默认 200），逻辑视口每维 1–10000（默认 100），等比居中绘制并裁切。
每个 Canvas ≤256 条命令，路径每条 1–256 段、总计 ≤2048 段，首段必须 moveTo；坐标 ±10000，
宽高/半径 0–10000，线宽 0.1–100，绘图字号 1–100，文字 ≤512 字符；拒绝未知属性、非有限值与子节点。

## 预期结果

- [ ] 工具结果在聊天正文中显示 Mochi 控件，不自动打开全屏页或 sheet，也不只出现在折叠思考链里。
- [ ] 背景四角呈连续圆角，滚动时图形和底色均不穿出边界；未传背景色时使用主题底色。
- [ ] primary_container 随主题变化，#FFE8F0 显示指定底色；退出重进后保留颜色和图形。
- [ ] Canvas 可见矩形、圆形、曲线与文字；窄屏仍保持比例，TalkBack 读出绘图描述。
- [ ] 非法颜色、超限绘图或缺失路径坐标显示既有错误行，仍能继续聊天。
- [ ] 空姓名确认时出现现有字段校验提示，不发送消息；输入、开关与下拉选择都能修改。
- [ ] 确认后只发出包含 `type=generative_ui_action`、对应 `tool_call_id`、`action=confirm` 和当前 values 的用户消息，模型继续回复。
- [ ] 生成中、消息预览及归档会话的控件只读；切换消息分支后，动作只关联当前分支中的有效工具调用。
- [ ] 退出再进、重启后原 UI 仍渲染；已经发出的选择仍在用户消息中，重放不会再次执行 wasm 或自动发消息。
- [ ] 未知/空/超限的 spec 显示本地化 Mochi 错误行；模型可读取诊断重试，聊天和其它工具不崩溃。
- [ ] 长 Column 在受限视口中可滚到最后一个控件；消息列表仍可滚动，键盘出现后可看到并提交字段。

## 边界

浅色/深色、Mochi/iOS/Nothing、玻璃开/关、减弱动效、系统大字号、窄屏/宽屏均待手动检查。
长文本、512 节点、32 层、图片失败、多字段验证错误及连续点击均需关注可读性、滚动与回传次数。
自定义固定色需分别检查深浅主题的对比度；优先主题角色。检查 Canvas 边缘裁切、不同宽度缩放与长描述。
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

自动检查（2026-12-12，本次圆角 / 背景色 / Canvas）：

~~~bash
KHATKIT_NATIVE_LIB="$PWD/khatkit-core/target/debug/libkhatkit_core.so" \
KHATKIT_LUA_NATIVE_LIB=/home/heizige/文档/Android/Project/.khatkit-optional-lua-20261211/khatkit-lua/target/release/libkhatkit_lua.so \
  bash /home/heizige/文档/.codex-work/kkbuild.sh \
  :app:compileDebugKotlin :app:testDebugUnitTest :khatkit:testDebugUnitTest \
  :khatkit-ui:testDebugUnitTest :card-validator:test
cargo test --manifest-path docscard-runtime-wasm/Cargo.toml --offline --lib
~~~

以上命令均退出 0。JVM 合计 1782 用例：1776 通过、6 跳过、0 失败/错误。
app 1327（3 跳过）、khatkit 324（3 跳过）、khatkit-ui 37、card-validator 94。
其中 GenerativeUiSpecTest 7/7、GenerativeUiWasmTest 4/4、UiCanvasParserTest 13/13、
RustEngineTest 6/6 均无跳过；真实 JNI 覆盖 Canvas 指令、背景色持久化重放与 Lua 构造器。
Rust 库测试 50/50 通过，包括新增的 4 组 Canvas 校验用例。
未设置 KHATKIT_NATIVE_LIB 时普通 JVM 环境会明确跳过 WASM 用例，不会假报执行成功。

MoonBit 在卡片仓库 moonbit/ 执行 moon build --target wasm --release 成功；产物与 asset
的 SHA-256 一致。桌面 JNI 按当前 khatkit-core 源码重建，避免使用旧含 Lua 产物。
执行 ANDROID_NDK_HOME=/home/heizige/文档/Android/SDK/ndk/28.2.13676358 bash khatkit-core/build-android.sh --offline
退出 0，更新 arm64-v8a / x86_64 原生库，两个 ABI 均通过 verify-no-bundled-lua 检查。
日志：build/genui-canvas-complete.log、build/genui-canvas-rust-tests.log、build/genui-canvas-android-native.log。
git diff --check 通过；未本地组装 APK、未操作设备，上面的设备验收项仍保持未勾选。
