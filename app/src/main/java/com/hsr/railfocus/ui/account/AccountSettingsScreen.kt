package com.hsr.railfocus.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.ui.components.RailModalBottomSheet
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.ui.focus.PassengerAvatar
import com.hsr.railfocus.ui.legal.LegalLinks
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railAction
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    active: Boolean = true,
    viewModel: AccountSettingsViewModel = hiltViewModel(),
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (active) LaunchedEffect(viewModel) { viewModel.onPageOpened() }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(uiState.signedOut, lifecycleState) {
        if (uiState.signedOut && lifecycleState == Lifecycle.State.RESUMED) onSignedOut()
    }

    AccountSettingsContent(
        authState = authState,
        uiState = uiState,
        onBack = onBack,
        onOpenTerms = onOpenTerms,
        onOpenPrivacy = onOpenPrivacy,
        onClearFeedback = viewModel::clearFeedback,
        onUpdateAvatarSeed = viewModel::updateAvatarSeed,
        onRedeemCode = viewModel::redeemCode,
        onLogout = viewModel::logout,
        onDeleteAccount = viewModel::deleteAccount,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountSettingsContent(
    authState: AuthState,
    uiState: AccountSettingsUiState,
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onClearFeedback: () -> Unit = {},
    onUpdateAvatarSeed: (Int) -> Unit = {},
    onRedeemCode: (String) -> Unit = {},
    onLogout: () -> Unit = {},
    onDeleteAccount: (String) -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }

    var showRedeemDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message, uiState.error) {
        val text = uiState.error ?: uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        onClearFeedback()
    }

    val user = (authState as? AuthState.LoggedIn)?.user
    var choosingAvatar by rememberSaveable(user?.id) { mutableStateOf(false) }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.account_settings_title),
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (user == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.account_not_logged_in),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val isPro = user.isPro()
        val tierLabel = when {
            isPro && user.proExpiresAt == null -> stringResource(R.string.account_tier_pro_lifetime)
            isPro && user.proExpiresAt != null -> {
                val dateStr = remember(user.proExpiresAt) {
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(user.proExpiresAt))
                }
                "${stringResource(R.string.account_tier_pro)} · 至 $dateStr"
            }
            else -> stringResource(R.string.account_tier_free)
        }

        val identity: @Composable () -> Unit = {
            // 1. 账户身份概览卡
            Card(
                shape = RailSmoothShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val editLabel = stringResource(R.string.account_edit_avatar)
                    val avatarSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier.size(70.dp).railPress(avatarSource, CircleShape, pressedScale = 0.965f)
                            .semantics { contentDescription = editLabel }
                            .clickable(
                                interactionSource = avatarSource,
                                indication = null,
                                role = Role.Button,
                                enabled = !uiState.isBusy,
                            ) { choosingAvatar = true },
                    ) {
                        UserAvatar(user = user, size = 64.dp)
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                                .padding(2.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                .padding(5.dp).size(14.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (user.email.isNotBlank()) {
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RailSmoothShape(10.dp),
                                color = if (isPro) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            ) {
                                Text(
                                    text = tierLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPro) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            if (user.uid > 0L) {
                                Text(
                                    text = stringResource(R.string.account_uid_format, user.uid),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        AccountForm(
            modifier = Modifier.padding(innerPadding),
            padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            header = identity,
        ) {
            // 2. 权益码兑换
            Card(
                shape = RailSmoothShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AccountActionRow(
                    icon = Icons.Default.ConfirmationNumber,
                    title = stringResource(R.string.account_redeem_title),
                    summary = stringResource(R.string.account_redeem_summary),
                    onClick = { showRedeemDialog = true },
                )
            }

            // 3. 退出登录与注销账号
            val logoutSource = remember { MutableInteractionSource() }
            val logoutShape = railPressShape(logoutSource, 22.dp)
            FilledTonalButton(
                onClick = { showLogoutDialog = true },
                interactionSource = logoutSource,
                enabled = !uiState.isBusy,
                shape = logoutShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .railPress(logoutSource, logoutShape, pressedScale = 0.975f),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.account_logout),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            Card(
                shape = RailSmoothShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AccountActionRow(
                    icon = Icons.Default.DeleteForever,
                    title = stringResource(R.string.account_delete),
                    summary = stringResource(R.string.account_delete_summary),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showDeleteDialog = true },
                )
            }

            LegalLinks(onOpenTerms, onOpenPrivacy, Modifier.align(Alignment.CenterHorizontally))
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (choosingAvatar && user != null) {
        AvatarSelectionSheet(
            seed = user.avatarSeed,
            onDismiss = { choosingAvatar = false },
            onSave = { next ->
                choosingAvatar = false
                onUpdateAvatarSeed(next)
            },
        )
    }

    if (showRedeemDialog) {
        var codeDraft by remember { mutableStateOf("") }
        AlertDialog(
            shape = RailSmoothShape(28.dp),
            onDismissRequest = { showRedeemDialog = false },
            title = { Text(stringResource(R.string.account_redeem_title)) },
            text = {
                OutlinedTextField(
                    value = codeDraft,
                    onValueChange = { codeDraft = it.take(32) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.account_redeem_placeholder)) },
                    shape = RailSmoothShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                RailTextButton(
                    onClick = {
                        showRedeemDialog = false
                        onRedeemCode(codeDraft)
                    },
                ) {
                    Text(stringResource(R.string.account_confirm))
                }
            },
            dismissButton = {
                RailTextButton(onClick = { showRedeemDialog = false }) {
                    Text(stringResource(R.string.account_cancel))
                }
            },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            shape = RailSmoothShape(28.dp),
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.account_logout_confirm_title)) },
            text = { Text(stringResource(R.string.account_logout_confirm_msg)) },
            confirmButton = {
                RailTextButton(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                ) {
                    Text(stringResource(R.string.account_logout))
                }
            },
            dismissButton = {
                RailTextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.account_cancel))
                }
            },
        )
    }

    if (showDeleteDialog) {
        var passwordDraft by remember { mutableStateOf("") }
        AlertDialog(
            shape = RailSmoothShape(28.dp),
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.account_delete_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.account_delete_confirm_msg))
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.account_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RailSmoothShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                RailTextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount(passwordDraft)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.account_delete))
                }
            },
            dismissButton = {
                RailTextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.account_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AvatarSelectionSheet(seed: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var draft by rememberSaveable(seed) { mutableStateOf(seed) }
    val original = remember(seed) { SpiritAppearance.fromSeed(seed) }
    val appearance = remember(draft) { SpiritAppearance.fromSeed(draft) }
    RailModalBottomSheet(
        onDismiss = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier.size(88.dp).background(appearance.body.avatarBackdrop, RailSmoothShape(28.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PassengerAvatar(appearance, size = 82.dp, fullBody = true)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.account_avatar_style),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "${appearance.body.displayName} · ${appearance.headwear.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    stringResource(R.string.account_spirit_body_label),
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SpiritBody.entries, key = { it.id }) { body ->
                        SpiritBodyOption(
                            body = body,
                            selected = appearance.body == body,
                            onClick = { draft = appearance.copy(body = body).encodeSeed() },
                        )
                    }
                }
                Text(
                    stringResource(R.string.account_spirit_headwear_label),
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SpiritHeadwear.entries, key = { it.id }) { headwear ->
                        SpiritHeadwearOption(
                            body = appearance.body,
                            headwear = headwear,
                            selected = appearance.headwear == headwear,
                            onClick = { draft = appearance.copy(headwear = headwear).encodeSeed() },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val cancelSource = remember { MutableInteractionSource() }
                val saveSource = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onDismiss,
                    interactionSource = cancelSource,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .railPress(cancelSource, CircleShape, pressedScale = 0.97f),
                ) {
                    Text(stringResource(R.string.account_cancel))
                }
                Button(
                    enabled = appearance != original,
                    onClick = { onSave(appearance.encodeSeed()) },
                    interactionSource = saveSource,
                    modifier = Modifier
                        .weight(1.5f)
                        .height(50.dp)
                        .railPress(saveSource, CircleShape, pressedScale = 0.97f),
                ) {
                    Text(stringResource(R.string.account_save))
                }
            }
        }
    }
}

@Composable
private fun AccountActionRow(
    icon: ImageVector,
    title: String,
    summary: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .railAction(onClick = onClick, radius = 28.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp),
        )
    }
}
