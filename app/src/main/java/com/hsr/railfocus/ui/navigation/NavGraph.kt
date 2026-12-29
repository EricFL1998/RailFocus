package com.hsr.railfocus.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.hsr.railfocus.ui.components.RailPageFromSheet
import com.hsr.railfocus.ui.components.RailSheetAnchor
import com.hsr.railfocus.ui.components.RailTransitionContent
import com.hsr.railfocus.ui.focus.FocusSessionScreen
import com.hsr.railfocus.ui.home.HomeScreen
import com.hsr.railfocus.ui.home.components.HomePanelSlot
import com.hsr.railfocus.ui.home.components.LocalPanelPreparation
import com.hsr.railfocus.ui.components.weather.MapWeatherViewModel
import com.hsr.railfocus.ui.legal.LegalDocument
import com.hsr.railfocus.ui.legal.LegalDocumentScreen
import com.hsr.railfocus.ui.onboarding.OnboardingScreen
import com.hsr.railfocus.ui.settings.FocusScenesFromMy
import com.hsr.railfocus.ui.timeselection.TimeSelectionScreen

/**
 * 应用导航图
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RailFocusNavGraph(
    navController: NavHostController,
    sharedTransitionScope: SharedTransitionScope,
    startDestinationViewModel: StartDestinationViewModel = hiltViewModel(),
) {
    val startDestination by startDestinationViewModel.startDestination.collectAsStateWithLifecycle()
    val initialSavedLocation by startDestinationViewModel.initialSavedLocation.collectAsStateWithLifecycle()
    val isSplashReady by startDestinationViewModel.isSplashReady.collectAsStateWithLifecycle()

    startDestination?.let { initialRoute ->
        val openTerms = { navController.navigate(Screen.Legal(LegalDocument.TERMS)) { launchSingleTop = true } }
        val openPrivacy = { navController.navigate(Screen.Legal(LegalDocument.PRIVACY)) { launchSingleTop = true } }
        NavHost(
            navController = navController,
            startDestination = initialRoute,
        ) {
            // 引导页
            composable<Screen.Onboarding> {
                val route = it.toRoute<Screen.Onboarding>()
                OnboardingScreen(
                    startAtPermissions = route.startAtPermissions,
                    pageIds = route.pageIds,
                    initialPageId = startDestinationViewModel.initialWelcomePage.takeIf { route.pageIds.isEmpty() },
                    onPageShown = startDestinationViewModel::onWelcomePageShown,
                    onOpenTerms = openTerms,
                    onOpenPrivacy = openPrivacy,
                    onLogin = { navController.navigate(Screen.Auth) { launchSingleTop = true } },
                    onComplete = {
                        if (route.pageIds.isNotEmpty()) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(Screen.Home) {
                                popUpTo<Screen.Onboarding> { inclusive = true }
                            }
                        }
                    },
                )
            }

            // 首页
            composable<Screen.Home>(
                // 二级页面从右侧推进来时，首页轻微左移淡出；返回时再滑回来
                exitTransition = {
                    if (targetState.destination.isSlidePage()) pagePushExit() else null
                },
                popEnterTransition = {
                    if (initialState.destination.isSlidePage()) pagePopEnter() else null
                },
            ) {
                val pendingPages by startDestinationViewModel.pendingWelcomePages.collectAsStateWithLifecycle()
                HomeScreen(
                    offerWelcome = pendingPages.isNotEmpty(),
                    onShowWelcome = {
                        navController.navigate(Screen.Onboarding(pageIds = pendingPages)) { launchSingleTop = true }
                    },
                    onAnnualSummaryClick = { navController.navigate(Screen.AnnualSummary) },
                    onNavigateToAuth = { navController.navigate(Screen.Auth) },
                    initialSavedLocation = initialSavedLocation,
                    isSplashReady = isSplashReady,
                    onMapRendered = startDestinationViewModel::onHomeMapRendered,
                    onWeatherSettled = startDestinationViewModel::onHomeWeatherSettled,
                    sharedTransitionScope = sharedTransitionScope,
                )
            }

            // 时间选择页
            composable<Screen.TimeSelection>(
                enterTransition = { pagePushEnter() },
                exitTransition = { pagePushExit() },
                popEnterTransition = { pagePopEnter() },
                popExitTransition = { pagePopExit() },
            ) {
                TimeSelectionScreen(
                    onBack = { navController.popBackStack() },
                    onStartFocus = { destination ->
                        navController.navigate(Screen.FocusSession(destination.toJson())) {
                            popUpTo<Screen.TimeSelection> { inclusive = false }
                        }
                    }
                )
            }

            // 专注页
            composable<Screen.FocusSession> { backStackEntry ->
                val focusSession: Screen.FocusSession = backStackEntry.toRoute()
                FocusSessionScreen(
                    onBackHome = {
                        navController.navigate(Screen.Home) {
                            popUpTo<Screen.Home> { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    destinationJson = focusSession.destinationJson,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = this,
                    onNavigateToAuth = { navController.navigate(Screen.Auth) },
                )
            }

            // 年度旅程总结页（每年 12/21 ~ 12/31 限时解锁）
            composable<Screen.AnnualSummary>(
                enterTransition = { pagePushEnter() },
                exitTransition = { pagePushExit() },
                popEnterTransition = { pagePopEnter() },
                popExitTransition = { pagePopExit() },
            ) {
                com.hsr.railfocus.ui.annual.AnnualSummaryScreen(
                    onBack = { navController.popBackStack() },
                )
            }

            authAndLegalPages({ navController.popBackStack() }, openTerms, openPrivacy)
        }
    } ?: run {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
        )
    }
}

internal class MyPageActions {
    val settings = MutableInteractionSource()
    val avatar = MutableInteractionSource()
    var busy by mutableStateOf(false)
}

internal val LocalMyPageActions = staticCompositionLocalOf<MyPageActions?> { null }

/** 保留抽屉高度和滚动位置。重建时恢复页面，点击坐标只对当前窗口有效。 */
@Composable
internal fun MyPanelPages(
    prepareAccount: MyPageEntry? = null,
    page: @Composable (MyPageEntry, () -> Unit) -> Unit = { entry, back -> MyPageHost(entry, back) },
    panel: @Composable (covered: Boolean, open: (MyPageEntry, Rect) -> Unit) -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf<MyPageEntry?>(null) }
    var anchor by remember { mutableStateOf(Rect.Zero) }
    val actions = remember { MyPageActions() }
    val homeIdle = LocalPanelPreparation.current
    val open: (MyPageEntry, Rect) -> Unit = { entry, bounds ->
        if (destination == null) {
            anchor = bounds
            destination = entry
        }
    }
    val close = { destination = null }
    Box(Modifier.fillMaxSize()) {
        val covered = destination != null
        Box(if (covered) Modifier.clearAndSetSemantics {} else Modifier) {
            CompositionLocalProvider(LocalMyPageActions provides actions) { panel(covered, open) }
        }
        // 首页空闲时排在两个抽屉之后。打开「我的」后优先准备入口，只保留当前登录状态对应的页面。
        val waitForPanels = if (homeIdle == null) 0L else 1_200L
        for (entry in MyPageEntry.entries) {
            if (entry == MyPageEntry.SCENES) continue
            val active = destination == entry
            val settings = entry == MyPageEntry.SETTINGS
            val prepare = prepareAccount != null && (settings || entry == prepareAccount)
            if (!active && !prepare) continue
            key(entry) {
                HomePanelSlot(
                    open = active,
                    prepareWhen = { destination == null && !actions.busy && homeIdle?.invoke() != false },
                    delayMillis = waitForPanels + if (settings) 300L else 800L,
                    trigger = if (settings) actions.settings else actions.avatar,
                ) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
                        MyButtonPage(anchor, onDismiss = close) { back -> page(entry, back) }
                    }
                }
            }
        }
        if (destination == MyPageEntry.SCENES) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
                FocusScenesFromMy(anchor, onDismiss = close) { back -> page(MyPageEntry.SCENES, back) }
            }
        }
    }
}

