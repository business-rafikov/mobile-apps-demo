package com.businessdatamanager.feature.locations

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.Coordinates
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.forms.OpenedRecord
import com.businessdatamanager.core.forms.RecordDeletion
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.testing.FakeExports
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.feature.locations.list.LocationListViewModel
import com.businessdatamanager.feature.locations.navigation.LocationTitles
import com.businessdatamanager.feature.locations.position.PositionReader
import com.businessdatamanager.feature.locations.position.PositionSource
import com.businessdatamanager.feature.locations.position.coarsened
import com.businessdatamanager.feature.locations.position.toCoordinates
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The location list, the stored form of coordinates and reading the position (claude/features/locations.md). */
@RunWith(RobolectricTestRunner::class)
class LocationsTest {
    private val source = FakePositions()
    private val results = mutableListOf<Coordinates?>()
    private val reader = PositionReader(MainScope(), source) { results += it }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun read(accuracy: Int) {
        source.readings.tryEmit(coordinates(accuracy = accuracy))
        idle()
    }

    @Test
    fun theListIsSortedAndFilteredByName() {
        val store = FakeLocationStore()
        store.locations.value =
            listOf("Zoo", "Öl depot", "Office").map { Location(it, it, Instant.EPOCH, Instant.EPOCH) }
        val vm = LocationListViewModel(
            store,
            FakeSettings(),
            LocationExport(FakeExports(), store),
            SavedStateHandle(),
            Dispatchers.Unconfined
        )
        vm.setLocale(Locale.GERMANY)
        MainScope().launch { vm.state.collect {} }
        idle()
        assertEquals(listOf("Office", "Öl depot", "Zoo"), vm.state.value.rows?.map { it.name })

        vm.onFilterChange("ol")
        idle()
        assertEquals(listOf("Öl depot"), vm.state.value.rows?.map { it.name })
        assertEquals(3, vm.state.value.total)
    }

    @Test
    fun theExportHasTheLatestCoordinatesAndNames() = runBlocking {
        val exports = FakeExports()
        val location = Location("00000000-0000-0000-0000-000000000001", "Office", Instant.EPOCH, Instant.EPOCH)
        LocationExport(exports, FakeLocationStore()).prepare(LocationTitles(1, 2, 3, 4, 5), listOf(location))
        val row = exports.rows().single()
        assertEquals(ExportCell.Text("Office"), row["name"])
        assertEquals(ExportCell.Number(BigDecimal("-33.856784")), row["latitude"])
        assertEquals(ExportCell.Number(BigDecimal("151.215297")), row["longitude"])
        assertEquals(ExportCell.Number(BigDecimal(12)), row["accuracy_m"])
        assertEquals(ExportCell.Text("Ann"), row["contacts"])
        assertEquals(ExportCell.Text("Depots"), row["categories"])
        assertEquals(setOf("measured", "created"), row.filterValues { it is ExportCell.DateTime }.keys)
    }

    @Test
    fun coordinatesSurviveTheirStoredForm() {
        val value = coordinates("-33.856784", "151.215297", accuracy = 12)
        assertEquals(value, CoordinatesCodec.decode(CoordinatesCodec.encode(value)))
        assertNull(CoordinatesCodec.decode("a|b"))
        assertNull(CoordinatesCodec.decode("id|x|1|2|3"))
    }

    @Test
    fun theMostAccurateReadingIsKeptAfterThirtySeconds() {
        reader.start(precise = true)
        idle()
        read(accuracy = 40)
        read(accuracy = 8)
        read(accuracy = 20)
        assertEquals(8, reader.measurement.value?.best?.accuracyMeters)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))

        assertEquals(listOf(8), results.map { it?.accuracyMeters })
        assertNull(reader.measurement.value)
        assertEquals(0, source.readings.subscriptionCount.value)
    }

    @Test
    fun stoppingEarlyKeepsTheBestReadingOnce() {
        reader.start(precise = true)
        idle()
        read(accuracy = 15)
        reader.finish()
        reader.finish()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
        assertEquals(listOf(15), results.map { it?.accuracyMeters })
    }

    @Test
    fun noReadingAndLostAccessReportNoPosition() {
        reader.start(precise = true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
        assertEquals(listOf<Coordinates?>(null), results)

        source.failing = true
        reader.start(precise = true)
        idle()
        assertEquals(listOf<Coordinates?>(null, null), results)
    }

    @Test
    fun devicePositionsBecomeExactDecimals() {
        val location = android.location.Location("test").apply {
            latitude = 48.13715449
            longitude = -11.5761245
            accuracy = 4.2f
            time = 1_000
        }
        val value = location.toCoordinates()
        assertEquals("48.137154", value.latitude.toPlainString())
        assertEquals("-11.576124", value.longitude.toPlainString())
        assertEquals(5, value.accuracyMeters)
        assertEquals(Instant.ofEpochMilli(1_000), value.takenAt)
    }

    @Test
    fun approximatePositionsAreCoarsened() {
        val value = coordinates("48.137154", "-11.576124", accuracy = 5).coarsened()
        assertEquals("48.140000", value.latitude.toPlainString())
        assertEquals("-11.580000", value.longitude.toPlainString())
        assertEquals(805, value.accuracyMeters)
        assertNotNull(CoordinatesCodec.decode(CoordinatesCodec.encode(value)))
    }
}

internal fun coordinates(latitude: String = "48.137154", longitude: String = "11.576124", accuracy: Int = 5) =
    Coordinates(BigDecimal(latitude), BigDecimal(longitude), accuracy, Instant.parse("2026-12-23T09:00:00Z"))

private class FakePositions : PositionSource {
    val readings = MutableSharedFlow<Coordinates>(extraBufferCapacity = 8)
    var failing = false
    override val isOn = true

    override fun isAllowed(precise: Boolean) = true

    override fun readings(precise: Boolean): Flow<Coordinates> =
        if (failing) flow { throw SecurityException("revoked") } else readings
}

/** Locations in memory, for the list. */
private class FakeLocationStore : LocationStore {
    override val table = OwnerTable.LOCATIONS
    val locations = MutableStateFlow<List<Location>>(emptyList())

    override fun locations() = locations

    override fun contacts(): Flow<List<Contact>> =
        flowOf(listOf(Contact("ann", "Ann", null, emptyMap(), Instant.EPOCH, Instant.EPOCH)))

    override fun tasks(): Flow<List<Task>> = emptyFlow()

    override fun categories(): Flow<List<Category>> = flowOf(listOf(Category("c", null, "Depots")))

    override suspend fun related(id: String) =
        RelatedToLocation(coordinates("-33.856784", "151.215297", accuracy = 12), setOf("ann"), setOf("c", "deleted"))

    override suspend fun load(id: String): OpenedRecord? = null

    override suspend fun save(id: String, isNew: Boolean, values: RecordValues, lists: Map<String, List<String>>) = Unit

    override suspend fun deletion(id: String) = RecordDeletion()

    override suspend fun delete(id: String) = Unit
}
