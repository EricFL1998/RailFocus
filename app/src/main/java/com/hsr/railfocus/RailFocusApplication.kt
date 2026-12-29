package com.hsr.railfocus

import android.app.Application
import com.hsr.railfocus.service.FocusTimerService
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class RailFocusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 启动时迁移旧的低优先级计时渠道，锁屏显示遵循系统和用户设置。
        FocusTimerService.ensureNotificationChannels(this)
    }
}
