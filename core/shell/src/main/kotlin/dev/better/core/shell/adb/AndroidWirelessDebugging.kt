// Поиск порта по mDNS и чтение service.adb.tls.port перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файл AdbRestoreSystem.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.shell.adb

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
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

    override val hasWifi: Boolean
        get() {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
            @Suppress("DEPRECATION")
            return manager.allNetworks.any {
                manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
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
    }
}
