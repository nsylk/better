package dev.better.core.data.connectivity

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Состояние сетей из системных событий: видны и переключения из штатной шторки. Систему спрашивает фоновый поток. */
class SystemConnectivityRepository(
    private val context: Context,
    scope: CoroutineScope,
    shell: ShellCommandExecutor,
) : ShellConnectivityRepository(shell) {

    private val wifiManager = context.getSystemService(WifiManager::class.java)
    private val bluetoothAdapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    override val wifi: StateFlow<RadioState> =
        observe(scope, WifiManager.WIFI_STATE_CHANGED_ACTION) { wifiState(wifiManager?.wifiState) }

    override val bluetooth: StateFlow<RadioState> =
        observe(scope, BluetoothAdapter.ACTION_STATE_CHANGED) { bluetoothState(bluetoothAdapter?.state) }

    private fun observe(scope: CoroutineScope, action: String, read: () -> RadioState): StateFlow<RadioState> =
        callbackFlow<Unit> {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    trySend(Unit)
                }
            }
            context.registerReceiver(receiver, IntentFilter(action))
            trySend(Unit)
            awaitClose { context.unregisterReceiver(receiver) }
        }.conflate().map { read() }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, read())

    internal companion object {
        fun wifiState(state: Int?): RadioState = when (state) {
            WifiManager.WIFI_STATE_ENABLED -> RadioState.ON
            WifiManager.WIFI_STATE_DISABLED -> RadioState.OFF
            WifiManager.WIFI_STATE_ENABLING, WifiManager.WIFI_STATE_DISABLING -> RadioState.TURNING
            else -> RadioState.UNKNOWN
        }

        fun bluetoothState(state: Int?): RadioState = when (state) {
            BluetoothAdapter.STATE_ON -> RadioState.ON
            BluetoothAdapter.STATE_OFF -> RadioState.OFF
            BluetoothAdapter.STATE_TURNING_ON, BluetoothAdapter.STATE_TURNING_OFF -> RadioState.TURNING
            else -> RadioState.UNKNOWN
        }
    }
}
