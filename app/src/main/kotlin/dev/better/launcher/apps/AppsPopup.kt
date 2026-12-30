package dev.better.launcher.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.design.component.Switch
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.settings.RenameField
import dev.better.launcher.settings.aboveKeyboard
import dev.better.launcher.settings.wholeRowSwitch
import dev.better.launcher.ui.shortcutLabel

/**
 * Меню рядом с ячейкой: справа от неё, а если там нет места — слева. По вертикали не выходит за панель.
 */
@Composable
fun PopupMenu(anchor: Rect, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.sheet)
    Column(
        modifier
            // При переименовании меню целиком остаётся над клавиатурой.
            .imePadding()
            .layout { measurable, constraints ->
                val gap = 12.dp.roundToPx()
                val placeable = measurable.measure(Constraints(maxHeight = constraints.maxHeight))
                val right = anchor.right.toInt() + gap
                val x = if (right + placeable.width <= constraints.maxWidth) {
                    right
                } else {
                    (anchor.left.toInt() - gap - placeable.width).coerceAtLeast(0)
                }
                val y = (anchor.top.toInt() + 8.dp.roundToPx())
                    .coerceIn(0, (constraints.maxHeight - placeable.height).coerceAtLeast(0))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(x, y) }
            }
            .softShadow(shape, BetterTheme.effects.shadow)
            .background(colors.popup, shape)
            .border(1.dp, colors.sheetBorder, shape)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .width(344.dp)
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        content = content,
    )
}

@Composable
fun PopupItem(
    text: String,
    icon: BetterIcon,
    onClick: () -> Unit,
    color: Color = BetterTheme.colors.ink,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(16.dp)
    val interaction = rememberInteraction()
    Row(
        Modifier
            .press(interaction, onClick)
            .pressEffect(interaction, shape)
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, size = 26.dp, tint = color)
        Text(text, Modifier.weight(1f), color = color)
        trailing()
    }
}

interface ShortcutMenuActions {
    fun rename(label: String)
    fun pickImage()
    fun openIconPacks()
    fun setMonochrome(on: Boolean)
    fun resetIcon()
    fun remove()
}

/**
 * Меню ярлыка.
 *
 * @param canType выключен во время движения: клавиатура отвлекает
 * @param canPickImage в системе есть чем выбрать картинку, иначе пункта нет
 */
@Composable
fun ShortcutMenu(
    shortcut: ShortcutItem,
    anchor: Rect,
    canType: Boolean,
    canPickImage: Boolean,
    actions: ShortcutMenuActions,
) {
    var renaming by remember(shortcut.id) { mutableStateOf(false) }
    val label = shortcutLabel(shortcut)
    PopupMenu(anchor) {
        if (renaming && canType) {
            RenameField(label, Modifier.padding(4.dp).aboveKeyboard()) {
                renaming = false
                actions.rename(it)
            }
            return@PopupMenu
        }
        if (canType) PopupItem(stringResource(R.string.shortcut_rename), BetterIcon.PENCIL, { renaming = true })
        if (canPickImage) PopupItem(stringResource(R.string.shortcut_own_image), BetterIcon.IMAGE, actions::pickImage)
        PopupItem(stringResource(R.string.shortcut_icon_pack), BetterIcon.ICON_PACK, actions::openIconPacks) {
            Icon(BetterIcon.CHEVRON_RIGHT, tint = BetterTheme.colors.mute)
        }
        val canTint = shortcut.icon != IconSource.SystemDefault
        val monochrome = stringResource(R.string.shortcut_monochrome)
        Row(
            Modifier
                .wholeRowSwitch(shortcut.isMonochromeTint, canTint, actions::setMonochrome)
                .fillMaxWidth()
                .height(60.dp)
                .padding(start = 16.dp, end = 4.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            Icon(BetterIcon.MONOCHROME, size = 26.dp)
            Text(monochrome, Modifier.weight(1f))
            Switch(
                shortcut.isMonochromeTint,
                actions::setMonochrome,
                monochrome,
                Modifier.clearAndSetSemantics {},
                enabled = canTint,
            )
        }
        PopupItem(stringResource(R.string.shortcut_reset), BetterIcon.RESET, actions::resetIcon)
        PopupItem(
            stringResource(R.string.shortcut_remove),
            BetterIcon.TRASH,
            actions::remove,
            color = BetterTheme.colors.danger,
        )
    }
}

/** Меню приложения из общего списка. */
@Composable
fun AppMenu(anchor: Rect, onAddShortcut: () -> Unit, onToSmall: () -> Unit, onToLarge: () -> Unit) {
    PopupMenu(anchor) {
        PopupItem(stringResource(R.string.add_shortcut), BetterIcon.PIN, onAddShortcut)
        PopupItem(stringResource(R.string.to_small_slot), BetterIcon.LAYOUT, onToSmall)
        PopupItem(stringResource(R.string.to_large_slot), BetterIcon.SPLIT, onToLarge)
    }
}
