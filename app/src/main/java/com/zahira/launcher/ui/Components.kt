package com.zahira.launcher.ui

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.zahira.launcher.data.AppEntry

private const val LONG_PRESS_REPEATS = 6

private class PressState {
    var down = false
    var longFired = false
}

/**
 * Fernbedienungs-Klick: OK kurz drücken = Klick, OK gedrückt halten oder Menü-Taste = langer Klick.
 * Der Klick löst erst beim Loslassen aus, damit ein gerade geöffneter Dialog das Loslassen nicht falsch deutet.
 */
fun Modifier.tvClickable(
    interactionSource: MutableInteractionSource,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val state = remember { PressState() }
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    onKeyEvent { event ->
        val native = event.nativeKeyEvent
        when (native.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> when (event.type) {
                KeyEventType.KeyDown -> {
                    if (native.repeatCount == 0) {
                        state.down = true
                        state.longFired = false
                    } else {
                        val action = longClick
                        if (state.down && !state.longFired && action != null &&
                            (native.isLongPress || native.repeatCount >= LONG_PRESS_REPEATS)
                        ) {
                            state.longFired = true
                            action()
                        }
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    val fire = state.down && !state.longFired
                    state.down = false
                    state.longFired = false
                    if (fire) click()
                    true
                }
                else -> false
            }
            KeyEvent.KEYCODE_MENU -> {
                val action = longClick ?: return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown && native.repeatCount == 0) action()
                true
            }
            else -> false
        }
    }.focusable(interactionSource = interactionSource)
}

@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.08f,
    focusRequester: FocusRequester? = null,
    selected: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val theme = LocalZTheme.current
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusedScale else 1f, tween(140), label = "focusScale")
    val borderColor = when {
        focused -> theme.accent
        selected -> theme.accent.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (focused) theme.surfaceFocused else theme.surface)
            .border(BorderStroke(2.dp, borderColor), shape)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .tvClickable(interactionSource, onLongClick, onClick),
        contentAlignment = contentAlignment,
    ) {
        content(focused)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalZTheme.current.textMuted,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
    )
}

/** Meldet die Farbe der fokussierten App, damit der Hintergrund mitleuchten kann. */
val LocalAppFocusSink = staticCompositionLocalOf<(Int?) -> Unit> { {} }

@Composable
fun AppCard(
    app: AppEntry,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    favoriteBadge: Boolean = false,
    moving: Boolean = false,
) {
    val theme = LocalZTheme.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusSink = LocalAppFocusSink.current
    LaunchedEffect(focused) { if (focused) focusSink(app.tint) }
    Column(modifier) {
        FocusCard(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            focusRequester = focusRequester,
            interactionSource = interaction,
            focusedScale = if (moving) 1.14f else 1.08f,
            selected = moving,
        ) {
            val banner = app.banner
            val icon = app.icon
            if (banner != null) {
                Image(
                    bitmap = banner,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Selbst erzeugtes Banner in der Farbe des App-Symbols.
                val tint = app.tint?.let { Color(it) } ?: theme.accent
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.12f))))
                        .padding(8.dp),
                ) {
                    if (icon != null) {
                        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = app.label,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (locked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xB3000000))
                        .padding(4.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Gesperrt", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            if (favoriteBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(theme.accent)
                        .padding(4.dp),
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = "Favorit", tint = theme.onAccent, modifier = Modifier.size(14.dp))
                }
            }
            if (moving) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x8C000000))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    @Suppress("DEPRECATION")
                    Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Nach links", tint = theme.accent, modifier = Modifier.size(30.dp))
                    Text("Verschieben", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    @Suppress("DEPRECATION")
                    Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Nach rechts", tint = theme.accent, modifier = Modifier.size(30.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = app.label,
            color = if (focused) theme.text else theme.textMuted,
            fontSize = 13.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun QuickTile(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    highlighted: Boolean = false,
) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = onClick,
        modifier = modifier.width(136.dp).height(78.dp),
        focusRequester = focusRequester,
        selected = highlighted,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Icon(icon, contentDescription = null, tint = if (focused || highlighted) theme.accent else theme.text, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, fontSize = 11.sp, color = theme.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(50),
        focusedScale = 1.05f,
        focusRequester = focusRequester,
        selected = selected,
    ) { focused ->
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected && !focused) theme.accent else theme.text,
        )
    }
}

@Composable
fun MeterBar(fraction: Float, modifier: Modifier = Modifier) {
    val theme = LocalZTheme.current
    Box(
        modifier
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(theme.surface),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .background(theme.accent),
        )
    }
}

private const val KEYBOARD_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÜß1234567890-'"
private const val KEYBOARD_COLUMNS = 7

/** Bildschirmtastatur für die Fernbedienung – schneller als die System-Tastatur und ohne Fokusprobleme. */
@Composable
fun TvKeyboard(
    uppercase: Boolean,
    onChar: (Char) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    firstKeyFocus: FocusRequester? = null,
    keySize: Dp = 38.dp,
) {
    val gap = 4.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        KEYBOARD_CHARS.chunked(KEYBOARD_COLUMNS).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { colIndex, char ->
                    val output = if (uppercase || char == 'ß') char else char.lowercaseChar()
                    KeyboardKey(
                        label = output.toString(),
                        onClick = { onChar(output) },
                        modifier = Modifier.size(keySize),
                        focusRequester = if (rowIndex == 0 && colIndex == 0) firstKeyFocus else null,
                    )
                }
            }
        }
        val fullWidth = keySize * KEYBOARD_COLUMNS + gap * (KEYBOARD_COLUMNS - 1)
        val wideKey = (fullWidth - gap * 2) / 3
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            KeyboardKey(icon = Icons.Rounded.SpaceBar, description = "Leerzeichen", onClick = onSpace, modifier = Modifier.width(wideKey).height(keySize))
            @Suppress("DEPRECATION")
            KeyboardKey(icon = Icons.Rounded.Backspace, description = "Löschen", onClick = onBackspace, modifier = Modifier.width(wideKey).height(keySize))
            KeyboardKey(label = "Leeren", onClick = onClear, modifier = Modifier.width(wideKey).height(keySize))
        }
    }
}

@Composable
private fun KeyboardKey(
    onClick: () -> Unit,
    modifier: Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    description: String? = null,
    focusRequester: FocusRequester? = null,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        focusedScale = 1.12f,
        focusRequester = focusRequester,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(18.dp))
        } else if (label != null) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Schreibt Großbuchstaben am Wortanfang, damit Namen und Städte ohne Umschalttaste richtig aussehen. */
fun autoUppercase(text: String): Boolean = text.isEmpty() || text.endsWith(' ') || text.endsWith('-')
