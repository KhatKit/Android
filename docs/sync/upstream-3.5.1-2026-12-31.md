# KhatKit 选择性同步 RikkaHub 3.4.0–3.5.1

基线为[上次同步](upstream-3.3.4-2026-12-12.md)的 3.3.4（`4a05c4087`）。
对照 [3.4.0](https://github.com/rikkahub/rikkahub/releases/tag/3.4.0)、
[3.4.1](https://github.com/rikkahub/rikkahub/releases/tag/3.4.1)、
[3.5.0](https://github.com/rikkahub/rikkahub/releases/tag/3.5.0) 和
[3.5.1](https://github.com/rikkahub/rikkahub/releases/tag/3.5.1)（`d5ff9163d`）。
不合并上游提交历史，不更换 KhatKit 版本、发布渠道、包名或主题。

## 移植内容

| 上游提交 | 本仓适配 |
|---|---|
| `5b0ce0008` | 递归清理不跟随软链接。启动清理跳过链接目录；删除、覆盖只解析父目录。覆盖工作区、Rootfs、技能、临时文件、命令会话和编码快照。 |
| `7336c1857`、`5ba269024` | 同步两种 ABI 的兼容 PRoot 和加载器，保留本仓默认 uproot。Rootfs 临时目录恢复 1777 权限。 |
| `7a8a55164` | 文件页创建目录和多选导入，沿用项目写锁，重名文件自动编号。 |
| `a09e4dc54` | SQLite 报损坏保留文件。消息搜索索引报损坏时先做 quick_check；主库有问题则抛出，只重建可恢复的 message_fts，不动角色记忆表。 |
| `716288868`、`7b028a40c` | 修复孤立 UTF-16 代理字符，尝试还原旧消息，不能解析的节点跳过。节点按 32 条分批写入同一事务；未移植上游 Okio 请求体。 |
| `179cf36be`、`26c320077` | 流式压缩每批最多 10 分钟。只接受完成且非空的摘要；识别 OpenAI `[DONE]` 和 Google `interaction.completed`，防止中断后覆盖原对话。 |
| `1792d746f` | 当前角色导入导出 `type=memory` 的 JSON，使用本仓 Markdown 路径白名单和脱敏规则。导入前检查全部路径，跳过同名文件；单文件原子写入，磁盘错误时已完成的文件保留。上限 16 MiB、2048 个文件、合计 400 万字符，每个文件最多 128000 字符。 |
| `8dd1d5824`、`9c2afcaa0` | Kimi 和 AnySearch 的搜索、网页读取、配置、序列化、服务分发。保留 KhatKit 搜索。 |
| `496c6311d`、`559c1dafc`、`526cc33d9` | Google 列表跳过字段缺失项，工具参数递归过滤；Codex 模型列表客户端版本更新到 0.177.4。 |
| `3f9d0d1a7`、`92a2ca626`、`1faa51c3d` | 去除多个提供商请求正文和流内容的直接日志；翻译目标用英文语言名；修正百灵图标误匹配。 |
| `8248807a0` | S3 备份前缀可设置，旧配置仍在 `rikkahub_backups/`，留空使用桶根目录。恢复与删除前校验所选文件是否仍属于当前目录。 |
| `460ab5a9e`、`da47c6296`、`4e57c8303` | 音量键翻页实时读设置和遮挡范围，默认隐藏模型名称，消息用量用底部面板展示最近一次上下文和累计用量。 |
| `836d04014`、`b9d502933`、`ded60289b`、`a676fe05c` | 长系统提示词不写入页面恢复状态，数值支持逗号小数，差异预览限制单行长度，网页渲染进程退出后可手动重载。 |

## 保留与未迁入

- 本仓 `WorkspaceDetailViewModel` 已在初始化时加载工作区（`1b76bd44d`）；选中文字后可引用回复。
  压缩直接替换原记录，不存在上游「保留压缩前历史」的分支选择。本仓 `:web` 不打包上游网页前端。
- 未引入 IM 首页、云沙箱或多工作区绑定、消息工作区链接、默认自动审批、长附件按需读取、
  MCP 客户端迁移及服务器技能、ChatGPT SIWC 重新登录。这些需要分别适配角色与项目会话、工具权限、
  数据库迁移、账号回调或连接器协议。现有手动审批与账号流程不变。
- 其他未迁入项包括上游网络兼容开关、悬浮窗替换、聊天地图开关、思考文本样式、图片导出字体、
  公式复制、媒体模型及请求头、推荐提供商、其他上游 UI 和依赖升级。本次对照版本不表示功能完全一致。

## 自动检查

- `:app:compileDebugKotlin` 通过。运行应用测试前需将 `moon` 加入 `PATH`。
- 在基于 `8d35c5bd2` 的独立副本中复测，`:app`、`:workspace`、`:ai`、`:search` 的 `testDebugUnitTest` 共 1952 项，1942 项通过，10 项跳过，0 项失败。
- arm64-v8a 和 x86_64 的 `libproot_exec.so`、`libproot_loader.so` 与上游 3.5.1 一致。未组装 APK。

## 手动验收（未操作设备）

### 改动点

以下路径相对 `app/src/main/java/heizige/kk/khatkit/app/`。

- `feature/workspace/WorkspaceDetailPage.kt:191`：文件页 Mochi 顶栏操作组，多选导入和新建目录弹窗。
- `feature/assistant/detail/RoleMemoryPanel.kt:239`：Mochi 分组内的角色记忆归档操作。
- `feature/settings/search/SearchProviderOptions.kt:149`：Kimi 接口地址和密钥、AnySearch 可选密钥。
- `feature/backup/tabs/S3Tab.kt:61`：S3 路径输入行。
- `core/ui/components/message/ChatMessageNerdLine.kt:66`、`core/data/datastore/SettingsRepository.kt:762`：
  用量明细面板、模型名默认值。
- `feature/chat/ChatList.kt:369`、`feature/chat/helper/ChatManager.kt:220`：音量键翻页、压缩失败保护。
- `feature/assistant/detail/AssistantBasicPage.kt:313`、`AssistantPromptPage.kt:143`：小数输入和长提示词。
- `core/ui/components/richtext/DiffView.kt:99`、`core/ui/components/webview/WebView.kt:98`：超长行省略和网页重载。

### 复现路径

1. 打开测试工作区 → 文件 → 新建目录，进入后导入多个文件，重复导入同一文件。
2. 设置 → 数据设置 → 记忆 → 角色 A，保存后导出；切到测试角色 B，导入两次。使用无敏感信息的样本。
3. 设置 → 搜索服务 → 添加 Kimi / AnySearch → 保存并重新进入；数据备份 → S3 → 填写测试桶内的独立路径。
4. 设置 → 通用 → 音量键翻页；聊天开启用量显示，发送含工具调用的消息，点统计行；在测试会话压缩期间断网。
5. 助手 → 基础设置，输入逗号小数，调整背景透明度；提示词页粘贴长文本，切入后台再返回。
6. 测试会话 → 查看包含超长单行的文件差异及网页预览；有渲染进程被回收的情况时尝试重载。

### 预期结果

- [ ] 非法目录名不能确认；两个同名文件各自保留，部分失败时显示失败数。
- [ ] 未保存时不能导入导出；B 原文件不被替换，第二次导入新增数为零。
- [ ] 两个搜索服务的配置可恢复，AnySearch 可留空密钥；S3 刷新后仅列出当前前缀下的备份。
- [ ] 音量键开关无需重启生效；点击统计行能查看并关闭用量明细，压缩中断不替换历史。
- [ ] 新配置默认不显示模型名，手动开启后可显示；小数和背景透明度不会回退到默认值。
- [ ] 长提示词切后台后可恢复已保存内容，超长行显示省略数量，网页重载不退出应用。

### 边界

待手测浅色/深色、玻璃开关、减弱动效、大字号、窄屏/横屏、预测性返回、系统选择器取消、
旧版配置恢复、无写入权限及磁盘空间不足。真实提供商、云存储、Rootfs、SQLite 损坏恢复与渲染进程回收未实机验证。
