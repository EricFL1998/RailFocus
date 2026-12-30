package com.hsr.railfocus.ui.journal

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.util.JournalAudioRecorder
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.theme.railNumberMotion

private const val MaxPhotos = 3
private const val MaxCharacters = 100
private const val MaxSeconds = 60
internal val Pencil = Color(0xFF685F50)
private val NoteFontSize = 16.sp
private const val LineHeightRatio = 31f / 16f

// 大字体的 sp 缩放并非线性，纸线和录音按正文实际字号取相同的行距。
internal val Density.journalLineHeight
    get() = (NoteFontSize.toPx() * LineHeightRatio).toDp()

internal fun JourneyJournal.photoUris() = imagePaths.filter { it.isNotBlank() }.map {
    if (it.startsWith('/')) Uri.fromFile(File(it)) else Uri.parse(it)
}

@Composable
internal fun JournalEditDialog(
    startStation: String,
    endStation: String,
    seatNumber: String?,
    carriageNumber: String?,
    journal: JourneyJournal?,
    previousJournals: List<JourneyJournal>,
    hasJournalEntries: Boolean,
    isSaving: Boolean,
    tabBounds: Rect,
    progress: Animatable<Float, AnimationVector1D>,
    onDismiss: () -> Unit,
    onSave: (String, List<Uri>, String?, Int) -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val originalVersion = rememberSaveable { journal?.updatedAt ?: 0L }
    // 打开时确定左页，第一次保存成功时不在合盖途中切换材质。
    val showLeftPage = rememberSaveable { hasJournalEntries || journal != null } || previousJournals.isNotEmpty()
    var text by rememberSaveable { mutableStateOf(journal?.content.orEmpty()) }
    val originalImages = remember(journal?.imagePaths) {
        ArrayList(journal?.photoUris().orEmpty())
    }
    var images by rememberSaveable { mutableStateOf(originalImages) }
    var audio by rememberSaveable { mutableStateOf(journal?.audioPath) }
    var duration by rememberSaveable { mutableIntStateOf(journal?.audioDurationSec ?: 0) }
    var closing by remember { mutableStateOf(false) }
    var mediaRequestPending by rememberSaveable { mutableStateOf(false) }
    val recorder = remember { JournalAudioRecorder(context.applicationContext) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    val recording = recordingFile != null
    val editable = !closing && !isSaving
    val scroll = rememberScrollState()
    var revealAttachment by remember { mutableStateOf(false) }
    LaunchedEffect(revealAttachment) {
        if (revealAttachment) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
            revealAttachment = false
        }
    }
    val date = rememberSaveable {
        SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.getDefault()).format(Date(journal?.createdAt ?: System.currentTimeMillis()))
    }

    fun discardTempAudio() {
        audio?.let { path ->
            val file = File(path)
            if (file.parentFile == context.cacheDir && file.name.startsWith("voice_temp_")) file.delete()
        }
    }

    fun close() {
        if (closing) return
        focus.clearFocus()
        if (recorder.isRecording) recorder.cancel()
        recordingFile = null
        closing = true
    }

    // 保存成功后才生成新版本。失败时原有纸页、附件和输入仍留在原处。
    LaunchedEffect(journal?.updatedAt) {
        if (journal != null && journal.updatedAt != originalVersion) close()
    }

    fun recordingError() {
        Toast.makeText(context, R.string.journal_record_failed, Toast.LENGTH_SHORT).show()
    }
    fun startRecording() {
        if (!editable || mediaRequestPending || recorder.isRecording) return
        val file = File(context.cacheDir, "voice_temp_${System.currentTimeMillis()}.m4a")
        if (recorder.start(file)) {
            seconds = 0
            recordingFile = file
        } else recordingError()
    }
    fun stopRecording(): Boolean {
        val file = recordingFile ?: return false
        val length = recorder.stop()
        recordingFile = null
        if (length > 0) {
            discardTempAudio()
            audio = file.absolutePath
            duration = length
            revealAttachment = true
        } else recordingError()
        return length > 0
    }

    fun saveAndClose() {
        // All actual dismissals share the same persistence path. A pending picker/permission
        // result or a failed recording must not lose the current draft or close the book.
        if (!editable || mediaRequestPending) return
        focus.clearFocus()
        if (recordingFile != null && !stopRecording()) return
        val content = text.trim()
        val empty = content.isEmpty() && images.isEmpty() && audio == null
        val unchanged = journal != null && content == journal.content &&
            images == originalImages && audio == journal.audioPath
        // Empty input never creates a journal or silently deletes an existing one.
        if (empty || unchanged) close()
        else onSave(content, images, audio, duration)
    }

    // JournalPages registers its more specific Back handler for historical pages below;
    // a photo preview also has its own dialog Back. Only true book dismissal saves here.
    BackHandler { saveAndClose() }

    LaunchedEffect(recordingFile) {
        if (recordingFile == null) return@LaunchedEffect
        while (seconds < MaxSeconds) {
            delay(1000L)
            seconds++
        }
        stopRecording()
    }
    LifecycleStartEffect(recorder) {
        onStopOrDispose { if (recorder.isRecording) stopRecording() }
    }

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        mediaRequestPending = false
        if (granted) startRecording()
        else Toast.makeText(context, R.string.journal_mic_required, Toast.LENGTH_SHORT).show()
    }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = MaxPhotos),
    ) { picked ->
        mediaRequestPending = false
        if (!closing && picked.isNotEmpty()) {
            images = ArrayList((images + picked).distinct().take(MaxPhotos))
            revealAttachment = true
        }
    }

    NotebookSheet(
        tabBounds = tabBounds,
        progress = progress,
        saved = journal != null,
        previousJournals = previousJournals,
        showLeftPage = showLeftPage,
        closing = closing,
        onOutsideTap = { saveAndClose() },
        onClosed = {
            discardTempAudio()
            onDismiss()
        },
    ) {
        JournalPages(
            previousJournals = previousJournals,
            canTurn = editable && !recording,
        ) { active ->
            JournalWritingArea(scroll) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.journal_card_label), color = JournalInk,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${text.length}/$MaxCharacters",
                        color = Pencil,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.railNumberMotion(text.length),
                    )
                    RailIconButton(onClick = { saveAndClose() }, enabled = editable && !mediaRequestPending) {
                        Icon(Icons.Default.Close, stringResource(R.string.action_close), tint = Pencil)
                    }
                }
                JourneyLetterhead {
                    Text(
                        "$startStation  →  $endStation", color = JournalInk,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val meta = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                        Text(date, modifier = Modifier.alignByBaseline(), color = Pencil, style = meta)
                        if (!seatNumber.isNullOrBlank() && !carriageNumber.isNullOrBlank()) {
                            Text(
                                stringResource(R.string.ticket_seat_format, carriageNumber, seatNumber),
                                modifier = Modifier.alignByBaseline(), color = Pencil, style = meta,
                            )
                        }
                    }
                }
                HorizontalDivider(color = JournalInk.copy(alpha = 0.42f))
                Column(Modifier.padding(top = 6.dp).wholeLines()) {
                    RuledNote(text, editable, scroll.viewportSize, images.isNotEmpty() || audio != null) {
                        if (it.length <= MaxCharacters) text = it
                    }
                    if (images.isNotEmpty()) {
                        PinnedPhotos(images) { uri -> if (editable) images = ArrayList(images - uri) }
                    }
                }
                val path = audio
                if (path != null && !recording) {
                    val lineHeight = LocalDensity.current.journalLineHeight
                    Row(Modifier.fillMaxWidth().height(lineHeight), verticalAlignment = Alignment.CenterVertically) {
                        VoicePlayPill(audioPath = path, durationSec = duration, compact = true, enabled = active)
                        RailIconButton(
                            enabled = editable,
                            onClick = {
                                discardTempAudio()
                                audio = null
                                duration = 0
                            },
                        ) {
                            Icon(Icons.Default.Close, stringResource(R.string.journal_delete_voice), tint = Pencil)
                        }
                    }
                }
            }

            // 合盖后不再接收操作，已印在纸上的图标仍保持原来的墨色。
            val disabledInk = if (closing) JournalInk else Pencil.copy(alpha = 0.45f)
            JournalPerforation()
            val largeText = LocalDensity.current.fontScale > 1.4f
            // 大字体下让出装饰图标，保留完整标签和触摸区域。
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!recording) {
                        RailIconButton(
                            enabled = editable && !mediaRequestPending && images.size < MaxPhotos,
                            onClick = {
                                if (mediaRequestPending) return@RailIconButton
                                focus.clearFocus()
                                mediaRequestPending = true
                                runCatching {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }.onFailure {
                                    mediaRequestPending = false
                                    Toast.makeText(context, R.string.journal_photo_missing, Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = JournalAccent, contentColor = JournalInk,
                                disabledContainerColor = JournalAccent,
                                disabledContentColor = if (images.size < MaxPhotos) disabledInk else Pencil.copy(alpha = 0.45f),
                            ),
                        ) {
                            val label = if (images.isEmpty()) stringResource(R.string.journal_image_label)
                            else stringResource(R.string.journal_image_count, images.size)
                            Icon(Icons.Default.AddPhotoAlternate, label)
                        }
                    }
                    RailTextButton(
                        enabled = editable && !mediaRequestPending,
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (recording) Color(0x1F9F3629) else JournalAccent,
                            disabledContainerColor = JournalAccent,
                            contentColor = if (recording) Color(0xFF9F3629) else JournalInk,
                            disabledContentColor = disabledInk,
                        ),
                        contentPadding = PaddingValues(horizontal = 9.dp),
                        onClick = {
                            focus.clearFocus()
                            when {
                                recording -> stopRecording()
                                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED -> startRecording()
                                else -> {
                                    if (!mediaRequestPending) {
                                        mediaRequestPending = true
                                        runCatching { microphone.launch(Manifest.permission.RECORD_AUDIO) }
                                            .onFailure {
                                                mediaRequestPending = false
                                                Toast.makeText(context, R.string.journal_mic_required, Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                }
                            }
                        },
                    ) {
                        if (!largeText || recording) {
                            Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, null, Modifier.size(22.dp))
                        }
                        Text(
                            if (recording) stringResource(R.string.voice_stop_recording, seconds)
                            else stringResource(R.string.voice_record),
                            modifier = Modifier.railNumberMotion(if (recording) seconds else null),
                        )
                    }
                }
                if (isSaving) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = JournalInk, strokeWidth = 2.dp)
                }
            }
        }
    }
}

