package dev.better.core.vehicle.debug

import android.annotation.SuppressLint
import android.os.Binder
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import dev.better.core.vehicle.dilink5.Signal
import java.io.File

/**
 * Служба `autoservice` для эмулятора: отвечает теми же словами, что и машина. Проверяет весь путь
 * с настоящим Binder, помощником и декодерами. Запускается только под root, в релиз не входит.
 *
 * Значения читаются из файла, указанного первым аргументом, в формате `ИМЯ_СИГНАЛА слово`
 * при каждом запросе: файл можно менять на ходу.
 */
object FakeAutoservice {
    private const val DESCRIPTOR = "android.gui.BYDAutoServer"
    private const val LINK_ERROR = 0x0000FFFF

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    @JvmStatic
    fun main(args: Array<String>) {
        val file = File(args.first())
        val byAddress = Signal.entries.filter { it.constant != null }
            .associateBy { Triple(it.decode.transact, it.device, it.constant) }
        val service = object : Binder() {
            override fun getInterfaceDescriptor(): String = DESCRIPTOR

            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code == IBinder.INTERFACE_TRANSACTION) {
                    reply?.writeString(DESCRIPTOR)
                    return true
                }
                data.enforceInterface(DESCRIPTOR)
                val signal = byAddress[Triple(code, data.readInt(), data.readInt())]
                reply?.writeInt(0)
                reply?.writeInt(signal?.let { values(file)[it.name] } ?: LINK_ERROR)
                return true
            }
        }
        Looper.prepareMainLooper()
        Class.forName("android.os.ServiceManager")
            .getMethod("addService", String::class.java, IBinder::class.java)
            .invoke(null, "autoservice", service)
        println("autoservice: готово, ${byAddress.size} сигналов")
        Looper.loop()
    }

    private fun values(file: File): Map<String, Int> =
        file.readLines().map { it.substringBefore('#').trim().split(Regex("\\s+")) }.filter { it.size == 2 }
            .associate { (name, word) ->
                name to if (word.endsWith("f")) word.dropLast(1).toFloat().toRawBits() else word.toInt()
            }
}
