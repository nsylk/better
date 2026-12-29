package dev.better.core.shell.adb

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Самоподписанный сертификат вокруг ключа ADB. Беспроводная отладка узнаёт лаунчер по самому
 * ключу, сертификат для неё только обёртка: срок, имя и издателя adbd не проверяет.
 *
 * Собран вручную, чтобы не тянуть в приложение библиотеку сертификатов ради одного файла.
 */
internal object AdbCertificate {

    private const val INTEGER = 0x02
    private const val BIT_STRING = 0x03
    private const val NULL = 0x05
    private const val OBJECT_ID = 0x06
    private const val UTF8 = 0x0c
    private const val GENERALIZED_TIME = 0x18
    private const val SEQUENCE = 0x30
    private const val SET = 0x31
    private const val VERSION = 0xa0

    /** Третья версия записывается числом 2. */
    private const val X509_V3: Byte = 2

    /** 1.2.840.113549.1.1.11, sha256WithRSAEncryption. */
    private val SHA256_WITH_RSA =
        byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x01, 0x0b)

    /** 2.5.4.3, commonName. */
    private val COMMON_NAME = byteArrayOf(0x55, 0x04, 0x03)

    fun create(privateKey: PrivateKey, publicKey: PublicKey): X509Certificate {
        val algorithm = der(SEQUENCE, der(OBJECT_ID, SHA256_WITH_RSA), der(NULL))
        val name = der(
            SEQUENCE,
            der(SET, der(SEQUENCE, der(OBJECT_ID, COMMON_NAME), der(UTF8, "better".toByteArray()))),
        )
        val body = der(
            SEQUENCE,
            der(VERSION, der(INTEGER, byteArrayOf(X509_V3))),
            der(INTEGER, BigInteger.ONE.toByteArray()),
            algorithm,
            name,
            der(SEQUENCE, time("20200101000000Z"), time("20991231235959Z")),
            name,
            publicKey.encoded,
        )
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(body)
            sign()
        }
        val certificate = der(SEQUENCE, body, algorithm, der(BIT_STRING, byteArrayOf(0) + signature))
        return CertificateFactory.getInstance("X.509").generateCertificate(certificate.inputStream()) as X509Certificate
    }

    private fun time(value: String) = der(GENERALIZED_TIME, value.toByteArray())

    /** Элемент DER: тип, длина, содержимое. */
    private fun der(tag: Int, vararg parts: ByteArray): ByteArray {
        val size = parts.sumOf { it.size }
        val out = ByteArrayOutputStream()
        out.write(tag)
        if (size < 0x80) {
            out.write(size)
        } else {
            val length = BigInteger.valueOf(size.toLong()).toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
            out.write(0x80 or length.size)
            out.write(length)
        }
        parts.forEach(out::write)
        return out.toByteArray()
    }
}
