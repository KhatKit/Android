# AI 优先实施与验收记录

产品依据：`ai-first-design-resolution.md`（2026-12-11）。本地只编译与 JVM 测试，不组装 APK、不代操作设备。人工验收均待进行。

## A1：对话首页

- 改动点：`feature/chat/ChatWelcome.kt` 改为本地需求示例与连接模型入口，点击只追加可编辑草稿；文档和图片复用附件选择器。`ChatViewModel` 不再创建欢迎页执行管理器。
- 复现路径：新会话 → 点击文档、图片或文字示例 → 修改草稿 → 返回模型设置 → 回会话。
- 预期结果：不请求工具目录、不运行小组件；示例不自动发送；图片能力缺失时进入配置；已有输入和附件保留；模型未连接时仍能准备草稿。
- 边界：深浅色、玻璃开关、减弱动画、大字号、窄宽屏、配置页返回待人工验证。

首页继承根部 Mochi 主题、Overscroll 和导航；分组使用 MochiListSection/ListRow，列表使用库默认惯性与内容显隐。没有独立顶栏、标签栏或多页面板，不新增主题或玻璃分支。

### 前台删除清单

| 文件 | 原调用方 | 删除条件与数据归属 |
| --- | --- | --- |
| `feature/chat/WelcomeWidgetTile.kt` | 原 ChatWelcome | 看板不再展示，无其他调用方；安装包、KV、布局偏好不删除 |
| `feature/chat/WelcomeWidgetGrid.kt` | WelcomeWidgetTile | 仅服务旧看板 |
| `feature/chat/helper/ChatWelcomeManager.kt` | 原 ChatViewModel、看板 | 唯一管理实例移除，仅拥有欢迎页前台 Job；不涉及 CardRunManager、下载或自动化任务 |
| `feature/chat/data/ChatWelcomeState.kt` | 上述 manager、看板 | 仅内存状态，未承载用户持久化数据 |

编译和 JVM 测试结果随各批交付更新；不把自动检查当作视觉或手势验收。

## A3：助手扩展与普通对话解耦

`ChatToolFactory` 使用本轮助手的云端发现、卡片选择和 MCP 范围。新助手云端发现默认关；V8 迁移为旧安装和旧备份中缺失的字段补 `true`，显式开关不覆盖。V4 的旧对象重编码也先补迁移字段。

`AiCardCatalogueRepository` 只组装本地卡片与缓存；启用发现时安排索引后台刷新。管理页读取本地卡片不再隐式刷新或批量更新。已安装卡片以本轮 manifest、schema、脚本和 WASM 字节执行；云端调用锁定缓存条目的版本并检查实际 schema。Flow 只能调用本轮已启用的卡片，记录保留原会话。

自动测试覆盖禁用发现时零 Hub 读取/刷新、Hub 等待不阻塞组装、助手选择隔离、版本快照、新建/旧安装/旧备份/显式关闭的迁移。
