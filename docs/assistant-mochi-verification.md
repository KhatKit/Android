# 角色设置 Mochi 改版验收

本清单用于安装本次提交对应的 Actions Debug APK 后手动验收。编译、JVM 单测和安装成功不代表以下视觉与交互项目已经通过。

## 改动点

以下路径相对于仓库根目录：

- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantDetailPage.kt:51`：角色目录使用 Mochi 大标题、简介卡片与七个设置入口。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantBasicPage.kt:114`：基本设置使用 Mochi 紧凑标题和分组；温度、Top P 范围说明资源化。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantPromptPage.kt:110`：提示词使用 Mochi 懒加载页面，保留变量、模板和正则配置。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/components/ui/TextArea.kt:62`：Mochi 多行输入、文件导入按钮与状态驱动的编辑 Sheet；取消后重新打开会读取已保存正文。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantExtensionsPage.kt:69`：Mochi 标题栏、四个标签及有界 Pager；各标签的 LazyColumn 独立负责纵向滚动。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantRequestPage.kt:26`：请求头与请求体嵌入 Mochi 懒加载页面，不再叠加旧页面骨架。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantLocalToolPage.kt:34`：内置工具使用 Mochi 分组、行与开关，保留权限入口。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/AssistantMcpPage.kt:21`、`app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ai/McpPickerSection.kt:24`：MCP 使用原生 Mochi 设置内容、状态图标与本地化状态说明，避免嵌套 LazyColumn。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/detail/RoleMemoryPanel.kt:127`：记忆文件使用 Mochi 分组编辑页、操作按钮与确认框；覆盖保存期间保留冲突确认状态，冲突正文可在有限高度内滚动。

## 复现路径

1. 启动应用 → 设置 → 角色 → 选择一个已有角色。
2. 依次进入基本设置、提示词、扩展、记忆、自定义请求、MCP、内置工具。
3. 准备一份文本文件供提示词导入；分别准备空扩展列表和包含多条记录的扩展列表。
4. MCP 页分别使用无服务器、未连接、连接中、已连接、连接失败的配置。
5. 记忆页启用角色记忆，编辑 `MEMORY.md`；需要验证冲突时，从文件夹入口修改同一文件，再回应用保存。

## 预期结果

- [ ] 目录的七个入口进入当前角色对应页面，标题栏返回可回到目录。
- [ ] 分组卡片、背景、文字、图标、按压与滚动采用当前 Mochi 主题；首行不被顶栏覆盖，末行不被导航栏挡住。
- [ ] 基本设置的名称、模型、颜色、温度、Top P 等修改退出重进仍保留，范围说明随应用语言切换。
- [ ] 提示词输入和变量插入可用；文件导入更新正文，失败显示全局提示。
- [ ] 打开提示词编辑面板，修改后取消，再打开应显示取消前的已保存内容；保存后正文更新。
- [ ] 扩展的四个标签可点击、可横滑；长列表可滚到末尾，空列表可进入管理页，不发生无限高度测量崩溃。
- [ ] 自定义请求头与请求体可新增、编辑、删除并持久化，键盘出现后仍可操作。
- [ ] MCP 整行和开关均可切换选择；显示本地化连接状态、已启用工具数，空状态有说明。
- [ ] 内置工具开关保留，所需权限未授予时仍能进入对应授权流程。
- [ ] 记忆文件可读取、编辑、保存、切换；未保存返回或切换有确认；冲突可重新载入或覆盖保存，长正文不会挤掉按钮。

## 边界

- [ ] 浅色、深色和各 Mochi 外观均检查文字与图标对比度。
- [ ] 玻璃效果开、关，以及系统动效减弱模式下，顶栏、Sheet、确认框可读且可关闭。
- [ ] 系统大字号与长角色名下，标题、标签和开关不重叠，正文可滚动。
- [ ] 窄屏、横屏或宽屏下扩展 Pager 高度有界，末行与导航区域留白正确。
- [ ] 顶栏返回、系统返回、预测性返回均检查；提示词面板和记忆未保存确认先处理当前浮层。
- [ ] 中英文切换后检查新增范围与 MCP 状态文案，不出现硬编码英文状态。
