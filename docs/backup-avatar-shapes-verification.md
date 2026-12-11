# 备份页与助手头像形状手动验收

以下设备项目均待主人手动验收；编译和 JVM 单测不代表视觉、交互或远端服务已验证。

本地检查（2026-12-12）：`bash /home/heizige/文档/.codex-work/kkbuild.sh :app:compileDebugKotlin` 通过；同脚本 `:app:testDebugUnitTest` 通过，1308 项、0 失败、3 跳过。两项旧弹层调用计数已按本次 WebDAV/S3 迁移从 45 更新为 43，其余护栏规则未变。

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/feature/backup/components/BackupTabScaffold.kt:21`：四个 tab 使用 Mochi 紧凑标题懒加载骨架，每个分组一项；当前 tab 独占返回按钮的共享注册，保留各 tab 滚动与运行状态。
- `app/src/main/java/heizige/kk/khatkit/app/feature/backup/tabs/ImportExportTab.kt:155`：备份项、导入导出和其他应用导入使用 Mochi 列表；覆盖导入、DeepSeek 结果与重启提示使用 MochiDialog；复制文件在 IO 线程执行，失败与取消后清理临时文件。
- `app/src/main/java/heizige/kk/khatkit/app/feature/backup/tabs/WebDavTab.kt:36`、`app/src/main/java/heizige/kk/khatkit/app/feature/backup/tabs/S3Tab.kt:38`：配置使用 Mochi 文本行与安全输入，备份项使用 MochiSwitch。
- `app/src/main/java/heizige/kk/khatkit/app/feature/backup/tabs/RemoteBackupTab.kt:91`：统一连接测试、立即备份、状态反馈；文件列表使用 state 驱动的 MochiSheet，含 skeleton、空态、失败重试和恢复/删除确认。
- `app/src/main/java/heizige/kk/khatkit/app/feature/backup/tabs/ReminderTab.kt:23`：提醒开关、间隔下拉选择与最近备份时间使用 Mochi 分组行。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/RoleAvatarStyle.kt:52`：恢复原目录全部 35 个稳定形状名及英中文案；未知值回落 Circle。Circle 使用 MochiCapsule；Square 保留既有 MochiSuperellipse 圆角方形，兼容当前外观语义；其余使用 MaterialShapes。
- `app/src/main/java/heizige/kk/khatkit/app/feature/assistant/components/ui/AvatarShapeSheet.kt:51`：打开定位当前形状，网格随字号调整列宽，标签自然换行，选择使用 MochiSelectFrame/MochiSelectionCheck，预览点击区至少 44dp。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/UIAvatar.kt:378`：已有 RoleAvatar 向 MochiAvatarButton/FramedAvatar 传入所选形状；库补丁将按钮 shape 同时传给 MochiIconButton 和内容裁切，无需改库。`feature/settings/MochiThemePreviews.kt` 当前仅含玻璃/配色预览，无头像形状调用。
- 主题、颜色、形状、按压及动效使用既有 Mochi 根配置；没有新增导航宿主、外观分支、手绘图形、依赖或自定义动效。多页 sheet、HDR 与新来源 morph 不适用。

## 复现路径

1. 启动 → 设置 → 数据备份 →「导入/导出」：准备测试会话及附件、可写目录、有效和损坏的 ZIP；分别准备 Chatbox、DeepSeek、Cherry Studio 导出文件。
2. 设置 → 数据备份 →「WebDAV 备份」：填写测试服务地址、账号、密码、目录；准备有文件、无文件和不可连接三种状态。
3. 设置 → 数据备份 →「S3 备份」：填写测试端点、Access Key、Secret Key、Bucket、Region；分别检查路径样式开关和不同目录内容。
4. 设置 → 数据备份 →「备份提醒」：启用提醒，修改间隔；完成一次备份后返回查看时间。
5. 侧栏 → 助手管理 → 选择助手 → 基本设置 → 头像形状：分别用文字、emoji、本地图片、模型图标头像；另准备历史形状配置和未知 avatarShape 配置。

## 预期结果

- [ ] 四个 tab 可点击和横滑切换；长页按分组滚动，切换后保留位置，备份中切换回来仍有进行中状态。
- [ ] 本地聊天记录、文件可分别勾选；导出产物可再次导入，选项控制实际内容。
- [ ] 覆盖导入先显示确认；取消确认或取消文件选择不导入、不弹重启。有效备份恢复后提示重启，损坏文件显示失败而不报成功。
- [ ] 导出失败显示备份失败提示；导出/导入中显示加载状态，重复动作被禁用，失败后可重试。
- [ ] Chatbox、Cherry Studio 导入入口仍可选 ZIP；DeepSeek 显示导入/跳过/缺失附件统计，不强制重启。
- [ ] WebDAV、S3 各字段修改后重进仍保存；密码可由 Mochi 安全输入切换可见性；S3 路径样式开关保留。
- [ ] 两个远端 tab 均可测试连接、立即备份，成功/失败有明确反馈；成功后文件列表与备份时间更新。
- [ ] 打开远端文件列表先显示 skeleton；空目录显示空态；断网或错误凭据显示失败与重试入口。
- [ ] 每个远端文件显示名称、时间和大小；恢复和删除均先确认，取消不执行；确认后只操作对应文件并显示进度，删除完成刷新列表。
- [ ] 提醒可开关，可选择 1/3/7/14/30 天；无备份时显示无记录，备份后显示时间。
- [ ] 形状网格共有 35 项；打开时定位并选中当前形状，选定后关闭并立即更新助手头像，重进仍保留。
- [ ] 历史 Arch、Cookie、Pixel、VerySunny 等值恢复对应轮廓；Circle 为圆形，Square 为圆角方形；未知字符串安全显示并选中 Circle。
- [ ] 文字/emoji/图片/图标头像的内容和完整按钮轮廓均匹配形状，长按/按下高亮不恢复成圆形。
- [ ] 中英文标签完整；主题设置里的玻璃和配色预览仍可进入。

## 边界

- [ ] 浅色、深色与三种外观各检查备份列表、密码框、弹层、形状选中框；玻璃开/关均无文字与底色混淆。
- [ ] 系统大字号、窄屏和宽屏下标签换行不裁字，形状区仍可点击；WebDAV/S3 弹键盘后末尾字段和操作可滚动到达。
- [ ] 减弱动效下切 tab、弹层起落和选择仍完成；不出现重复按压/震动。
- [ ] 返回手势/预测性返回先关闭确认或 sheet，再退页面；取消返回留在原处，不双退。
- [ ] 远端慢网、断网、空目录、长文件名与多文件均可查看；恢复/删除失败后解禁并可重试。
- [ ] 旧配置覆盖所有历史形状名，另测空串和未知值；不同头像内容均不崩溃。进程重建会取消当前页面操作，重进后应可重新发起。
