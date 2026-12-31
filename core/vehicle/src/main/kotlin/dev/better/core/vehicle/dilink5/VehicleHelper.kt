// Вызовы autoservice (коды 5, 6 и 7, разбор ответа) перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы AutoserviceTransact.kt, HelperDaemon.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.vehicle.dilink5

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import dalvik.system.PathClassLoader
import dev.better.core.shell.helper.HelperSockets
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import kotlin.system.exitProcess

/**
 * Помощник машины под UID shell: читает `autoservice` и исполняет записи из [WriteAction].
 * Отдельный процесс от помощника слотов: сбой одного не задевает другой.
 */
object VehicleHelper {
    private const val TAG = "BetterVehicle"

    @JvmStatic
    fun main(args: Array<String>) {
        val code = try {
            HelperSockets.connect(args).use(::serve)
            0
        } catch (_: IOException) {
            // Лаунчер закрыл соединение: обычное завершение.
            0
        } catch (error: Throwable) {
            Log.e(TAG, "Помощник машины остановлен", error)
            1
        }
        exitProcess(code)
    }

    private fun serve(socket: Socket) {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val output = DataOutputStream(socket.getOutputStream().buffered())
        val car = Car()
        Log.i(TAG, "Помощник подключён: $car")

        while (true) {
            when (val request = input.readUnsignedByte()) {
                VehicleWire.LOOKUP -> {
                    val symbols = VehicleWire.readLookup(input)
                    val found = car.catalog()?.let { known ->
                        symbols.mapNotNull { symbol -> known.find(symbol)?.let { symbol to it } }.toMap()
                    }
                    VehicleWire.writeLookupReply(output, found)
                }
                VehicleWire.READ -> {
                    val addresses = VehicleWire.readRead(input)
                    VehicleWire.writeReadReply(output, car.service()?.let { service -> addresses.map(service::read) })
                }
                VehicleWire.WRITE -> {
                    val write = VehicleWire.readWrite(input)
                    VehicleWire.writeWriteReply(output, write(car.service(), car.catalog(), write))
                }
                else -> throw IOException("Неизвестный запрос помощнику машины: $request")
            }
        }
    }

    /** Служба и адреса прошивки. Чего не нашлось при запуске, ищется снова, когда служба появляется. */
    private class Car {
        private val slot = ServiceSlot(Autoservice::connect, Autoservice::isUsable)
        private var known: Autoservice? = slot.current()?.takeIf { it.isUsable }
        private var catalog: FirmwareCatalog? = FirmwareCatalog.load(SdkClasses::find)

        fun service(): Autoservice? {
            val found = slot.current()?.takeIf { it.isUsable }
            if (found !== known) {
                known = found
                if (catalog == null && found != null) catalog = FirmwareCatalog.load(SdkClasses::find)
                Log.i(TAG, "Служба машины: $this")
            }
            return found
        }

        fun catalog(): FirmwareCatalog? {
            service()
            return catalog
        }

        override fun toString() = "autoservice=${known != null}, адресов в прошивке ${catalog?.size ?: 0}"
    }

    private fun write(service: Autoservice?, catalog: FirmwareCatalog?, write: Pair<WriteAction, Int>?): WriteAnswer {
        if (write == null || service == null) return WriteAnswer.REFUSED
        val (action, value) = write
        // Без каталога записи нет вовсе: адрес другой модели проверить нечем.
        val fid = catalog?.find(action.symbol) ?: return WriteAnswer.NO_ADDRESS
        val status = service.write(action.device, fid, value)
        Log.i(TAG, "Запись $action=$value: ответ $status")
        return if (status >= 1) WriteAnswer.ACCEPTED else WriteAnswer.REFUSED
    }
}

@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
internal class Autoservice(private val binder: IBinder, private val token: String) {

    /** Без имени интерфейса служба отклонит любой вызов: она умерла или ещё поднимается. */
    val isUsable: Boolean get() = binder.isBinderAlive && token.isNotEmpty()

    /** `null`, если вызов не удался. Служебные слова возвращаются как есть, их разбирает [Decode]. */
    fun read(address: SignalAddress): Int? = try {
        call(address.transact, address.device, address.fid, null).let { (status, word) -> word.takeIf { status == 0 } }
    } catch (error: Exception) {
        Log.w("BetterVehicle", "Чтение ${address.device}/${address.fid} не удалось: $error")
        null
    }

    /** 1 и больше — принято, 0 — без действия, меньше нуля — отказ. */
    fun write(device: Int, fid: Int, value: Int): Int = try {
        call(WRITE, device, fid, value).first
    } catch (error: Exception) {
        Log.w("BetterVehicle", "Запись $device/$fid не удалась: $error")
        -1
    }

    private fun call(code: Int, device: Int, fid: Int, value: Int?): Pair<Int, Int?> {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(token)
            data.writeInt(device)
            data.writeInt(fid)
            value?.let(data::writeInt)
            binder.transact(code, data, reply, 0)
            val status = if (reply.dataAvail() >= Int.SIZE_BYTES) reply.readInt() else NO_ANSWER
            return status to if (reply.dataAvail() >= Int.SIZE_BYTES) reply.readInt() else null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    companion object {
        private const val WRITE = 6
        private const val NO_ANSWER = -999

        fun connect(): Autoservice? {
            val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
                .invoke(null, "autoservice") as? IBinder ?: return null
            val token = runCatching { binder.interfaceDescriptor }.getOrNull()
            return Autoservice(binder, token.orEmpty())
        }
    }
}

/**
 * Классы SDK BYD. На одних прошивках они доступны всем, на других лежат
 * внутри системного приложения: оттуда берутся только константы, код не запускается.
 */
internal object SdkClasses {
    private const val HOST_PACKAGE = "com.byd.data.collect"

    /** Запоминается только удача: при раннем старте система о приложении могла ещё не знать. */
    private var hostLoader: ClassLoader? = null

    private fun host(): ClassLoader? = hostLoader ?: runCatching {
        val process = ProcessBuilder("/system/bin/pm", "path", HOST_PACKAGE).start()
        process.inputStream.bufferedReader().readLine()?.removePrefix("package:")?.takeIf { it.endsWith(".apk") }
            ?.let { PathClassLoader(it, ClassLoader.getSystemClassLoader()) }
    }.getOrNull().also { hostLoader = it }

    fun find(name: String): Class<*>? =
        runCatching { Class.forName(name) }.getOrNull() ?: runCatching { host()?.loadClass(name) }.getOrNull()
}
