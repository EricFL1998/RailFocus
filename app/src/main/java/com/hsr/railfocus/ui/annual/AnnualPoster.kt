package com.hsr.railfocus.ui.annual

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun AnnualPoster(summary: AnnualSummary, messages: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var palette by rememberSaveable { mutableStateOf(TicketPalette.Day) }
    var exporting by remember { mutableStateOf(false) }
    var ready by remember(palette, summary) { mutableStateOf(false) }

    fun export(action: AnnualExport) {
        if (exporting || (!ready && action != AnnualExport.ShareText)) return
        exporting = true
        scope.launch {
            val ok = try {
                exportAnnual(context, action, summary) { layer.toImageBitmap() }
            } finally {
                exporting = false
            }
            val message = when {
                !ok && action == AnnualExport.SaveImage -> "保存失败，请检查可用空间后重试"
                !ok -> "分享失败，请重试"
                action == AnnualExport.SaveImage -> "纪念票已保存到相册"
                else -> return@launch
            }
            messages.currentSnackbarData?.dismiss()
            messages.showSnackbar(message)
        }
    }

    Row(
        Modifier.widthIn(max = 260.dp).fillMaxWidth().selectableGroup().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TicketPalette.entries.forEach { item ->
            val source = remember { MutableInteractionSource() }
            val selected = palette == item
            val colors = MaterialTheme.colorScheme
            Row(
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).pressScale(source).clip(CircleShape)
                    .background(if (selected) colors.primary else Color.Transparent)
                    .selectable(
                        selected = selected, enabled = !exporting, role = Role.RadioButton,
                        interactionSource = source,
                        onClick = { palette = item },
                    )
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            ) {
                if (LocalDensity.current.fontScale <= 1.4f) {
                    if (selected) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
                    else Box(Modifier.size(16.dp).background(item.ridge, CircleShape))
                }
                Text(item.title, color = if (selected) colors.onPrimary else colors.onSurface, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    TicketPreview(summary, palette, layer, onRecorded = { ready = true })
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        val shareSource = remember { MutableInteractionSource() }
        Button(
            onClick = { export(AnnualExport.ShareImage) },
            interactionSource = shareSource,
            modifier = Modifier.pressScale(shareSource),
            enabled = ready && !exporting, contentPadding = padding,
        ) {
            Icon(Icons.Default.Share, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("分享图片")
        }
        val saveSource = remember { MutableInteractionSource() }
        FilledTonalButton(
            onClick = { export(AnnualExport.SaveImage) },
            interactionSource = saveSource,
            modifier = Modifier.pressScale(saveSource),
            enabled = ready && !exporting, contentPadding = padding,
        ) {
            Icon(Icons.Default.Download, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("保存图片")
        }
        RailTextButton(
            onClick = { export(AnnualExport.ShareText) },
            enabled = !exporting, contentPadding = padding,
        ) {
            Text("分享文字")
        }
    }
    Caption("分享时隐藏站名、座位号、场景和手账。")
}

private const val TICKET_WIDTH = 1080

/** 按 360 dp 的版面排一次，完整记录后仅缩放预览。图片清晰度不受屏幕、滚动和系统字号影响。 */
@Composable
internal fun TicketPreview(
    summary: AnnualSummary,
    palette: TicketPalette,
    layer: GraphicsLayer,
    onRecorded: () -> Unit,
) {
    Layout(
        modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)),
        content = {
            CompositionLocalProvider(
                LocalDensity provides Density(TICKET_WIDTH / 360f, 1f),
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = FontFamily.SansSerif),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                        onRecorded()
                    }.background(palette.sky),
                ) {
                    TicketPrint(summary, palette)
                }
            }
        },
    ) { children, constraints ->
        val ticket = children.single().measure(Constraints.fixedWidth(TICKET_WIDTH))
        val factor = constraints.maxWidth.toFloat() / ticket.width
        layout(constraints.maxWidth, (ticket.height * factor).roundToInt()) {
            ticket.placeWithLayer(0, 0) {
                scaleX = factor
                scaleY = factor
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

@Composable
private fun TicketPrint(summary: AnnualSummary, palette: TicketPalette) {
    val paper = Color(0xFFFFFAEE)
    val ink = palette.ink
    Column(
        Modifier.fillMaxWidth().background(palette.sky).padding(start = 22.dp, end = 22.dp, top = 18.dp),
    ) {
        TicketBrand(palette.lettering, "${summary.year} 年度纪念票")
        Text(
            summary.travelerTitle, color = palette.lettering, fontSize = 36.sp, lineHeight = 46.sp,
            fontWeight = FontWeight.Black, letterSpacing = 2.sp,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(summary.travelerTagline, color = palette.lettering, fontSize = 14.sp, lineHeight = 22.sp)
    }
    AnnualLandscape(palette)
    Column(Modifier.fillMaxWidth().background(paper)) {
        if (summary.hasJourneys) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
                Text("累计专注", color = ink, fontSize = 13.sp)
                Text(
                    annualDuration(summary.totalDurationMin), color = ink, fontSize = 28.sp, lineHeight = 38.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "${summary.totalJourneys} 趟列车   ·   ${annualDistance(summary.totalDistanceKm)}",
                    color = ink, fontSize = 15.sp, lineHeight = 24.sp,
                )
            }
            TicketPerforation(ink, ink.copy(alpha = .4f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TicketNumber("沿途城市", "${summary.visitedCitiesCount} 座", ink)
                if (summary.visitedProvincesCount > 0) {
                    TicketNumber("途经省份", "${summary.visitedProvincesCount} 个", ink)
                }
                TicketNumber("专注天数", "${summary.activeDaysCount} 天", ink)
            }
        } else {
            Text(
                "这张票，留给下一次出发。", modifier = Modifier.padding(22.dp),
                color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
    Row(
        Modifier.fillMaxWidth().background(ink).padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("专注如同乘坐高铁", color = paper, fontSize = 12.sp, letterSpacing = 2.sp)
        Text("RF ${summary.year}", color = paper, fontWeight = FontWeight.Black, letterSpacing = 1.sp, fontSize = 13.sp)
    }
}

@Composable
private fun TicketNumber(label: String, value: String, ink: Color) {
    Column {
        Text(label, color = ink, fontSize = 13.sp, lineHeight = 20.sp)
        Text(value, color = ink, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    }
}
