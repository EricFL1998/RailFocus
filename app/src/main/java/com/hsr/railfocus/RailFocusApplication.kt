package com.hsr.railfocus

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class RailFocusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // MapLibre 原生库按需在首次进入地图页（MapLibreView）时延迟初始化，
        // 避免桌面小组件广播或后台计时服务冷启动时无谓加载地图 .so 与上下文。
    }
}
