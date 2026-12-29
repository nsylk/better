package dev.better.core.data

import dev.better.core.data.settings.FavoriteStation
import dev.better.core.data.stations.ConnectorType
import dev.better.core.data.stations.DefaultStationsRepository
import dev.better.core.data.stations.GeoPoint
import dev.better.core.data.stations.MockChargerProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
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
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class StationsRepositoryTest {

    /** Минута, в которой на первой станции свободны два места из четырёх, как на макете. */
    private val clock = Clock.fixed(Instant.ofEpochSecond(0), ZoneOffset.UTC)
    private val provider = MockChargerProvider(clock)
    private val favorites = MutableStateFlow(emptyList<FavoriteStation>())
    private val position = MutableStateFlow<GeoPoint?>(MockChargerProvider.ORIGIN)

    private fun TestScope.repository() =
        DefaultStationsRepository(backgroundScope, listOf(provider), favorites, position, clock).also {
            it.state.launchIn(backgroundScope)
        }

    @Test
    fun `stations are sorted by distance and match the design`() = runTest {
        val repository = repository()
        advanceTimeBy(1_000)
        val state = repository.state.value

        assertEquals(listOf(3.2f, 5.8f, 6.4f, 9.1f), state.stations!!.map { Math.round(it.distanceKm!! * 10) / 10f })
        val nearest = state.nearestFree!!
        assertEquals("Станция 1", nearest.status.displayName)
        assertEquals(7, nearest.driveMinutes)
        assertEquals(2, nearest.status.freeCount)
        assertEquals(4, nearest.status.totalCount)
        assertEquals(ConnectorType.GBT_DC, nearest.status.connectors.first().type)
        assertTrue(state.stations!!.last().status.isOffline)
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
        assertEquals(4, repository.state.value.stations!!.size)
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
