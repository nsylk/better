package dev.better.core.shell.adb

import java.io.Closeable
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Сторона adbd из протокола ADB: проверяет подпись по-настоящему, как это делает Android,
 * и отвечает на `shell,v2,raw`. Отправляет ответ мелкими кусками, чтобы проверить сборку блоков.
 */
internal class FakeAdbd(
    private val secure: Boolean = true,
    private val acceptNewKeys: Boolean = true,
    /** Порт беспроводной отладки: требует TLS и знакомый ключ в сертификате. */
    private val tlsKeys: List<AdbKeys>? = null,
    port: Int = 0,
    private val shell: (String) -> Reply = { Reply(0, "") },
) : Closeable {

    class Reply(val exitCode: Int?, val output: String, val hang: Boolean = false)

    private val server = ServerSocket(port, 8, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = server.localPort

    val commands = CopyOnWriteArrayList<String>()
    @Volatile
    var onTcpip: () -> Unit = {}
    val trustedKeys = CopyOnWriteArrayList<String>()
    val closedStreams = CopyOnWriteArrayList<Int>()
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: IOException) {
                    break
                }
                sockets += socket
                thread(isDaemon = true) { runCatching { serve(socket) }.also { socket.close() } }
            }
        }
    }

    fun dropConnections() = sockets.forEach { it.close() }

    override fun close() {
        server.close()
        dropConnections()
    }

    private fun serve(plain: Socket) {
        check(AdbWire.read(plain.getInputStream()).command == AdbWire.CNXN)
        val socket = if (tlsKeys != null) startTls(plain, tlsKeys) ?: return else plain
        val input = socket.getInputStream()
        val output = socket.getOutputStream()
        if (tlsKeys == null && secure && !authorize(socket)) return
        AdbWire.write(output, AdbPacket(AdbWire.CNXN, AdbWire.VERSION, 4096, "device::".toByteArray()))

        var nextRemote = 100
        while (true) {
            val packet = AdbWire.read(input)
            when (packet.command) {
                AdbWire.OPEN -> {
                    val service = packet.payload.toString(Charsets.UTF_8).trimEnd('\u0000')
                    val command = service.removePrefix("shell,v2,raw:")
                    if (service.startsWith("tcpip:")) {
                        commands += service
                        onTcpip()
                        // adbd перезапускается, не попрощавшись.
                        return
                    }
                    val remote = nextRemote++
                    commands += command
                    AdbWire.write(output, AdbPacket(AdbWire.OKAY, remote, packet.arg0))
                    val reply = shell(command)
                    if (reply.hang) continue
                    val blocks = block(1, reply.output.toByteArray()) +
                        (reply.exitCode?.let { block(3, byteArrayOf(it.toByte())) } ?: ByteArray(0))
                    blocks.toList().chunked(7).forEach {
                        AdbWire.write(output, AdbPacket(AdbWire.WRTE, remote, packet.arg0, it.toByteArray()))
                    }
                    AdbWire.write(output, AdbPacket(AdbWire.CLSE, remote, packet.arg0))
                }
                AdbWire.CLSE -> closedStreams += packet.arg0
            }
        }
    }

    private fun startTls(plain: Socket, trusted: List<AdbKeys>): Socket? {
        AdbWire.write(plain.getOutputStream(), AdbPacket(AdbWire.STLS, AdbWire.VERSION, 0))
        check(AdbWire.read(plain.getInputStream()).command == AdbWire.STLS)
        val own = AdbKeys.loadOrCreate(java.io.File.createTempFile("adbd", ".key").also { it.delete() })
        val store = java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("adbd", own.privateKey, charArrayOf(), arrayOf(own.certificate))
        }
        val managers = javax.net.ssl.KeyManagerFactory.getInstance("SunX509").apply { init(store, charArrayOf()) }
        val acceptAll = object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, type: String?) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, type: String?) = Unit
            override fun getAcceptedIssuers() = emptyArray<java.security.cert.X509Certificate>()
        }
        val context = javax.net.ssl.SSLContext.getInstance("TLSv1.3")
        context.init(managers.keyManagers, arrayOf(acceptAll), null)
        val tls = context.socketFactory.createSocket(plain, null, plain.port, true) as javax.net.ssl.SSLSocket
        tls.useClientMode = false
        tls.needClientAuth = true
        tls.startHandshake()
        // Как настоящий adbd: решает открытый ключ клиента, а не издатель сертификата.
        val presented = tls.session.peerCertificates.first().publicKey
        return tls.takeIf { trusted.any { it.certificate.publicKey == presented } }
    }

    private fun authorize(socket: Socket): Boolean {
        val token = ByteArray(20) { (it * 7 + 1).toByte() }
        val challenge = AdbPacket(AdbWire.AUTH, AdbWire.AUTH_TOKEN, 0, token)
        AdbWire.write(socket.getOutputStream(), challenge)
        val signature = AdbWire.read(socket.getInputStream())
        check(signature.arg0 == AdbWire.AUTH_SIGNATURE)
        if (trustedKeys.any { verifies(it, token, signature.payload) }) return true

        AdbWire.write(socket.getOutputStream(), challenge)
        val key = AdbWire.read(socket.getInputStream())
        check(key.arg0 == AdbWire.AUTH_PUBLIC_KEY)
        if (!acceptNewKeys) return false
        trustedKeys += key.payload.toString(Charsets.UTF_8).trimEnd('\u0000')
        return true
    }

    /** Токен — это готовый SHA-1, поэтому подпись проверяется возведением в степень и сравнением хвоста. */
    private fun verifies(line: String, token: ByteArray, signature: ByteArray): Boolean {
        val struct = ByteBuffer.wrap(Base64.getDecoder().decode(line.substringBefore(' ')))
            .order(ByteOrder.LITTLE_ENDIAN)
        val words = struct.int
        struct.int
        val modulus = BigInteger(1, ByteArray(words * 4).also { struct.get(it) }.reversedArray())
        struct.position(struct.position() + words * 4)
        val exponent = BigInteger.valueOf(struct.int.toLong())
        val block = BigInteger(1, signature).modPow(exponent, modulus).toByteArray()
        return block.first() == 1.toByte() && block.takeLast(token.size) == token.toList()
    }

    private fun block(id: Int, data: ByteArray): ByteArray =
        ByteBuffer.allocate(5 + data.size).order(ByteOrder.LITTLE_ENDIAN).put(id.toByte()).putInt(data.size).put(data)
            .array()
}
