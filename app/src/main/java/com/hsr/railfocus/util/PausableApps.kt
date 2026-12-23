package com.hsr.railfocus.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AppBadge(val name: String, val bitmap: Bitmap)

internal suspend fun Context.loadAppBadge(pkg: String, size: Int): AppBadge? = withContext(Dispatchers.IO) {
    val pm = packageManager
    try {
        @Suppress("DEPRECATION")
        val info = pm.getApplicationInfo(pkg, 0)
        AppBadge(info.loadLabel(pm).toString(), info.loadIcon(pm).toBitmap(size, size))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: RuntimeException) {
        null
    }
}

/** 选择和执行时都检查一次，避免换桌面、换默认电话后把系统入口挡住。 */
internal fun Context.protectedFocusPackages(): Set<String> = buildSet {
    add(packageName)
    add("android")
    add("com.android.systemui")
    add("com.android.phone")
    add("com.android.settings")
    add("com.android.permissioncontroller")
    add("com.google.android.permissioncontroller")
    getSystemService(TelecomManager::class.java)?.let { telecom ->
        telecom.defaultDialerPackage?.let { add(it) }
        telecom.systemDialerPackage?.let { add(it) }
    }
    for (intent in listOf(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
        Intent(Intent.ACTION_DIAL),
        Intent(Settings.ACTION_SETTINGS),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
    )) {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(intent, 0).forEach { add(it.activityInfo.packageName) }
    }
}
