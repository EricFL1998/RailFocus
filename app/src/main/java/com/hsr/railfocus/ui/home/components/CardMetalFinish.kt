package com.hsr.railfocus.ui.home.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import com.hsr.railfocus.domain.model.MembershipTier

/** 底材、切面和压印使用不同的明度范围。银与金采用深色压印，其余三种保留亮面烫印。 */
internal data class MetalCardStyle(
    val baseColors: List<Color>,
    val foilColors: List<Color>,
    val edgeHighlight: Color,
    val edgeCore: Color,
    val edgeDark: Color,
    val text: Color,
    val accent: Color,
    val sheenTint: Color,
    val darkInk: Boolean = false,
    val hasStarlight: Boolean = false,
) {
    val letterShadow = if (darkInk) {
        Shadow(Color(0x9AFFFFFF), Offset(0f, 1.2f), 1f)
    } else {
        Shadow(Color(0x9A020408), Offset(0f, 1.5f), 2f)
    }
    val warning = if (darkInk) Color(0xFF7B1A13) else Color(0xFFFFBDB1)
    val groove = if (darkInk) Color(0x4021150B) else Color(0x73000000)
}

internal fun metalCardStyleFor(tier: MembershipTier): MetalCardStyle = when (tier) {
    MembershipTier.CLASSIC -> MetalCardStyle(
        baseColors = listOf(Color(0xFF414C55), Color(0xFF202A30), Color(0xFF111C21), Color(0xFF303D42)),
        foilColors = listOf(Color(0xFFFFFFFF), Color(0xFFBED0D5), Color(0xFFF4FCFF), Color(0xFFB5C6CE)),
        edgeHighlight = Color(0xFFE0FBFF), edgeCore = Color(0xFF748B93), edgeDark = Color(0xFF142328),
        text = Color(0xFFEDF5F5), accent = Color(0xFFC3E0DF), sheenTint = Color(0xFFCEE3E4),
    )
    MembershipTier.SILVER -> MetalCardStyle(
        baseColors = listOf(Color(0xFFA5B3C4), Color(0xFFD0D7E1), Color(0xFFA5B3C1), Color(0xFFC3CBD4)),
        foilColors = listOf(Color(0xFF111D2D), Color(0xFF354659), Color(0xFF101922), Color(0xFF35455C)),
        edgeHighlight = Color.White, edgeCore = Color(0xFFAFBFD6), edgeDark = Color(0xFF515F70),
        text = Color(0xFF101E2E), accent = Color(0xFF172D43), sheenTint = Color(0xFFF4FCFF),
        darkInk = true,
    )
    MembershipTier.GOLD -> MetalCardStyle(
        baseColors = listOf(Color(0xFFC8984A), Color(0xFFEEC97C), Color(0xFFCD9C52), Color(0xFFE7C480)),
        foilColors = listOf(Color(0xFF311B09), Color(0xFF673B0E), Color(0xFF361A00), Color(0xFF5E340A)),
        edgeHighlight = Color(0xFFFFF1C2), edgeCore = Color(0xFFD39835), edgeDark = Color(0xFF794613),
        text = Color(0xFF321B04), accent = Color(0xFF442006), sheenTint = Color(0xFFFFE29C),
        darkInk = true,
    )
    MembershipTier.PLATINUM -> MetalCardStyle(
        baseColors = listOf(Color(0xFF3E6582), Color(0xFF173551), Color(0xFF081F35), Color(0xFF1F4662)),
        foilColors = listOf(Color.White, Color(0xFFA4D9FF), Color(0xFFF7FEFF), Color(0xFF9BD8F8)),
        edgeHighlight = Color(0xFFE3FDFF), edgeCore = Color(0xFF669AC9), edgeDark = Color(0xFF122E4F),
        text = Color(0xFFECF9FF), accent = Color(0xFFB8E9FF), sheenTint = Color(0xFF9FDCFF),
    )
    MembershipTier.DIAMOND -> MetalCardStyle(
        baseColors = listOf(Color(0xFF30274C), Color(0xFF100F22), Color(0xFF080915), Color(0xFF231B35)),
        foilColors = listOf(Color(0xFFFFF6E0), Color(0xFFDABDFB), Color(0xFFFFF5FF), Color(0xFFEFCF98)),
        edgeHighlight = Color(0xFFFFEBCC), edgeCore = Color(0xFF9480BD), edgeDark = Color(0xFF261C40),
        text = Color(0xFFFCF5FF), accent = Color(0xFFF0D2FF), sheenTint = Color(0xFFB6A5F7),
        hasStarlight = true,
    )
}
