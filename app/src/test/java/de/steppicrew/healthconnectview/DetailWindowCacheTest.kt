package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.health.Span
import de.steppicrew.healthconnectview.ui.dashboard.DetailWindowCache
import de.steppicrew.healthconnectview.ui.dashboard.DetailWindowKey
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailWindowCacheTest {

    private fun key(
        span: Span = Span.DAY,
        end: LocalDate = LocalDate.of(2026, 12, 6),
        source: String? = null,
        night: Boolean = false,
        historyGranted: Boolean = false,
    ) = DetailWindowKey(
        typeName = "HeartRateRecord",
        span = span,
        end = end,
        source = source,
        night = night,
        historyGranted = historyGranted,
    )

    @Test
    fun spansAreStoredAndRetrievedIndependently() {
        val cache = DetailWindowCache<String>()
        Span.entries.forEach { span ->
            cache.put(key(span = span), span.name)
        }

        Span.entries.forEach { span ->
            assertEquals(span.name, cache.get(key(span = span)))
        }
    }

    @Test
    fun keysDistinguishEndSourceNightAndHistory() {
        val cache = DetailWindowCache<String>()
        val base = key()
        val otherDate = key(end = LocalDate.of(2026, 12, 5))
        val withSource = key(source = "com.example.app")
        val withNight = key(night = true)
        val withHistory = key(historyGranted = true)

        cache.put(base, "base")
        cache.put(otherDate, "date")
        cache.put(withSource, "source")
        cache.put(withNight, "night")
        cache.put(withHistory, "history")

        assertEquals("base", cache.get(base))
        assertEquals("date", cache.get(otherDate))
        assertEquals("source", cache.get(withSource))
        assertEquals("night", cache.get(withNight))
        assertEquals("history", cache.get(withHistory))
    }

    @Test
    fun updateTransformsExistingAndIgnoresMissing() {
        val cache = DetailWindowCache<Int>()
        val existing = key(span = Span.WEEK)
        val missing = key(span = Span.MONTH)

        cache.put(existing, 1)
        cache.update(existing) { it + 10 }
        cache.update(missing) { it + 10 }

        assertEquals(11, cache.get(existing))
        assertNull(cache.get(missing))
    }

    @Test
    fun exceedingMaxEntriesEvictsLeastRecentlyUsed() {
        val cache = DetailWindowCache<String>(maxEntries = 2)
        val first = key(span = Span.DAY)
        val second = key(span = Span.WEEK)
        val third = key(span = Span.MONTH)

        cache.put(first, "day")
        cache.put(second, "week")
        assertEquals("day", cache.get(first))

        cache.put(third, "month")

        assertEquals("day", cache.get(first))
        assertNull(cache.get(second))
        assertEquals("month", cache.get(third))
    }

    @Test
    fun clearRemovesAllEntries() {
        val cache = DetailWindowCache<String>()
        val first = key(span = Span.DAY)
        val second = key(span = Span.YEAR)

        cache.put(first, "day")
        cache.put(second, "year")
        cache.clear()

        assertNull(cache.get(first))
        assertNull(cache.get(second))
    }
}