@Composable
internal fun MyButtonPage(
    origin: Rect,
    onDismiss: () -> Unit,
    content: @Composable (back: () -> Unit) -> Unit,
) {
    val preparation = LocalPanelPreparation.current
    RailPageFromSheet(
        anchor = RailSheetAnchor(origin, 22.dp, MaterialTheme.colorScheme.surfaceContainerHigh),
        onDismiss = onDismiss,
        active = preparation == null,
    ) { back ->
        RailTransitionContent(enabled = preparation != null || !origin.isEmpty, prepareWhen = preparation) {
            content(back)
        }
    }
}

/** 子页面都在同一个窗口内导航。进入协议、场景或登录页时不会弹掉下方的「我的」。 */
@Composable
internal fun MyPageHost(entry: MyPageEntry, onClose: () -> Unit) {
    val start = when (entry) {
        MyPageEntry.SCENES -> {
            com.hsr.railfocus.ui.settings.FocusTypeSettingsScreen(onBack = onClose, viewModel = hiltViewModel())
            return
        }
        MyPageEntry.SETTINGS -> Screen.Settings
        MyPageEntry.ACCOUNT -> Screen.AccountSettings
        MyPageEntry.AUTH -> Screen.Auth
    }
    val navController = rememberNavController()
    val back: () -> Unit = {
        if (navController.previousBackStackEntry == null) onClose() else navController.popBackStack()
    }
    val openTerms = { navController.navigate(Screen.Legal(LegalDocument.TERMS)) { launchSingleTop = true } }
    val openPrivacy = { navController.navigate(Screen.Legal(LegalDocument.PRIVACY)) { launchSingleTop = true } }
    NavHost(
        navController = navController,
        startDestination = start,
        enterTransition = { pagePushEnter() },
        exitTransition = { pagePushExit() },
        popEnterTransition = { pagePopEnter() },
        popExitTransition = { pagePopExit() },
    ) {
        // 设置页
        composable<Screen.Settings> {
            com.hsr.railfocus.ui.settings.SettingsScreen(
                active = LocalPanelPreparation.current == null,
                onBack = back,
                onOpenTerms = openTerms,
                onOpenPrivacy = openPrivacy,
                onNavigateToFocusTypeSettings = { navController.navigate(Screen.FocusTypeSettings) },
                onNavigateToAuth = { navController.navigate(Screen.Auth) },
                onNavigateToAccountSettings = { navController.navigate(Screen.AccountSettings) },
            )
        }

        // 从设置进入时继续用普通页面导航。
        composable<Screen.FocusTypeSettings> {
            com.hsr.railfocus.ui.settings.FocusTypeSettingsScreen(
                onBack = back,
                viewModel = hiltViewModel()
            )
        }

        // 账户设置页
        composable<Screen.AccountSettings> {
            com.hsr.railfocus.ui.account.AccountSettingsScreen(
                active = LocalPanelPreparation.current == null,
                onBack = back,
                onSignedOut = back,
                onOpenTerms = openTerms,
                onOpenPrivacy = openPrivacy,
            )
        }
        authAndLegalPages(back, openTerms, openPrivacy)
    }
}

