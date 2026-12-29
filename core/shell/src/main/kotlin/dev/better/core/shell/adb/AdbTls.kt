// Переход соединения ADB на TLS перенесён из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файл AdbTls.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.shell.adb

import android.annotation.SuppressLint
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

/**
 * TLS для порта беспроводной отладки. Сертификат adbd самоподписанный и проверке не поддаётся,
 * поэтому подключение разрешено только к 127.0.0.1: на другом конце может быть лишь эта машина.
 */
internal object AdbTls {
    private const val ALIAS = "better"

    fun upgrade(plain: Socket, keys: AdbKeys): Socket {
        check(plain.inetAddress.isLoopbackAddress) { "TLS без проверки допустим только для loopback" }
        val context = SSLContext.getInstance("TLSv1.3")
        context.init(arrayOf(keyManager(keys.privateKey, keys.certificate)), arrayOf(TRUST_LOCAL), SecureRandom())
        val tls = context.socketFactory
            .createSocket(plain, plain.inetAddress.hostAddress, plain.port, true) as SSLSocket
        tls.startHandshake()
        return tls
    }

    private fun keyManager(key: PrivateKey, certificate: X509Certificate) = object : X509ExtendedKeyManager() {
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
        override fun getCertificateChain(alias: String?) = arrayOf(certificate)
        override fun getPrivateKey(alias: String?) = key
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    }

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private val TRUST_LOCAL = object : X509ExtendedTrustManager() {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?, socket: Socket?) = Unit
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?, engine: SSLEngine?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?, socket: Socket?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?, engine: SSLEngine?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
