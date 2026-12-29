package dev.better.core.shell.adb

import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher

/**
 * Ключ, которым лаунчер представляется отладчику ГУ. Хранится в приватной папке приложения.
 * Удаление файла означает новый запрос отладки на экране.
 */
class AdbKeys private constructor(private val key: RSAPrivateCrtKey) {

    /** Подпись запроса adbd: PKCS#1 v1.5 поверх готового SHA-1. */
    internal fun sign(token: ByteArray): ByteArray {
        require(token.size == TOKEN_SIZE) { "Недопустимая длина токена ADB: ${token.size}" }
        return Cipher.getInstance("RSA/ECB/PKCS1Padding")
            .apply { init(Cipher.ENCRYPT_MODE, key) }
            .doFinal(SHA1_DIGEST_INFO + token)
    }

    /** Открытый ключ в формате `adb_keys`: структура RSAPublicKey в Base64 и подпись владельца. */
    internal fun publicKeyLine(): String {
        val modulus = key.modulus
        val word = BigInteger.ONE.shiftLeft(Int.SIZE_BITS)
        val inverse = modulus.mod(word).modInverse(word).negate().mod(word)
        val rr = BigInteger.ONE.shiftLeft(KEY_BYTES * 8 * 2).mod(modulus)
        val struct = ByteBuffer.allocate(Int.SIZE_BYTES * 3 + KEY_BYTES * 2).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(KEY_BYTES / Int.SIZE_BYTES)
            .putInt(inverse.toInt())
            .put(littleEndian(modulus))
            .put(littleEndian(rr))
            .putInt(key.publicExponent.toInt())
        return Base64.getEncoder().encodeToString(struct.array()) + " better@dilink"
    }

    private fun littleEndian(value: BigInteger): ByteArray {
        val bigEndian = value.toByteArray()
        return ByteArray(KEY_BYTES) { index -> bigEndian.getOrElse(bigEndian.lastIndex - index) { 0 } }
    }

    companion object {
        private const val KEY_BYTES = 256
        private const val TOKEN_SIZE = 20
        private val SHA1_DIGEST_INFO = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        )

        internal fun decode(pkcs8: ByteArray): AdbKeys {
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8)) as RSAPrivateCrtKey
            require(key.modulus.bitLength() == KEY_BYTES * 8) { "Нужен ключ RSA 2048" }
            return AdbKeys(key)
        }

        /** Читает ключ из [file] или создаёт новый. Повреждённый файл заменяется. */
        fun loadOrCreate(file: File): AdbKeys {
            if (file.isFile) runCatching { decode(file.readBytes()) }.onSuccess { return it }
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(KEY_BYTES * 8) }.generateKeyPair()
            file.parentFile?.mkdirs()
            // Через временный файл: обрыв питания не должен оставить половину ключа.
            val temporary = File(file.path + ".tmp")
            temporary.writeBytes(pair.private.encoded)
            check(temporary.renameTo(file)) { "Не удалось сохранить ключ ADB" }
            return decode(pair.private.encoded)
        }
    }
}
