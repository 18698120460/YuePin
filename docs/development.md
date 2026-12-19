# 构建与实现

## 从源码构建

需要 JDK 17、Android SDK Platform 36 和 Build Tools 36.0.0。设置 `ANDROID_HOME` 或在未入库的 `local.properties` 中设置 `sdk.dir`。项目使用 Gradle Wrapper 9.1.0 和 Android Gradle Plugin 9.0.1，首次构建需要下载依赖。

```sh
git clone https://github.com/18698120460/YuePin.git
cd YuePin
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

Windows PowerShell 下将最后一行换成：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

- 调试包输出到 `app/build/outputs/apk/debug/app-debug.apk`。
- 没有本地签名配置时，Release 产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`。签名后才能安装。
- 可选的 Release 配置从用户主目录下的 `.android/yuepin-release.properties` 读取 `password`，密钥文件为同目录的 `yuepin-release.p12`，别名为 `yuepin`。请使用自己的密钥并妥善保管。
- 调试包和自行签名的版本无法覆盖不同签名的正式包。更换签名前，先用旧版恢复系统设置，避免丢失还原所需的备份。

## 核对正式包

在同一目录下载 Release 提供的 APK 和 `SHA256SUMS.txt`。Linux 可以运行 `sha256sum -c SHA256SUMS.txt`。Windows PowerShell 可以运行以下命令，再与校验文件比较。

```powershell
Get-FileHash -Algorithm SHA256 .\YuePin-1.10.0.apk
```

也可以用 Android SDK Build Tools 的 `apksigner verify --print-certs YuePin-1.10.0.apk` 核对签名。v1.9.0 和 v1.10.0 使用同一张签名证书，其 SHA-256 为

```text
dc253589a39f1cd96485ce4c0efa268d0a6aa50586fd8788e80b9192ff9a468a
```

## 代码入口

| 文件 | 作用 |
| --- | --- |
| [MainActivity](../app/src/main/java/app/songyuan/hertz/MainActivity.java) 和 [AppPicker](../app/src/main/java/app/songyuan/hertz/AppPicker.java) | 档位、确认弹窗、应用列表和监测 |
| [PhoneApp](../app/src/main/java/app/songyuan/hertz/PhoneApp.java) | Shizuku 连接、本地备份、待处理记录和提交 |
| [DisplayBridge](../app/src/main/java/app/songyuan/hertz/DisplayBridge.java) | 设置读写、显示服务与 SurfaceFlinger 查询 |
| [Compatibility](../app/src/main/java/app/songyuan/hertz/Compatibility.java) 和 [ApplyCheck](../app/src/main/java/app/songyuan/hertz/ApplyCheck.java) | 品牌与可用档位检查、提交后回读和滑动采样判断 |
| [RatePolicy](../app/src/main/java/app/songyuan/hertz/RatePolicy.java) 和 [NativeDynamic](../app/src/main/java/app/songyuan/hertz/NativeDynamic.java) | 档位切换、原生动态、插件值检查和失败还原 |
| [SceneTable](../app/src/main/java/app/songyuan/hertz/SceneTable.java) 和 [ExactTable](../app/src/main/java/app/songyuan/hertz/ExactTable.java) | 按包名登记、冲突检测和撤销 |
| [Switching](../app/src/main/java/app/songyuan/hertz/Switching.java) | 同时保存自动切档键和显示服务的实际切档状态 |

## 系统交互

原生动态依赖 MiRIM 与 PowerKeeper 对用户设置的不同读取方式。首次进入时先把目标写入 system 下的 `user_refresh_rate`，暂时把 secure 同名项设为 60，核对策略后清除 secure 项并复核。该过程可能短暂降至 60 Hz。切出方案时恢复接管前的 system 项。

过渡动画高刷通过 `plugin_refresh_rate` 调整全局插件上限，和模拟外屏、视频状态相互独立。系统策略可以再次写入这个值。按应用的上限通过显示服务登记，依赖窗口焦点。精确请求还会更新 `ext_force_refresh_rate_list`。同一个包名和同一个值无法可靠区分写入来源，遇到陌生格式或冲突应先核对系统状态。

首次应用前写入本地备份，成功后提交生效状态。某些设置原来可能不存在。恢复时应保留这种区别，不能把所有缺失值统一还原成 0。应用没有通用的任意命令执行接口。

v1.10.0 起，写入时检查品牌和能力。先用 `cmd display get-supported-modes 0` 读取默认屏幕，命令不可用时尝试通过显示服务查询模式。全局目标、原生动态的过渡档和实际写入应用表的档位都须可用。缺少场景服务时仅允许常规策略或旧版直写。应用表还依赖厂商私有 Binder 调用，表结构可读并不能保证每个系统对该调用的实现一致。

事务内验证失败时尝试回滚。提交后的再次回读或滑动采样仅提示结果，保留首次备份。动态模式应用后 15 秒内，主页滑动会触发最多 6 次面板查询，达到目标或取得 4 个有效样本即结束。静止和离开页面均不会触发新的自动采样。

## 测试与适配

[单元测试](../app/src/test/java/app/songyuan/hertz)通过模拟系统接口覆盖档位切换、组合、登记冲突、中断恢复和失败回滚。测试无需连接手机。扩展固件支持时，请验证该固件的接口、设置含义和回读格式，再进行备份、应用、重进和还原对照。不要只移除机型检查。

## 第三方组件

- [Shizuku API / Provider 13.1.5](https://github.com/RikkaApps/Shizuku-API) 使用 [MIT 许可证](../SHIZUKU-LICENSE.txt)，声明随 APK 分发。
- Gradle Wrapper 和 AndroidX Annotation 保留各自的 Apache License 2.0 许可，参见 [Apache-2.0](../third_party/Apache-2.0.txt)。
- JUnit 4.13.2 仅用于测试。
- 跃频原创部分以 [GPL-3.0-only](../LICENSE) 发布。
