# 启动首屏外观与取色验收（2026-12-12）

## 改动点

- `app/src/main/java/heizige/kk/khatkit/app/core/ui/theme/StartupTheme.kt:21`：
  主 Activity 的主题根把 Mochi / iOS / Nothing 外观及浅色 / 深色 / 跟随系统同步给
  Android 12+ 的 `setSplashScreenTheme`。平台在下一次启动前即可读取，不依赖应用进程先启动。
  旧版 `mochiNothingPalette` 配置沿用归一化后的 Nothing 外观。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/theme/Theme.kt:175`：
  把当前取色算法及真实浅 / 深色 `background` / `primary` 一起传给平台主题选择器，
  修复只同步外观、明暗而漏掉预设色 / 算法的问题。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/theme/ExportedSplashPalettes.kt:7`
  与 `app/src/main/res/values*/splash_palettes.xml`：
  导出默认种子及现有 12 个预设种子的 6 种算法，共 78 套配色、234 个稳定主题名。
  预设配色精确匹配；自定义 / 壁纸色在所选算法中按浅深背景与字形的 RGB 距离选择最接近的一套。
  维护命令 `./gradlew :app:exportStartupThemePalettes` 直接调用当前 Mochi 依赖；
  更改预设色或升级 Mochi 配色实现后重新运行，不能手工猜色值。
- `app/src/main/res/values/splash_themes.xml:4`：
  提供名称稳定的系统启动主题；跟随系统走 `-night`，固定明暗使用独立资源，
  同时设置系统栏图标对比度。iOS / Nothing 启动颜色来自对应 Mochi 库的 `background` / `primary`。
- `scripts/gen_splash_avd.py:168` 与生成的 `app/src/main/res/drawable/splash_animated_icon.xml:28`：
  启动字形的填充、描边读取主题属性，避免换底色后字形仍固定绿色；字形几何与动画时序不变。
- `app/src/main/java/heizige/kk/khatkit/app/RouteActivity.kt:244`：
  持久化设置进入组合后才交出应用首帧，避免覆盖层先显示默认外观再切换。
- `app/src/main/java/heizige/kk/khatkit/app/core/ui/hooks/Settings.kt:13`：
  直接使用 StateFlow 当前值，移除每个新组合都先注入 dummy 设置的路径。

## 复现路径

1. Android 12+ 安装更新后先进入应用一次，让平台记录当前启动主题。
2. 设置 → 界面 → 外观，依次选择 Nothing、iOS、Mochi；每次返回桌面，结束应用进程后从桌面图标启动。
3. 配色页分别选择固定浅色、固定深色、跟随系统，重复冷启动。
4. 跟随系统时，退出应用后切换系统明暗，再启动；另用分享 / 深链进入一次，并旋转或重建 Activity。
5. Mochi 外观下，在配色页选择中性黑色与「中性」算法，冷启动；再选择彩色预设，
   依次换 6 种算法并冷启动，比较首屏和第二段的背景与字形。

## 预期结果（待手动验收）

- [ ] Nothing 首屏使用中性底色和库中的强调色，不再先出现 Mochi 默认绿色，再到第二段才换外观。
- [ ] iOS 首屏与应用内启动覆盖层使用相同的背景和蓝色字形。
- [ ] 固定浅色遇到系统深色、固定深色遇到系统浅色，启动页仍使用应用选择的明暗。
- [ ] 跟随系统时，退出后切换系统明暗，下一次启动直接使用新的明暗，不冻结上次退出时的颜色。
- [ ] 图标的填充、描边一起换色；系统栏图标在浅色和深色底上均可辨认。
- [ ] 中性黑色的首屏不再固定青绿色；12 种预设色和 6 种算法的背景 / 字形均与第二段对应。
- [ ] 自定义色或壁纸色的首屏选用同算法的近似配色，第二段使用实际运行时配色。
- [ ] 系统字形绘入到应用覆盖层的交接不闪默认色；名称、版本、揭幕动画仍衔接。
- [ ] 分享 / 深链不额外播放品牌动画，Activity 重建不重播；初次安装仍可进入引导。

## 边界与验证范围

- Android 的系统启动页先于应用进程绘制。旧安装更新后的第一次启动仍可能使用以前的系统记录；
  进入应用同步后，后续冷启动生效。清数据、卸载重装或系统移除记录后重新建立记录。
- Android 11 及更早版本没有平台启动主题持久化接口；应用内动画首帧使用已加载设置，
  系统启动窗口仍使用安装包的静态回退主题。
- 平台接口只持久化已打包的主题名称，不能持久化运行时任意色值。预设种子和算法可精确同步；
  自定义 / 壁纸种子色选择同算法最接近的已导出主题，可能与第二段存在色差。
  应用退出后更换壁纸要在下一次进入应用后同步新记录；系统明暗由 `-night` 资源直接跟随。
- 覆盖浅色 / 深色 / 跟随系统、玻璃开 / 关、窄屏 / 宽屏和系统大字号；
  启动动画的动效设计未改，系统关闭动画时仍需确认平台交接可完成。
- 本地验证只做 Kotlin 编译与 JVM 单测；系统渲染、ROM 差异和交接视觉效果未代操作设备验证。

## Mochi 接入核对

- [x] 外观解析和平台同步留在主题根；预览与其它 Activity 不改主应用的启动主题记录。
- [x] 应用内启动覆盖层继续读取 `MochiTheme.colorScheme`，没有添加第二套 Compose 调色板。
- [x] iOS / Nothing 平台资源与实际库 token 的一致性由 JVM 测试覆盖。
- [x] Mochi 预设色 / 算法与运行时 token、静态资源、固定明暗 / 夜间别名的契约由 JVM 测试覆盖。
- [x] 沿用现有导航、动画和依赖；没有新形状库、页面返回处理或本地 APK 组装。

自动检查：在隔离工作区基于 `e66b111c9` 加本次搜索区与首屏取色修改执行
`./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --max-workers=2` 通过。
198 个测试类、1361 项测试、0 失败、0 错误、9 跳过；首屏 7 项回归测试全部通过。
主工作区同期图片生成页的并行修改有 `loadStateFlow` 编译错误，未带入本次验证或提交。
未组装 APK，未操作设备。
