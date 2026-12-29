package dev.better.core.design.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import kotlin.math.roundToInt

/** Тумблер 64 × 36 dp в зоне нажатия 88 × 56 dp. */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = BetterTheme.colors
    val track by animateColorAsState(if (checked) colors.selected else colors.control, tween(BetterMotion.STATE), label = "track")
    val knob by animateDpAsState(if (checked) 28.dp else 0.dp, tween(BetterMotion.STATE), label = "knob")
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(
                value = checked,
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .size(88.dp, 56.dp)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.size(64.dp, 36.dp).background(track, CircleShape).padding(4.dp)) {
            Box(
                Modifier
                    .offset(x = knob)
                    .size(28.dp)
                    .background(if (checked) colors.onSelected else colors.mute, CircleShape),
            )
        }
    }
}

/** Выбор одного из нескольких коротких значений. */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    enabled: Boolean = true,
    text: @Composable (T) -> String,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.segment)
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .background(colors.control, shape)
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SameTextScale {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    Modifier
                        .weight(1f)
                        .selectable(
                            selected = isSelected,
                            interactionSource = null,
                            indication = null,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(option) },
                        )
                        .background(if (isSelected) colors.selected else Color.Transparent, shape)
                        .widthIn(min = 56.dp)
                        .height(height)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text(option),
                        style = if (isSelected) BetterTheme.type.strong else BetterTheme.type.body,
                        color = if (isSelected) colors.onSelected else colors.ink,
                    )
                }
            }
        }
    }
}

/** Значение с кнопками «меньше» и «больше». На границе диапазона кнопка гаснет. */
@Composable
fun Stepper(
    value: String,
    onDecrease: (() -> Unit)?,
    onIncrease: (() -> Unit)?,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
    width: Dp = 196.dp,
) {
    Row(
        modifier.width(width),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(BetterIcon.MINUS, decreaseLabel, { onDecrease?.invoke() }, enabled = onDecrease != null, repeating = true)
        Text(value, style = BetterTheme.type.strong)
        IconButton(BetterIcon.PLUS, increaseLabel, { onIncrease?.invoke() }, enabled = onIncrease != null, repeating = true)
    }
}

/** Ползунок 0–100. Работает и касанием в любой точке, и перетаскиванием. */
@Composable
fun PercentSlider(
    percent: Int,
    onChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = BetterTheme.colors
    val currentOnChange by rememberUpdatedState(onChange)
    Box(
        modifier
            .height(56.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(percent.toFloat(), 0f..100f)
                setProgress { currentOnChange(it.roundToInt().coerceIn(0, 100)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { currentOnChange((it.x / size.width * 100).roundToInt().coerceIn(0, 100)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    currentOnChange((change.position.x / size.width * 100).roundToInt().coerceIn(0, 100))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(12.dp).drawBehind {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(colors.control, cornerRadius = radius)
                drawRoundRect(colors.selected, size = Size(size.width * percent / 100f, size.height), cornerRadius = radius)
            },
        )
        Box(
            Modifier
                .align(BiasAlignment(percent / 50f - 1f, 0f))
                .softShadow(CircleShape, 8.dp, Color.Black.copy(alpha = 0.35f), 2.dp)
                .size(36.dp)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = BetterTheme.colors
    Row(
        modifier
            .background(colors.control, CircleShape)
            .height(56.dp)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BetterIcon.SEARCH, tint = colors.mute)
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            textStyle = BetterTheme.type.body.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.accentInk),
            singleLine = true,
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(placeholder, color = colors.mute)
                    field()
                }
            },
        )
    }
}
