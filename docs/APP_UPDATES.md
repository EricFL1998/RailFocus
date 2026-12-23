# Rail Focus 更新通道

客户端自动检查先读取 `https://dl.railfocus.cn/latest.json`。官方清单不可用、内容无效或低于本机版本时，改查 GitHub 最新正式版。首页和设置页在一分钟内复用同一版本的成功结果。手动检查跳过缓存，比较两个来源，同版本优先使用官方下载地址。

## 启用发布同步

[同步工作流](../.github/workflows/sync-update.yml)默认关闭。域名、证书和 COS 就绪后再启用。

1. 将 `dl.railfocus.cn` 指向发布桶的根目录，允许 HTTPS 读取 APK 和清单。若使用 CDN，令 `latest.json` 遵循源站的 60 秒缓存，避免长时间缓存 404。
2. 在 GitHub Actions 仓库变量里设置 `COS_REGION`、`COS_BUCKET`（含 APPID），在 Secrets 里设置 `COS_SECRET_ID` 和 `COS_SECRET_KEY`。使用只允许写入发布桶中 APK 和清单的凭据。
3. 设置仓库变量 `RAILFOCUS_COS_ENABLED=true`。在 main 上手动运行一次 **Sync official update** 可同步最新正式版。对照 GitHub 检查清单中的版本、文件长度和 SHA-256。

## 发版

在发布 GitHub Release 前上传已签名的正式版 APK。沿用纯数字点分标签，如 `3.3`，文件名为 `RailFocus-3.3.apk`。每次发版使用新版本号，已发布的安装包会长时间缓存。

发布正式版后，工作流读取 GitHub 最新正式版，检查签名是否有效、包名、版本及文件大小，若 GitHub 提供摘要也会比对。先上传 APK，再用新清单替换 `latest.json`。APK 上传失败不会改动清单。同步失败或补传附件后可在 main 手动重试。

客户端仍通过浏览器下载。`versionCode`、`fileSize`、`sha256` 和 `forceUpdate` 均为可选元数据，当前不执行应用内安装或强制升级。
