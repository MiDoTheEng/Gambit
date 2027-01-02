package com.midotheeng.gambit

import android.content.Context
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.ui.tappable

/** One set of colours for the whole app: page, cards, a bright accent (accA to accB) and the glowing card. */
class Palette(
    val ar: String, val en: String, val page: Color, val card: Color, val field: Color, val line: Color, val muted: Color,
    val accA: Color, val accB: Color, val second: Color, val hero: List<Color>, val glowA: Color, val glowB: Color,
    val light: Boolean = false,
)

val PALETTES = listOf(
    Palette("غروب", "Sunset", Color(0xFF150A1F), Color(0xFF231331), Color(0xFF2F1B40), Color(0xFF4A2D60), Color(0xFFB9A6C4), Color(0xFFFFE08A), Color(0xFFFFB03A), Color(0xFFFF8FB8),
        listOf(Color(0xFFD9486A), Color(0xFF7A2468), Color(0xFF26103F)), Color(0xFFFF9A4D), Color(0xFF7B3FF2)),
    Palette("شفق", "Aurora", Color(0xFF0A0D24), Color(0xFF141938), Color(0xFF1E2450), Color(0xFF343C78), Color(0xFFA5ACD0), Color(0xFF9BFFD6), Color(0xFF2FE0B4), Color(0xFFB79BFF),
        listOf(Color(0xFF3D4FE0), Color(0xFF2B2A8F), Color(0xFF0D1140)), Color(0xFF2FE6C0), Color(0xFFB04BFF)),
    Palette("محيط", "Ocean", Color(0xFF05132A), Color(0xFF0C2142), Color(0xFF143056), Color(0xFF234A78), Color(0xFF9DB6CF), Color(0xFFFFE59A), Color(0xFFFFC24D), Color(0xFF6FE3F2),
        listOf(Color(0xFF1583B8), Color(0xFF0B4A86), Color(0xFF061B44)), Color(0xFF37E0E0), Color(0xFF3E6BFF)),
    Palette("وردي", "Rose", Color(0xFF1C0C17), Color(0xFF2C1525), Color(0xFF3A1E31), Color(0xFF5A314B), Color(0xFFC7A9B8), Color(0xFFFFE6D6), Color(0xFFFFBFA6), Color(0xFFFF8DB4),
        listOf(Color(0xFFC04E7C), Color(0xFF8A2F5C), Color(0xFF3F1533)), Color(0xFFFFC3B0), Color(0xFFE05A9B)),
    Palette("زمرد", "Emerald", Color(0xFF06140F), Color(0xFF0E231B), Color(0xFF163227), Color(0xFF264E3D), Color(0xFF9DB8AB), Color(0xFFE2FF9C), Color(0xFFB6EE4B), Color(0xFF4CC9A0),
        listOf(Color(0xFF0F7A58), Color(0xFF0C4632), Color(0xFF06261C)), Color(0xFFC9F56B), Color(0xFF4CC9A0)),
    Palette("ليل", "Midnight", Color(0xFF0B0C11), Color(0xFF171921), Color(0xFF21242F), Color(0xFF383C4C), Color(0xFFA6A9B6), Color(0xFFFFE3A3), Color(0xFFE0A63E), Color(0xFF93A2DC),
        listOf(Color(0xFF3A3D4A), Color(0xFF1C1E27), Color(0xFF0B0C11)), Color(0xFFE8B75A), Color(0xFF5566A8)),
    Palette("دافي", "Warm", Color(0xFFF7F3EC), Color.White, Color(0xFFF3EEE5), Color(0xFFE0D8CB), Color(0xFF6A6672), Color(0xFFD18A38), Color(0xFFAD5F14), Color(0xFF6F5AD8),
        listOf(Color(0xFFCB842E), Color(0xFFB0651A), Color(0xFF5E2F10)), Color(0xFFFFE3A0), Color(0xFF8E7CF6), light = true),
)
private const val WARM = 6

/** The chosen colours. Everything that draws reads this, so a change shows at once everywhere. */
object Skin {
    var now by mutableStateOf(PALETTES[6])
        private set

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun load(ctx: Context) {
        val p = prefs(ctx)
        // the warm look arrives once; whatever is chosen after that stays
        if (!p.getBoolean("warm_v1", false)) p.edit().putBoolean("warm_v1", true).putInt("palette", WARM).apply()
        now = PALETTES.getOrElse(p.getInt("palette", WARM)) { PALETTES[WARM] }
    }
    fun set(ctx: Context, i: Int) { now = PALETTES[i]; prefs(ctx).edit().putInt("palette", i).apply() }
}

/** The accent (the name stays from the first version). */
val Gold get() = Skin.now.accB
/** Text and icons on the accent. */
val OnGold get() = if (Skin.now.light) Color.White else Color(0xFF1A1016)
/** Main writing, and a softer one for long text. */
val Txt get() = if (Skin.now.light) Color(0xFF1A1620) else Color.White
val TxtSoft get() = if (Skin.now.light) Color(0xFF3F3A48) else Color(0xFFDDDDDD)
/** The accent where it sits on the glowing card. */
val OnHero get() = if (Skin.now.light) Color(0xFFFFE3A0) else Skin.now.accB
val Page get() = Skin.now.page
val Card get() = Skin.now.card
val Field get() = Skin.now.field
val Line get() = Skin.now.line
val Muted get() = Skin.now.muted
val Good get() = if (Skin.now.light) Color(0xFF1B8150) else Color(0xFF7FE0A6)
val Bad get() = if (Skin.now.light) Color(0xFFC62F3B) else Color(0xFFFF8A80)
val accent get() = Brush.linearGradient(listOf(Skin.now.accA, Skin.now.accB))

