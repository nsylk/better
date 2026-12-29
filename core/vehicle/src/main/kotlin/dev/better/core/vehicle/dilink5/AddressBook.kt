// Адреса, кодировки и наблюдения о прошивках перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы FidCatalog.kt, FidResolver.kt, DiagnosticsDaemon.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.

package dev.better.core.vehicle.dilink5

import java.lang.reflect.Modifier

/**
 * Адреса сигналов, которые вычислила прошивка этой машины: константы классов
 * `BYDAutoFeatureIds$Ac`, `$Bodywork` и других. Читается в процессе помощника.
 */
internal class FirmwareCatalog private constructor(
    private val nested: Map<String, Int>,
    private val flat: Map<String, Int>,
) {
    val size: Int get() = nested.size + flat.size

    /** Все имена с адресами, как их видит прошивка. Для отчёта с машины. */
    fun lines(): List<String> =
        (nested.ifEmpty { flat.mapKeys { "BYDAutoFeatureIds.${it.key}" } }).map { "${it.key}=${it.value}" }.sorted()

    /** [symbol] в виде `Ac.AC_CYCLE_MODE`. На старых прошивках вложенных классов нет, ищется имя поля. */
    fun find(symbol: String): Int? {
        val value = if (nested.isNotEmpty()) nested[symbol] else flat[symbol.substringAfter('.')]
        // Маленькие числа — порядковые номера из заглушек SDK, а не адреса. Писать по ним опасно.
        return value?.takeIf { it !in STUB_NUMBERS }
    }

    companion object {
        private const val CLASS_NAME = "android.hardware.bydauto.BYDAutoFeatureIds"
        private val STUB_NUMBERS = -99_999..99_999

        /** `null`, если классов SDK на устройстве нет. */
        fun load(resolve: (String) -> Class<*>?): FirmwareCatalog? {
            val root = resolve(CLASS_NAME) ?: return null
            val nested = HashMap<String, Int>()
            // Сбой статической инициализации одного класса не должен лишить остальных.
            runCatching { root.declaredClasses }.getOrDefault(emptyArray()).forEach { type ->
                constantsOf(type).forEach { (name, value) -> nested["${type.simpleName}.$name"] = value }
            }
            val catalog = FirmwareCatalog(nested, constantsOf(root))
            return catalog.takeIf { it.size > 0 }
        }

        /** Разбор текстового снимка `Prefix.FIELD=<число>`: так адреса приходят из тестов и дампов. */
        fun parse(dump: String): FirmwareCatalog {
            val lines = dump.lineSequence().map { it.trim() }.filter { !it.startsWith("#") && '=' in it }
            val pairs = lines.mapNotNull { line ->
                line.substringAfterLast('=').toIntOrNull()?.let { line.substringBeforeLast('=') to it }
            }.toList()
            val (flat, nested) = pairs.partition { it.first.startsWith("BYDAutoFeatureIds.") }
            return FirmwareCatalog(
                nested.filterNot { it.first.startsWith("BYDAutoConstants.") }.toMap(),
                flat.associate { it.first.substringAfter('.') to it.second },
            )
        }

        private fun constantsOf(type: Class<*>): Map<String, Int> = runCatching {
            type.declaredFields
                .filter { Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType && '$' !in it.name }
                .associate { field ->
                    field.isAccessible = true
                    field.name to field.getInt(null)
                }
        }.getOrDefault(emptyMap())
    }
}

/** Откуда взят адрес. Нужно для диагностики на машине. */
internal enum class AddressSource { CATALOG, KNOWN_CONSTANT, FALLBACK }

internal data class ResolvedAddress(
    val address: SignalAddress,
    val decode: Decode,
    val source: AddressSource,
    val isMoved: Boolean,
) {
    fun decode(word: Int): Double? = decode.decode(word, isMoved)
}

/**
 * Выбор адресов для этой машины.
 *
 * Отличие от BYDMate: если каталог прошивки есть, доверяем только ему. Константа другой модели
 * указывает на Song Plus на чужой сигнал, и правдоподобное число оттуда хуже прочерка.
 */
internal object AddressBook {

    /** Устройства `BYDAUTO_DEVICE_*` одинаковы во всех просмотренных прошивках. */
    private val DEVICES = mapOf(
        "Ac" to 1000, "Bodywork" to 1001, "Light" to 1004, "Power" to 1005, "Instrument" to 1007,
        "Charging" to 1009, "Gearbox" to 1011, "Engine" to 1012, "Speed" to 1013, "Statistic" to 1014,
        "Tyre" to 1016, "Setting" to 1023, "Ota" to 1032, "Gb" to 1039,
    )

    /** Имена, которые нужно спросить у помощника. */
    val symbols: List<String> =
        Signal.entries.flatMap { listOfNotNull(it.symbol, it.fallback?.symbol) }.distinct()

    /**
     * [catalog] — найденные адреса по имени, `null` — каталога нет.
     * Пустой список вариантов означает, что сигнала на этой машине нет.
     */
    fun resolve(catalog: Map<String, Int>?): Map<Signal, List<ResolvedAddress>> =
        Signal.entries.associateWith { signal -> variants(signal, catalog) }

    private fun variants(signal: Signal, catalog: Map<String, Int>?): List<ResolvedAddress> {
        val transact = signal.decode.transact
        if (catalog == null) {
            val fid = signal.constant ?: return emptyList()
            val address = SignalAddress(signal.device, fid, transact)
            return listOf(ResolvedAddress(address, signal.decode, AddressSource.KNOWN_CONSTANT, isMoved = false))
        }
        val primary = catalog[signal.symbol]?.let { fid ->
            val isMoved = fid != signal.constant
            // Знакомый адрес читается с того же устройства, что и на Leopard 3, даже если имя говорит о другом.
            val device = if (isMoved) deviceOf(signal.symbol) ?: signal.device else signal.device
            ResolvedAddress(SignalAddress(device, fid, transact), signal.decode, AddressSource.CATALOG, isMoved)
        }
        val fallback = signal.fallback?.let { spare ->
            catalog[spare.symbol]?.let { fid ->
                val address = SignalAddress(deviceOf(spare.symbol) ?: signal.device, fid, spare.decode.transact)
                ResolvedAddress(address, spare.decode, AddressSource.FALLBACK, isMoved = true)
            }
        }
        return listOfNotNull(primary, fallback)
    }

    private fun deviceOf(symbol: String): Int? = DEVICES[symbol.substringBefore('.')]
}
