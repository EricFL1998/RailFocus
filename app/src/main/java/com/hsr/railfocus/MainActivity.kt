package com.hsr.railfocus

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.ui.navigation.RailFocusNavGraph
import com.hsr.railfocus.ui.navigation.StartDestinationViewModel
import com.hsr.railfocus.ui.theme.RailFocusTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.maplibre.android.LibraryLoader

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val startupViewModel: StartDestinationViewModel by viewModels()

    private var heldSplashView: SplashScreenView? = null
    private var splashFadeAnimator: ObjectAnimator? = null
    private var splashDismissed: Boolean = false
    private var bootstrapPreDrawListener: ViewTreeObserver.OnPreDrawListener? = null

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 后台线程提前加载 MapLibre 原生 .so，与 DataStore/Compose 初始化并行，消除主线程 dlopen 卡顿；
        // 仅在 Activity 启动时触发，不影响桌面小组件或后台计时服务的轻量冷启动。
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { LibraryLoader.load() }
        }

        if (savedInstanceState == null) {
            setupExtendedSplashScreen()
        }

        setContent {
            val themeMode by startupViewModel.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode ?: "auto") {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            RailFocusTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val navController = rememberNavController()
                    SharedTransitionLayout {
                        RailFocusNavGraph(
                            navController = navController,
                            sharedTransitionScope = this,
                            startDestinationViewModel = startupViewModel,
                        )
                    }
                }
            }
        }
    }

    /**
     * 两段式无缝开屏延展（Android 12+ 原生 SplashScreen API）：
     * 1. PreDraw 短暂保持系统开屏，等待主题与初始路由解析（通常 < 50ms），避免首帧主题错位或空屏闪现；
     * 2. 首帧放行后，由 [SplashScreenView] 继续覆盖在窗口最顶层，让底层的 MapLibre TextureView
     *    与天气加载并行完成，待地图首帧完整渲染且天气就绪（或安全超时）后柔和淡出移除。
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupExtendedSplashScreen() {
        val contentView: View = findViewById(android.R.id.content)

        val preDrawListener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (startupViewModel.isBootstrapReady.value) {
                    contentView.viewTreeObserver.removeOnPreDrawListener(this)
                    bootstrapPreDrawListener = null
                    return true
                }
                return false
            }
        }
        bootstrapPreDrawListener = preDrawListener
        contentView.viewTreeObserver.addOnPreDrawListener(preDrawListener)

        lifecycleScope.launch {
            startupViewModel.isBootstrapReady.first { it }
            contentView.invalidate()
        }

        splashScreen.setOnExitAnimationListener { splashScreenView ->
            if (splashDismissed || isFinishing || isDestroyed) {
                runCatching { splashScreenView.remove() }
                return@setOnExitAnimationListener
            }
            // 延展期间拦截误触，避免穿透点击到底层首页按钮
            splashScreenView.setOnTouchListener { _, _ -> true }
            heldSplashView = splashScreenView
            if (startupViewModel.isSplashReady.value) {
                splashScreenView.postOnAnimation { dismissSplashScreen() }
            }
        }

        lifecycleScope.launch {
            startupViewModel.isSplashReady.first { it }
            // 等当前帧提交完毕，确保刚落定的天气胶囊、天气图层与地图首帧都已绘制后再淡出开屏
            contentView.postOnAnimation {
                dismissSplashScreen()
            }
        }
    }

    private fun dismissSplashScreen() {
        val splashView = heldSplashView ?: return
        if (splashDismissed) return
        splashDismissed = true
        heldSplashView = null

        if (isFinishing || isDestroyed) {
            runCatching { splashView.remove() }
            return
        }

        val interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
        val fadeOut = ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
            duration = SPLASH_EXIT_DURATION_MS
            this.interpolator = interpolator
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    runCatching { splashView.remove() }
                }

                override fun onAnimationCancel(animation: Animator) {
                    runCatching { splashView.remove() }
                }
            })
        }
        runCatching { splashView.iconView }
            .getOrNull()
            ?.animate()
            ?.scaleX(1.05f)
            ?.scaleY(1.05f)
            ?.setDuration(SPLASH_EXIT_DURATION_MS)
            ?.setInterpolator(interpolator)
            ?.start()

        splashFadeAnimator = fadeOut
        fadeOut.start()
    }

    override fun onResume() {
        // 先标记前台状态再触发 Lifecycle ON_RESUME，避免恢复回调读取到过期状态
        FocusTimerService.isAppInForeground = true
        super.onResume()
    }

    override fun onPause() {
        FocusTimerService.isAppInForeground = false
        super.onPause()
    }

    override fun onDestroy() {
        bootstrapPreDrawListener?.let { listener ->
            runCatching {
                findViewById<View>(android.R.id.content)
                    ?.viewTreeObserver
                    ?.removeOnPreDrawListener(listener)
            }
            bootstrapPreDrawListener = null
        }
        splashFadeAnimator?.cancel()
        splashFadeAnimator = null
        heldSplashView?.let { runCatching { it.remove() } }
        heldSplashView = null
        super.onDestroy()
    }

    companion object {
        private const val SPLASH_EXIT_DURATION_MS = 200L
    }
}
