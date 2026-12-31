package dev.better.core.data.connectivity

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.SystemClock
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Состояние сетей из системных событий: видны и переключения из штатной шторки.
 *
 * Состояние берётся из самого события, а не переспрашивается. Сразу после включения машины Android 12 на вопрос
 * о Wi-Fi не успевает ответить и молча отдаёт «выключен», а новых событий потом нет: ошибка осталась бы навсегда.
 */
class SystemConnectivityRepository(
    private val context: Context,
    scope: CoroutineScope,
    shell: ShellCommandExecutor,
) : ShellConnectivityRepository(shell) {

    private val wifiManager = context.getSystemService(WifiManager::class.java)
    private val bluetoothAdapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    override val wifi: StateFlow<RadioState> =
        observe(scope, WifiManager.WIFI_STATE_CHANGED_ACTION, WifiManager.EXTRA_WIFI_STATE, ::wifiState) {
            wifiManager?.wifiState
        }

    override val bluetooth: StateFlow<RadioState> =
        observe(scope, BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothAdapter.EXTRA_STATE, ::bluetoothState) {
            bluetoothAdapter?.state
        }

    /** @param ask вопрос системе, только если события не было. Последнее событие о Wi-Fi она хранит сама. */
    private fun observe(
        scope: CoroutineScope,
        action: String,
        extra: String,
        parse: (Int?) -> RadioState,
        ask: () -> Int?,
    ): StateFlow<RadioState> {
        val filter = IntentFilter(action)
        return callbackFlow {
            val hasEvent = AtomicBoolean()
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    hasEvent.set(true)
                    trySend(parse(intent.state(extra)))
                }
            }
            if (context.registerReceiver(receiver, filter) == null) {
                launch {
                    val answer = trustedAnswer(SystemClock::elapsedRealtime, ask)
                    // Пока спрашивали, пришло событие: оно новее ответа.
                    if (!hasEvent.get()) send(parse(answer))
                }
            }
            awaitClose { context.unregisterReceiver(receiver) }
        }.conflate().flowOn(Dispatchers.Default)
            .stateIn(scope, SharingStarted.Eagerly, parse(context.registerReceiver(null, filter)?.state(extra)))
    }

    private fun Intent.state(extra: String): Int? = getIntExtra(extra, NO_STATE).takeIf { it != NO_STATE }

    internal companion object {
        private const val NO_STATE = -1

        /** Система ждёт своего ответа 4 с и потом отдаёт «выключен», не говоря, что это отказ. */
        const val LONGEST_HONEST_ANSWER_MS = 3_000L
        const val ASK_AGAIN_MS = 5_000L

        /** Слишком долгому ответу верить нельзя: вопрос повторяется, до этого состояние неизвестно. */
        suspend fun trustedAnswer(elapsedMs: () -> Long, ask: () -> Int?): Int? {
            while (true) {
                val askedAt = elapsedMs()
                val answer = ask()
                if (elapsedMs() - askedAt < LONGEST_HONEST_ANSWER_MS) return answer
                delay(ASK_AGAIN_MS)
            }
        }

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
