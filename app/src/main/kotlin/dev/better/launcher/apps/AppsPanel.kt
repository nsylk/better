package dev.better.launcher.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.SearchField
import dev.better.core.design.component.SheetHeader
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.pages.bleedBottom
import dev.better.launcher.settings.matching
import dev.better.launcher.shell.AppsMenu
import dev.better.launcher.shell.Panel
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.ShortcutIcon
import dev.better.launcher.ui.shortcutLabel

interface AppsActions {
    fun close()
    fun launch(app: ComponentRef)
    fun addShortcut(app: ComponentRef)
    fun setAdding(on: Boolean)
    fun openMenu(menu: AppsMenu?)

    /** Ярлык [id] встаёт на место ярлыка [toPlaceOf]. По номерам нельзя: часть ярлыков может быть скрыта. */
    fun move(id: String, toPlaceOf: String)
}

private val CELL_HEIGHT = 124.dp
/** Поле панели приложений. */
private val PANEL_PADDING = 24.dp
private const val COLUMNS = 7

/** Ключ ячейки в сетке: у ярлыка и приложения из общего списка компонент может совпадать. */
private fun keyOf(shortcut: ShortcutItem) = "shortcut:${shortcut.id}"
private fun keyOf(app: InstalledApp) = "app:${app.component}"

/** Приложения, у которых ярлыка ещё нет. */
fun List<InstalledApp>.withoutShortcuts(shortcuts: List<ShortcutItem>): List<InstalledApp> {
    val taken = shortcuts.mapTo(mutableSetOf()) { it.component }
    return filter { it.component !in taken }
}

/**
 * Список приложений: сверху ярлыки, под линией все приложения по алфавиту.
 *
 * @param canEdit ввод текста и перетаскивание, выключены во время движения
 * @param popup меню по удержанию: получает место ячейки внутри панели
 */
@Composable
fun BoxScope.AppsPanel(
    panel: Panel.Apps,
    shortcuts: List<ShortcutItem>,
    apps: List<InstalledApp>?,
    canEdit: Boolean,
    actions: AppsActions,
    popup: @Composable BoxScope.(AppsMenu, anchor: Rect) -> Unit,
) {
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    if (!canEdit && searching) searching = false
    val anchors = remember { mutableStateMapOf<String, Rect>() }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Column(Modifier.fillMaxSize().onGloballyPositioned { root = it }, Arrangement.spacedBy(12.dp)) {
        SheetHeader(
            stringResource(if (panel.adding) R.string.add_shortcut else R.string.apps_title),
            stringResource(R.string.action_close),
            actions::close,
            leading = {
                if (panel.adding) {
                    IconButton(BetterIcon.CHEVRON_LEFT, stringResource(R.string.action_back), { actions.setAdding(false) })
                }
            },
            actions = {
                if (searching) {
                    SearchField(query, { query = it }, stringResource(R.string.search), Modifier.width(360.dp))
                } else if (canEdit) {
                    IconButton(BetterIcon.SEARCH, stringResource(R.string.search), { searching = true })
                }
            },
        )
        val offered = remember(apps, shortcuts, panel.adding) {
            if (panel.adding) apps?.withoutShortcuts(shortcuts) else apps
        }
        val found = remember(offered, query, searching) { offered?.matching(if (searching) query else "") }
        SameTextScale {
            Grid(
                shortcuts = shortcuts,
                showShortcuts = !panel.adding && !(searching && query.isNotBlank()),
                apps = found,
                selected = panel.menu,
                canDrag = canEdit,
                onAppClick = { if (panel.adding) actions.addShortcut(it.component) else actions.launch(it.component) },
                actions = actions,
                onPlaced = { key, coordinates ->
                    root?.takeIf { it.isAttached }?.let { anchors[key] = it.localBoundingBoxOf(coordinates) }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }

    panel.menu?.let { menu ->
        val key = when (menu) {
            is AppsMenu.Shortcut -> "shortcut:${menu.id}"
            is AppsMenu.App -> "app:${menu.component}"
        }
        // Тап мимо меню закрывает его и ничего не запускает.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { actions.openMenu(null) } })
        anchors[key]?.let { popup(menu, it) }
    }
}

@Composable
private fun Grid(
    shortcuts: List<ShortcutItem>,
    showShortcuts: Boolean,
    apps: List<InstalledApp>?,
    selected: AppsMenu?,
    canDrag: Boolean,
    onAppClick: (InstalledApp) -> Unit,
    actions: AppsActions,
    onPlaced: (String, LayoutCoordinates) -> Unit,
    modifier: Modifier,
) {
    val state = rememberLazyGridState()
    val drag = remember { ShortcutDrag() }
    val currentShortcuts by rememberUpdatedState(shortcuts)
    LazyVerticalGrid(
        GridCells.Fixed(COLUMNS),
        modifier.bleedBottom(PANEL_PADDING).fillMaxHeight(),
        state = state,
        contentPadding = PaddingValues(bottom = PANEL_PADDING),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showShortcuts) {
            itemsIndexed(shortcuts, key = { _, item -> keyOf(item) }) { index, item ->
                Cell(
                    shortcutLabel(item),
                    isSelected = selected == AppsMenu.Shortcut(item.id),
                    onClick = { actions.launch(item.component) },
                    modifier = Modifier
                        .animateItem()
                        .alpha(if (drag.from == index) 0.4f else 1f)
                        .selectedBorder(drag.target == index && drag.from != index, BetterTheme.radii.card)
                        .onGloballyPositioned { onPlaced(keyOf(item), it) },
                    gestures = Modifier.shortcutGestures(item, state, drag, canDrag, { currentShortcuts }, actions),
                ) { ShortcutIcon(item) }
            }
            item(key = "add") { AddCell { actions.setAdding(true) } }
            item(key = "line", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(9.dp).bottomLine(BetterTheme.colors.line))
            }
            item(key = "gap", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.height(3.dp)) }
        }
        when {
            apps == null -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { Spinner() }
            }

            apps.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.nothing_found),
                    Modifier.fillMaxWidth().padding(24.dp),
                    color = BetterTheme.colors.mute,
                    align = TextAlign.Center,
                )
            }

            else -> items(apps, key = { keyOf(it) }) { app ->
                Cell(
                    app.label,
                    isSelected = selected == AppsMenu.App(app.component),
                    onClick = { onAppClick(app) },
                    onLongClick = { actions.openMenu(AppsMenu.App(app.component)) },
                    modifier = Modifier.onGloballyPositioned { onPlaced(keyOf(app), it) },
                ) { AppIcon(app.component, size = 72.dp) }
            }
        }
    }
}

