package dev.better.launcher.menu

import dev.better.core.data.settings.MenuItem

/** Состав меню после подгонки под высоту рабочей области. */
data class MenuLayout(
    val showWeather: Boolean,
    val showCharge: Boolean,
    val networks: Networks,
    val sections: List<MenuItem>,
) {
    enum class Networks { HIDDEN, SEPARATE, COLLAPSED }

    companion object {
        /** Разделы, которые открывают страницу или приложение. */
        val SECTION_ITEMS = listOf(
            MenuItem.VEHICLE,
            MenuItem.STATIONS,
            MenuItem.DESTINATIONS,
            MenuItem.PHONE,
            MenuItem.CAMERAS,
            MenuItem.SCREEN_OFF,
        )

        /** Четвёртый раздел не помещается ни при каком наполнении рабочей области в 632 dp. */
        const val MAX_SECTIONS = 3

        private const val GAP = 12
        private const val CAPSULE_PADDING = 16
        private const val BUTTON = 56
        private const val BUTTON_GAP = 4
        private const val CLOCK = 46
        private const val STATUS_PADDING = 20
        private const val STATUS_GAP = 6
        private const val WEATHER = 44
        private const val CHARGE = 78

        /**
         * Сети сворачиваются в одну кнопку, когда не помещаются. Если окно ниже обычного,
         * сначала уходит погода, затем последние разделы.
         */
        fun of(enabled: List<MenuItem>, heightDp: Int): MenuLayout {
            val sections = enabled.filter { it in SECTION_ITEMS }.take(MAX_SECTIONS)
            val hasNetworks = MenuItem.CONNECTIVITY in enabled
            val full = MenuLayout(
                showWeather = MenuItem.WEATHER in enabled,
                showCharge = MenuItem.CHARGE in enabled,
                networks = if (hasNetworks) Networks.SEPARATE else Networks.HIDDEN,
                sections = sections,
            )
            val collapsed = if (hasNetworks) full.copy(networks = Networks.COLLAPSED) else full
            val compact = collapsed.copy(showWeather = false)
            val candidates = listOf(full, collapsed, compact) +
                sections.indices.reversed().map { compact.copy(sections = sections.take(it)) }
            return candidates.firstOrNull { it.heightDp <= heightDp } ?: candidates.last()
        }

        private fun buttons(count: Int) =
            if (count == 0) 0 else CAPSULE_PADDING + count * BUTTON + (count - 1) * BUTTON_GAP
    }

    val heightDp: Int
        get() {
            val status = STATUS_PADDING + CLOCK +
                (if (showWeather) STATUS_GAP + WEATHER else 0) + (if (showCharge) STATUS_GAP + CHARGE else 0)
            val capsules = listOf(
                status,
                buttons(
                    when (networks) {
                        Networks.HIDDEN -> 0
                        Networks.SEPARATE -> 2
                        Networks.COLLAPSED -> 1
                    },
                ),
                buttons(sections.size),
                buttons(2),
            ).filter { it > 0 }
            return capsules.sum() + GAP * (capsules.size - 1)
        }
}
