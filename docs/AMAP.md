# Android 地图接入

在项目根目录的 `local.properties` 中配置 `AMAP_ANDROID_KEY`。也可以用同名 Gradle 属性或环境变量注入。构建会将 Android Key 写入 APK 的清单，请在高德控制台限制包名 `com.railfocus.focus` 和分发包的实际签名证书。不要把 Key 或生成的清单提交到仓库。

Android 客户端仅使用高德地图。第一次进入首页时会询问是否开启，可以通过设置中的「高德在线地图」开关更改选择。用户同意前不会初始化地图 SDK。关闭地图、没有 Key 或原生进程使用 x86_64 时，仍可选站和专注。断网后显示提示，联网后自动加载，初始化超时可手动重试。高德只用于地图显示和坐标转换，原始车站、线路、列车插值和存储仍使用 WGS84。

## 简约底图

首页、行程、总旅程和横屏车厢共用日夜样式。默认关闭建筑立体效果、室内地图、路况、道路方向箭头和 POI 点击，保留高德标识。底图上方使用原来的站牌、终点与列车图标。

精细调整需要在[高德自定义地图平台](https://lbs.amap.com/api/android-sdk/guide/create-map/custom)分别发布两套移动端样式。发布后将 ID 写入 `AMAP_DAY_STYLE_ID` 与 `AMAP_NIGHT_STYLE_ID`，重新构建。未配置的时段使用高德对应的日间或夜间底图和轻微着色。高德样式 ID 与 Android Key 分别配置。

| 图层 | 日间 | 夜间 |
| --- | --- | --- |
| 陆地 | `#F3EEE4` | `#0B0F0C` |
| 湖海 | `#B8D4E0` | `#0F2A30` |
| 河流 | `#9FC4D4` | `#1A3A44` |
| 公园及林地 | `#E4EDDF` | `#0D1A12` |
| 普通道路 | `#D9D1C5` | `#2A2E28` |
| 铁路 | `#7C6F5F` | `#C9A227` |
| 省界 | `#A8A098` | `#3A4A3E` |
| 城市文字 | `#262421` | `#E6EEE2` |
| 乡镇文字 | `#4A4640` | `#B8C5B4` |

自定义样式沿用原有的简约层级。道路统一为细线，铁路略粗。保留必要的行政区名，降低乡镇文字对比度，隐藏商户、门牌、公交站、道路编号等密集标注。车站、列车和行程线由应用单独绘制。

## 验证

用 `./gradlew test` 检查镜头留白和缩放逻辑。联网渲染测试只在显式提供测试参数时运行。在支持 ARM64 的专用测试设备上，可使用以下命令验证日夜模式和路线投影。

```shell
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.amap=true -Pandroid.testInstrumentationRunnerArguments.class=com.hsr.railfocus.ui.components.map.AmapRenderTest
```

测试只使用预设车站，不写入用户的地图选择。另可用同样的参数指定 `com.hsr.railfocus.ui.journeys.JourneyCameraTest` 检查选站取景、概览返回与地图停用。截图在测试应用缓存目录，文件名为 `amap-day.png`、`amap-night.png`、`amap-route.png` 和 `amap-selection.png`。
