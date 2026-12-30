package dev.better.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import kotlinx.coroutines.delay

enum class ButtonKind { PRIMARY, SECONDARY }

/** Широкая кнопка с подписью. [trailing] — значение приглушённым весом, например расстояние. */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: BetterIcon? = null,
    kind: ButtonKind = ButtonKind.PRIMARY,
    trailing: String? = null,
    height: Dp = 64.dp,
    enabled: Boolean = true,
    /** Ждёт ответа: дуга на месте [icon], ширина прежняя, повторный тап ничего не делает. */
    pending: Boolean = false,
    /** Боковые поля. Кнопке во всю ширину хватает меньших: подпись стоит по центру. */
    sidePadding: Dp = 24.dp,
) {
    val colors = BetterTheme.colors
    val effects = BetterTheme.effects
    val shape = RoundedCornerShape(if (BetterTheme.radii.pill >= 32.dp) height / 2 else BetterTheme.radii.pill)
    val primary = kind == ButtonKind.PRIMARY
    val interaction = rememberInteraction()
    val glow = if (primary && !colors.isLight && enabled) 0.40f * effects.glow else 0f
    val style = if (height >= 64.dp) BetterTheme.type.action else BetterTheme.type.strong
    CompositionLocalProvider(LocalContentColor provides if (primary) colors.onPrimary else colors.ink) {
        Row(
            modifier
                .alpha(if (enabled) 1f else 0.45f)
                .softShadow(shape, 26.dp, colors.primary.copy(alpha = glow.coerceAtMost(1f)))
                .press(interaction, onClick, enabled && !pending)
                .pressEffect(interaction, shape)
                .background(if (primary) colors.primary else colors.control, shape)
                .height(height)
                .padding(horizontal = sidePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                pending -> Spinner(size = 24.dp, strokeWidth = 3.dp, color = LocalContentColor.current)
                icon != null -> Icon(icon)
            }
            Text(text, style = style)
            trailing?.let {
                Text(
                    it,
                    style = style.copy(fontWeight = FontWeight.Medium),
                    color = LocalContentColor.current.copy(alpha = 0.8f),
                )
            }
        }
    }
}

/** Квадратная кнопка с иконкой, зона нажатия равна видимому размеру. */
@Composable
fun IconButton(
    icon: BetterIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    iconSize: Dp = 24.dp,
    selected: Boolean = false,
    enabled: Boolean = true,
    background: Color? = null,
    /** Удержание показывает [label] под кнопкой. */
    hint: Boolean = false,
    /** Удержание повторяет нажатие: шаг значения. */
    repeating: Boolean = false,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.button)
    val interaction = rememberInteraction()
    var hintVisible by remember { mutableStateOf(false) }
    if (hintVisible) {
        val pressed by interaction.collectIsPressedAsState()
        if (!pressed) hintVisible = false
        Hint(label, below = size + 12.dp)
    }
    if (repeating) RepeatWhilePressed(interaction, enabled, onClick)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .press(interaction, onClick, enabled, onLongClick = if (hint) ({ hintVisible = true }) else null)
            .pressEffect(interaction, shape)
            .background(background ?: if (selected) colors.selected else colors.control, shape)
            .size(size)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, size = iconSize, tint = if (selected) colors.onSelected else colors.ink)
    }
}

/** Первое нажатие обрабатывает сама кнопка, повтор начинается через полсекунды. */
@Composable
private fun RepeatWhilePressed(interaction: InteractionSource, enabled: Boolean, onClick: () -> Unit) {
    val pressed by interaction.collectIsPressedAsState()
    val current by rememberUpdatedState(onClick)
    LaunchedEffect(pressed, enabled) {
        if (!pressed || !enabled) return@LaunchedEffect
        delay(REPEAT_AFTER_MS)
        while (true) {
            current()
            delay(REPEAT_EVERY_MS)
        }
    }
}

private const val REPEAT_AFTER_MS = 500L
private const val REPEAT_EVERY_MS = 150L

/** Подпись кнопки, видна, пока её держат. */
@Composable
private fun Hint(text: String, below: Dp) {
    val colors = BetterTheme.colors
    val offset = with(LocalDensity.current) { IntOffset(0, below.roundToPx()) }
    Popup(alignment = Alignment.TopCenter, offset = offset) {
        Text(
            text,
            Modifier
                .background(colors.popup, RoundedCornerShape(BetterTheme.radii.chip))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            style = BetterTheme.type.caption,
            color = colors.ink,
        )
    }
}
