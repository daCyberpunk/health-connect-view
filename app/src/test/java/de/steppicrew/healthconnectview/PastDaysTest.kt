package de.steppicrew.healthconnectview

import androidx.health.connect.client.records.RespiratoryRateRecord
import de.steppicrew.healthconnectview.health.PastDays
import de.steppicrew.healthconnectview.health.dayRange
import de.steppicrew.healthconnectview.health.missingRuns
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PastDaysTest {
    private val first = LocalDate.of(2026, 11, 1)

    @After
    fun clearPastDays() {
        PastDays.clear()
    }

    @Test
    fun `a range of days runs up to its end, not including it`() {
        assertEquals(3, dayRange(first, first.plusDays(3)).size)
        assertEquals(first.plusDays(2), dayRange(first, first.plusDays(3)).last())
        assertEquals(0, dayRange(first, first).size)
    }

    @Test
    fun `only the days not kept are asked, in runs`() {
        val days = dayRange(first, first.plusDays(10))
        val kept = setOf(first.plusDays(2), first.plusDays(3), first.plusDays(7))
        val runs = missingRuns(days) { it in kept }
        assertEquals(
            listOf(
                listOf(first, first.plusDays(1)),
                listOf(first.plusDays(4), first.plusDays(5), first.plusDays(6)),
                listOf(first.plusDays(8), first.plusDays(9)),
            ),
            runs,
        )
    }

    @Test
    fun `a day step back asks one day, and today is always asked`() {
        // Kept: the year up to yesterday. A step back by a day needs only the new first day.
        val today = first.plusDays(365)
        val keptDays = dayRange(first, today).toSet()
        val stepped = dayRange(first.minusDays(1), today.plusDays(1))
        val runs = missingRuns(stepped) { it < today && it in keptDays }
        assertEquals(listOf(listOf(first.minusDays(1)), listOf(today)), runs)
    }

    @Test
    fun `dailyMeans caches past days including empty ones, always re-reads today, and clears on clear`() = runBlocking {
        val today = first.plusDays(2)
        var calls = 0
        val firstPass = PastDays.dailyMeans(
            RespiratoryRateRecord::class,
            emptySet(),
            first,
            today.plusDays(1),
            today,
        ) { from, until ->
            calls++
            buildMap {
                if (first in dayRange(from, until)) put(first, 14.0)
                if (today in dayRange(from, until)) put(today, 16.0)
            }
        }
        assertEquals(1, calls)
        assertEquals(mapOf(first to 14.0, today to 16.0), firstPass)

        val fetchedRanges = mutableListOf<Pair<LocalDate, LocalDate>>()
        val secondPass = PastDays.dailyMeans(
            RespiratoryRateRecord::class,
            emptySet(),
            first,
            today.plusDays(1),
            today,
        ) { from, until ->
            fetchedRanges += from to until
            mapOf(today to 17.0)
        }
        assertEquals(listOf(today to today.plusDays(1)), fetchedRanges)
        assertEquals(mapOf(first to 14.0, today to 17.0), secondPass)

        PastDays.clear()
        val afterClear = mutableListOf<Pair<LocalDate, LocalDate>>()
        PastDays.dailyMeans(
            RespiratoryRateRecord::class,
            emptySet(),
            first,
            today.plusDays(1),
            today,
        ) { from, until ->
            afterClear += from to until
            emptyMap()
        }
        assertEquals(listOf(first to today.plusDays(1)), afterClear)
    }

    @Test
    fun `hrvNights caches past nights, always re-reads today, and clears on clear`() = runBlocking {
        val today = first.plusDays(2)
        val yesterday = first.plusDays(1)
        val firstPass = PastDays.hrvNights(emptySet(), first, today, today) { _, _ ->
            mapOf(first to 45.0, today to 50.0)
        }
        assertEquals(mapOf(first to 45.0, today to 50.0), firstPass)

        val fetchedRanges = mutableListOf<Pair<LocalDate, LocalDate>>()
        val secondPass = PastDays.hrvNights(emptySet(), first, today, today) { from, through ->
            fetchedRanges += from to through
            mapOf(today to 52.0)
        }
        assertEquals(listOf(today to today), fetchedRanges)
        assertEquals(mapOf(first to 45.0, today to 52.0), secondPass)
        assertNull(secondPass[yesterday])

        PastDays.clear()
        val afterClear = mutableListOf<Pair<LocalDate, LocalDate>>()
        PastDays.hrvNights(emptySet(), first, today, today) { from, through ->
            afterClear += from to through
            emptyMap()
        }
        assertEquals(listOf(first to today), afterClear)
    }

    @Test
    fun `dayZone caches past days including null, always re-reads today, and clears on clear`() = runBlocking {
        val today = first.plusDays(2)
        val yesterday = first.plusDays(1)
        val phone = ZoneOffset.UTC
        val berlin = ZoneOffset.ofHours(1)

        var pastCalls = 0
        assertEquals(berlin, PastDays.dayZone(first, phone, today) { pastCalls++; berlin })
        assertEquals(berlin, PastDays.dayZone(first, phone, today) { pastCalls++; phone })
        assertEquals(1, pastCalls)

        var nullCalls = 0
        assertNull(PastDays.dayZone(yesterday, phone, today) { nullCalls++; null })
        assertNull(PastDays.dayZone(yesterday, phone, today) { nullCalls++; berlin })
        assertEquals(1, nullCalls)

        var todayCalls = 0
        assertEquals(berlin, PastDays.dayZone(today, phone, today) { todayCalls++; berlin })
        assertEquals(phone, PastDays.dayZone(today, phone, today) { todayCalls++; phone })
        assertEquals(2, todayCalls)

        PastDays.clear()
        assertEquals(phone, PastDays.dayZone(first, phone, today) { pastCalls++; phone })
        assertEquals(2, pastCalls)
    }
}
