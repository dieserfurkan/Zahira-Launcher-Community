package com.zahira.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

@Immutable
data class ZTheme(
    val id: String,
    val name: String,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val glow: Color,
    val secondaryGlow: Color,
    val surface: Color,
    val surfaceFocused: Color,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val textMuted: Color,
)

object ZThemes {
    val all = listOf(
        ZTheme(
            id = "studio", name = "Cinema",
            backgroundTop = Color(0xFF101D2D), backgroundBottom = Color(0xFF080D16),
            glow = Color(0xFF365071), secondaryGlow = Color(0xFF14283F),
            surface = Color(0xFF202C3A), surfaceFocused = Color(0xFF384A60),
            accent = Color(0xFFE4F0FF), onAccent = Color(0xFF13243A),
            text = Color(0xFFF0F5FC), textMuted = Color(0xFFACBFD3),
        ),
        ZTheme(
            id = "midnight", name = "Mitternacht",
            backgroundTop = Color(0xFF0B1020), backgroundBottom = Color(0xFF141B35),
            glow = Color(0xFF3D5AFE), secondaryGlow = Color(0xFF7C4DFF),
            surface = Color(0x1AFFFFFF), surfaceFocused = Color(0x33FFFFFF),
            accent = Color(0xFF8C9EFF), onAccent = Color(0xFF0B1020),
            text = Color(0xFFF5F7FF), textMuted = Color(0xFFA9B0CC),
        ),
        ZTheme(
            id = "emerald", name = "Smaragd",
            backgroundTop = Color(0xFF03130E), backgroundBottom = Color(0xFF0A2A20),
            glow = Color(0xFF1DE9B6), secondaryGlow = Color(0xFF00897B),
            surface = Color(0x1AFFFFFF), surfaceFocused = Color(0x331DE9B6),
            accent = Color(0xFF64FFDA), onAccent = Color(0xFF03130E),
            text = Color(0xFFF1FFFA), textMuted = Color(0xFF9FC7BA),
        ),
        ZTheme(
            id = "rose", name = "Rosé",
            backgroundTop = Color(0xFF180A11), backgroundBottom = Color(0xFF2E1120),
            glow = Color(0xFFFF4081), secondaryGlow = Color(0xFFFFAB91),
            surface = Color(0x1AFFFFFF), surfaceFocused = Color(0x33FF80AB),
            accent = Color(0xFFFF80AB), onAccent = Color(0xFF180A11),
            text = Color(0xFFFFF5F8), textMuted = Color(0xFFD1A9B8),
        ),
        ZTheme(
            id = "sunset", name = "Sonnenuntergang",
            backgroundTop = Color(0xFF1A0B10), backgroundBottom = Color(0xFF3A1420),
            glow = Color(0xFFFF6D00), secondaryGlow = Color(0xFFD500F9),
            surface = Color(0x1AFFFFFF), surfaceFocused = Color(0x33FFAB40),
            accent = Color(0xFFFFAB40), onAccent = Color(0xFF1A0B10),
            text = Color(0xFFFFF6EE), textMuted = Color(0xFFD9B3A8),
        ),
        ZTheme(
            id = "ocean", name = "Ozean",
            backgroundTop = Color(0xFF02121C), backgroundBottom = Color(0xFF07304A),
            glow = Color(0xFF00B0FF), secondaryGlow = Color(0xFF00E5FF),
            surface = Color(0x1AFFFFFF), surfaceFocused = Color(0x3300E5FF),
            accent = Color(0xFF40C4FF), onAccent = Color(0xFF02121C),
            text = Color(0xFFF0FAFF), textMuted = Color(0xFF9EC3D6),
        ),
        ZTheme(
            id = "neon", name = "Neon",
            backgroundTop = Color(0xFF07020F), backgroundBottom = Color(0xFF150A2B),
            glow = Color(0xFFD500F9), secondaryGlow = Color(0xFF00E676),
            surface = Color(0x17FFFFFF), surfaceFocused = Color(0x3376FF03),
            accent = Color(0xFF76FF03), onAccent = Color(0xFF07020F),
            text = Color(0xFFFAF5FF), textMuted = Color(0xFFB5A6CF),
        ),
        ZTheme(
            id = "graphite", name = "Graphit",
            backgroundTop = Color(0xFF0C0C0E), backgroundBottom = Color(0xFF1C1D22),
            glow = Color(0xFF90A4AE), secondaryGlow = Color(0xFF546E7A),
            surface = Color(0x17FFFFFF), surfaceFocused = Color(0x2EFFFFFF),
            accent = Color(0xFFECEFF1), onAccent = Color(0xFF0C0C0E),
            text = Color(0xFFF5F5F5), textMuted = Color(0xFFA7A9B0),
        ),
    )

    fun byId(id: String?): ZTheme = all.firstOrNull { it.id == id } ?: all.first()
}

val LocalZTheme = staticCompositionLocalOf { ZThemes.all.first() }

@Composable
fun ZahiraTheme(theme: ZTheme, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = theme.accent,
        onPrimary = theme.onAccent,
        background = theme.backgroundTop,
        onBackground = theme.text,
        surface = theme.backgroundBottom,
        onSurface = theme.text,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalZTheme provides theme, LocalContentColor provides theme.text, content = content)
    }
}

/** Hintergrund mit Farbverlauf. Die Pinsel werden nur bei Größen- oder Designwechsel neu gebaut. */
fun Modifier.launcherBackground(theme: ZTheme, constrained: Boolean = false): Modifier = drawWithCache {
    if (constrained) {
        // Rasterise the static ambience once at 1/4 linear resolution, not on every focus frame.
        // Android's unchanged output remains 1080p. Text, controls and cards remain full resolution.
        val w = 480
        val h = (w.toFloat() * size.height / size.width.coerceAtLeast(1f)).roundToInt().coerceIn(128, 480)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), theme.backgroundTop.toArgb(), theme.backgroundBottom.toArgb(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        val rightX = w * .88f
        val rightY = h * .02f
        val topRadius = w * .55f
        paint.shader = RadialGradient(rightX, rightY, topRadius, theme.glow.copy(alpha = .22f).toArgb(), Color.Transparent.toArgb(), Shader.TileMode.CLAMP)
        canvas.drawCircle(rightX, rightY, topRadius, paint)
        val leftX = w * .05f
        val leftY = h * 1.05f
        val bottomRadius = w * .45f
        paint.shader = RadialGradient(leftX, leftY, bottomRadius, theme.secondaryGlow.copy(alpha = .14f).toArgb(), Color.Transparent.toArgb(), Shader.TileMode.CLAMP)
        canvas.drawCircle(leftX, leftY, bottomRadius, paint)
        val image = bitmap.asImageBitmap()
        onDrawBehind {
            drawImage(image, dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)))
        }
    } else {
    val base = Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom))
    val topRight = Offset(size.width * 0.88f, size.height * 0.02f)
    val topRadius = size.width * 0.55f
    val topGlow = Brush.radialGradient(listOf(theme.glow.copy(alpha = 0.22f), Color.Transparent), topRight, topRadius)
    val bottomLeft = Offset(size.width * 0.05f, size.height * 1.05f)
    val bottomRadius = size.width * 0.45f
    val bottomGlow = Brush.radialGradient(listOf(theme.secondaryGlow.copy(alpha = 0.14f), Color.Transparent), bottomLeft, bottomRadius)
    onDrawBehind {
        drawRect(base)
        drawCircle(brush = topGlow, radius = topRadius, center = topRight)
        drawCircle(brush = bottomGlow, radius = bottomRadius, center = bottomLeft)
    }
    }
}
