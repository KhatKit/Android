# Vibe coding：GenUI 本地联动（2026-12-12）

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/data/GenerativeUiBindings.kt:12`：
  GenUI 新增可选 `bindings`。绑定唯一节点 key，
  从声明字段读取值，即时更新文字、列表行数值、进度及按钮禁用状态；支持算术、数值字符串转换、
  定点格式、比较、布尔运算、条件分支和文本拼接。编译时核对操作参数及输出类型。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/data/GenerativeUiSpec.kt:31`：
  校验并持久化绑定，旧消息缺少绑定仍可重放；
  动作提交重新计算禁用状态。只有声明字段进入用户动作消息。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/helper/GenerativeUiToolHelper.kt:23`：
  向模型提供实际表达式协议、示例及限制，
  明确交互原型与工作区源码的区别；生成失败沿现有诊断与重试流程修复。
  节点 key 是宿主定位信息，不发给旧 native 属性解析器；WASM 返回后核对结构再恢复已校验的 key。
  渲染属性仍来自实际 WASM/bridge 输出，不拿输入树代替失败结果。
- `app/src/main/java/heizige/kk/khatkit/app/feature/genui/GenerativeUiCard.kt:41`：
  输入用 JSON Saver 保留类型、中文、多选、空输入；
  外部状态交给 `NodeTreePage`，局部重算不重建字段状态。
- `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/NodeTreeRenderer.kt:77`：
  新增可选外部字段状态及展示树解析回调。
  滚动、字段校验和页面身份继续绑定源树，避免拖动时刷新滚动位置；既有卡片入口省略参数即可。

## 复现路径

启动 → 支持工具调用的助手 → 新会话，发送：

“调用 render_generative_ui，做一个能立即使用的小费分账计算器。用 bindings 在本地实时显示小费、
总额和人均金额，字段是金额、小费百分比、人数。不要用每次改值都发消息的实现。
保留一个‘请助手检查’按钮，点击后才发送当前字段。”

金额设 268、小费设 18%、人数选 3。连续修改三项，再清空金额，重新输入。
滚动到卡片离开屏幕后返回，旋转屏幕，再点击助手检查。
进入历史预览、归档和生成中的会话，检查只读状态；另生成一条新原型，检查状态归属。

可使用下面的确定性工具参数验证最小本地计算，不需要等待模型另算结果：

```json
{
  "title": "小费计算",
  "tree": {
    "kind": "Column",
    "spacing": 8,
    "children": [
      {"kind": "NumberField", "id": "bill", "label": "金额", "value": 268, "min": 0, "step": 0.01},
      {"kind": "Slider", "id": "tip", "label": "小费（%）", "value": 18, "min": 0, "max": 30, "step": 1},
      {"kind": "Text", "key": "result", "text": "请输入金额"}
    ]
  },
  "bindings": {
    "result": {
      "text": {
        "op": "concat",
        "args": [
          "小费 ",
          {"op": "fixed", "args": [
            {"op": "div", "args": [
              {"op": "mul", "args": [{"field": "bill"}, {"field": "tip"}]},
              100
            ]},
            2
          ]}
        ]
      }
    }
  }
}
```

完整的三结果计算器和真实 WASM 重放案例见
`GenerativeUiBindingsTest.kt` 的 `tipPrototype()` 与 `GenerativeUiWasmTest.kt`。

## 预期结果

- [ ] 拖滑块、改金额和人数时本地立即更新；没有新增用户消息或模型请求。
- [ ] 268 / 18% / 3 得到小费 48.24、总额 316.24、人均显示 105.41。
- [ ] 清空金额、无效数值、除零与溢出显示原占位内容，旧结果不残留，也不显示 NaN/Infinity。
- [ ] 数值变化不重置输入焦点、字段值或当前滚动位置；连续读数直接显示，没有计数动画追赶。
- [ ] 卡片滚动回收、屏幕重建后输入恢复；新工具调用使用自己的初始值。
- [ ] 点击明确的动作按钮才把声明字段发给助手；动态禁用时不能发送动作。
- [ ] 历史预览、归档、生成中仍遵守原有只读规则，不产生新消息。
- [ ] 未知字段、重复目标 key、未知操作、错误参数类型和绑定禁用属性有诊断及现有修复入口。
- [ ] 旧结果不含 `bindings` 时仍能显示、提交和重放。

## 边界

绑定最多 128 个目标、表达式深度 16、总表达式节点 2048、每个字符串 4000 字符，
整体仍受 128 KiB GenUI 规范限制。绑定只读字段、更新指定展示属性，不运行 JavaScript、
不访问文件或网络、不自动发送消息，不绑定字段值、动作、图标、URL 或布局属性。
定点显示使用 HALF_UP，计算使用有限 Double；适合交互原型，不提供十进制记账或尾差分配算法。

输入保存属于 Compose 保存状态，不是额外数据库草稿；彻底结束应用会话后仍按规范初始值重放。
已提交值继续保存在原用户动作消息。模型生成能力与具体提供商有关，真实模型和设备交互尚待验收。

Mochi 接入：沿用根主题、原生字段/按钮/分组、主题圆角、受限滚动视口及原有单一高度所有者；
逐帧计算的读数直接显示。未增加页面、导航、标签栏、弹层、材质开关、图标或宿主可见文案，
因此这些接入项沿用原入口。需手动覆盖浅/深色、三种外观、玻璃开/关、大字号、窄/宽屏、
减弱动画、键盘和返回手势，编译通过不代替视觉或触摸验收。

## 自动检查

隔离工作树执行 `:app:compileDebugKotlin :app:testDebugUnitTest :khatkit-ui:testDebugUnitTest --offline`，
合入最新主分支后全部通过。共 206 个套件、1394 项：1391 项通过、
3 项因既有浏览器示例夹具缺失跳过、0 失败。
其中 GenUI 共 29 项（规范 7、结果 4、联动 9、状态保存 3、真实 WASM/JNI 6）全部通过，
使用项目已有桌面 JNI 与实际随包 `genui/card.wasm`，覆盖带 key 的原型往返及持久结果重放。
`git diff --check` 通过。未组装 APK，未操作设备，真实模型与视觉交互项仍待验收。
