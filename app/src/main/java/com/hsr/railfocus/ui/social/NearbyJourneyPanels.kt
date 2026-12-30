package com.hsr.railfocus.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hsr.railfocus.data.remote.nearby.NearbyRoomMember
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.ui.focus.HsrCoachClass
import com.hsr.railfocus.ui.focus.coachClassForTier
import com.hsr.railfocus.ui.focus.randomCarriageForCoach

/** A small genuine action; discovery does not require reopening this panel. */
@Composable
internal fun NearbyEntry(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(onClick = onClick, modifier = modifier.testTag("nearby-entry"),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Icon(Icons.Default.Group, contentDescription = "同行")
    }
}

@Composable
internal fun NearbyDialogs(state: NearbyJourneyState, vm: NearbyJourneyViewModel,
    showFriends: Boolean, onDismissFriends: () -> Unit,
    onRequestPermission: () -> Unit, onLogin: () -> Unit) {
    var deferredInvitation by remember { mutableStateOf<String?>(null) }
    val confirmation = state.consent
    if (confirmation != null) {
        AlertDialog(onDismissRequest = vm::cancelConsent,
            title = { Text(confirmation.preview.peer.nickname) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val route = confirmation.preview.route
                    if (route != null) Text("${route.path.firstOrNull()?.name.orEmpty()} → ${route.path.lastOrNull()?.name.orEmpty()}")
                    Text("核对码 ${confirmation.code}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(if (confirmation.waiting) "等待对方确认" else "确认后建立同行关系，并加入这趟旅程。")
                }
            },
            confirmButton = { TextButton(onClick = { vm.answerConsent(true) }, enabled = !confirmation.waiting) { Text("确认同行") } },
            dismissButton = { TextButton(onClick = vm::cancelConsent) { Text("取消") } })
    } else if (showFriends) {
        var deleting by remember { mutableStateOf<Long?>(null) }
        Dialog(onDismissRequest = onDismissFriends) {
            Surface(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth().testTag("nearby-friends")) {
                Column(Modifier.padding(20.dp).heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("同行", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismissFriends) { Icon(Icons.Default.Close, "关闭") }
                    }
                    if (state.uid == null) {
                        Text("登录后可与同行人一起乘车。")
                        Button(onClick = { onDismissFriends(); onLogin() }) { Text("登录") }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("附近同行", fontWeight = FontWeight.SemiBold)
                                Text("仅首页与选座前台发现", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = state.enabled, onCheckedChange = { enable ->
                                if (enable) onRequestPermission() else vm.setEnabled(false)
                            })
                        }
                        if (state.advertising) Text("正在等待附近旅客", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                        if (state.friends.isEmpty()) Text("暂无同行人", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        state.friends.forEach { friend ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(friend.nickname, fontWeight = FontWeight.Medium)
                                    if (!friend.nearbyVerified) Text("需近场确认", style = MaterialTheme.typography.labelSmall)
                                }
                                if (state.room?.let { it.isHost && !it.isStarted && it.memberCount < 5 } == true && friend.canInvite) {
                                    TextButton(onClick = { vm.inviteFriend(friend.uid) }) { Text("邀请") }
                                }
                                TextButton(onClick = { deleting = friend.uid }) { Text("删除") }
                            }
                        }
                        state.invitations.forEach { invite ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${invite.nickname} 邀请同行", Modifier.weight(1f))
                                TextButton(onClick = { vm.respond(invite.inviteId, false) }) { Text("拒绝") }
                                TextButton(onClick = { vm.respond(invite.inviteId, true); onDismissFriends() },
                                    enabled = state.room == null) { Text("加入") }
                            }
                        }
                        state.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        if (deleting != null) AlertDialog(onDismissRequest = { deleting = null },
            title = { Text("删除同行人？") }, text = { Text("双方的同行关系和未处理邀请将同时移除，历史旅程不受影响。") },
            confirmButton = { TextButton(onClick = { deleting?.let(vm::removeFriend); deleting = null }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } })
    } else if (state.room == null && state.invitations.any { it.inviteId != deferredInvitation }) {
        val invite = state.invitations.first { it.inviteId != deferredInvitation }
        AlertDialog(onDismissRequest = { deferredInvitation = invite.inviteId },
            title = { Text("${invite.nickname} 邀请同行") },
            text = { Text("加入后由发起人分配座位，专注场景由你自行选择。") },
            confirmButton = { TextButton(onClick = { vm.respond(invite.inviteId, true) }) { Text("加入") } },
            dismissButton = { TextButton(onClick = { vm.respond(invite.inviteId, false) }) { Text("拒绝") } })
    }
}

internal data class GroupBoardingActions(
    val assign: (Long, String, String) -> Unit,
    val selectMode: (FocusType) -> Unit,
    val toggleReady: () -> Unit,
    val start: () -> Unit,
    val kick: (Long) -> Unit,
    val leave: () -> Unit,
)
internal fun NearbyJourneyViewModel.boardingActions() =
    GroupBoardingActions(::assign, ::selectMode, ::toggleReady, ::start, ::kick, ::leave)

/** Authoritative room seats. Same carriage grid and class as normal coach;
 * only the host writes seats. Each member owns their own mode/ready flag. */
@Composable
internal fun GroupBoardingPanel(
    state: NearbyJourneyState,
    focusTypes: List<FocusType>,
    tier: MembershipTier,
    actions: GroupBoardingActions,
    onOpenFriends: () -> Unit,
    onSizeChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val room = state.room ?: return
    val self = state.self
    val route = room.route
    val initialCoach = remember(room.journeyCode) { coachClassForTier(tier) }
    val initialCarriage = remember(room.journeyCode) { randomCarriageForCoach(initialCoach).toString() }
    val carriage = room.members.firstNotNullOfOrNull { it.carriageNumber?.takeIf(String::isNotBlank) } ?: initialCarriage
    val coach = HsrCoachClass.entries.firstOrNull { carriage.toIntOrNull() in it.carriagePool } ?: initialCoach
    var selectedMember by remember(room.journeyCode) { mutableStateOf(state.uid) }
    var confirmLeave by remember { mutableStateOf(false) }
    var kickMember by remember { mutableStateOf<NearbyRoomMember?>(null) }
    val mayEdit = room.isHost && !room.isStarted && !state.busy
    BackHandler { if (!room.isStarted) confirmLeave = true }
    Surface(
        modifier = modifier.fillMaxWidth().onSizeChanged { onSizeChanged(it.height) }.testTag("nearby-group-panel"),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${route?.path?.firstOrNull()?.name.orEmpty()} → ${route?.path?.lastOrNull()?.name.orEmpty()}",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                Text("${room.memberCount}/5", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (room.isHost && !room.isStarted && room.memberCount < 5) NearbyEntry(true, onOpenFriends)
            }
            room.members.forEach { member ->
                val chosen = selectedMember == member.uid
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(if (chosen && mayEdit) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.shapes.large)
                    .then(if (mayEdit) Modifier.clickable(role = Role.Button) { selectedMember = member.uid } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(member.nickname, fontWeight = FontWeight.Medium)
                        Text(if (member.hasSeat) "${member.carriageNumber}车 ${member.seatNumber}" else "待分座",
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Text(if (member.ready) "已准备" else "未准备", style = MaterialTheme.typography.labelMedium,
                        color = if (member.ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mayEdit && !member.isHost) IconButton(onClick = { kickMember = member }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, "移出${member.nickname}")
                    }
                }
            }
            if (room.isHost && !room.isStarted) {
                Text("${carriage}车", style = MaterialTheme.typography.labelLarge)
                for (row in 1..coach.rows) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        for (column in coach.leftColumns + listOf("") + coach.rightColumns) {
                            if (column.isEmpty()) Spacer(Modifier.weight(0.3f))
                            else {
                                val code = "%02d%s".format(row, column)
                                val occupant = room.members.firstOrNull { it.carriageNumber?.toIntOrNull() == carriage.toIntOrNull() &&
                                    it.seatNumber?.dropLast(1)?.toIntOrNull() == row && it.seatNumber?.lastOrNull()?.toString() == column }
                                val editable = mayEdit && selectedMember != null &&
                                    (occupant == null || occupant.uid == selectedMember)
                                Surface(onClick = { selectedMember?.let { actions.assign(it, carriage, code) } },
                                    enabled = editable, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nearby-seat-$code"),
                                    color = if (occupant == null) MaterialTheme.colorScheme.surfaceContainerHighest
                                        else MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                                    Box(Modifier.padding(4.dp), contentAlignment = Alignment.Center) { Text(code, style = MaterialTheme.typography.labelMedium) }
                                }
                            }
                        }
                    }
                }
            }
            if (self?.hasSeat == true && !room.isStarted) {
                // Actual local modes are never sent to the room server.
                focusTypes.chunked(2).forEach { chunk ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEach { type ->
                            FilterChip(selected = state.localMode?.id == type.id,
                                onClick = { actions.selectMode(type) }, enabled = !self.ready,
                                label = { Text(type.displayName) }, modifier = Modifier.weight(1f))
                        }
                        if (chunk.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Button(onClick = actions.toggleReady, enabled = !state.busy && (self.ready || state.localMode != null),
                    modifier = Modifier.fillMaxWidth().testTag("nearby-ready")) {
                    Text(if (self.ready) "取消准备" else "准备")
                }
            }
            if (room.isHost && !room.isStarted) {
                Button(onClick = actions.start, enabled = room.canStartGroup && state.localMode != null && !state.busy,
                    modifier = Modifier.fillMaxWidth().testTag("nearby-start")) { Text("一起出发") }
            }
            if (room.isStarted) Text("即将出发", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium)
            state.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (confirmLeave) AlertDialog(onDismissRequest = { confirmLeave = false },
        title = { Text(if (room.isHost) "结束同行？" else "离开同行？") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; actions.leave() }) { Text("确认") } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("取消") } })
    kickMember?.let { member ->
        AlertDialog(onDismissRequest = { kickMember = null }, title = { Text("移出${member.nickname}？") },
            confirmButton = { TextButton(onClick = { actions.kick(member.uid); kickMember = null }) { Text("移出") } },
            dismissButton = { TextButton(onClick = { kickMember = null }) { Text("取消") } })
    }
}
