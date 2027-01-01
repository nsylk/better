// Поиск порта по mDNS и чтение service.adb.tls.port перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файл AdbRestoreSystem.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.shell.adb

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

internal class AndroidWirelessDebugging(private val context: Context) : WirelessDebugging {

    override val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override val missingPermission: String?
        get() = Manifest.permission.WRITE_SECURE_SETTINGS.takeIf {
            context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }

    private val networks = context.getSystemService(ConnectivityManager::class.java)

    override val hasWifi: Boolean get() = currentWifi() != null

    private fun currentWifi(): Long? = wifiNetworks().lastOrNull()?.networkHandle

    @Suppress("DEPRECATION")
    private fun wifiNetworks(): List<Network> = networks?.run {
        allNetworks.filter { getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }.orEmpty()

    /**
     * Точная примета — адрес точки доступа, по нему же помнит сети и система. Android отдаёт его только вместе с геопозицией.
     * Грубая — адреса внутри сети: у разных телефонов они могут совпасть.
     */
    override fun networkMarks(): List<String> {
        val links = wifiNetworks().lastOrNull()?.let { networks?.getLinkProperties(it) } ?: return emptyList()
        val gateways = links.routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway?.hostAddress }
        val subnets = links.linkAddresses.filter { it.address is Inet4Address }
            .map { "${it.address.hostAddress?.substringBeforeLast('.')}/${it.prefixLength}" }
        val servers = links.dnsServers.mapNotNull { it.hostAddress }
        return listOfNotNull(
            accessPoint()?.let { "ap $it" },
            "net ${(gateways + subnets + servers).map { it.substringBefore('%') }.sorted().joinToString(" ")}",
        )
    }

    @Suppress("DEPRECATION")
    private fun accessPoint(): String? = try {
        context.getSystemService(WifiManager::class.java)?.connectionInfo?.bssid?.lowercase()?.takeIf { it != HIDDEN_ADDRESS }
    } catch (error: SecurityException) {
        Log.i(TAG, "Адрес точки доступа закрыт: $error")
        null
    }

    override val wifi: Flow<WifiLink> = combine(wifiSwitch(), wifiNetwork(), ::WifiLink)
        .conflate()
        .catch { error ->
            Log.w(TAG, "События Wi-Fi недоступны", error)
            emit(WifiLink(isOn = true, network = currentWifi()))
        }

    /** Выключатель берётся из последнего события: на прямой вопрос Android 12 сразу после включения отвечает неверно. */
    private fun wifiSwitch(): Flow<Boolean> = callbackFlow {
        fun isOn(intent: Intent?) = when (intent?.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)) {
            WifiManager.WIFI_STATE_DISABLED, WifiManager.WIFI_STATE_DISABLING -> false
            else -> true
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(isOn(intent))
            }
        }
        trySend(isOn(context.registerReceiver(receiver, IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION))))
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private fun wifiNetwork(): Flow<Long?> = callbackFlow {
        trySend(currentWifi())
        // Обе функции система вызывает по очереди в одном своём потоке.
        val callback = object : ConnectivityManager.NetworkCallback() {
            private val known = mutableListOf<Long>()

            override fun onAvailable(network: Network) {
                known -= network.networkHandle
                known += network.networkHandle
                trySend(known.last())
            }

            override fun onLost(network: Network) {
                known -= network.networkHandle
                trySend(known.lastOrNull())
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        networks?.registerNetworkCallback(request, callback)
        awaitClose { networks?.unregisterNetworkCallback(callback) }
    }

    override val isEnabled: Boolean
        get() = Settings.Global.getInt(context.contentResolver, SETTING, 0) == 1

    override fun setEnabled(enabled: Boolean): Boolean = try {
        Settings.Global.putInt(context.contentResolver, SETTING, if (enabled) 1 else 0)
    } catch (error: SecurityException) {
        Log.w(TAG, "Беспроводная отладка не переключается", error)
        false
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    override fun knownPort(): Int? = runCatching {
        val value = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            .invoke(null, "service.adb.tls.port") as? String
        value?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    }.getOrNull()

    override suspend fun discoverPort(timeoutMs: Long): Int? =
        withTimeoutOrNull(timeoutMs) { ports().firstOrNull() }

    private fun ports() = callbackFlow {
        val manager = context.getSystemService(NsdManager::class.java)
        // Система отклоняет второй запрос адреса, пока не завершён первый.
        val isResolving = AtomicBoolean()

        val resolve = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) = isResolving.set(false)

            @Suppress("DEPRECATION")
            override fun onServiceResolved(info: NsdServiceInfo) {
                if (isThisDevice(info.host)) trySend(info.port) else isResolving.set(false)
            }
        }
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String, error: Int) {
                close()
            }

            @Suppress("DEPRECATION")
            override fun onServiceFound(info: NsdServiceInfo) {
                if (isResolving.compareAndSet(false, true)) manager.resolveService(info, resolve)
            }

            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onServiceLost(info: NsdServiceInfo) = Unit
        }
        manager.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, discovery)
        awaitClose { runCatching { manager.stopServiceDiscovery(discovery) } }
    }

    /** В той же сети может отлаживаться телефон или другая машина. */
    private fun isThisDevice(host: InetAddress?): Boolean = host != null && (
        host.isLoopbackAddress || runCatching { NetworkInterface.getByInetAddress(host) != null }.getOrDefault(false)
        )

    override suspend fun isListening(port: Int): Boolean = runInterruptible(Dispatchers.IO) {
        runCatching {
            Socket().use { it.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), CONNECT_MS) }
        }.isSuccess
    }

    private companion object {
        const val TAG = "BetterAdb"
        const val SETTING = "adb_wifi_enabled"
        const val CONNECT_MS = 500

        /** Так Android отвечает, когда геопозиция не разрешена. */
        const val HIDDEN_ADDRESS = "02:00:00:00:00:00"
    }
}
