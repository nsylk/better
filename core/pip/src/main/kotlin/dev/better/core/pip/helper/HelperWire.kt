package dev.better.core.pip.helper

import dev.better.core.pip.input.TouchFrame
import dev.better.core.pip.input.TouchPointer
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * Язык лаунчера и помощника. Обе стороны собраны из одного APK, поэтому версии совпадают всегда.
 */
internal object HelperWire {
    sealed interface Request {
        /** Чей это помощник: он следит, видно ли пакет на основном экране. Первый запрос соединения, без ответа. */
        data class WatchHost(val packageName: String) : Request

        /** Ответ приходит с тем же [id]. У касаний ответа нет. */
        data class Launch(val id: Int, val displayId: Int, val packageName: String, val className: String) : Request
        data class HasTask(val id: Int, val displayId: Int, val packageName: String) : Request
        data class Close(val id: Int, val displayId: Int, val packageName: String) : Request

        /** Перенос на основной экран. */
        data class MoveToMain(val id: Int, val displayId: Int, val packageName: String) : Request
        data class Key(val displayId: Int, val keyCode: Int) : Request

        /** Сообщать, нарисовалось ли приложение на дисплее, пока оно не нарисуется. Без ответа. */
        data class WatchDrawn(val displayId: Int) : Request
        data class Touch(val frame: TouchFrame) : Request
    }

    sealed interface Message {
        data class Reply(val id: Int, val status: Status) : Message

        /** Приложение, запущенное на [displayId], исчезло с него. */
        data class TaskGone(val displayId: Int, val packageName: String) : Message

        /** Окно приложения на [displayId] нарисовано или создаётся заново, `null` — узнать не удастся. Только при перемене. */
        data class Drawn(val displayId: Int, val isDrawn: Boolean?) : Message

        /** Лаунчер закрыт другим приложением или снова на экране. Первое сообщение приходит сразу после подключения. */
        data class HostCovered(val isCovered: Boolean) : Message
    }

    enum class Status {
        OK,

        /** Приложения на дисплее нет. */
        NOT_FOUND,

        /** Приложение открылось на основном экране, и перенести его не удалось. */
        STAYED_ON_MAIN,

        /** Система отказала в запуске: нет такого экрана приложения. */
        REJECTED,
        ERROR,
    }

    fun write(out: DataOutputStream, request: Request) {
        when (request) {
            is Request.WatchHost -> {
                out.writeByte(WATCH_HOST)
                out.writeUTF(request.packageName)
            }
            is Request.Launch -> {
                out.header(LAUNCH, request.id, request.displayId, request.packageName)
                out.writeUTF(request.className)
            }
            is Request.HasTask -> out.header(HAS_TASK, request.id, request.displayId, request.packageName)
            is Request.Close -> out.header(CLOSE, request.id, request.displayId, request.packageName)
            is Request.MoveToMain -> out.header(MOVE_TO_MAIN, request.id, request.displayId, request.packageName)
            is Request.Key -> {
                out.writeByte(KEY)
                out.writeInt(request.displayId)
                out.writeInt(request.keyCode)
            }
            is Request.WatchDrawn -> {
                out.writeByte(WATCH_DRAWN)
                out.writeInt(request.displayId)
            }
            is Request.Touch -> {
                out.writeByte(TOUCH)
                out.writeInt(request.frame.displayId)
                out.writeByte(request.frame.action)
                out.writeByte(request.frame.actionIndex)
                out.writeByte(request.frame.pointers.size)
                request.frame.pointers.forEach {
                    out.writeByte(it.id)
                    out.writeFloat(it.x)
                    out.writeFloat(it.y)
                }
            }
        }
        out.flush()
    }

    fun readRequest(input: DataInputStream): Request = when (val type = input.readUnsignedByte()) {
        LAUNCH -> Request.Launch(input.readInt(), input.readInt(), input.readUTF(), input.readUTF())
        HAS_TASK -> Request.HasTask(input.readInt(), input.readInt(), input.readUTF())
        CLOSE -> Request.Close(input.readInt(), input.readInt(), input.readUTF())
        MOVE_TO_MAIN -> Request.MoveToMain(input.readInt(), input.readInt(), input.readUTF())
        KEY -> Request.Key(input.readInt(), input.readInt())
        WATCH_HOST -> Request.WatchHost(input.readUTF())
        WATCH_DRAWN -> Request.WatchDrawn(input.readInt())
        TOUCH -> {
            val displayId = input.readInt()
            val action = input.readUnsignedByte()
            val actionIndex = input.readUnsignedByte()
            val count = input.readUnsignedByte()
            if (count !in 1..TouchFrame.MAX_POINTERS || actionIndex >= count) throw IOException("Повреждено касание")
            Request.Touch(
                TouchFrame(
                    displayId,
                    action,
                    actionIndex,
                    List(count) { TouchPointer(input.readUnsignedByte(), input.readFloat(), input.readFloat()) },
                ),
            )
        }
        else -> throw IOException("Неизвестный запрос помощнику: $type")
    }

    fun write(out: DataOutputStream, message: Message) {
        when (message) {
            is Message.Reply -> {
                out.writeByte(REPLY)
                out.writeInt(message.id)
                out.writeByte(message.status.ordinal)
            }
            is Message.TaskGone -> {
                out.writeByte(TASK_GONE)
                out.writeInt(message.displayId)
                out.writeUTF(message.packageName)
            }
            is Message.Drawn -> {
                out.writeByte(DRAWN)
                out.writeInt(message.displayId)
                out.writeByte(DRAWN_VALUES.indexOf(message.isDrawn))
            }
            is Message.HostCovered -> {
                out.writeByte(HOST_COVERED)
                out.writeBoolean(message.isCovered)
            }
        }
        out.flush()
    }

    fun readMessage(input: DataInputStream): Message = when (val type = input.readUnsignedByte()) {
        REPLY -> Message.Reply(
            input.readInt(),
            Status.entries.getOrNull(input.readUnsignedByte()) ?: throw IOException("Неизвестный ответ помощника"),
        )
        TASK_GONE -> Message.TaskGone(input.readInt(), input.readUTF())
        HOST_COVERED -> Message.HostCovered(input.readBoolean())
        DRAWN -> Message.Drawn(
            input.readInt(),
            input.readUnsignedByte().let { DRAWN_VALUES.getOrElse(it) { throw IOException("Неизвестный признак кадра") } },
        )
        else -> throw IOException("Неизвестное сообщение помощника: $type")
    }

    private fun DataOutputStream.header(type: Int, id: Int, displayId: Int, packageName: String) {
        writeByte(type)
        writeInt(id)
        writeInt(displayId)
        writeUTF(packageName)
    }

    private const val LAUNCH = 1
    private const val HAS_TASK = 2
    private const val CLOSE = 3
    private const val MOVE_TO_MAIN = 4
    private const val KEY = 5
    private const val TOUCH = 6
    private const val WATCH_HOST = 7
    private const val WATCH_DRAWN = 8
    private const val REPLY = 101
    private const val TASK_GONE = 102
    private const val HOST_COVERED = 103
    private const val DRAWN = 104
    private val DRAWN_VALUES = listOf(false, true, null)
}
