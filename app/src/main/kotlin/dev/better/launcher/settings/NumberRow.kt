package dev.better.launcher.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import java.math.BigDecimal

/**
 * Характеристика, которую вводят с клавиатуры: значение с карандашом, по касанию — поле и галочка «Готово».
 *
 * @param isEditing поле открыто. Открытым бывает одно на весь экран, поэтому помнит о нём экран
 * @param enabled выключен во время движения: клавиатура отвлекает
 * @param onDone `null` — остаётся прежнее число
 * @param onReset значение изменено вручную, и его можно вернуть
 */
@Composable
fun NumberRow(
    label: String,
    value: BigDecimal,
    unit: String,
    rules: NumberRules,
    isEditing: Boolean,
    onEdit: () -> Unit,
    onDone: (BigDecimal?) -> Unit,
    onReset: (() -> Unit)? = null,
    enabled: Boolean = true,
    last: Boolean = false,
) {
    val initial = rules.text(value)
    if (!isEditing || !enabled) {
        SettingRow(label, last = last, gap = 8.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                onReset?.let {
                    IconButton(BetterIcon.RESET, stringResource(R.string.reset_value, label), it, enabled = enabled)
                }
                ValueButton(label, "$initial\u00A0$unit", enabled, onEdit)
            }
        }
        return
    }
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    // Нажали «Готово» на клавиатуре раньше времени: подсказка держится до следующей цифры.
    var isRefused by remember { mutableStateOf(false) }
    val entry = rules.entry(text.text)
    val canFinish = entry is NumberEntry.Valid || entry == NumberEntry.Empty
    val isWrong = entry == NumberEntry.OutOfRange || (isRefused && !canFinish)
    val finish = {
        when (entry) {
            NumberEntry.Empty -> onDone(null)
            is NumberEntry.Valid -> onDone(entry.number)
            NumberEntry.Unfinished, NumberEntry.OutOfRange -> isRefused = true
        }
    }
    BackHandler { onDone(null) }
    OnKeyboardHidden { onDone(null) }
    SettingRow(
        if (isWrong) stringResource(R.string.number_range, rules.text(rules.from), rules.text(rules.to)) else label,
        Modifier.aboveKeyboard(),
        last = last,
        labelColor = if (isWrong) BetterTheme.colors.warnInk else BetterTheme.colors.ink,
        gap = 8.dp,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(label, text, unit, finish) { typed ->
                rules.typed(typed.text)?.let {
                    if (it != text.text) isRefused = false
                    text = typed.copy(text = it)
                }
            }
            IconButton(BetterIcon.CHECK, stringResource(R.string.done), finish, selected = true, enabled = canFinish)
        }
    }
}

@Composable
private fun ValueButton(label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = rememberInteraction()
    val shape = RoundedCornerShape(BetterTheme.radii.button)
    val description = stringResource(R.string.change_value, label, value)
    Row(
        Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .press(interaction, onClick, enabled)
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.control, shape)
            .height(56.dp)
            .padding(start = 20.dp, end = 18.dp)
            .semantics { contentDescription = description },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(value, Modifier.clearAndSetSemantics {}, style = BetterTheme.type.strong)
        Icon(BetterIcon.PENCIL, size = 24.dp, tint = BetterTheme.colors.mute)
    }
}

@Composable
private fun Field(
    label: String,
    text: TextFieldValue,
    unit: String,
    onDone: () -> Unit,
    onChange: (TextFieldValue) -> Unit,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.button)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier
            .background(colors.control, shape)
            .border(2.dp, colors.accentInk, shape)
            .height(56.dp)
            .padding(start = 20.dp, end = 18.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        BasicTextField(
            text,
            onChange,
            Modifier
                .width(IntrinsicSize.Min)
                .focusRequester(focus)
                .semantics { contentDescription = label },
            textStyle = BetterTheme.type.strong.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.accentInk),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
        Text(unit, color = colors.mute)
    }
}

/** «Назад» при открытой клавиатуре достаётся ей, а не полю: оно узнаёт об этом по тому, что клавиатура ушла. */
@Composable
private fun OnKeyboardHidden(action: () -> Unit) {
    val isShown = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var wasShown by remember { mutableStateOf(false) }
    LaunchedEffect(isShown) {
        if (isShown) wasShown = true else if (wasShown) action()
    }
}
