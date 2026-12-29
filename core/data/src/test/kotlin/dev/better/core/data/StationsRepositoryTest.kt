package dev.better.core.data

import dev.better.core.data.settings.FavoriteStation
import dev.better.core.data.stations.ConnectorType
import dev.better.core.data.stations.DefaultStationsRepository
import dev.better.core.data.stations.GeoPoint
import dev.better.core.data.stations.MockChargerProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class StationsRepositoryTest {

    /** Минута, в которой на первой станции свободны два места из четырёх, как на макете. */
    private var now = Instant.ofEpochSecond(0)
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = now
    }
    private val provider = MockChargerProvider(clock)
    private val favorites = MutableStateFlow(emptyList<FavoriteStation>())
    private val position = MutableStateFlow<GeoPoint?>(MockChargerProvider.ORIGIN)

    private fun TestScope.repository() =
        DefaultStationsRepository(
            scope = backgroundScope,
            providers = listOf(provider),
            favorites = favorites,
            updateFavorites = { favorites.update(it) },
            position = position,
            clock = clock,
        ).also {
            it.state.launchIn(backgroundScope)
        }

    @Test
    fun `stations are sorted by distance and match the design`() = runTest {
        val repository = repository()
        advanceTimeBy(1_000)
        val state = repository.state.value

        assertEquals(listOf(3.2f, 5.8f, 6.4f, 9.1f, 11f, 14f), state.stations!!.map { Math.round(it.distanceKm!! * 10) / 10f })
        val nearest = state.nearestFree!!
        assertEquals("Станция 1", nearest.status.displayName)
        assertEquals(7, nearest.driveMinutes)
        assertEquals(2, nearest.status.freeCount)
        assertEquals(4, nearest.status.totalCount)
        assertEquals(ConnectorType.GBT_DC, nearest.status.connectors.first().type)
        assertTrue(state.stations!![3].status.isOffline)
        assertTrue(state.hasFree)
    }

    @Test
    fun `owner names replace operator names`() = runTest {
        favorites.value = listOf(FavoriteStation("mock-2", "У дома"))
        val repository = repository()
        advanceTimeBy(1_000)
        assertEquals(listOf("У дома"), repository.state.value.stations!!.map { it.status.displayName })
    }

    @Test
    fun `failed refresh keeps previous data`() = runTest {
        val repository = repository()
        advanceTimeBy(1_000)
        provider.failing = true
        advanceTimeBy(61_000)

        assertTrue(repository.state.value.hasError)
        assertFalse(repository.state.value.isRefreshing)
        assertEquals(6, repository.state.value.stations!!.size)
    }

    @Test
    fun `favorites are managed from the catalog`() = runTest {
        val repository = repository()
        advanceTimeBy(1_000)
        assertEquals(6, repository.state.value.stations!!.size)

        repository.addFavorite("mock-3")
        repository.addFavorite("mock-3")
        repository.renameFavorite("mock-3", "  Работа ")
        advanceTimeBy(1_000)
        assertEquals(listOf("Работа"), repository.state.value.stations!!.map { it.status.displayName })
        val catalog = repository.catalog().getOrThrow()
        assertEquals(listOf("mock-3"), catalog.filter { it.isFavorite }.map { it.status.id })
        assertEquals(6, catalog.size)

        repository.addFavorite("mock-1")
        advanceTimeBy(1_000)
        assertEquals(listOf("mock-1", "mock-3"), repository.state.value.stations!!.map { it.status.id })

        repository.renameFavorite("mock-3", " ")
        repository.removeFavorite("mock-1")
        advanceTimeBy(1_000)
        assertEquals(listOf("Станция 3"), repository.state.value.stations!!.map { it.status.displayName })

        repository.removeFavorite("mock-3")
        advanceTimeBy(1_000)
        assertEquals(6, repository.state.value.stations!!.size)
    }

    @Test
    fun `old data is marked and the catalog reports a failure`() = runTest {
        val repository = repository()
        advanceTimeBy(1_000)
        provider.failing = true
        now = now.plusSeconds(301)
        advanceTimeBy(16_000)
        assertTrue(repository.state.value.isStale)
        assertTrue(repository.catalog().isFailure)
    }

    @Test
    fun `without position distances are unknown`() = runTest {
        position.value = null
        val repository = repository()
        advanceTimeBy(1_000)
        assertNull(repository.state.value.stations!!.first().distanceKm)
        assertNull(repository.state.value.stations!!.first().driveMinutes)
    }
}
