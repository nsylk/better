package dev.better.core.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import dev.better.core.data.stations.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Место машины через `LocationManager`: сервисов Google на ГУ нет. Точность до полукилометра
 * достаточна для погоды и расстояний, поэтому обновления редкие.
 */
class LocationSource(private val context: Context, scope: CoroutineScope) {

    private val manager = context.getSystemService(LocationManager::class.java)
    private val permissionCheck = MutableStateFlow(0)

    /** `null`, пока места нет: нет разрешения или спутников. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val position: StateFlow<GeoPoint?> =
        permissionCheck.flatMapLatest { updates() }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(30_000), null)

    /** Разрешение выдано: подписаться заново. */
    fun onPermissionGranted() {
        permissionCheck.update { it + 1 }
    }

    @SuppressLint("MissingPermission")
    private fun updates(): Flow<GeoPoint?> = callbackFlow {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            trySend(null)
            awaitClose()
            return@callbackFlow
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(location.toPoint())
            }

            // До Android 11 у этих методов нет реализации по умолчанию: без них приложение падает.
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Нужен только Android 10")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        val providers = manager.allProviders.filter { it != LocationManager.PASSIVE_PROVIDER }
        trySend(providers.mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.time }?.toPoint())
        providers.forEach {
            manager.requestLocationUpdates(it, MIN_INTERVAL_MS, MIN_DISTANCE_M, listener, Looper.getMainLooper())
        }
        awaitClose { manager.removeUpdates(listener) }
    }

    private fun Location.toPoint() = GeoPoint(latitude, longitude)

    private companion object {
        const val MIN_INTERVAL_MS = 60_000L
        const val MIN_DISTANCE_M = 500f
    }
}
