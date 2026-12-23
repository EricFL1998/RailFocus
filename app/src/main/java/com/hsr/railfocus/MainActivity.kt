package com.hsr.railfocus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.ui.navigation.RailFocusNavGraph
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.ui.theme.RailFocusTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by userPreferencesRepository.themeMode.collectAsStateWithLifecycle(initialValue = "auto")
            val darkTheme = when (themeMode) {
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
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 服务据此判断应用是否在前台：前台完成旅程时不再弹"已到达"通知
        FocusTimerService.isAppInForeground = true
    }

    override fun onPause() {
        super.onPause()
        FocusTimerService.isAppInForeground = false
    }
}
