package com.zahira.launcher.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zahira.launcher.data.ClockDigits
import kotlinx.coroutines.delay
import java.util.Calendar

/** Only the draw phase observes the seconds tick; the parent layout is fixed. */
@Composable
internal fun FastClockFace(showSeconds: Boolean, accessibleTime: String) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clockArgb = LocalZTheme.current.text.toArgb()
    val tick = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle, showSeconds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val step = if (showSeconds) 1_000L else 60_000L
            while (true) {
                val now = System.currentTimeMillis()
                tick.longValue = now
                delay(step - now % step + 5)
            }
        }
    }
    val height = with(LocalDensity.current) { 70.sp.toDp() }
    Box(Modifier.fillMaxWidth().height(height)
        .semantics { contentDescription = accessibleTime }
        .drawWithCache {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = clockArgb
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                textSize = 64.sp.toPx()
                fontFeatureSettings = "tnum"
            }
            val calendar = Calendar.getInstance()
            val digits = CharArray(8)
            val fm = paint.fontMetrics
            val baseline = size.height / 2f - (fm.ascent + fm.descent) / 2f
            onDrawBehind {
                calendar.timeInMillis = tick.longValue
                val count = ClockDigits.fill(digits, calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE), calendar.get(Calendar.SECOND), showSeconds)
                drawIntoCanvas { canvas -> canvas.nativeCanvas.drawText(digits, 0, count, 0f, baseline, paint) }
            }
        })
}
