package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.health.TallyRecord
import de.steppicrew.healthconnectview.health.atLeast
import de.steppicrew.healthconnectview.health.openTally
import de.steppicrew.healthconnectview.health.resolveOpenTally
import de.steppicrew.healthconnectview.health.supportsOpenTally
import de.steppicrew.healthconnectview.registry.RecordRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Today's total must not read below what one writer has already reported.
 *
 * Measured on the phone at 10:32: Garmin's running tally, labelled 00:00-23:59, said 906 kcal
 * while Health Connect's total up to now said 786, because the platform spread the record
 * across the whole day and kept only the elapsed share.
 */
class OpenTallyTest {

    private val now = Instant.parse("2026-09-27T08:32:00Z")
    private val laterToday = Instant.parse("2026-09-27T21:59:00Z")
    private val earlier = Instant.parse("2026-09-27T06:00:00Z")

    @Test
    fun `a record reaching past now sets the floor`() {
        val tally = openTally(listOf(TallyRecord("garmin", laterToday, 906.0)), now)
        assertEquals(906.0, tally!!, 0.0)
        assertEquals(906.0, atLeast(786.0, tally)!!, 0.0)
    }

    @Test
    fun `a day whose records have all ended is left to the platform`() {
        assertNull(openTally(listOf(TallyRecord("garmin", earlier, 906.0)), now))
    }

    @Test
    fun `writers are compared, never added`() {
        val tally = openTally(
            listOf(
                TallyRecord("garmin", laterToday, 906.0),
                TallyRecord("sync", earlier, 500.0),
                TallyRecord("sync", earlier, 300.0),
            ),
            now,
        )
        assertEquals(906.0, tally!!, 0.0)
    }

    @Test
    fun `a higher platform total stands`() {
        assertEquals(1200.0, atLeast(1200.0, 906.0)!!, 0.0)
        assertNull(atLeast(null, null))
    }

    @Test
    fun `a single page computes the tally without probing the start or paging writers`() = runBlocking {
        var startProbeCalls = 0
        var writerCalls = 0
        val tally = resolveOpenTally(
            now = now,
            readNewestPage = { listOf(TallyRecord("garmin", laterToday, 906.0)) to false },
            readStartProbe = { startProbeCalls++; emptyList() },
            readWriterAll = { writerCalls++; emptyList() },
        )
        assertEquals(906.0, tally!!, 0.0)
        assertEquals(0, startProbeCalls)
        assertEquals(0, writerCalls)
    }

    @Test
    fun `a multi-page day with no open record stops after the start probe`() = runBlocking {
        var startProbeCalls = 0
        var writerCalls = 0
        val tally = resolveOpenTally(
            now = now,
            readNewestPage = { listOf(TallyRecord("garmin", earlier, 200.0)) to true },
            readStartProbe = { startProbeCalls++; listOf(TallyRecord("sync", earlier, 100.0)) },
            readWriterAll = { writerCalls++; emptyList() },
        )
        assertNull(tally)
        assertEquals(1, startProbeCalls)
        assertEquals(0, writerCalls)
    }

    @Test
    fun `a multi-page day finds a midnight-to-midnight running tally in the start probe`() = runBlocking {
        val queriedWriters = mutableListOf<String>()
        val tally = resolveOpenTally(
            now = now,
            readNewestPage = { listOf(TallyRecord("sync", earlier, 200.0)) to true },
            readStartProbe = { listOf(TallyRecord("garmin", laterToday, 906.0)) },
            readWriterAll = { writer ->
                queriedWriters += writer
                listOf(TallyRecord("garmin", laterToday, 906.0))
            },
        )
        assertEquals(906.0, tally!!, 0.0)
        assertEquals(listOf("garmin"), queriedWriters)
    }

    @Test
    fun `a multi-page day finds an open block in the newest page and sums only open writers`() = runBlocking {
        val queriedWriters = mutableListOf<String>()
        val tally = resolveOpenTally(
            now = now,
            readNewestPage = {
                listOf(
                    TallyRecord("writerA", laterToday, 400.0),
                    TallyRecord("writerB", earlier, 500.0),
                ) to true
            },
            readStartProbe = { listOf(TallyRecord("writerB", earlier, 100.0)) },
            readWriterAll = { writer ->
                queriedWriters += writer
                listOf(
                    TallyRecord("writerA", earlier, 350.0),
                    TallyRecord("writerA", laterToday, 400.0),
                )
            },
        )
        assertEquals(750.0, tally!!, 0.0)
        assertEquals(listOf("writerA"), queriedWriters)
    }

    @Test
    fun `supportsOpenTally accepts cumulative interval types and skips sessions and averages`() {
        assertTrue(supportsOpenTally(RecordRegistry.specOrNull("StepsRecord")!!))
        assertTrue(supportsOpenTally(RecordRegistry.specOrNull("TotalCaloriesBurnedRecord")!!))
        assertFalse(supportsOpenTally(RecordRegistry.specOrNull("ExerciseSessionRecord")!!))
        assertFalse(supportsOpenTally(RecordRegistry.specOrNull("SleepSessionRecord")!!))
        assertFalse(supportsOpenTally(RecordRegistry.specOrNull("HeartRateRecord")!!))
    }
}
