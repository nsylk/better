package dev.better.core.vehicle.dilink5

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** Язык лаунчера и помощника машины: запрос и сразу ответ, по одному. */
internal object VehicleWire {
    const val LOOKUP = 1
    const val READ = 2
    const val WRITE = 3

    const val STATUS_OK = 0
    const val STATUS_NO_SERVICE = 1
    const val STATUS_NO_CATALOG = 2

    /** Больше сигналов за раз не бывает: защита от повреждённого запроса. */
    const val MAX_ITEMS = 256

    fun writeLookup(out: DataOutputStream, symbols: List<String>) {
        out.writeByte(LOOKUP)
        out.writeShort(symbols.size)
        symbols.forEach(out::writeUTF)
        out.flush()
    }

    fun readLookup(input: DataInputStream): List<String> = List(size(input)) { input.readUTF() }

    fun writeLookupReply(out: DataOutputStream, fids: Map<String, Int>?) {
        out.writeByte(if (fids == null) STATUS_NO_CATALOG else STATUS_OK)
        if (fids != null) {
            out.writeShort(fids.size)
            fids.forEach { (symbol, fid) ->
                out.writeUTF(symbol)
                out.writeInt(fid)
            }
        }
        out.flush()
    }

    fun readLookupReply(input: DataInputStream): Map<String, Int>? {
        if (input.readUnsignedByte() != STATUS_OK) return null
        return buildMap { repeat(size(input)) { put(input.readUTF(), input.readInt()) } }
    }

    fun writeRead(out: DataOutputStream, addresses: List<SignalAddress>) {
        out.writeByte(READ)
        out.writeShort(addresses.size)
        addresses.forEach {
            out.writeByte(it.transact)
            out.writeInt(it.device)
            out.writeInt(it.fid)
        }
        out.flush()
    }

    fun readRead(input: DataInputStream): List<SignalAddress> = List(size(input)) {
        val transact = input.readUnsignedByte()
        if (transact != Decode.INT && transact != Decode.FLOAT) throw IOException("Недопустимый вызов: $transact")
        SignalAddress(device = input.readInt(), fid = input.readInt(), transact = transact)
    }

    /** [words] равен `null`, если службы `autoservice` нет. */
    fun writeReadReply(out: DataOutputStream, words: List<Int?>?) {
        out.writeByte(if (words == null) STATUS_NO_SERVICE else STATUS_OK)
        if (words != null) {
            out.writeShort(words.size)
            words.forEach {
                out.writeBoolean(it != null)
                out.writeInt(it ?: 0)
            }
        }
        out.flush()
    }

    fun readReadReply(input: DataInputStream): List<Int?>? {
        if (input.readUnsignedByte() != STATUS_OK) return null
        return List(size(input)) {
            val isPresent = input.readBoolean()
            input.readInt().takeIf { isPresent }
        }
    }

    fun writeWrite(out: DataOutputStream, action: WriteAction, value: Int) {
        out.writeByte(WRITE)
        out.writeByte(action.ordinal)
        out.writeInt(value)
        out.flush()
    }

    /** `null` для действия или значения вне списка: помощник такую запись не исполняет. */
    fun readWrite(input: DataInputStream): Pair<WriteAction, Int>? {
        val action = WriteAction.entries.getOrNull(input.readUnsignedByte())
        val value = input.readInt()
        return if (action != null && action.allows(value)) action to value else null
    }

    fun writeWriteReply(out: DataOutputStream, answer: WriteAnswer) {
        out.writeByte(answer.ordinal)
        out.flush()
    }

    fun readWriteReply(input: DataInputStream): WriteAnswer =
        WriteAnswer.entries.getOrNull(input.readUnsignedByte()) ?: throw IOException("Неизвестный ответ на запись")

    private fun size(input: DataInputStream): Int =
        input.readUnsignedShort().also { if (it > MAX_ITEMS) throw IOException("Слишком длинный запрос: $it") }
}
