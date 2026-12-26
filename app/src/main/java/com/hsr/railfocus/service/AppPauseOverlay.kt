package com.hsr.railfocus.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.hsr.railfocus.MainActivity
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailFocusTheme
import com.hsr.railfocus.util.AppBadge
import com.hsr.railfocus.util.loadAppBadge

/** 不获取键盘焦点，保留系统返回、桌面和最近任务手势。 */
internal class AppPauseOverlay(private val context: Context) {
    private val windowContext by lazy {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        context.createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }
    private var visible: OverlayWindow? = null

    suspend fun show(pkg: String) {
        if (visible?.pkg == pkg) return
        hide()
        val app = context.loadAppBadge(pkg, 216)
        try {
            val window = OverlayWindow(windowContext, pkg)
            visible = window
            window.attach(app)
        } catch (_: WindowManager.BadTokenException) {
            hide()
        } catch (_: SecurityException) {
            hide()
        } catch (_: WindowManager.InvalidDisplayException) {
            hide()
        }
    }

    fun hide() {
        visible?.close()
        visible = null
    }

    private class OverlayWindow(private val context: Context, val pkg: String) : SavedStateRegistryOwner {
        override val lifecycle = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry get() = controller.savedStateRegistry
        private val manager = context.getSystemService(WindowManager::class.java)
        private val view = ComposeView(context)

        fun attach(app: AppBadge?) {
            controller.performRestore(null)
            lifecycle.currentState = Lifecycle.State.CREATED
            view.setViewTreeLifecycleOwner(this)
            view.setViewTreeSavedStateRegistryOwner(this)
            view.setContent {
                RailFocusTheme(darkTheme = isSystemInDarkTheme()) {
                    PausedAppScreen(app, onReturn = {
                        launch(Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        })
                    }, onHome = {
                        launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                    })
                }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.OPAQUE,
            ).apply { title = "${context.getString(R.string.app_name)} · 暂停应用" }
            manager.addView(view, params)
            lifecycle.currentState = Lifecycle.State.RESUMED
        }

        private fun launch(intent: Intent) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: android.content.ActivityNotFoundException) {
                // 部分设备没有默认桌面，仍保留另一个出口。
            }
        }

        fun close() {
            if (view.isAttachedToWindow) manager.removeViewImmediate(view)
            view.disposeComposition()
            lifecycle.currentState = Lifecycle.State.DESTROYED
        }
    }
}

@Composable
private fun PausedAppScreen(app: AppBadge?, onReturn: () -> Unit, onHome: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Box(Modifier.size(96.dp)) {
                app?.let {
                    Image(it.bitmap.asImageBitmap(), contentDescription = null, Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)))
                }
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).size(38.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(Icons.Default.Pause, contentDescription = null, Modifier.padding(7.dp))
                }
            }
            Text(
                app?.let { stringResource(R.string.scene_pause_title, it.name) }
                    ?: stringResource(R.string.scene_pause_apps),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.scene_pause_message),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 320.dp),
            )
            Column(Modifier.widthIn(max = 320.dp).fillMaxWidth().padding(top = 14.dp)) {
                Button(onClick = onReturn, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                    Text(stringResource(R.string.scene_pause_back), fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.scene_pause_home))
                }
            }
        }
    }
}