private fun NavGraphBuilder.authAndLegalPages(
    back: () -> Unit,
    openTerms: () -> Unit,
    openPrivacy: () -> Unit,
) {
    // 登录 / 注册 / 找回密码页
    composable<Screen.Auth>(
        enterTransition = { pagePushEnter() },
        exitTransition = { pagePushExit() },
        popEnterTransition = { pagePopEnter() },
        popExitTransition = { pagePopExit() },
    ) {
        com.hsr.railfocus.ui.account.AuthScreen(
            active = LocalPanelPreparation.current == null,
            onBack = back,
            onAuthSuccess = back,
            onOpenTerms = openTerms,
            onOpenPrivacy = openPrivacy,
        )
    }

    composable<Screen.Legal>(
        enterTransition = { pagePushEnter() },
        popExitTransition = { pagePopExit() },
    ) { entry ->
        val document = entry.toRoute<Screen.Legal>().document
        val weather = if (document == LegalDocument.PRIVACY) {
            hiltViewModel<MapWeatherViewModel>().activeWeather.collectAsStateWithLifecycle().value
        } else null
        LegalDocumentScreen(
            document = document,
            weatherAttributions = weather?.attributions.orEmpty(),
            onBack = back,
        )
    }
}

/**
 * 二级页面之间共用的横向推入动画时长。
 * 与 App 内其它过渡保持同一节奏，用同一条缓动曲线，短促不拖沓。
 */
private const val PAGE_SLIDE_DURATION_MS = 320

/** 底层页面让位时退让的比例：只往旁边挪一点，做出层叠推进的纵深感 */
private const val PAGE_SLIDE_BACK_FRACTION = 4

/** 新页面从右侧滑入 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.pagePushEnter(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
    ) { it } + fadeIn(tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing))

/** 当前页面往左退让并淡出，让新页面盖上来 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.pagePushExit(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
    ) { -it / PAGE_SLIDE_BACK_FRACTION } +
        fadeOut(tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing))

/** 返回时下层页面从左侧滑回原位 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.pagePopEnter(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
    ) { -it / PAGE_SLIDE_BACK_FRACTION } +
        fadeIn(tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing))

/** 返回时当前页面整体向右滑出 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.pagePopExit(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(PAGE_SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
    ) { it }

/** 当前页面是否属于需要横向推入动画的二级页面 */
private fun NavDestination.isSlidePage(): Boolean =
    hasRoute<Screen.TimeSelection>() ||
        hasRoute<Screen.AnnualSummary>() ||
        hasRoute<Screen.Auth>()
