package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
            .clip(RoundedCornerShape(16.dp))
            .background(Card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun H1(t: String) = Text(t, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)

@Composable
fun H2(t: String, color: Color = Color.White) = Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = color)

@Composable
fun Small(t: String, color: Color = Muted) = Text(t, fontSize = 13.sp, color = color, lineHeight = 19.sp)

@Composable
fun Body(t: String) = Text(t, fontSize = 15.sp, color = Color(0xFFDDDDDD), lineHeight = 22.sp)

@Composable
fun Bar(fraction: Float, color: Color = Gold) = LinearProgressIndicator(
    progress = { fraction.coerceIn(0f, 1f) },
    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
    color = color,
    trackColor = Color(0xFF2A2A2A),
)

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(
        onClick, modifier, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.White),
    ) { Text(text, fontWeight = FontWeight.SemiBold) }

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier) { Text(text, color = Gold) }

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
