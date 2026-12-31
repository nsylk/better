package dev.better.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.ReadScope
import androidx.datastore.core.Storage
import androidx.datastore.core.StorageConnection
import androidx.datastore.core.WriteScope
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import dev.better.core.data.settings.DataStoreSettingsRepository
import dev.better.core.data.settings.DataStoreSlotStore
import dev.better.core.pip.SlotsConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * DataStore 1.1.7 при записи сначала увеличивает номер версии, потом пишет файл. Кто подписался между этим,
 * получает прежнее содержимое с новым номером, а новое пропускает как уже виденное.
 */
class SubscriptionDuringWriteTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Настоящее хранилище, в котором запись можно придержать, когда номер уже новый, а файл ещё старый. */
    private class HeldStorage(private val real: Storage<Preferences>) : Storage<Preferences> {
        @Volatile
        var hold: CompletableDeferred<Unit>? = null
        val isWriting = CompletableDeferred<Unit>()

        override fun createConnection(): StorageConnection<Preferences> {
            val connection = real.createConnection()
            return object : StorageConnection<Preferences> by connection {
                override suspend fun writeScope(block: suspend WriteScope<Preferences>.() -> Unit) =
                    connection.writeScope {
                        val scope = this
                        val held = object : WriteScope<Preferences>, ReadScope<Preferences> by scope {
                            override suspend fun writeData(value: Preferences) {
                                hold?.let {
                                    isWriting.complete(Unit)
                                    it.await()
                                }
                                scope.writeData(value)
                            }
                        }
                        held.block()
                    }
            }
        }
    }

    private fun onStore(block: suspend CoroutineScope.(DataStore<Preferences>, HeldStorage) -> Unit) {
        val io = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val path = File(folder.root, "held.preferences_pb").toOkioPath()
        val storage = HeldStorage(OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { path })
        try {
            runBlocking {
                withTimeout(5_000) { block(PreferenceDataStoreFactory.create(storage, scope = io), storage) }
            }
        } finally {
            io.cancel()
        }
    }

    @Test
    fun `slots appear even if the first launch saves them while they are being read`() = onStore { store, storage ->
        val slots = DataStoreSlotStore(store)
        assertEquals(SlotsConfig(), slots.config.first())
        val release = CompletableDeferred<Unit>().also { storage.hold = it }
        launch(Dispatchers.IO) { slots.update { it.copy(seeded = true) } }
        storage.isWriting.await()

        val loaded = async(Dispatchers.IO) { slots.config.first { it.seeded } }
        // Подписка успевает прочитать прежний файл.
        delay(200)
        release.complete(Unit)
        assertTrue(loaded.await().seeded)
    }

    @Test
    fun `settings changed while they are being read are shown`() = onStore { store, storage ->
        val screen = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            // Другая запись уже идёт, когда хранилище открывают.
            DataStoreSettingsRepository(store, screen).run { isLoaded.first { it } }
            val release = CompletableDeferred<Unit>().also { storage.hold = it }
            val writer = DataStoreSettingsRepository(store, screen)
            launch(Dispatchers.IO) { writer.update { it.copy(setupDone = true) } }
            storage.isWriting.await()

            val late = DataStoreSettingsRepository(store, screen)
            delay(200)
            release.complete(Unit)
            assertTrue(late.settings.first { it.setupDone }.setupDone)
        } finally {
            screen.cancel()
        }
    }
}
