# ColorTE (ThemeEnhancer) - 1.0-preview

面向 ColorOS 的 LSPosed 主题增强模块，使用 Xposed API 102，主模块包名为 `io.github.themeenhancer`（附带独立锁屏模块 `io.github.notificationglass.lockartwork`）。项目目前仍在持续迭代中，主要在 OPPO PYK110（`PYK110_17.0.1.201(CN01)`）上实测，其他机型与系统版本的视图及作用域可能存在差异。

> An open-source LSPosed module for ColorOS 17 UI and theme customization (theme presets, notification and banner glass/blur, control center, launcher icon materials, app surfaces, and lock screen artwork). Source code is licensed under GPL-3.0.

[下载 APK](https://github.com/astella-ryo1/ThemeEnhancer/releases) | [功能说明与实测指南](docs/guide.md) | [更新日志](CHANGELOG.md) | [问题反馈](.github/ISSUE_TEMPLATE/bug_report.md) | [功能建议](.github/ISSUE_TEMPLATE/feature_request.md) | [安全说明](SECURITY.md) | [开源协议](LICENSE)

## 主要功能

| 模块范围 | 主要可调内容 |
| --- | --- |
| 主题预设与主题管理 | 四档主题预设（默认、纯色、玻璃、液态玻璃）与独立「启用功能菜单」，主题商店「我的主题」入口与三层主题锁防重置保护 |
| 通知与横幅 | 五档卡片样式与统一 `SurfacePalette` 色板，细长与宽横幅模糊和深浅色文字对比度自适应，常驻通知渐变与 Q 版立绘 |
| 控制中心、流体云与浮层 | 主题磁贴光晕、6 档统一圆角，流体云与锁屏岛四档独立样式，音量条与电源菜单统一接入 ColorOS 原生 `BlurDrawable` 模糊 |
| 桌面图标材质 | 保持原样、主题色渐变与玻璃三种材质，前景与底板分离着色、第三方保守去底、逐应用例外规则及图标包自动避让 |
| 应用背景与锁屏外观 | 设置、电话本（含拨号盘与营业厅）、信息、通话与浏览器背景跟随；锁屏壁纸跟随、横屏扩图、快捷入口、充电动画与自定义 Logo / 手机图案 |

更多细项与实机验证步骤见 [功能说明与实测指南](docs/guide.md)。

## 选择模块

| 模块 | 版本 | 包名 | 适用场景 |
| --- | --- | --- | --- |
| ColorTE（测试包显示为 `ColorTE测试`） | 1.0-preview (100) | `io.github.themeenhancer` | 完整主模块：主题预设、通知与横幅、控制中心、浮层模糊、图标材质、应用背景和锁屏外观（当前仅适配单个主题） |
| 锁屏外观 | 1.0.2 (3) | `io.github.notificationglass.lockartwork` | 独立模块：单独调整锁屏 Logo 和手机图案 |

只使用主模块时可直接配置锁屏外观；安装独立模块后，在独立模块里修改这两项，主模块会自动避让。

## 安装与升级

1. 从 [GitHub Releases](https://github.com/astella-ryo1/ThemeEnhancer/releases) 获取正式签名 APK，升级前先记录现有版本并导出配置备份。
2. 同签名覆盖安装后，在 LSPosed 中启用对应模块：通知、控制中心、锁屏与浮层功能需勾选系统界面 `com.android.systemui`，应用背景与图标材质按需勾选设置、电话本、信息、桌面、浏览器等目标应用。启用主题锁时需额外勾选 `com.oplus.uxdesign`（壁纸与个性化）与 `com.heytap.themestore`（主题商店）。
3. 重载所选作用域或重启 SystemUI。打开「启用模块修改」并选择主题预设或单项样式，检查深浅色文字对比度。
4. 若遇显示异常，可在模块内关闭总开关或对应选项后重载作用域；若无法进入模块，在 LSPosed 中停用模块并重启即可恢复。

- **适配边界**：主要依据 OPPO PYK110 ColorOS 17 实机验证，不把 `minSdk 33` 视为所有 Android 13+ ROM 均完整支持。
- **签名区分**：Releases 正式签名包、Actions 7 天测试包与本机 Debug 包证书不同；覆盖升级前请核对来源，卸载会清除应用数据。
- **配置备份范围**：JSON 配置备份 v2 仅保存设置参数，不包含本机上传的自定义壁纸或锁屏图片，换机需单独迁移素材。

## 本地构建

准备 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。配置 `ANDROID_HOME` 后在仓库根目录使用内置 Gradle Wrapper（8.11.1）构建，无需手动安装 Gradle，首次构建需要联网下载依赖。

```shell
# Linux / macOS
./gradlew :app:assembleDebug :lock-artwork:assembleDebug

# Windows (PowerShell / CMD)
.\gradlew.bat :app:assembleDebug :lock-artwork:assembleDebug
```

`settings.gradle` 为兼容保留 `rootProject.name = 'NotificationGlass'`。主模块通过 `buildTypes` 自动区分构建类型：`debug` 构建显示为 `ColorTE测试`（关于页带「测试」标签），`release` 构建显示为 `ColorTE`（无标签）。构建通过不等同于全部机型的实机视觉与流畅度验收。

| 目标 | 输出文件 |
| --- | --- |
| 主模块（Debug） | `app/build/outputs/apk/debug/app-debug.apk` |
| 主模块（Release 未签名） | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| 独立模块 | `lock-artwork/build/outputs/apk/debug/lock-artwork-debug.apk` |

两模块共用 `lock-artwork-shared`。通过 [Android APK 工作流](.github/workflows/android.yml) 自动构建的 Debug 测试包可从 Actions Artifacts 下载（保留 7 天），仅修改 Markdown 的推送会跳过构建。私钥、签名配置与私有开发记录请保存在仓库外。

## 参与贡献

欢迎通过 Issue 反馈问题或建议，或提交 Pull Request 参与改进：

1. 提交前请确认双模块可正常构建，并参考 [Android APK 工作流](.github/workflows/android.yml) 运行 `app/src/test` 下的独立单元测试。
2. 反馈日志或截图前请遮盖个人隐私信息，详见 [安全说明](SECURITY.md)。

## 作者与支持

- 主要维护者（Primary Maintainer）：**Astella**（GitHub [@astella-ryo1](https://github.com/astella-ryo1) / [酷安主页](https://www.coolapk.com/u/3292811)）
- 本项目及全部功能永久免费开源，请勿购买任何付费转售或打包版本。

## 参考与致谢

- [Status C17 (SANWU5/c17-statusbar)](https://github.com/SANWU5/c17-statusbar)：参考并使用了部分液态玻璃实现代码，同时参考了其项目主页结构（原项目采用 GPL-3.0 协议，与本项目源码协议一致）
- [LuckyTool (luckyzyx/LuckyTool)](https://github.com/luckyzyx/LuckyTool)：模块设置界面与交互布局参考
- [XposedBridge](https://github.com/rovo89/XposedBridge) 与 [LSPosed](https://github.com/LSPosed/LSPosed)：提供 Xposed API 82 接口与运行框架支持
## 免责声明与许可

- 本项目为独立开源项目，与 OPPO、ColorOS 官方无任何关联。LSPosed 模块修改系统界面存在显示异常或 SystemUI 崩溃风险，使用前请做好备份。
- 本项目**源代码**采用 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 开源许可。
- 仓库中 `app/src/main/assets/`、`lock-artwork-shared/src/main/assets/` 等目录下的官方公开二创及衍生图片素材，其原有版权与商标仍归原权利方所有，仅限非商业学习与个人交流使用，不适用上述代码开源协议的商用授权；如原权利方有任何异议，请通过 Issue 联系处理。
