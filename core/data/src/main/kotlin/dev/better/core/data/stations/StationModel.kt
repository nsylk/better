package dev.better.core.data.stations

import java.time.Instant

/** Словарь типов и статусов согласован с OCPI. */
data class StationStatus(
    val id: String,
    val operator: String,
    /** Имя, которое задал владелец. */
    val customName: String?,
    val connectors: List<Connector>,
    val lastUpdated: Instant,
    /** `null`, если оператор не отдаёт координаты: расстояние и маршрут тогда недоступны. */
    val position: GeoPoint? = null,
    val name: String = id,
) {
    val displayName: String get() = customName ?: name
    val freeCount: Int get() = connectors.count { it.status == ConnectorStatus.FREE }
    val totalCount: Int get() = connectors.size
    val hasFree: Boolean get() = freeCount > 0

    /** Все коннекторы не на связи. */
    val isOffline: Boolean get() = connectors.isEmpty() || connectors.all { it.status == ConnectorStatus.OFFLINE }
}

data class Connector(val type: ConnectorType, val powerKw: Float, val status: ConnectorStatus)

enum class ConnectorType(val isDc: Boolean) {
    GBT_DC(true),
    GBT_AC(false),
    CCS2(true),
    TYPE2(false),
    CHADEMO(true),
}

enum class ConnectorStatus { FREE, BUSY, OFFLINE }

data class GeoPoint(val latitude: Double, val longitude: Double)
