package dev.shadow.sleeve

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Stream {
    val Ink = Color(0xFF0B0C0F); val Text = Color(0xFFF5F1E8); val Muted = Color(0xFFA3A597)
    val Lime = Color(0xFFC7F24A); val OnLime = Color(0xFF0B0C0F); val Coral = Color(0xFFFF6A4D)
    val Display = FontFamily(Font(R.font.bricolage_bold, FontWeight.Bold))
    val Body = FontFamily(Font(R.font.figtree_regular), Font(R.font.figtree_semibold, FontWeight.SemiBold))

    /** start, end, text, subtext for each of the 8 pass colour ways. */
    class Way(val a: Color, val b: Color, val text: Color, val sub: Color)
    val Ways = listOf(
        Way(Color(0xFF33421A), Color(0xFF141B0A), Color(0xFFF1F7DC), Color(0xFFB9C68F)),
        Way(Color(0xFF4A2238), Color(0xFF24101C), Color(0xFFFFE6F1), Color(0xFFD7A9BF)),
        Way(Color(0xFF20304F), Color(0xFF0D1728), Color(0xFFE4EEFF), Color(0xFFA7B8D2)),
        Way(Color(0xFF342A5C), Color(0xFF181331), Color(0xFFEFE9FF), Color(0xFFBDB0DA)),
        Way(Color(0xFF4E3712), Color(0xFF261B08), Color(0xFFFFEFCC), Color(0xFFD8BE8A)),
        Way(Color(0xFF164A47), Color(0xFF0A2523), Color(0xFFDFFBF5), Color(0xFF9AC8C1)),
        Way(Color(0xFF2A2D36), Color(0xFF14161B), Color(0xFFF5F1E8), Color(0xFFA3A597)),
        Way(Color(0xFFF5F1E8), Color(0xFFDED7C6), Color(0xFF14150F), Color(0xFF6B6D62)),
    )
}

@Composable
fun SleeveTheme(trueBlack: Boolean = false, content: @Composable () -> Unit) {
    val base = TextStyle(fontFamily = Stream.Body, color = Stream.Text)
    val bg = if (trueBlack) Color.Black else Stream.Ink
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Stream.Lime, onPrimary = Stream.OnLime, background = bg,
            surface = bg, onSurface = Stream.Text, onBackground = Stream.Text),
        typography = Typography(
            displaySmall = TextStyle(fontFamily = Stream.Display, fontSize = 34.sp, color = Stream.Text),
            titleLarge = TextStyle(fontFamily = Stream.Display, fontSize = 22.sp, color = Stream.Text),
            titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            bodyLarge = base.copy(fontSize = 15.sp), bodyMedium = base.copy(fontSize = 14.sp),
            bodySmall = base.copy(fontSize = 12.sp, color = Stream.Muted),
            labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        ),
        content = content,
    )
}

/** Soft glow ground used behind every screen. */
@Composable
fun Ground(trueBlack: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val bg = if (trueBlack) Color.Black else Stream.Ink
    Box(
        Modifier.fillMaxSize().background(bg).drawBehind {
            if (!trueBlack) {
                drawRect(Brush.radialGradient(listOf(Stream.Lime.copy(alpha = .16f), Color.Transparent), Offset(size.width * .9f, 0f), size.width * .9f))
                drawRect(Brush.radialGradient(listOf(Color(0x265A78FF), Color.Transparent), Offset(0f, size.height * .45f), size.width))
            }
        },
    ) { content() }
}

/** Translucent glass surface with a lit hairline border. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), strong: Boolean = false): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color(if (strong) 0x38FFFFFF else 0x24FFFFFF), Color(if (strong) 0x1CFFFFFF else 0x0FFFFFFF))))
    .border(1.dp, Brush.verticalGradient(listOf(Color(0x47FFFFFF), Color(0x10FFFFFF))), shape)
