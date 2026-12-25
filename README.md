# ColorTE (ThemeEnhancer)

面向 ColorOS 的 LSPosed 模块，用于调整主题预设、通知与横幅、控制中心、系统浮层模糊、桌面图标材质、应用背景和锁屏外观。当前测试基线为 OPPO PYK110，系统版本 `PYK110_17.0.1.201(CN01)`。其他系统版本的视图和作用域会有差异。

[功能说明与真机测试](docs/guide.md) | [更新日志](CHANGELOG.md) | [问题反馈](.github/ISSUE_TEMPLATE/bug_report.md) | [功能建议](.github/ISSUE_TEMPLATE/feature_request.md) | [安全说明](SECURITY.md) | [开源协议](LICENSE)

## 选择模块

| 模块 | 版本 | 包名 | 适用场景 |
| --- | --- | --- | --- |
| ColorTE（测试包显示为 `ColorTE测试`） | 0.70 (70) | `io.github.themeenhancer` | 五档主题预设、通知与横幅、控制中心、浮层模糊、图标材质、应用背景和锁屏外观 |
| 锁屏外观 | 1.0.2 (3) | `io.github.notificationglass.lockartwork` | 单独调整锁屏 Logo 和手机图案 |

只使用主模块时可直接配置锁屏外观。安装独立模块后，在独立模块里修改这两项，主模块会避让。

## 安装与验证

1. 记录现有版本并备份配置。按需安装 APK，在 LSPosed 中启用对应模块。
2. 通知、控制中心、锁屏和浮层功能勾选系统界面 `com.android.systemui`。应用背景和图标材质按需勾选设置、电话本、信息、桌面等目标应用。
3. 重新加载所选作用域。使用 ColorTE 主模块时打开「启用模块修改」，先选择主题预设或单样式，再检查通知、横幅与深浅色文字对比度。
4. 若显示异常，先关闭对应功能并重新加载作用域。若无法进入模块，在 LSPosed 中停用模块后重启。反馈时请注明复现步骤及已尝试的恢复方法。

**升级前检查包名和签名。** 本机 Debug、云端测试包和正式签名包使用不同的证书。保留原签名构建用于日常覆盖升级。遇到签名冲突时，请先核对来源，卸载会清除应用数据。

## 本地构建

准备 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。配置 `ANDROID_HOME` 后在仓库根目录使用内置 Gradle Wrapper（8.11.1）构建，无需手动安装 Gradle，首次构建需要联网下载依赖。

```shell
# Linux / macOS
./gradlew :app:assembleDebug :lock-artwork:assembleDebug

# Windows (PowerShell / CMD)
.\gradlew.bat :app:assembleDebug :lock-artwork:assembleDebug
```

`settings.gradle` 为保持兼容性仍保留 `rootProject.name = 'NotificationGlass'`。主模块已通过 `buildTypes` 自动区分构建类型：`debug` 构建显示为 `ColorTE测试`（「关于模块」页版本号后带「测试」标签），`release` 构建显示为 `ColorTE`（不含「测试」标签）。

| 目标 | 输出文件 |
| --- | --- |
| 主模块（Debug） | `app/build/outputs/apk/debug/app-debug.apk` |
| 主模块（Release 未签名） | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| 独立模块 | `lock-artwork/build/outputs/apk/debug/lock-artwork-debug.apk` |

两模块共用 `lock-artwork-shared`。正式签名版本请从 GitHub Releases 下载；通过 [Android APK 工作流](.github/workflows/android.yml) 构建的 Debug 测试包可从对应 Actions 运行页的 Artifacts 下载，保留 7 天，其签名证书与正式包不同。仅修改 Markdown 的推送跳过构建。私钥和恢复材料请保存在仓库外。

## 参与贡献

欢迎通过 Issue 提交问题反馈或功能建议，或通过 Pull Request 参与改进：

1. 提交前请确保两个模块均可正常构建，并参考 [Android APK 工作流](.github/workflows/android.yml) 运行 `app/src/test` 下的独立单元测试。
2. 请勿提交密钥、签名配置、本地路径或含个人隐私的日志与截图，详见 [安全说明](SECURITY.md)。

## 免责声明

- 本项目为独立开源项目，与 OPPO、ColorOS 官方无任何关联。
- LSPosed 模块修改系统界面存在显示异常、SystemUI 崩溃或无法开机的风险，安装与调整前请备份重要数据。若遇异常无法进入模块，可在 LSPosed 中停用对应模块后重启恢复。

## 开源协议与素材声明

- 本项目**源代码**采用 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 开源许可。
- 仓库中 `app/src/main/assets/`、`lock-artwork-shared/src/main/assets/` 等目录下的官方公开二创及衍生图片素材，其原有版权与商标仍归原权利方所有，仅限非商业学习与个人交流使用，不适用上述代码开源协议的商用授权。如原权利方有任何异议，请通过 Issue 联系处理。
