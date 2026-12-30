package com.hsr.railfocus.ui.onboarding

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.PermissionPriority
import com.hsr.railfocus.domain.model.PermissionState
import com.hsr.railfocus.domain.model.PermissionStatus
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.focus.PassengerAvatar
import com.hsr.railfocus.ui.legal.LegalLinks
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class OnboardingHeroKind {
    WELCOME,
    LOCATION,
    JOURNEY,
    FOCUS_GUARD,
    JOURNAL,
    COMPANIONS,
}

private enum class OnboardingTone {
    PRIMARY,
    SECONDARY,
    TERTIARY,
}

private data class OnboardingStep(
    // 使用稳定标识，调整顺序无需改动。纯插画改版若需重新展示，可更新该页标识。
    val id: String,
    val heroKind: OnboardingHeroKind,
    val tone: OnboardingTone,
    val icon: ImageVector? = null,
    @param:StringRes val tagRes: Int,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descRes: Int,
    @param:StringRes val guestHintRes: Int? = null,
    val permissions: List<PermissionType> = emptyList(),
)

internal const val COMPANIONS_PAGE_ID = "companions"

/**
 * 渐进式故事引导步骤：每介绍一项核心特色功能，随即就地询问与该功能强关联的权限，
 * 避免在末页一股脑堆砌全部权限请求。
 */
private val ONBOARDING_STEPS = listOf(
    OnboardingStep(
        id = "welcome",
        heroKind = OnboardingHeroKind.WELCOME,
        tone = OnboardingTone.PRIMARY,
        icon = Icons.Default.Train,
        tagRes = R.string.onboarding_welcome_tag,
        titleRes = R.string.onboarding_welcome_title,
        descRes = R.string.onboarding_welcome_slogan,
        permissions = emptyList(),
    ),
    OnboardingStep(
        id = "location",
        heroKind = OnboardingHeroKind.LOCATION,
        tone = OnboardingTone.SECONDARY,
        icon = Icons.Default.Route,
        tagRes = R.string.onboarding_feature_location_subtitle,
        titleRes = R.string.onboarding_feature_location_title,
        descRes = R.string.onboarding_feature_location_desc,
        permissions = listOf(PermissionType.LOCATION),
    ),
    OnboardingStep(
        id = "journey",
        heroKind = OnboardingHeroKind.JOURNEY,
        tone = OnboardingTone.PRIMARY,
        icon = Icons.Default.Timer,
        tagRes = R.string.onboarding_feature_journey_subtitle,
        titleRes = R.string.onboarding_feature_journey_title,
        descRes = R.string.onboarding_feature_journey_desc,
        permissions = listOf(
            PermissionType.NOTIFICATIONS,
            PermissionType.SYSTEM_ALERT_WINDOW,
        ),
    ),
    OnboardingStep(
        id = "focus_guard",
        heroKind = OnboardingHeroKind.FOCUS_GUARD,
        tone = OnboardingTone.TERTIARY,
        icon = Icons.Default.DoNotDisturbOn,
        tagRes = R.string.onboarding_feature_focus_subtitle,
        titleRes = R.string.onboarding_feature_focus_title,
        descRes = R.string.onboarding_feature_focus_desc,
        permissions = listOf(
            PermissionType.DO_NOT_DISTURB,
            PermissionType.USAGE_STATS,
        ),
    ),
    OnboardingStep(
        id = "journal",
        heroKind = OnboardingHeroKind.JOURNAL,
        tone = OnboardingTone.SECONDARY,
        icon = Icons.Default.AutoAwesome,
        tagRes = R.string.onboarding_feature_journal_subtitle,
        titleRes = R.string.onboarding_feature_journal_title,
        descRes = R.string.onboarding_feature_journal_desc,
        permissions = listOf(PermissionType.RECORD_AUDIO),
    ),
    OnboardingStep(
        id = COMPANIONS_PAGE_ID,
        heroKind = OnboardingHeroKind.COMPANIONS,
        tone = OnboardingTone.PRIMARY,
        tagRes = R.string.onboarding_companions_tag,
        titleRes = R.string.onboarding_companions_title,
        descRes = R.string.onboarding_companions_desc,
        guestHintRes = R.string.onboarding_companions_hint,
    ),
)

