package dev.better.core.vehicle.dilink5

import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.helper.HelperSockets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket

/** Связь с машиной через [VehicleHelper]. Помощник запускается при первом чтении и поднимается заново после сбоя. */
internal class HelperCarLink(private val shell: ShellCommandExecutor) : CarLink {

    private class Session(private val socket: Socket) : Closeable by socket {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val output = DataOutputStream(socket.getOutputStream().buffered())

        init {
            socket.soTimeout = ANSWER_TIMEOUT_MS
        }
    }

    private val requests = Mutex()
    private var session: Session? = null

    override suspend fun lookup(symbols: List<String>): CarLink.Catalog = exchange(CarLink.Catalog.NoChannel) {
        VehicleWire.writeLookup(it.output, symbols)
        VehicleWire.readLookupReply(it.input)?.let(CarLink.Catalog::Found) ?: CarLink.Catalog.Missing
    }

    override suspend fun read(addresses: List<SignalAddress>): CarLink.Reply = exchange(CarLink.Reply.NoChannel) {
        VehicleWire.writeRead(it.output, addresses)
        VehicleWire.readReadReply(it.input)?.let(CarLink.Reply::Words) ?: CarLink.Reply.NoService
    }

    override suspend fun write(action: WriteAction, value: Int): WriteAnswer = exchange(WriteAnswer.NO_CHANNEL) {
        VehicleWire.writeWrite(it.output, action, value)
        VehicleWire.readWriteReply(it.input)
    }

    /** Запросы идут по одному. Сбой или отмена на середине закрывают соединение: ответ уже не сопоставить. */
    private suspend fun <T> exchange(noChannel: T, block: (Session) -> T): T = requests.withLock {
        val active = session ?: HelperSockets.start(shell, VehicleHelper::class.java.name)?.let(::Session)
            ?.also { session = it } ?: return noChannel
        var isDone = false
        try {
            return runInterruptible(Dispatchers.IO) { block(active) }.also { isDone = true }
        } catch (_: IOException) {
            return noChannel
        } finally {
            if (!isDone) {
                active.close()
                session = null
            }
        }
    }

    private companion object {
        const val ANSWER_TIMEOUT_MS = 10_000
    }
}
