package dev.better.core.data.settings

import kotlinx.serialization.Serializable

/** Виджет слота. Четыре показывают то же, что боковые страницы. */
@Serializable
enum class SlotWidget { MUSIC, CHARGE, STATIONS, WEATHER, VEHICLE }

@Serializable
enum class WidgetMode {
    /** Набор листается. */
    CAROUSEL,

    /** Всегда виден [WidgetSettings.current], выбирают его из всех, а не только из включённых. */
    SINGLE,
}

/** Какой слот занят виджетами, хранит `SlotsConfig.widgetSlot`: им управляет `SlotController`. */
@Serializable
data class WidgetSettings(
    /** Состав и порядок карусели. */
    val items: List<Toggleable<SlotWidget>> = SlotWidget.entries.map { Toggleable(it, enabled = true) },
    val mode: WidgetMode = WidgetMode.CAROUSEL,
    /** Закреплённый виджет. В карусели — страница, на которой остановились, всегда из включённых. */
    val current: SlotWidget = SlotWidget.MUSIC,
    /** Пакет выбранного источника музыки. Меняется через `MediaRepository.select`. */
    val player: String? = null,
    /** «Играть после сна»: музыка, которая играла перед сном машины, включается сама. */
    val resumeMusic: Boolean = false,
) {
    val enabledItems: List<SlotWidget> get() = items.filter { it.enabled }.map { it.item }

    /** Виджеты, которые можно увидеть в слоте. */
    val reachable: List<SlotWidget> get() = if (mode == WidgetMode.SINGLE) listOf(current) else enabledItems
}
