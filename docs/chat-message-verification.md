# ChatPage 消息与动效验收（2026-11-29）

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/message/ChatMessage.kt:207`：
  一次发送的正文、相册、音频及文件共用用户气泡；操作栏仍在气泡外。用户气泡与整条助手卡片
  各自用 Mochi `mochiAnimateHeight` 管高度，后代不再叠加尺寸动画。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/message/ChatMessageMedia.kt:57`：
  连续图片、视频组成相册，奇数张使用首张横幅，解码前后几何不变；视频显示封面及播放入口，
  图片可从点选位置打开同组图片预览。音频和文件显示有标题的附件行。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/message/ChatMessageEntrance.kt:25`：
  新发出的用户气泡从右下方浮出，复用 Mochi 弹簧与统一时长；懒列表回收后不重复播放。
- `khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/KkStreamingText.kt:59`：
  AI 新增文字使用 780ms Mochi 平滑弹簧，位移与延长的模糊一同落定；后续批次不会取消前一批。
  共用完整 Text 排版，保留粗体、链接、换行、Unicode 字符、选择及读屏；历史正文直接显示普通 Text。
  每批只录新增范围，最多同时保留 24 个动画图层，大批内容只动画末尾约 256 个 UTF-16 单元。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/ChainOfThought.kt:104`：
  思考链正确读取传入的透明背景；助手外卡、思考标题及折叠控制行四周统一使用 16dp 内缩。
  共享卡内展开内容四周为 12dp。
- `app/src/main/java/heizige/kk/khatkit/app/feature/chat/ConversationExport.kt:513`：
  图片导出复用同一套媒体分组，新增视频封面也进入导出；导出请求关闭硬件位图。

## 复现路径

启动 KhatKit → 打开单聊或新建会话 → 输入文字 → 「＋」添加图片、视频、音频、文件 → 发送。
准备 1 / 2 / 3 / 5 张媒体，以及一次图片与视频混发。选可流式返回的模型，分别请求普通长回复、
粗体与链接、列表、带思考过程和工具调用的回复。再从消息操作进入图片导出。

## 预期结果

- [ ] 文字与附件属于一张右对齐气泡；连续图片和视频拼成相册，原始内容顺序保留。
- [ ] 一张媒体是较大的预览；三张、五张不会留下单个空格。缩略图解码完成后气泡不跳高。
- [ ] 点相册第二张图片直接打开第二张，可左右浏览同组图片并保存；重复图片也按点选位置打开。
  点视频打开外部播放器。
- [ ] 远程 / `content://` / 本机附件均能尝试打开；无播放器、文件失效时显示已有错误提示。
- [ ] 发送时整张用户气泡向上浮出；滚出再滚回、切换会话、查看历史时不重新浮出。
- [ ] AI 只有新增文字从右下方飞入，模糊逐渐收束；快速连续 token、换行及生成结束均不截断前一批。
- [ ] 粗体、链接、中文、英文、组合字符及 emoji 不被拆开；带行内公式的段落沿用原渲染器。
- [ ] 停止生成后最后一批文字先落定，再恢复长按选择；重新生成、编辑、删除不让旧字整段重播。
- [ ] 最顶端思考项的上边距与左右边距一致；展开、折叠及多步控制条的标题内缩一致。
- [ ] 关闭助手气泡、开启按段分泡时正文仍可显示及流式生成；媒体、导出和消息操作可用。

## 边界

- 浅色 / 深色 / AMOLED，Mochi / iOS / Nothing 外观及玻璃开 / 关：
  检查气泡、播放按钮、附件标题和思考链对比度。
- 系统动画倍率为 0 或关闭应用特效：新增气泡与文字直接出现；Android 26–30 自动降级为位移与透明度，
  Android 31+ 才有内容模糊，附件功能相同。
- 系统大字号、窄屏 / 宽屏、横竖屏：检查长文件名、长回复、相册及思考项不裁字，换行时不丢字。
- 自动跟随开启 / 关闭、键盘展开 / 收起、生成中向上翻历史、停止 / 重新生成：
  检查阅读位置及最后一条消息可见性。
- 普通返回 / 预测性返回：先关闭现有图片预览或消息弹层；回到聊天后会话、草稿仍在。
- 旧群聊保持归档限制；只读消息、工具审批、消息分支与媒体内容不能因为布局分组而改变。

以上均为待主人执行的设备验收项；没有操作手机、模拟器或组装本地 APK。

## Mochi 接入核对

- 已复用根部 `Theme.kt` 的唯一主题、材质与 `RouteActivity.kt` 的导航 / Overscroll；本次没有新增页面、
  顶栏、标签栏或多页面板，相关来源导航、共享顶栏、刷新与搜索要求不适用。
- 已接入连续圆角、主题色与字阶、等距内缩、单一高度动画，以及 `rememberKkReduceMotion` 和特效开关。
  新字层使用 Mochi 的弹簧、缓存模糊和透明度原语；静止时移除临时图层。
- 可点击媒体最小格子大于 44dp；文案复用英文与简体资源，保留原 Text 语义和链接。
  没有新增外观判断、硬编码文案、渐变装饰、HDR 或废弃共享元素接口。

## 自动检查

已在独立工作树，以已提交的 `af838d22f` 加本次完整代码执行：

```text
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :khatkit-ui:testDebugUnitTest --console=plain --max-workers=2
```

- App 编译通过；JVM 共 1,226 项，1,223 项通过，3 项按既有假设跳过，无失败及错误。
  跳过项为 `BrowserExampleCardsTest`，依赖的同级 KhatKitCards JavaScript 夹具缺失。
- khatkit-ui JVM 共 23 项，全部通过；本次新增 4 项媒体分组与 5 项流式文字范围测试。
- 本次暂存差异的 `git diff --check` 通过。

主工作区同期另有未完成的 Mochi `.8` 升级，本地还没有对应产物；以上检查使用已提交的
Mochi `.7`，没有改动那部分依赖升级或打包补丁。设备端观感与交互仍待按上面清单验收。
