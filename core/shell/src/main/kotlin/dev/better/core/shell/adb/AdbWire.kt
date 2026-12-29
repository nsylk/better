package dev.better.core.shell.adb

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Пакет протокола ADB: заголовок из шести слов и данные. */
internal class AdbPacket(
    val command: Int,
    val arg0: Int,
    val arg1: Int,
    val payload: ByteArray = EMPTY,
) {
    override fun toString(): String = "${AdbWire.nameOf(command)}($arg0, $arg1, ${payload.size} Б)"

    private companion object {
        val EMPTY = ByteArray(0)
    }
}

/** Чтение и запись пакетов. Описание протокола: `packages/modules/adb/protocol.txt` в AOSP. */
internal object AdbWire {
    const val CNXN = 0x4e584e43
    const val AUTH = 0x48545541
    const val STLS = 0x534c5453
    const val OPEN = 0x4e45504f
    const val OKAY = 0x59414b4f
    const val CLSE = 0x45534c43
    const val WRTE = 0x45545257

    const val AUTH_TOKEN = 1
    const val AUTH_SIGNATURE = 2
    const val AUTH_PUBLIC_KEY = 3

    /** Первая версия протокола: контрольная сумма обязательна в обе стороны. */
    const val VERSION = 0x01000000
    const val MAX_PAYLOAD = 256 * 1024
    private const val HEADER_SIZE = 24

    fun write(output: OutputStream, packet: AdbPacket) {
        val buffer = ByteBuffer.allocate(HEADER_SIZE + packet.payload.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(packet.command)
            .putInt(packet.arg0)
            .putInt(packet.arg1)
            .putInt(packet.payload.size)
            .putInt(checksum(packet.payload))
            .putInt(packet.command.inv())
            .put(packet.payload)
        output.write(buffer.array())
        output.flush()
    }

    fun read(input: InputStream): AdbPacket {
        val header = ByteBuffer.wrap(readExactly(input, HEADER_SIZE)).order(ByteOrder.LITTLE_ENDIAN)
        val command = header.int
        val arg0 = header.int
        val arg1 = header.int
        val size = header.int
        val sum = header.int
        if (header.int != command.inv()) throw IOException("Повреждён заголовок пакета ADB")
        if (size !in 0..MAX_PAYLOAD) throw IOException("Недопустимый размер пакета ADB: $size")
        val payload = readExactly(input, size)
        if (checksum(payload) != sum) throw IOException("Не сошлась контрольная сумма пакета ADB")
        return AdbPacket(command, arg0, arg1, payload)
    }

    fun nameOf(command: Int): String =
        ByteBuffer.allocate(Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putInt(command).array()
            .toString(Charsets.US_ASCII)

    private fun checksum(payload: ByteArray): Int = payload.sumOf { it.toInt() and 0xff }

    private fun readExactly(input: InputStream, size: Int): ByteArray {
        val bytes = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(bytes, offset, size - offset)
            if (read < 0) throw EOFException("Соединение ADB закрыто")
            offset += read
        }
        return bytes
    }
}

/** Разбор ответа службы `shell,v2`: блоки «тип, длина, данные», последний блок — код завершения. */
internal class ShellV2Decoder {
    private var pending = ByteArray(0)
    private val text = java.io.ByteArrayOutputStream()

    var exitCode: Int? = null
        private set

    val output: String get() = text.toByteArray().toString(Charsets.UTF_8)

    fun feed(chunk: ByteArray) {
        val data = pending + chunk
        var offset = 0
        while (data.size - offset >= BLOCK_HEADER) {
            val id = data[offset].toInt()
            val size = ByteBuffer.wrap(data, offset + 1, Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).int
            if (size < 0) throw IOException("Повреждён ответ shell")
            if (data.size - offset - BLOCK_HEADER < size) break
            val start = offset + BLOCK_HEADER
            when (id) {
                STDOUT, STDERR -> if (text.size() < MAX_OUTPUT) text.write(data, start, size)
                EXIT -> if (size > 0) exitCode = data[start].toInt() and 0xff
            }
            offset = start + size
        }
        pending = data.copyOfRange(offset, data.size)
    }

    private companion object {
        const val STDOUT = 1
        const val STDERR = 2
        const val EXIT = 3
        const val BLOCK_HEADER = 5
        const val MAX_OUTPUT = 1024 * 1024
    }
}