/** A still picture of light: nothing in it moves, so an idle screen draws nothing. */
fun DrawScope.heroLight(p: Palette) {
    if (p.light) { warmHero(p); return }
    drawRect(Brush.linearGradient(p.hero, Offset.Zero, Offset(size.width, size.height)))
    drawRect(Brush.radialGradient(listOf(p.glowA.copy(alpha = 0.55f), Color.Transparent), Offset(size.width, 0f), size.width * 0.75f))
    drawRect(Brush.radialGradient(listOf(p.glowB.copy(alpha = 0.40f), Color.Transparent), Offset(0f, size.height), size.width * 0.85f))
}

/** Warm: a sun over two hills. */
private fun DrawScope.warmHero(p: Palette) {
    val w = size.width
    val h = size.height
    val k = minOf(h * 0.3f, 76.dp.toPx())
    // the sun rises from behind the hills, on the side where the writing ends
    val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
    val sun = if (rtl) Offset(w * 0.13f, h - k * 0.62f) else Offset(w * 0.86f, h - k * 1.12f)
    drawRect(Brush.linearGradient(p.hero, Offset.Zero, Offset(w, h)))
    drawRect(Brush.radialGradient(listOf(p.glowA.copy(alpha = 0.5f), Color.Transparent), sun, w * 0.45f))
    drawCircle(p.glowA, minOf(26.dp.toPx(), h * 0.16f), sun)
    fun hill(a: Float, b: Float, c: Float, color: Color) = drawPath(androidx.compose.ui.graphics.Path().apply {
        moveTo(0f, h - k * a); cubicTo(w * 0.25f, h - k * b, w * 0.5f, h - k * 0.3f, w * 0.72f, h - k * c)
        cubicTo(w * 0.85f, h - k * c * 1.15f, w * 0.94f, h - k * c, w, h - k * c * 0.8f); lineTo(w, h); lineTo(0f, h); close()
    }, color)
    hill(0.5f, 0.2f, 0.95f, Color(0xFF8E4B14))
    hill(0.12f, 0.3f, 0.45f, Color(0xFF5E2F10))
}

/** The page: its colour with a soft light at the top. */
fun DrawScope.pageLight(p: Palette) {
    drawRect(p.page)
    drawRect(Brush.radialGradient(listOf(p.hero[0].copy(alpha = if (p.light) 0.20f else 0.34f), Color.Transparent), Offset(size.width, 0f), size.width * 0.9f))
    drawRect(Brush.radialGradient(listOf(p.glowB.copy(alpha = if (p.light) 0.08f else 0.20f), Color.Transparent), Offset(0f, size.height * 0.12f), size.width * 0.8f))
}

@OptIn(ExperimentalTextApi::class)
private fun cairo(w: Int) = Font(R.font.cairo, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
private val Cairo = FontFamily(cairo(400), cairo(500), cairo(600), cairo(700), cairo(800))

@Composable
fun GambitTheme(content: @Composable () -> Unit) {
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = Cairo, letterSpacing = 0.sp)
    val p = Skin.now
    // the clock and icons follow the page: dark on the light one
    val act = LocalContext.current as? androidx.activity.ComponentActivity
    LaunchedEffect(p.light) {
        val bars = if (p.light) androidx.activity.SystemBarStyle.light(0, 0) else androidx.activity.SystemBarStyle.dark(0)
        act?.enableEdgeToEdge(bars, bars)
    }
    MaterialTheme(
        colorScheme = (if (p.light) lightColorScheme() else darkColorScheme()).copy(
            primary = p.accB, onPrimary = OnGold, secondary = p.accB, background = p.page, surface = p.page, surfaceVariant = p.field,
            surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.field, secondaryContainer = p.accB, onSecondaryContainer = OnGold,
            outline = p.line, outlineVariant = p.line, surfaceContainerLow = p.card, surfaceTint = Color.Transparent, onBackground = Txt, onSurface = Txt, onSurfaceVariant = p.muted,
        ),
        typography = base.copy(
            bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
            labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
            titleLarge = base.titleLarge.f(), titleMedium = base.titleMedium.f(), headlineSmall = base.headlineSmall.f().copy(fontWeight = FontWeight.Bold),
        ),
        content = content,
    )
}

/** The light palette, then six dark ones, each shown as a small glowing card; the app changes as you tap. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColoursSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Card,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), scrimColor = Color.Black.copy(alpha = 0.25f),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t("الألوان", "Colours"), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            (listOf(listOf(WARM)) + (0 until WARM).chunked(3)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { i ->
                        val p = PALETTES[i]
                        val on = p === Skin.now
                        Column(Modifier.weight(1f).tappable(RoundedCornerShape(24.dp), Color.Transparent) { Skin.set(ctx, i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().border(3.dp, if (on) p.accB else Color.Transparent, RoundedCornerShape(24.dp)).padding(6.dp)) {
                                Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(18.dp)).drawBehind { heroLight(p) })
                            }
                            Text(t(p.ar, p.en), fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
