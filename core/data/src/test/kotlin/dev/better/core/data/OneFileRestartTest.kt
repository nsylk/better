package dev.better.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import dev.better.core.data.settings.DataStoreSettingsRepository
import dev.better.core.data.settings.DataStoreSlotStore
import dev.better.core.data.settings.readPreferencesNow
import dev.better.core.data.stations.GeoPoint
import dev.better.core.data.vehicle.DataStoreDrivingLog
import dev.better.core.data.weather.DataStoreWeatherCache
import dev.better.core.data.weather.OpenMeteoWeatherRepository
import dev.better.core.data.weather.WeatherState
import dev.better.core.pip.SlotId
import dev.better.core.vehicle.dilink5.DrivingLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Настройки, слоты, погода и журнал поездок лежат в одном файле и пишут его вперемешку. */
class OneFileRestartTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val evening = Instant.parse("2026-12-29T18:00:00Z")
    /** Условное место, как в [WeatherTest]. */
    private val place = GeoPoint(10.123456, 20.987654)

    /** Один запуск лаунчера: своё хранилище над тем же файлом, в конце процесс остановлен. */
    private fun launchOnce(block: suspend CoroutineScope.(DataStore<Preferences>, CoroutineScope) -> Unit) = runBlocking {
        val process = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = process) { File(folder.root, "better.preferences_pb") }
        try {
            withTimeout(20_000) { block(store, process) }
        } finally {
            checkNotNull(process.coroutineContext[Job]).cancelAndJoin()
        }
    }

    private fun weather(store: DataStore<Preferences>, scope: CoroutineScope, now: Instant, download: (String) -> String) =
        OpenMeteoWeatherRepository(
            scope = scope,
            position = flowOf(place),
            store = DataStoreWeatherCache(store),
            clock = Clock.fixed(now, ZoneOffset.UTC),
            io = Dispatchers.IO,
            download = download,
        )

    @Test
    fun `first frame reads the same file without the storage`() {
        val file = File(folder.root, "better.preferences_pb")
        assertEquals(emptyPreferences(), readPreferencesNow(file))
        launchOnce { store, process ->
            DataStoreSettingsRepository(store, process).update { it.copy(widgets = it.widgets.copy(player = "ru.yandex.music")) }
            DataStoreSlotStore(store).update { it.copy(widgetSlot = SlotId.B, seeded = true) }
        }
        launchOnce { store, _ ->
            val saved = readPreferencesNow(file)
            assertEquals(store.data.first(), saved)
            // Корутин ещё нет, а настройки уже видны.
            val settings = DataStoreSettingsRepository(store, CoroutineScope(Job().apply { cancel() })).apply { show(saved) }
            assertTrue(settings.isLoaded.value)
            assertEquals("ru.yandex.music", settings.settings.value.widgets.player)
            assertEquals(SlotId.B, DataStoreSlotStore(store).parse(saved).widgetSlot)
        }

        file.writeText("не похоже на настройки")
        assertEquals(emptyPreferences(), readPreferencesNow(file))
    }

    @Test
    fun `everything survives a restart and the weather is seen without the network`() {
        val driven = DrivingLog(hasClusterRange = true).record(1_000.0, 200.0, LocalDate.of(2026, 12, 30), 0)
        lateinit var shown: WeatherState.Content
        launchOnce { store, process ->
            listOf(
                launch { DataStoreDrivingLog(store).save(driven) },
                launch { DataStoreSlotStore(store).update { it.copy(widgetSlot = SlotId.B, seeded = true) } },
                launch {
                    DataStoreSettingsRepository(store, process).update { it.copy(widgets = it.widgets.copy(player = "ru.yandex.music")) }
                },
                launch { shown = weather(store, process, evening) { weatherSample }.state.first { it is WeatherState.Content } as WeatherState.Content },
            ).forEach { it.join() }
            // Ответ виден на экране раньше, чем записан.
            while (DataStoreWeatherCache(store).load() == null) delay(10)
        }

        launchOnce { store, process ->
            val now = evening.plusSeconds(20 * 60)
            val offline = weather(store, process, now) { throw IOException("сети нет") }
            assertEquals(shown.weather, (offline.state.first { it is WeatherState.Content } as WeatherState.Content).weather)

            val settings = DataStoreSettingsRepository(store, process).apply { isLoaded.first { it } }.settings.value
            assertEquals("ru.yandex.music", settings.widgets.player)
            val slots = DataStoreSlotStore(store).config.first()
            assertEquals(SlotId.B, slots.widgetSlot)
            assertTrue(slots.seeded)
            assertEquals(driven, DataStoreDrivingLog(store).load())
        }
    }
}
