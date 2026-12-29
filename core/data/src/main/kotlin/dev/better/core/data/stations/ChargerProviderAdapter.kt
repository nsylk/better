package dev.better.core.data.stations

import android.content.Intent
import android.net.Uri

/**
 * Один оператор зарядных станций.
 *
 * TODO: реальные адаптеры операторов. В первой версии подключён только [MockChargerProvider].
 */
interface ChargerProviderAdapter {
    val operatorId: String

    /** Пустой [stationIds] означает «всё, что оператор готов показать рядом». */
    suspend fun fetch(stationIds: List<String>): Result<List<StationStatus>>

    /** Маршрут до станции: `geo:` или приложение оператора. `null`, если координат нет. */
    fun navigationIntent(station: StationStatus): Intent? = station.position?.let { point ->
        val coordinates = "${point.latitude},${point.longitude}"
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:$coordinates?q=$coordinates(${Uri.encode(station.displayName)})"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