/** Перетаскивание ярлыка: откуда и над каким местом палец сейчас. */
private class ShortcutDrag {
    var from by mutableIntStateOf(NONE)
    var target by mutableIntStateOf(NONE)

    fun reset() {
        from = NONE
        target = NONE
    }

    companion object {
        const val NONE = -1
    }
}

/** Удержание открывает меню. Если палец после этого двинулся, меню закрывается и ярлык едет за ним. */
private fun Modifier.shortcutGestures(
    item: ShortcutItem,
    grid: LazyGridState,
    drag: ShortcutDrag,
    canDrag: Boolean,
    shortcuts: () -> List<ShortcutItem>,
    actions: AppsActions,
): Modifier = pointerInput(item.id, canDrag) {
    var position = Offset.Zero
    var travelled = 0f
    detectDragGesturesAfterLongPress(
        onDragStart = { start ->
            position = start
            travelled = 0f
            actions.openMenu(AppsMenu.Shortcut(item.id))
        },
        onDragEnd = {
            val list = shortcuts()
            val moved = list.getOrNull(drag.from)
            val place = list.getOrNull(drag.target)
            if (moved != null && place != null && moved != place) actions.move(moved.id, place.id)
            drag.reset()
        },
        onDragCancel = { drag.reset() },
    ) { change, amount ->
        change.consume()
        position += amount
        travelled += amount.getDistance()
        if (!canDrag || travelled < viewConfiguration.touchSlop) return@detectDragGesturesAfterLongPress
        if (drag.from < 0) {
            actions.openMenu(null)
            drag.from = shortcuts().indexOfFirst { it.id == item.id }
        }
        val visible = grid.layoutInfo.visibleItemsInfo
        val own = visible.firstOrNull { it.key == keyOf(item) } ?: return@detectDragGesturesAfterLongPress
        val finger = own.offset.toOffset() + position
        val over = visible.firstOrNull { Rect(it.offset.toOffset(), it.size.toSize()).contains(finger) }
        drag.target = shortcuts().indexOfFirst { keyOf(it) == over?.key }.takeIf { it >= 0 } ?: drag.from
    }
}

@Composable
private fun Cell(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** Жесты внутри нажатия: удержание забирает касание себе, и отпускание уже не запускает приложение. */
    gestures: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val radius = BetterTheme.radii.card
    val interaction = rememberInteraction()
    Column(
        modifier
            .press(interaction, onClick, onLongClick = onLongClick)
            .then(gestures)
            .pressEffect(interaction, RoundedCornerShape(radius))
            .background(if (isSelected) BetterTheme.colors.card else Color.Transparent, RoundedCornerShape(radius))
            .selectedBorder(isSelected, radius)
            .fillMaxWidth()
            .height(CELL_HEIGHT),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        icon()
        Text(label, Modifier.widthIn(max = 144.dp), BetterTheme.type.caption, align = TextAlign.Center)
    }
}

@Composable
private fun AddCell(onClick: () -> Unit) {
    val mute = BetterTheme.colors.mute
    val interaction = rememberInteraction()
    val name = stringResource(R.string.add_shortcut)
    val shape = RoundedCornerShape(72.dp * BetterTheme.radii.tileFraction)
    Column(
        Modifier
            .press(interaction, onClick)
            .semantics { contentDescription = name }
            .pressEffect(interaction, RoundedCornerShape(BetterTheme.radii.card))
            .fillMaxWidth()
            .height(CELL_HEIGHT),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.border(2.dp, BetterTheme.colors.line, shape).size(72.dp), Alignment.Center) {
            Icon(BetterIcon.PLUS, size = 32.dp, tint = mute)
        }
        Text(stringResource(R.string.apps_add), style = BetterTheme.type.caption, color = mute)
    }
}
