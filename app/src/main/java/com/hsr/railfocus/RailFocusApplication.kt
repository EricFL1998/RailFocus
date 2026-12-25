package com.hsr.railfocus

import android.app.Application
import com.hsr.railfocus.service.FocusTimerService
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class RailFocusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 启动时即注册并迁移通知渠道，确保覆盖安装后的旧低优渠道及时升级为锁屏可见渠道。
        FocusTimerService.ensureNotificationChannels(this)
        // MapLibre 原生库按需在首次进入地图页（MapLibreView）时延迟初始化，
        // 避免桌面小组件广播或后台计时服务冷启动时无谓加载地图 .so 与上下文。
    }
}
