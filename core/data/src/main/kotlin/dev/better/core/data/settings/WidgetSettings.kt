package dev.better.core.data.settings

import kotlinx.serialization.Serializable

/** Виджет слота. Четыре показывают то же, что боковые страницы. */
@Serializable
enum class SlotWidget { MUSIC, CHARGE, STATIONS, VEHICLE, WEATHER }

@Serializable
enum class WidgetMode {
    /** Набор листается. */
    CAROUSEL,

    /** Всегда виден [WidgetSettings.current]. */
    SINGLE,
}

/** Какой слот занят виджетами, хранит `SlotsConfig.widgetSlot`: им управляет `SlotController`. */
@Serializable
data class WidgetSettings(
    /** Состав и порядок карусели. */
    val items: List<Toggleable<SlotWidget>> = SlotWidget.entries.map { Toggleable(it, enabled = true) },
    val mode: WidgetMode = WidgetMode.CAROUSEL,
    /** Закреплённый виджет, а в карусели — страница, на которой остановились. Всегда из включённых. */
    val current: SlotWidget = SlotWidget.MUSIC,
    /** Пакет выбранного источника музыки. Меняется через `MediaRepository.select`. */
    val player: String? = null,
    /** «Продолжать после включения»: музыка, которая играла перед сном машины, включается сама. */
    val resumeMusic: Boolean = false,
) {
    val enabledItems: List<SlotWidget> get() = items.filter { it.enabled }.map { it.item }
}
