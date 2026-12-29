package dev.better.core.vehicle.dilink5

import android.os.Build
import kotlin.system.exitProcess

/**
 * Отчёт о машине для замера Этапа 0. Только читает. Запускается вручную через ADB,
 * см. `tools/device-report.sh`. VIN, координаты и другие личные данные не запрашиваются.
 */
object VehicleReport {

    @JvmStatic
    fun main(args: Array<String>) {
        val catalog = FirmwareCatalog.load(SdkClasses::find)
        val service = Autoservice.connect()
        println("## Платформа")
        println("Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT}, ${Build.DISPLAY}")
        println("autoservice: ${if (service != null) "есть" else "нет"}")
        println("Каталог адресов: ${catalog?.let { "${it.size} имён" } ?: "классов SDK нет"}")

        println()
        println("## Сигналы")
        val addresses = AddressBook.resolve(
            catalog?.let { known -> AddressBook.symbols.mapNotNull { s -> known.find(s)?.let { s to it } }.toMap() },
        )
        addresses.forEach { (signal, variants) ->
            if (variants.isEmpty()) println("$signal | ${signal.symbol} | имени нет в прошивке")
            variants.forEach { variant ->
                val word = service?.read(variant.address)
                val value = word?.let(variant::decode)
                println(
                    "$signal | ${variant.address.device}/${variant.address.fid} | ${variant.source} | " +
                        "слово ${word ?: "нет ответа"} | значение ${value ?: "—"}",
                )
            }
        }

        println()
        println("## Записи, адреса которых знает прошивка (ничего не записывается)")
        WriteAction.entries.forEach { println("$it | ${it.symbol} | ${catalog?.find(it.symbol) ?: "нет"}") }

        if ("--catalog" in args) {
            println()
            println("## Каталог")
            catalog?.lines()?.forEach(::println)
        }
        exitProcess(0)
    }
}
