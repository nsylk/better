package dev.better.launcher.apps

import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.SettingsRepository
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Правки списка ярлыков. Чистые функции, чтобы порядок и сбросы проверялись тестами. */
internal object ShortcutList {

    fun List<ShortcutItem>.edited(id: String, change: (ShortcutItem) -> ShortcutItem): List<ShortcutItem> =
        map { if (it.id == id) change(it) else it }

    /** Повторный ярлык того же приложения не создаётся. */
    fun List<ShortcutItem>.added(component: ComponentRef): List<ShortcutItem> {
        if (any { it.component == component }) return this
        val ids = map { it.id }.toSet()
        val base = component.packageName
        val id = generateSequence(0) { it + 1 }
            .map { if (it == 0) base else "$base-$it" }
            .first { it !in ids }
        return this + ShortcutItem(id, component)
    }

    /** Ярлык [id] встаёт на место [toPlaceOf]. */
    fun List<ShortcutItem>.moved(id: String, toPlaceOf: String): List<ShortcutItem> {
        val from = indexOfFirst { it.id == id }
        val to = indexOfFirst { it.id == toPlaceOf }
        if (from < 0 || to < 0 || from == to) return this
        return toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Возвращает убранный ярлык на прежнее место. */
    fun List<ShortcutItem>.restored(item: ShortcutItem, index: Int): List<ShortcutItem> =
        if (any { it.id == item.id }) this else toMutableList().apply { add(index.coerceIn(0, size), item) }

    fun ShortcutItem.withLabel(label: String): ShortcutItem =
        copy(customLabel = label.trim().take(MAX_LABEL).ifEmpty { null })

    /** Одноцветной бывает только картинка с прозрачным фоном, у системной иконки это выключается. */
    fun ShortcutItem.withIcon(icon: IconSource): ShortcutItem =
        copy(icon = icon, isMonochromeTint = isMonochromeTint && icon != IconSource.SystemDefault)

    const val MAX_LABEL = 40
}

class ShortcutsEditor(
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    /** Показать «Ярлык убран» с возвратом. */
    private val onRemoved: (undo: () -> Unit) -> Unit,
) {
    private val current get() = settings.settings.value.shortcuts

    private fun update(change: (List<ShortcutItem>) -> List<ShortcutItem>) {
        scope.launch { settings.update { it.copy(shortcuts = change(it.shortcuts)) } }
    }

    fun find(id: String): ShortcutItem? = current.firstOrNull { it.id == id }

    fun add(component: ComponentRef) = update { with(ShortcutList) { it.added(component) } }

    fun rename(id: String, label: String) = edit(id) { with(ShortcutList) { it.withLabel(label) } }

    fun setIcon(id: String, icon: IconSource) = edit(id) { with(ShortcutList) { it.withIcon(icon) } }

    fun setMonochrome(id: String, on: Boolean) = edit(id) { it.copy(isMonochromeTint = on) }

    fun move(id: String, toPlaceOf: String) = update { with(ShortcutList) { it.moved(id, toPlaceOf) } }

    fun remove(id: String) {
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return
        val item = current[index]
        update { list -> list.filterNot { it.id == id } }
        onRemoved { update { with(ShortcutList) { it.restored(item, index) } } }
    }

    private fun edit(id: String, change: (ShortcutItem) -> ShortcutItem) =
        update { with(ShortcutList) { it.edited(id, change) } }
}
