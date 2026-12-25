# ColorTE (ThemeEnhancer)

面向 ColorOS 的 LSPosed 模块，用于调整主题预设、通知与横幅、控制中心、系统浮层模糊、桌面图标材质、应用背景和锁屏外观。当前测试基线为 OPPO PYK110，系统版本 `PYK110_17.0.1.201(CN01)`。其他系统版本的视图和作用域会有差异。

[功能说明与真机测试](docs/guide.md) | [更新日志](CHANGELOG.md) | [问题反馈](.github/ISSUE_TEMPLATE/bug_report.md) | [功能建议](.github/ISSUE_TEMPLATE/feature_request.md)

## 选择模块

| 模块 | 版本 | 包名 | 适用场景 |
| --- | --- | --- | --- |
| ColorTE（测试包显示为 `ColorTE测试`） | 1.0-preview (100) | `io.github.themeenhancer` | 四档主题预设、通知与横幅、控制中心、浮层模糊、图标材质、应用背景和锁屏外观（当前仅适配单个主题） |
| 锁屏外观 | 1.0.2 (3) | `io.github.notificationglass.lockartwork` | 单独调整锁屏 Logo 和手机图案 |

只使用主模块时可直接配置锁屏外观。安装独立模块后，在独立模块里修改这两项，主模块会避让。

## 安装与验证

1. 记录现有版本并备份配置。按需安装 APK，在 LSPosed 中启用对应模块。
2. 通知、控制中心、锁屏和浮层功能勾选系统界面 `com.android.systemui`。应用背景和图标材质按需勾选设置、电话本、信息、桌面等目标应用。启用主题锁时需额外勾选 `com.oplus.uxdesign`（壁纸与个性化）与 `com.heytap.themestore`（主题商店）。
3. 重新加载所选作用域。使用 ColorTE 主模块时打开「启用模块修改」，先选择主题预设或单样式，再检查通知、横幅与深浅色文字对比度。
4. 若显示异常，先关闭对应功能并重新加载作用域。若无法进入模块，在 LSPosed 中停用模块后重启。反馈时请注明复现步骤及已尝试的恢复方法。

**升级前检查包名和签名。** 本机 Debug、云端测试包和正式签名包使用不同的证书。保留原签名构建用于日常覆盖升级。遇到签名冲突时，请先核对来源，卸载会清除应用数据。

## 本地构建

准备 JDK 17、Gradle 8.11.1、Android SDK Platform 35 和 Build Tools 35.0.0。配置 `ANDROID_HOME` 后在仓库根目录运行，首次构建需要联网下载依赖。

```shell
gradle :app:assembleDebug :lock-artwork:assembleDebug
```

主模块已通过 `buildTypes` 自动区分构建类型：`debug` 构建显示为 `ColorTE测试`（「关于模块」页版本号后带「测试」标签），`release` 构建显示为 `ColorTE`（不含「测试」标签）。

| 目标 | 输出文件 |
| --- | --- |
| 主模块（Debug） | `app/build/outputs/apk/debug/app-debug.apk` |
| 主模块（Release 未签名） | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| 独立模块 | `lock-artwork/build/outputs/apk/debug/lock-artwork-debug.apk` |

两模块共用 `lock-artwork-shared`。通过 [Android APK 工作流](.github/workflows/android.yml) 构建的测试包可从对应 Actions 运行页的 Artifacts 下载，保留 7 天。仅修改 Markdown 的推送跳过构建。私钥和恢复材料请保存在仓库外。