/** 与页码、构建产生的资源编号和登录状态无关。改文案时只更新对应页的标记。 */
internal fun welcomePageFlags(context: Context): Map<String, String> = ONBOARDING_STEPS.associate { step ->
    val copy = listOfNotNull(step.tagRes, step.titleRes, step.descRes, step.guestHintRes)
        .joinToString("|") { context.getString(it).filterNot(Char::isWhitespace) }
    step.id to "${step.id}.${copy.hashCode().toUInt().toString(16)}"
}

@Composable
fun OnboardingScreen(
    startAtPermissions: Boolean,
    onLogin: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onComplete: () -> Unit,
    onPageShown: (String) -> Unit,
    pageIds: List<String> = emptyList(),
    initialPageId: String? = null,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingLogin by rememberSaveable { mutableStateOf(false) }
    val reviewingPages = pageIds.isNotEmpty()

    // 仅从登录页成功返回时自动结束引导，取消登录或从系统设置返回则保留当前页。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!reviewingPages) {
            viewModel.checkPermissions(returningFromLogin = pendingLogin)
        } else if (pendingLogin && viewModel.authState.value is AuthState.LoggedIn) {
            onComplete()
        }
        pendingLogin = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.checkPermissions()
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.checkPermissions()
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.checkPermissions()
    }

    val requestPermission: (PermissionType) -> Unit = remember(context) {
        { type ->
            when (type) {
                PermissionType.RECORD_AUDIO -> {
                    permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                }
                PermissionType.LOCATION -> {
                    locationLauncher.launch(
                        arrayOf(
                            android.Manifest.permission.ACCESS_FINE_LOCATION,
                            android.Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                }
                PermissionType.NOTIFICATIONS -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.checkPermissions()
                    }
                }
                PermissionType.SYSTEM_ALERT_WINDOW -> {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        "package:${context.packageName}".toUri(),
                    )
                    settingsLauncher.launch(intent)
                }
                PermissionType.DO_NOT_DISTURB -> {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    settingsLauncher.launch(intent)
                }
                PermissionType.USAGE_STATS -> {
                    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    settingsLauncher.launch(intent)
                }
            }
        }
    }

    when (val state = uiState) {
        is OnboardingUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        is OnboardingUiState.PermissionsRequired -> {
            if (startAtPermissions) {
                // 老用户因必需权限被系统关闭而回来：只精简展示缺失的核心必需权限，不重复打扰
                RestoreRequiredPermissionsView(
                    overview = state.overview,
                    onOpenTerms = onOpenTerms,
                    onOpenPrivacy = onOpenPrivacy,
                    onRequestPermission = requestPermission,
                    onContinue = { viewModel.completeOnboarding() },
                )
            } else {
                OnboardingPagerFlow(
                    overview = if (reviewingPages) PermissionsOverview.from(emptyList()) else state.overview,
                    isLoggedIn = authState is AuthState.LoggedIn,
                    onOpenTerms = onOpenTerms,
                    onOpenPrivacy = onOpenPrivacy,
                    onLogin = {
                        pendingLogin = true
                        onLogin()
                    },
                    onRequestPermission = requestPermission,
                    onComplete = if (reviewingPages) onComplete else viewModel::completeOnboarding,
                    pageIds = pageIds,
                    initialPageId = initialPageId,
                    onPageShown = onPageShown,
                )
            }
        }

        is OnboardingUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Error: ${state.message}",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        is OnboardingUiState.Completed -> {
            LaunchedEffect(Unit) {
                onComplete()
            }
        }
    }
}

/**
 * Material 3 Expressive 故事式引导主流程
 */
