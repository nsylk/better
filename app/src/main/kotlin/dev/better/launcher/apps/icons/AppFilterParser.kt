package dev.better.launcher.apps.icons

import dev.better.core.shell.ComponentRef
import org.xmlpull.v1.XmlPullParser

/** Содержимое `appfilter.xml`: какая картинка набора подходит какому приложению. */
data class AppFilter(
    val byComponent: Map<ComponentRef, String>,
    /** Все картинки в порядке файла, без повторов. */
    val drawables: List<String>,
) {
    /** Точное совпадение или любая картинка того же пакета: экран запуска у приложений иногда меняется. */
    fun match(component: ComponentRef): String? =
        byComponent[component] ?: byComponent.entries.firstOrNull { it.key.packageName == component.packageName }?.value

    /** Без записей, для которых в наборе нет картинки: иначе на экране выбора были бы пустые ячейки. */
    fun withExisting(exists: (String) -> Boolean): AppFilter {
        val real = drawables.filterTo(LinkedHashSet(), exists)
        return AppFilter(byComponent.filterValues { it in real }, real.toList())
    }
}

/**
 * Разбирает элементы `<item component="ComponentInfo{pkg/cls}" drawable="name"/>`.
 *
 * `iconback`, `iconmask`, `iconupon` и календарь в первой версии не поддерживаются.
 * Битые записи в наборах встречаются часто, поэтому пропускаются молча.
 */
object AppFilterParser {

    fun parse(parser: XmlPullParser): AppFilter {
        val byComponent = LinkedHashMap<ComponentRef, String>()
        val drawables = LinkedHashSet<String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val drawable = parser.getAttributeValue(null, "drawable")?.trim()?.takeIf(DRAWABLE::matches) ?: continue
            drawables += drawable
            component(parser.getAttributeValue(null, "component"))?.let { byComponent.putIfAbsent(it, drawable) }
        }
        return AppFilter(byComponent, drawables.toList())
    }

    internal fun component(raw: String?): ComponentRef? {
        val body = raw?.trim()?.removePrefix(PREFIX)?.removeSuffix("}") ?: return null
        return ComponentRef.parse(body)
    }

    private const val PREFIX = "ComponentInfo{"
    private val DRAWABLE = Regex("[a-zA-Z0-9_]+")
}
