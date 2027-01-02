package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import com.midotheeng.gambit.Field
import com.midotheeng.gambit.OnGold
import com.midotheeng.gambit.accent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Card
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Muted

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Card)
            .border(1.dp, com.midotheeng.gambit.Line.copy(alpha = 0.55f), RoundedCornerShape(26.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun H1(t: String) = Text(t, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = com.midotheeng.gambit.Txt)

@Composable
fun H2(t: String, color: Color = com.midotheeng.gambit.Txt) = Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)

@Composable
fun Small(t: String, color: Color = Muted) = Text(t, fontSize = 13.sp, color = color, lineHeight = 19.sp)

@Composable
fun Body(t: String) = Text(t, fontSize = 15.sp, color = com.midotheeng.gambit.TxtSoft, lineHeight = 22.sp)

/** Glides to its new value; read only while drawing, so a moving bar redraws itself and nothing else. */
@Composable
fun Bar(fraction: Float, color: Color = Gold) {
    val f = animateFloatAsState(if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f), tween(700, easing = Smooth), label = "bar")
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Field).drawBehind {
        val w = size.width * f.value
        if (w > 0f) drawRoundRect(
            color, topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f),
            size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2),
        )
    })
}

private val ButtonShape = RoundedCornerShape(20.dp)

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.pressScale(source).clip(ButtonShape).background(if (enabled) accent else SolidColor(Field))
            .clickable(source, ripple(), enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) OnGold else Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center) }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.pressScale(source).clip(ButtonShape).background(Field).border(1.dp, Gold.copy(alpha = 0.28f), ButtonShape)
            .clickable(source, ripple(), role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = com.midotheeng.gambit.Txt, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

@Composable
fun RowSpaced(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) { content() }

fun pawns(cp: Int): String {
    if (cp >= 9000) return t("مات", "mate")
    if (cp <= -9000) return t("متمّت", "mated")
    val v = cp / 100.0
    return (if (v > 0) "+" else "") + String.format(java.util.Locale.US, "%.1f", v)
}