@Composable
internal fun OnboardingPagerFlow(
    overview: PermissionsOverview,
    isLoggedIn: Boolean,
    onLogin: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onRequestPermission: (PermissionType) -> Unit,
    onComplete: () -> Unit,
    onPageShown: (String) -> Unit,
    pageIds: List<String> = emptyList(),
    initialPageId: String? = null,
) {
    val steps = remember(pageIds) {
        if (pageIds.isEmpty()) ONBOARDING_STEPS else ONBOARDING_STEPS.filter { it.id in pageIds }
    }
    if (steps.isEmpty()) {
        // 恢复旧版本保存的导航栈时，原先的页面可能已下线。
        LaunchedEffect(Unit) { onComplete() }
        return
    }
    val pageCount = steps.size
    val pagerState = rememberPagerState(
        initialPage = steps.indexOfFirst { it.id == initialPageId }.coerceAtLeast(0),
        pageCount = { pageCount },
    )
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (lifecycleState == Lifecycle.State.RESUMED && !pagerState.isScrollInProgress) {
        val visiblePage = steps.getOrNull(pagerState.settledPage)
        LaunchedEffect(visiblePage) { visiblePage?.let { onPageShown(it.id) } }
    }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val permissionMap = remember(overview.permissions) {
        overview.permissions.associateBy { it.type }
    }

    val currentStep = steps[pagerState.currentPage.coerceIn(steps.indices)]
    val targetGlowColor = when (currentStep.tone) {
        OnboardingTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
        OnboardingTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
        OnboardingTone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val ambientGlow by animateColorAsState(
        targetValue = targetGlowColor,
        animationSpec = tween(550),
        label = "onboarding_ambient_glow",
    )

    val missingRequiredOnCurrentPage = currentStep.permissions
        .mapNotNull { permissionMap[it] }
        .filter { it.type.priority == PermissionPriority.REQUIRED && it.status != PermissionStatus.GRANTED }

    val missingRequiredOverall = overview.permissions
        .filter { it.type.priority == PermissionPriority.REQUIRED && it.status != PermissionStatus.GRANTED }

    val isFirstPage = pagerState.currentPage == 0
    val isLastPage = pagerState.currentPage == pageCount - 1

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // 顶部极柔和氛围色调光晕（随步骤平滑变色，营造 M3E 情绪律动）
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to ambientGlow.copy(alpha = 0.42f),
                    0.55f to ambientGlow.copy(alpha = 0.14f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.5f, size.height * 0.16f),
                    radius = size.width * 0.88f,
                ),
                radius = size.width * 0.88f,
                center = Offset(size.width * 0.5f, size.height * 0.16f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // 首次请求权限前即可查阅，也可在后续各页返回查看。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(
                    visible = !isFirstPage,
                    enter = fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = fadeOut() + scaleOut(targetScale = 0.85f),
                ) {
                    val backSource = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                            }
                        },
                        interactionSource = backSource,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(42.dp)
                            .pressScale(backSource),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.onboarding_prev_page),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                LegalLinks(onOpenTerms, onOpenPrivacy)
            }

            // 慢拖约四分之一屏即可翻页，仍由 Pager 区分横滑和页内上下滚动。
            HorizontalPager(
                state = pagerState,
                key = { steps[it].id },
                modifier = Modifier.fillMaxWidth().weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.25f,
                ),
            ) { pageIndex ->
                val step = steps[pageIndex]
                val pageOffset = abs(pagerState.getOffsetDistanceInPages(pageIndex)).coerceIn(0f, 1f)
                val stepPermissionStates = if (step.heroKind == OnboardingHeroKind.COMPANIONS) {
                    missingRequiredOverall
                } else {
                    step.permissions.mapNotNull { permissionMap[it] }
                }

                OnboardingStepPage(
                    step = step,
                    pageOffset = pageOffset,
                    permissionStates = stepPermissionStates,
                    isLoggedIn = isLoggedIn,
                    onRequestPermission = { type ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRequestPermission(type)
                    },
                )
            }

            // 3. 底部导航栏：弹性胶囊进度点 + 智能主按钮（绝不出现灰色死按钮）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isLastPage && currentStep.id == COMPANIONS_PAGE_ID && !isLoggedIn && missingRequiredOverall.isEmpty()) {
                    val skipSource = remember { MutableInteractionSource() }
                    val loginSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        interactionSource = skipSource,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onComplete()
                        },
                        modifier = Modifier.weight(1f).height(54.dp).pressScale(skipSource),
                    ) {
                        Text(stringResource(R.string.onboarding_skip), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onLogin()
                        },
                        interactionSource = loginSource,
                        modifier = Modifier.weight(1.5f).height(54.dp).pressScale(loginSource),
                    ) {
                        Text(
                            text = stringResource(R.string.account_action_login),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
                    }
                    return@Row
                }

                if (pageCount > 1) {
                    ExpressivePageIndicator(
                        pageCount = pageCount,
                        currentPage = pagerState.currentPage,
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }

                val ctaSource = remember { MutableInteractionSource() }
                val primaryPermissionToRequest: PermissionType? = when {
                    missingRequiredOnCurrentPage.isNotEmpty() -> missingRequiredOnCurrentPage.first().type
                    isLastPage && missingRequiredOverall.isNotEmpty() -> missingRequiredOverall.first().type
                    else -> null
                }

                val ctaLabel = when {
                    currentStep.heroKind == OnboardingHeroKind.WELCOME && !isLastPage -> stringResource(R.string.onboarding_welcome_cta)
                    primaryPermissionToRequest != null -> {
                        if (isLastPage) {
                            stringResource(R.string.onboarding_grant_required)
                        } else {
                            "开启${stringResource(primaryPermissionToRequest.titleRes)}"
                        }
                    }
                    isLastPage -> stringResource(R.string.onboarding_start)
                    else -> stringResource(R.string.onboarding_continue)
                }

                val showArrow = !isLastPage && primaryPermissionToRequest == null

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            primaryPermissionToRequest != null -> {
                                onRequestPermission(primaryPermissionToRequest)
                            }
                            isLastPage -> onComplete()
                            else -> {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pageCount - 1))
                                }
                            }
                        }
                    },
                    interactionSource = ctaSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .height(54.dp)
                        .pressScale(ctaSource),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 0.dp),
                ) {
                    AnimatedContent(
                        targetState = ctaLabel to showArrow,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                        label = "onboarding_cta_text",
                    ) { (label, withArrow) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                            if (withArrow) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个功能引导页：上方 M3E 几何主视觉 + 居中表达力排版 + 紧跟对应的情境权限卡片
 */
@Composable
private fun OnboardingStepPage(
    step: OnboardingStep,
    pageOffset: Float,
    permissionStates: List<PermissionState>,
    isLoggedIn: Boolean,
    onRequestPermission: (PermissionType) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val parallaxScale = if (reduceMotion) 1f else (1f - pageOffset * 0.10f).coerceIn(0.90f, 1f)
    val parallaxAlpha = if (reduceMotion) 1f else (1f - pageOffset * 0.45f).coerceIn(0.55f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // 1. 专属 M3E 表达力主视觉徽章（随滑动轻微弹性缩放）
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = parallaxScale
                scaleY = parallaxScale
                alpha = parallaxAlpha
            },
        ) {
            OnboardingHeroArt(
                kind = step.heroKind,
                tone = step.tone,
                icon = step.icon,
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        // 2. 主题标签胶囊
        val tagBg = when (step.tone) {
            OnboardingTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
            OnboardingTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
            OnboardingTone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer
        }
        val tagFg = when (step.tone) {
            OnboardingTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
            OnboardingTone.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
            OnboardingTone.TERTIARY -> MaterialTheme.colorScheme.onTertiaryContainer
        }

        Surface(
            shape = CircleShape,
            color = tagBg,
            contentColor = tagFg,
        ) {
            Text(
                text = stringResource(step.tagRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3. M3E 强对比标题与精简说明
        Text(
            text = stringResource(step.titleRes),
            style = if (step.heroKind == OnboardingHeroKind.WELCOME) {
                MaterialTheme.typography.displaySmall
            } else {
                MaterialTheme.typography.headlineMedium
            },
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.6).sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(step.descRes),
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        // 4. 紧跟本页特色功能的对应权限卡片（精准情境化，绝不一股脑堆砌）
        if (permissionStates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(26.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                permissionStates.forEach { state ->
                    ContextualPermissionCard(
                        permissionState = state,
                        onRequestPermission = { onRequestPermission(state.type) },
                    )
                }
            }
        }

        if (step.guestHintRes != null && !isLoggedIn && permissionStates.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(step.guestHintRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/**
 * 老用户必需权限被关闭后的精简恢复视图（不重播 6 页欢迎流程，直击核心）
 */
@Composable
private fun RestoreRequiredPermissionsView(
    overview: PermissionsOverview,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onRequestPermission: (PermissionType) -> Unit,
    onContinue: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val requiredStates = remember(overview.permissions) {
        overview.permissions.filter { it.type.priority == PermissionPriority.REQUIRED }
    }
    val firstMissing = requiredStates.firstOrNull { it.status != PermissionStatus.GRANTED }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LegalLinks(onOpenTerms, onOpenPrivacy, Modifier.align(Alignment.End))
            Spacer(modifier = Modifier.weight(0.7f))

            OnboardingHeroArt(
                kind = OnboardingHeroKind.JOURNEY,
                tone = OnboardingTone.PRIMARY,
                icon = Icons.Default.VerifiedUser,
            )

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = stringResource(R.string.onboarding_restore_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.onboarding_restore_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(28.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                requiredStates.forEach { state ->
                    ContextualPermissionCard(
                        permissionState = state,
                        onRequestPermission = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRequestPermission(state.type)
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            val ctaSource = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (firstMissing != null) {
                        onRequestPermission(firstMissing.type)
                    } else {
                        onContinue()
                    }
                },
                interactionSource = ctaSource,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
                    .height(54.dp)
                    .pressScale(ctaSource),
            ) {
                Text(
                    text = if (firstMissing != null) {
                        "开启${stringResource(firstMissing.type.titleRes)}"
                    } else {
                        stringResource(R.string.onboarding_continue)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

/**
 * 情境权限卡片：克制柔和、无刺眼红框、授权瞬间平滑过渡为主色已开启态。
 */
@Composable
private fun ContextualPermissionCard(
    permissionState: PermissionState,
    onRequestPermission: () -> Unit,
) {
    val icon = when (permissionState.type) {
        PermissionType.RECORD_AUDIO -> Icons.Default.RecordVoiceOver
        PermissionType.LOCATION -> Icons.Default.LocationOn
        PermissionType.NOTIFICATIONS -> Icons.Default.Notifications
        PermissionType.SYSTEM_ALERT_WINDOW -> Icons.Default.PictureInPicture
        PermissionType.DO_NOT_DISTURB -> Icons.Default.DoNotDisturb
        PermissionType.USAGE_STATS -> Icons.Default.BarChart
    }

    val isGranted = permissionState.status == PermissionStatus.GRANTED
    val isRequired = permissionState.type.priority == PermissionPriority.REQUIRED

    val containerColor by animateColorAsState(
        targetValue = if (isGranted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
        label = "perm_card_bg",
    )

    val iconBgColor by animateColorAsState(
        targetValue = if (isGranted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
        label = "perm_icon_bg",
    )

    val iconTint by animateColorAsState(
        targetValue = if (isGranted) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
        label = "perm_icon_tint",
    )

    val cardSource = remember { MutableInteractionSource() }

    Surface(
        onClick = { if (!isGranted) onRequestPermission() },
        interactionSource = cardSource,
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(cardSource, pressedScale = if (isGranted) 1f else 0.98f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(15.dp),
                color = iconBgColor,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(permissionState.type.titleRes),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isGranted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (!isGranted) {
                        Surface(
                            shape = CircleShape,
                            color = if (isRequired) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Text(
                                text = stringResource(
                                    if (isRequired) R.string.perm_state_required else R.string.onboarding_perm_optional_tag
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isRequired) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(permissionState.type.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isGranted) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            AnimatedContent(
                targetState = isGranted,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.8f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 0.85f))
                },
                label = "perm_action_state",
            ) { granted ->
                if (granted) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = stringResource(R.string.perm_state_granted),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.perm_state_granted),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = onRequestPermission,
                        shape = CircleShape,
                        color = if (isRequired) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isRequired) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_perm_enable),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 每页专属的 Material 3 Expressive 几何主视觉徽章（纯矢量绘制，清爽优雅）
 */
@Composable
private fun OnboardingHeroArt(
    kind: OnboardingHeroKind,
    tone: OnboardingTone,
    icon: ImageVector?,
) {
    val container = when (tone) {
        OnboardingTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
        OnboardingTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
        OnboardingTone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val accent = when (tone) {
        OnboardingTone.PRIMARY -> MaterialTheme.colorScheme.primary
        OnboardingTone.SECONDARY -> MaterialTheme.colorScheme.secondary
        OnboardingTone.TERTIARY -> MaterialTheme.colorScheme.tertiary
    }
    val onContainer = when (tone) {
        OnboardingTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
        OnboardingTone.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
        OnboardingTone.TERTIARY -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Box(
        modifier = Modifier.size(
            width = if (kind == OnboardingHeroKind.COMPANIONS) 208.dp else 152.dp,
            height = 152.dp,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f

            when (kind) {
                OnboardingHeroKind.WELCOME -> {
                    // 双层柔和轨道环 + 弧形铁道轨迹
                    drawCircle(color = container.copy(alpha = 0.42f), radius = r)
                    drawCircle(
                        color = accent.copy(alpha = 0.16f),
                        radius = r * 0.86f,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    val trackPath = Path().apply {
                        moveTo(cx - r * 0.72f, cy + r * 0.56f)
                        quadraticTo(cx, cy + r * 0.28f, cx + r * 0.72f, cy + r * 0.56f)
                    }
                    drawPath(
                        path = trackPath,
                        color = accent.copy(alpha = 0.36f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                OnboardingHeroKind.LOCATION -> {
                    // 站际曲线弧 + 起点/终点双圆点
                    drawCircle(color = container.copy(alpha = 0.45f), radius = r * 0.96f)
                    val curve = Path().apply {
                        moveTo(cx - r * 0.62f, cy + r * 0.40f)
                        quadraticTo(cx - r * 0.05f, cy - r * 0.68f, cx + r * 0.62f, cy - r * 0.24f)
                    }
                    drawPath(
                        path = curve,
                        color = accent.copy(alpha = 0.30f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawCircle(color = accent.copy(alpha = 0.65f), radius = 5.dp.toPx(), center = Offset(cx - r * 0.62f, cy + r * 0.40f))
                    drawCircle(color = accent, radius = 6.dp.toPx(), center = Offset(cx + r * 0.62f, cy - r * 0.24f))
                }

                OnboardingHeroKind.JOURNEY -> {
                    // 圆角旋转叠层 + 速度胶囊装饰
                    rotate(degrees = 14f) {
                        drawRoundRect(
                            color = container.copy(alpha = 0.50f),
                            topLeft = Offset(cx - r * 0.82f, cy - r * 0.82f),
                            size = Size(r * 1.64f, r * 1.64f),
                            cornerRadius = CornerRadius(40.dp.toPx()),
                        )
                    }
                    drawCircle(
                        color = accent.copy(alpha = 0.22f),
                        radius = r * 0.94f,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }

                OnboardingHeroKind.FOCUS_GUARD -> {
                    // 静谧菱形软盾底纹
                    rotate(degrees = 45f) {
                        drawRoundRect(
                            color = container.copy(alpha = 0.52f),
                            topLeft = Offset(cx - r * 0.74f, cy - r * 0.74f),
                            size = Size(r * 1.48f, r * 1.48f),
                            cornerRadius = CornerRadius(32.dp.toPx()),
                        )
                    }
                    drawCircle(color = container.copy(alpha = 0.28f), radius = r * 0.96f)
                }

                OnboardingHeroKind.JOURNAL -> {
                    // 倾斜手账相片卡底 + 声波点缀
                    rotate(degrees = -10f) {
                        drawRoundRect(
                            color = container.copy(alpha = 0.52f),
                            topLeft = Offset(cx - r * 0.84f, cy - r * 0.74f),
                            size = Size(r * 1.68f, r * 1.48f),
                            cornerRadius = CornerRadius(34.dp.toPx()),
                        )
                    }
                    // 右下角柔和声波柱
                    val barHeights = listOf(10f, 18f, 13f)
                    barHeights.forEachIndexed { idx, hDp ->
                        val bx = cx + r * 0.42f + idx * 7.dp.toPx()
                        val bh = hDp.dp.toPx()
                        drawLine(
                            color = accent.copy(alpha = 0.45f),
                            start = Offset(bx, cy + r * 0.58f - bh / 2f),
                            end = Offset(bx, cy + r * 0.58f + bh / 2f),
                            strokeWidth = 3.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                OnboardingHeroKind.COMPANIONS -> {
                    drawCircle(color = container.copy(alpha = 0.6f), radius = r)
                    drawLine(
                        color = accent.copy(alpha = 0.28f),
                        start = Offset(8.dp.toPx(), cy + 42.dp.toPx()),
                        end = Offset(size.width - 8.dp.toPx(), cy + 42.dp.toPx()),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (icon == null) {
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 33.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (seed in listOf(4, 3, 1)) {
                    PassengerAvatar(
                        appearance = remember(seed) { SpiritAppearance.fromSeed(seed) },
                        size = if (seed == 3) 96.dp else 76.dp,
                        fullBody = true,
                    )
                }
            }
            return@Box
        }

        // 中心质感方圆核心徽章
        Surface(
            modifier = Modifier.size(92.dp),
            shape = RoundedCornerShape(30.dp),
            color = container,
            contentColor = onContainer,
            tonalElevation = 2.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpressivePageIndicator(
    pageCount: Int,
    currentPage: Int,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val isSelected = index == currentPage
            val animatedWidth by animateDpAsState(
                targetValue = if (isSelected) 26.dp else 8.dp,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "indicator_width",
            )
            val animatedColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                },
                animationSpec = tween(260),
                label = "indicator_color",
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(animatedWidth)
                    .clip(CircleShape)
                    .background(animatedColor),
            )
        }
    }
}
