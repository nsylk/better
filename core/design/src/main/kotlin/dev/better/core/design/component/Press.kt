package dev.better.core.design.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import dev.better.core.design.theme.BetterMotion

/** Отклик на нажатие: элемент сжимается до 97 % и темнеет. Рябь не используется. */
fun Modifier.pressEffect(interaction: MutableInteractionSource, shape: Shape): Modifier = composed {
    val pressed by interaction.pressedAsState()
    val progress by animateFloatAsState(if (pressed) 1f else 0f, tween(BetterMotion.PRESS), label = "press")
    graphicsLayer {
        val scale = 1f - 0.03f * progress
        scaleX = scale
        scaleY = scale
    }.drawWithContent {
        drawContent()
        if (progress > 0f) {
            drawOutline(shape.createOutline(size, layoutDirection, this), Color.Black.copy(alpha = 0.16f * progress))
        }
    }
}

/** Нажатие без визуального отклика: отклик рисует [pressEffect] на видимой части элемента. */
fun Modifier.press(
    interaction: MutableInteractionSource,
    onClick: () -> Unit,
    enabled: Boolean = true,
    label: String? = null,
    role: Role? = Role.Button,
    onLongClick: (() -> Unit)? = null,
): Modifier = if (onLongClick == null) {
    clickable(interaction, indication = null, enabled = enabled, onClickLabel = label, role = role, onClick = onClick)
} else {
    combinedClickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        onClickLabel = label,
        role = role,
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

/**
 * Нажат ли элемент. Решает последнее событие, а не счёт нажатий и отмен, как в библиотеке: при пачке касаний на
 * занятом процессоре очередь событий теряет старые, и с потерянной отменой элемент остался бы нажатым навсегда.
 */
@Composable
fun InteractionSource.pressedAsState(): State<Boolean> {
    val pressed = remember(this) { mutableStateOf(false) }
    LaunchedEffect(this) {
        interactions.collect { if (it is PressInteraction) pressed.value = it is PressInteraction.Press }
    }
    return pressed
}

@Composable
fun rememberInteraction(): MutableInteractionSource = remember { MutableInteractionSource() }
