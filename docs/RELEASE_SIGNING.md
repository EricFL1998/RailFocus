# Rail Focus 发布签名

从 3.3 起，直装 APK 使用 Android 的签名密钥轮换。3.2.2 的安装包使用了当时开发机的 Android Debug 证书。要保留已安装用户的数据，仍需保管那一把旧密钥及其轮换证明。其他开发机生成的同名证书不能替代它。

| 系统 | 生效的签名 | SHA-256 证书指纹 |
| --- | --- | --- |
| Android 12 和 12L | v3.0 旧证书 | `66022734a3adbc0f76eef85607c8f4c61a933864119bcdf04d14782ad1395c91` |
| Android 13 及以上 | v3.1 Rail Focus Release | `d9b348dd967ce56368946d62ca24beb8fd535e44dc005ed9a7ef240d93de3dcb` |

## 在发布机上构建

使用 Windows PowerShell、项目所需的 JDK 和 Android SDK Build Tools 37.0.0。在仓库根目录执行以下命令。

```powershell
.\gradlew.bat :app:assembleRelease :app:testDebugUnitTest
```

当 `%LOCALAPPDATA%\RailFocus\signing` 目录存在时，`assembleRelease` 自动运行 `:app:signRailFocusRelease`。该任务用 Android SDK 的 apksigner 签名，分别检查新旧系统的证书、轮换历史以及 APK 对齐。任何一步失败都应停止发布。其他开发机仍可编译未签名包。单独执行 `:app:signRailFocusRelease` 可强制要求签名材料就绪。

发布文件位于 `app/build/outputs/railfocus/release/`。仅使用本次构建成功后输出的 `RailFocus-<版本>.apk` 和同名的 `.apk.sha256`。核对控制台打印的 SHA-256。保留 `app/build/outputs/apk/release/app-release-unsigned.apk` 作为中间产物。

发布前在两组系统上都用上一版已发布的 APK 准备车票、手账和专注记录，再执行 `adb install -r` 覆盖安装。检查首次安装时间、冷启动、旧数据和图片。Android 13 及以上升级后，不能再用仅含旧签名的 APK 覆盖安装。

## 备份与恢复

发布目录内的 `RailFocus-legacy.jks`、`RailFocus-release.jks` 和 `RailFocus.lineage` 必须整套备份到独立的安全存储。两份密钥库的别名分别是 `railfocus-legacy` 和 `railfocus-release`。本机签名无需读取默认的 `.android/debug.keystore`。

`signing.dpapi` 由 Windows 当前用户的 DPAPI 保护。更换电脑或重装系统前，务必把密钥库密码单独保存在密码管理器中。仅复制这个文件无法保证换机恢复。严禁把密钥库、密码或本地备份提交到仓库或随 APK 发布。

在新机器上创建仅限当前帐号访问的签名目录，恢复两份密钥库和原来的轮换证明。通过下面的交互命令在新用户环境中保存密码，然后运行签名任务核对两个证书指纹。

```powershell
$keys = Join-Path $env:LOCALAPPDATA 'RailFocus\signing'
Read-Host '输入密钥库密码' -AsSecureString | ConvertFrom-SecureString |
    Set-Content -LiteralPath "$keys\signing.dpapi" -NoNewline -Encoding ASCII
```

参考 [Android APK 签名方案 v3.1](https://source.android.com/docs/security/features/apksigning/v3-1) 和 [apksigner](https://developer.android.com/tools/apksigner)。
