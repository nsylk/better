package dev.better.launcher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.IconButton
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R

/** Поле имени с галочкой. Пустое имя возвращает исходное. Клавиатура не закрывает ни поле, ни галочку. */
@Composable
fun RenameField(initial: String, modifier: Modifier = Modifier, onDone: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // Сама система прокручивает список только до строки текста: низ поля и галочка остались бы под клавиатурой.
    val view = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    LaunchedEffect(keyboard, size) {
        val margin = with(density) { 12.dp.toPx() }
        view.bringIntoView(Rect(0f, -margin, size.width.toFloat(), size.height + margin))
    }
    Row(modifier.bringIntoViewRequester(view).onSizeChanged { size = it }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .background(BetterTheme.colors.control, RoundedCornerShape(BetterTheme.radii.segment))
                .height(56.dp)
                .padding(horizontal = 18.dp),
            Alignment.CenterStart,
        ) {
            BasicTextField(
                value,
                { value = it },
                Modifier.focusRequester(focus),
                textStyle = BetterTheme.type.body.copy(color = BetterTheme.colors.ink),
                cursorBrush = SolidColor(BetterTheme.colors.accentInk),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(value.text) }),
            )
        }
        IconButton(BetterIcon.CHECK, stringResource(R.string.done), { onDone(value.text) }, selected = true)
    }
}
