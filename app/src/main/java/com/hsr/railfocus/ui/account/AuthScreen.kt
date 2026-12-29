package com.hsr.railfocus.ui.account

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.RailExpand
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    onBack: () -> Unit,
    onAuthSuccess: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    active: Boolean = true,
    // 创建登录模型会消费一次性提示。仅预排版时使用空表单，不读写登录状态。
    viewModel: AuthViewModel? = if (active) hiltViewModel<AuthViewModel>() else null,
) {
    val uiState = viewModel?.uiState?.collectAsStateWithLifecycle()?.value ?: AuthUiState()

    // 请求期间可能打开了协议，等表单回到前台再退出，避免提前弹出阅读页。
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(uiState.authCompleted, lifecycleState) {
        if (uiState.authCompleted && lifecycleState == Lifecycle.State.RESUMED) {
            onAuthSuccess()
        }
    }

    AuthScreenContent(
        uiState = uiState,
        onBack = onBack,
        onModeChange = { viewModel?.setMode(it) },
        onEmailChange = { viewModel?.onEmailChanged(it) },
        onOtpCodeChange = { viewModel?.onOtpCodeChanged(it) },
        onPasswordChange = { viewModel?.onPasswordChanged(it) },
        onNicknameChange = { viewModel?.onNicknameChanged(it) },
        onConsentChange = { viewModel?.onConsentChanged(it) },
        onOpenTerms = onOpenTerms,
        onOpenPrivacy = onOpenPrivacy,
        onSendOtp = { viewModel?.sendOtp() },
        onSubmit = { viewModel?.submit() },
        onDismissPricingNotice = { viewModel?.dismissPricingNotice() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AuthScreenContent(
    uiState: AuthUiState,
    onBack: () -> Unit,
    onModeChange: (AuthMode) -> Unit,
    onEmailChange: (String) -> Unit,
    onOtpCodeChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onNicknameChange: (String) -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onSendOtp: () -> Unit,
    onSubmit: () -> Unit,
    onDismissPricingNotice: () -> Unit,
) {
    var passwordVisible by remember { mutableStateOf(false) }
    val needsOtp = uiState.mode != AuthMode.LOGIN
    val consent: @Composable () -> Unit = {
        AuthConsent(
            checked = uiState.hasAgreedToTerms,
            needsOtp = needsOtp,
            onCheckedChange = onConsentChange,
            onOpenTerms = onOpenTerms,
            onOpenPrivacy = onOpenPrivacy,
        )
    }

    if (uiState.showPricingNotice && uiState.mode != AuthMode.RESET_PASSWORD) {
        AlertDialog(
            shape = RailSmoothShape(28.dp),
            onDismissRequest = onDismissPricingNotice,
            icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            title = {
                Text(
                    text = stringResource(R.string.account_pricing_notice_title),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.account_pricing_notice_offline),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.account_pricing_notice_online),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            lineBreak = LineBreak.Heading,
                            lineHeight = 22.sp,
                        ),
                    )
                }
            },
            confirmButton = {
                val source = remember { MutableInteractionSource() }
                Button(
                    onClick = onDismissPricingNotice,
                    interactionSource = source,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .railPress(source, CircleShape, pressedScale = 0.97f),
                ) {
                    Text(
                        text = stringResource(R.string.account_pricing_notice_dismiss),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            },
        )
    }

    val titleRes = when (uiState.mode) {
        AuthMode.LOGIN -> R.string.account_auth_login_title
        AuthMode.REGISTER -> R.string.account_auth_register_title
        AuthMode.RESET_PASSWORD -> R.string.account_auth_reset_title
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(titleRes),
                        fontWeight = FontWeight.Black,
                    )
                },
                navigationIcon = {
                    val backSource = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = onBack,
                        interactionSource = backSource,
                        shape = CircleShape,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .railPress(backSource, CircleShape, pressedScale = 0.965f),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.selection_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        val modes: @Composable () -> Unit = {
            // 登录 / 注册 双段切换胶囊（找回密码时收起）
            if (uiState.mode != AuthMode.RESET_PASSWORD) {
                Surface(
                    shape = RailSmoothShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ModeChip(
                            label = stringResource(R.string.account_tab_login),
                            selected = uiState.mode == AuthMode.LOGIN,
                            onClick = { onModeChange(AuthMode.LOGIN) },
                            modifier = Modifier.weight(1f),
                        )
                        ModeChip(
                            label = stringResource(R.string.account_tab_register),
                            selected = uiState.mode == AuthMode.REGISTER,
                            onClick = { onModeChange(AuthMode.REGISTER) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        AccountForm(
            modifier = Modifier.padding(innerPadding).imePadding(),
            padding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            header = modes,
        ) {
            // 表单卡片
            Card(
                shape = RailSmoothShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedTextField(
                        value = uiState.email,
                        onValueChange = onEmailChange,
                        label = { Text(stringResource(R.string.account_email_label)) },
                        placeholder = { Text(stringResource(R.string.account_email_placeholder)) },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        shape = RailSmoothShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 将协议放在首次联网操作之前，获取验证码也需要先同意。
                    if (needsOtp) consent()

                    RailExpand(visible = needsOtp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = uiState.otpCode,
                                onValueChange = onOtpCodeChange,
                                label = { Text(stringResource(R.string.account_otp_label)) },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.account_otp_placeholder),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                ),
                                shape = RailSmoothShape(18.dp),
                                modifier = Modifier.weight(1f),
                            )
                            val otpSource = remember { MutableInteractionSource() }
                            val otpShape = railPressShape(otpSource, 18.dp)
                            FilledTonalButton(
                                onClick = onSendOtp,
                                enabled = uiState.canSendOtp,
                                interactionSource = otpSource,
                                shape = otpShape,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .width(114.dp)
                                    .height(56.dp)
                                    .railPress(otpSource, otpShape, pressedScale = 0.97f),
                            ) {
                                if (uiState.isSendingOtp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(
                                        text = if (uiState.otpCooldownSec > 0) {
                                            stringResource(R.string.account_send_otp_countdown, uiState.otpCooldownSec)
                                        } else {
                                            stringResource(R.string.account_send_otp)
                                        },
                                        modifier = Modifier.railNumberMotion(uiState.otpCooldownSec),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = onPasswordChange,
                        label = {
                            Text(
                                stringResource(
                                    if (uiState.mode == AuthMode.RESET_PASSWORD) {
                                        R.string.account_new_password_label
                                    } else {
                                        R.string.account_password_label
                                    },
                                ),
                            )
                        },
                        placeholder = { Text(stringResource(R.string.account_password_hint)) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            val source = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                interactionSource = source,
                                modifier = Modifier.railPress(source, CircleShape, pressedScale = 0.95f),
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (uiState.mode == AuthMode.REGISTER) ImeAction.Next else ImeAction.Done,
                        ),
                        shape = RailSmoothShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    RailExpand(visible = uiState.mode == AuthMode.REGISTER) {
                        OutlinedTextField(
                            value = uiState.nickname,
                            onValueChange = onNicknameChange,
                            label = { Text(stringResource(R.string.account_nickname_label)) },
                            placeholder = { Text(stringResource(R.string.account_nickname_placeholder)) },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            shape = RailSmoothShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    uiState.infoMessage?.let { info ->
                        Surface(
                            shape = RailSmoothShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = info,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }

                    uiState.errorMessage?.let { err ->
                        Surface(
                            shape = RailSmoothShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }

                    if (!needsOtp) consent()

                    val actionLabel = when (uiState.mode) {
                        AuthMode.LOGIN -> stringResource(R.string.account_action_login)
                        AuthMode.REGISTER -> stringResource(R.string.account_action_register)
                        AuthMode.RESET_PASSWORD -> stringResource(R.string.account_action_reset)
                    }

                    val submitSource = remember { MutableInteractionSource() }
                    val submitShape = railPressShape(submitSource, 20.dp)
                    Button(
                        onClick = onSubmit,
                        enabled = uiState.canSubmit,
                        interactionSource = submitSource,
                        shape = submitShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .railPress(submitSource, submitShape, pressedScale = 0.975f),
                    ) {
                        if (uiState.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // 找回密码 / 返回登录入口
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                when (uiState.mode) {
                    AuthMode.LOGIN -> RailTextButton(onClick = { onModeChange(AuthMode.RESET_PASSWORD) }) {
                        Text(stringResource(R.string.account_forgot_password))
                    }
                    AuthMode.RESET_PASSWORD -> RailTextButton(onClick = { onModeChange(AuthMode.LOGIN) }) {
                        Text(stringResource(R.string.account_back_to_login))
                    }
                    AuthMode.REGISTER -> Unit
                }
            }
        }
    }
}

@Composable
private fun AuthConsent(
    checked: Boolean,
    needsOtp: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val links = TextLinkStyles(
        style = SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline,
        ),
    )
    val prefix = stringResource(R.string.account_consent_prefix)
    val terms = stringResource(R.string.legal_terms)
    val and = stringResource(R.string.account_consent_and)
    val privacy = stringResource(R.string.settings_privacy)
    val label = buildAnnotatedString {
        append(prefix)
        withLink(LinkAnnotation.Clickable("terms", links) { onOpenTerms() }) { append(terms) }
        append(and)
        withLink(LinkAnnotation.Clickable("privacy", links) { onOpenPrivacy() }) { append(privacy) }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val source = remember { MutableInteractionSource() }
        Checkbox(
            interactionSource = source,
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .railPress(source, CircleShape, pressedScale = 0.95f)
                .semantics { contentDescription = label.text },
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(
                    if (needsOtp && !checked) R.string.account_consent_otp_hint
                    else R.string.account_consent_offline_hint,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val shape = railPressShape(source, if (selected) 18.dp else 14.dp)
    Surface(
        selected = selected,
        onClick = onClick,
        interactionSource = source,
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier.height(44.dp).railPress(source, shape, pressedScale = 0.965f),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}
