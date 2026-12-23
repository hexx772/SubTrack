package app.subtrack.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun ServiceAvatar(name: String, color: Int, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val bg = remember(color) { Color(color) }
    val fg = remember(bg) { if (bg.luminance() > 0.5f) Color(0xFF1C1B20) else Color.White }
    val letter = remember(name) { name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?" }
    val shape = remember(size) { RoundedCornerShape(size * 0.3f) }
    val fontSize = with(LocalDensity.current) { (size * 0.42f).toSp() }
    val base = MaterialTheme.typography.titleMedium
    val style = remember(base, fontSize) { base.copy(fontSize = fontSize) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = letter, color = fg, fontWeight = FontWeight.Bold, style = style)
    }
}
