# Rail Focus · Wear OS

在手机上选好线路并发车，手表自动切到旅程面板。定时旅程显示倒计时，外圈表示已经专注的时间占比。“说走就走”显示累计时间。停靠时显示当前站，到站后保留五分钟的专注小结。暂停和继续可以在手表上操作，退票、下车和领取车票留在手机上。

手表端源码、截图和设备测试见独立仓库 [railfocus-watch](https://github.com/EricFL1998/railfocus-watch)。界面参考了 [FocusKit](https://apps.apple.com/us/app/pomodoro-timer-focuskit/id6752217216?platform=watch) 的腕上计时控制和 [StationWatch](https://apps.apple.com/gb/app/stationwatch/id1515082829) 的车站信息展示方式。

## 安装

需要配对的 Android 手机和 Wear OS 手表，两端均需可用的 Google Play 服务和 [Wear OS Data Layer](https://developer.android.com/training/wearables/data/overview)。手机端最低 API 31，手表端最低 API 30。两端使用相同的应用 ID `com.railfocus.focus`，必须使用同一签名。以下命令假设两个仓库位于同一父目录下。

```powershell
.\gradlew.bat :app:assembleDebug
..\railfocus-watch\gradlew.bat -p ..\railfocus-watch :wear:assembleDebug
adb -s PHONE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s WATCH_SERIAL install -r ../railfocus-watch/wear/build/outputs/apk/debug/wear-debug.apk
```

将命令中的设备占位符替换为 `adb devices` 列出的序列号。若已安装其他签名的正式版，调试包无法直接覆盖，请使用测试设备。表盘支持短文本组件时，可在表盘编辑器中添加“旅程计时”，轻点组件即可打开面板。

## 同步与验证

- 手机的 `FocusTimerService` 负责实际计时。两端共用 `:wear-sync` 协议。手机用 `DataClient` 在 `/railfocus/v1/journey` 写入最新快照，包含计时基准、状态、必要站名和操作标识。发车、暂停、继续、停靠、换站、到站和取消时更新。手表按时间基准本地走秒，低功耗模式显示分钟。
- 手表通过能力 `rail_focus_phone_v1` 查找手机，进入前台或重连时通过 `MessageClient.sendRequest` 请求校准。暂停和继续同样走 `/railfocus/v1/request`，操作标识在状态切换后失效。断连期间只展示缓存估算，归零不自行结算，重连不补发操作。
- 这条链路独立于账号和在线同车服务。不会从手机复制数据库、经纬度、登录令牌、手账或语音。
- 两个仓库都包含 `:wear-sync`，可独立构建。修改协议时请同步更新两边的协议文件和兼容性测试。

联调时用同一对已配对设备，分别检查正常倒计时、手机锁屏后从表端暂停和继续、断连后手机取消再重连、到站、说走就走与停靠下车。确认表盘跟随状态更新，且只有手机产生一条结算记录。

```powershell
.\gradlew.bat test
..\railfocus-watch\gradlew.bat -p ..\railfocus-watch test :wear:lintDebug
```
