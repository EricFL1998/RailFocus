package com.hsr.railfocus.ui.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hsr.railfocus.util.springFestivalDays
import java.time.Instant
import java.time.ZoneOffset

/** 按北京时间换日，设备处于其他时区也同步。只在车厢可见时监听，恢复时立即重读时间。 */
@Composable
internal fun rememberSpringFestival(now: () -> Instant = { Instant.now() }): SpringZodiac? {
    fun today() = now().atOffset(ZoneOffset.ofHours(8)).toLocalDate()
    val context = LocalContext.current
    var date by remember { mutableStateOf(today()) }
    LifecycleResumeEffect(context, now) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                date = today()
            }
        }
        val changes = IntentFilter().apply {
            // 系统换日事件按设备时区发出，分钟广播同时覆盖境外设备的北京时间零点。
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        date = today()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    val period = remember(date.year) { springFestivalDays(date.year) }
    return if (date in period) SpringZodiac.forYear(date.year) else null
}

private const val GLOW_RADIUS = 9f
private val lanternGlow = Brush.radialGradient(
    listOf(Color(0x55FFBA63), Color(0x00FF9A44)), center = Offset(0f, 8f), radius = GLOW_RADIUS,
)

/** 小灯笼从檐口向下悬挂。车站与远处人家的灯共用轮廓，夜间只有灯芯周围泛光。 */
internal fun DrawScope.festivalLantern(x: Float, top: Float, width: Float, sky: WindowScenery) {
    val night = sky.night
    fun tint(color: Color) = lerp(color, sky.horizon, sky.mist * 0.45f)
    val vermilion = tint(if (night) Color(0xFFEA4931) else Color(0xFFCF392F))
    val silk = tint(if (night) Color(0xFFFF9050) else Color(0xFFF46539))
    val trim = tint(if (night) Color(0xFFFFD184) else Color(0xFFE2AD57))
    translate(x, top) {
        scale(width / 12f, width / 12f, Offset.Zero) {
            if (night) drawCircle(lanternGlow, GLOW_RADIUS, Offset(0f, 8f))
            panel(vermilion, -0.45f, 0f, 0.9f, 5f)
            drawOval(vermilion, Offset(-6f, 4f), Size(12f, 10.5f))
            drawOval(silk, Offset(-3.7f, 4f), Size(7.4f, 10.5f))
            drawOval(trim.copy(alpha = if (night) 0.7f else 0.33f), Offset(-1.35f, 4f), Size(2.7f, 10.5f))
            panel(trim, -2.8f, 3.4f, 5.6f, 1.5f, 0.6f)
            panel(trim, -2.6f, 13.5f, 5.2f, 1.45f, 0.6f)
            panel(vermilion, -1f, 15f, 2f, 5.2f, 0.7f)
            panel(trim, -1f, 16f, 2f, 0.8f)
        }
    }
}

// 红绳固定在隔扇中间的窗柱上，随墙面一起透视。交错的盘长结不占用玻璃和行李架。
internal fun DrawScope.drawFestivalKnots(cabin: CarriageLayout, dark: Boolean) {
    val cord = if (dark) Color(0xFFE17556) else Color(0xFFBD392D)
    val gold = if (dark) Color(0xFFFFCF83) else Color(0xFFD69B46)
    val loop = Path().apply {
        moveTo(-1.8f, 0f)
        lineTo(-1.8f, -3.7f)
        cubicTo(-1.8f, -6.5f, 1.8f, -6.5f, 1.8f, -3.7f)
        lineTo(1.8f, 0f)
    }
    val thread = Stroke(width = 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    for (i in 1 until cabin.windowStarts.size step 2) {
        translate(cabin.windowStarts[i] - 6f, WINDOW_TOP + 15f) {
            panel(cord, -0.5f, -15f, 1f, 11f)
            drawCircle(gold, 1.25f, Offset(0f, -9f))
            repeat(4) { turn ->
                rotate(turn * 90f, Offset.Zero) { drawPath(loop, cord, style = thread) }
            }
            rotate(45f, Offset.Zero) {
                drawRect(cord, Offset(-2.7f, -2.7f), Size(5.4f, 5.4f))
                drawRect(gold, Offset(-1.2f, -1.2f), Size(2.4f, 2.4f))
            }
            for (side in listOf(-1f, 1f)) {
                drawLine(cord, Offset(0f, 5.5f), Offset(1.35f * side, 8f), 1f)
                panel(cord, 1.35f * side - 0.85f, 8f, 1.7f, 6.5f, 0.8f)
                drawCircle(gold, 0.95f, Offset(1.35f * side, 8.5f))
            }
        }
    }
}