// 文字和相片一共占整数行，下一行的语音始终在两条纸线正中。
internal fun Modifier.wholeLines() = layout { measurable, constraints ->
    val body = measurable.measure(constraints)
    val pitch = journalLineHeight.toPx()
    val rows = kotlin.math.ceil((body.height - 0.5f) / pitch).toInt()
    val height = (rows * pitch + 0.5f).toInt().coerceIn(body.height, constraints.maxHeight)
    layout(body.width, height) { body.placeRelative(0, 0) }
}

@Composable
internal fun RuledNote(
    text: String,
    enabled: Boolean,
    viewportHeight: Int,
    hasAttachments: Boolean,
    onChange: ((String) -> Unit)? = null,
) {
    val style = MaterialTheme.typography.bodyLarge.copy(
        fontSize = NoteFontSize, lineHeight = LineHeightRatio.em, color = Color(0xFF353832),
    )
    val rules = Modifier.fillMaxWidth().drawBehind {
        val step = journalLineHeight.toPx()
        var y = step
        // 横线延伸至可滚动纸页的下沿，照片和录音自然叠在线上。
        while (y <= size.height + viewportHeight) {
            drawLine(Color(0x443C766E), Offset(0f, y), Offset(size.width, y), 0.65.dp.toPx())
            y += step
        }
    }
    if (onChange == null) {
        Text(text, modifier = rules, style = style, minLines = if (hasAttachments) 1 else 5)
        return
    }
    BasicTextField(
        value = text,
        onValueChange = onChange,
        enabled = enabled,
        minLines = if (hasAttachments) 3 else 5,
        textStyle = style,
        cursorBrush = SolidColor(JournalInk),
        modifier = rules,
        decorationBox = { field ->
            Box {
                if (text.isEmpty()) {
                    Text(
                        stringResource(R.string.journal_hint), color = Pencil,
                        style = style.copy(lineBreak = LineBreak.Heading),
                    )
                }
                field()
            }
        },
    )
}
