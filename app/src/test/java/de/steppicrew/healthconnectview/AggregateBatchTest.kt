package de.steppicrew.healthconnectview

import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import de.steppicrew.healthconnectview.health.batchFetch
import de.steppicrew.healthconnectview.registry.RecordRegistry
import de.steppicrew.healthconnectview.ui.dashboard.dayTotalMetricBatches
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AggregateBatchTest {
    @Test
    fun `batchFetch uses one batch call when it succeeds`() = runBlocking {
        var batchCalls = 0
        var singleCalls = 0

        val result = batchFetch(
            keys = setOf("a", "b", "c"),
            fetchBatch = { keys ->
                batchCalls++
                keys.associateWith { it.length }
            },
            fetchSingle = {
                singleCalls++
                0
            },
        )

        assertEquals(1, batchCalls)
        assertEquals(0, singleCalls)
        assertEquals(mapOf("a" to 1, "b" to 1, "c" to 1), result)
    }

    @Test
    fun `batchFetch falls back to individual calls on a non-quota error`() = runBlocking {
        var batchCalls = 0
        val singleAttempts = mutableListOf<String>()

        val result = batchFetch(
            keys = setOf("ok1", "broken", "ok2"),
            fetchBatch = {
                batchCalls++
                throw IllegalArgumentException("unsupported metric")
            },
            fetchSingle = { key ->
                singleAttempts += key
                if (key == "broken") throw IllegalArgumentException("unsupported")
                key.length
            },
        )

        assertEquals(1, batchCalls)
        assertEquals(listOf("ok1", "broken", "ok2"), singleAttempts)
        assertEquals(mapOf("ok1" to 3, "ok2" to 3), result)
    }

    @Test
    fun `batchFetch does not fall back on a rate-limit refusal`() {
        var singleCalls = 0

        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                batchFetch(
                    keys = setOf("a", "b"),
                    fetchBatch = { throw IllegalStateException("Rate limited request quota has been exceeded") },
                    fetchSingle = {
                        singleCalls++
                        1
                    },
                )
            }
        }
        assertEquals(0, singleCalls)
    }

    @Test
    fun `batchFetch does not fall back on a background refusal`() {
        var singleCalls = 0

        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                batchFetch(
                    keys = setOf("a", "b"),
                    fetchBatch = { throw IllegalStateException("must be in foreground to call aggregate method") },
                    fetchSingle = {
                        singleCalls++
                        1
                    },
                )
            }
        }
        assertEquals(0, singleCalls)
    }

    @Test
    fun `batchFetch with empty keys makes no calls`() = runBlocking {
        var batchCalls = 0
        var singleCalls = 0

        val result = batchFetch<String, Int>(
            keys = emptySet(),
            fetchBatch = {
                batchCalls++
                emptyMap()
            },
            fetchSingle = {
                singleCalls++
                1
            },
        )

        assertTrue(result.isEmpty())
        assertEquals(0, batchCalls)
        assertEquals(0, singleCalls)
    }

    @Test
    fun `dayTotalMetricBatches groups by origin, skips ungranted and sessions, includes secondary and granted stack parts`() {
        val steps = RecordRegistry.spec(StepsRecord::class)
        val bp = RecordRegistry.spec(BloodPressureRecord::class)
        val totalCalories = RecordRegistry.spec(TotalCaloriesBurnedRecord::class)
        val activeCalories = RecordRegistry.spec(ActiveCaloriesBurnedRecord::class)
        val sleep = RecordRegistry.spec(SleepSessionRecord::class)
        val hrv = RecordRegistry.spec(HeartRateVariabilityRmssdRecord::class)

        val watch = setOf(DataOrigin("com.watch.app"))
        val combined = emptySet<DataOrigin>()

        // Grant steps, blood pressure, total calories, sleep, and HRV — deliberately NOT active calories first.
        val withoutActive = setOf(
            steps.permission,
            bp.permission,
            totalCalories.permission,
            sleep.permission,
            hrv.permission,
        )
        val batchesWithoutActive = dayTotalMetricBatches(
            specs = listOf(
                steps to combined,
                bp to watch,
                totalCalories to combined,
                activeCalories to combined, // ungranted -> skipped
                sleep to combined, // SESSIONS -> skipped
                hrv to combined, // nightlyStatus -> skipped
                steps to null, // unresolved origin -> skipped
            ),
            granted = withoutActive,
        )

        assertEquals(setOf(combined, watch), batchesWithoutActive.keys)
        assertEquals(
            setOf(StepsRecord.COUNT_TOTAL, TotalCaloriesBurnedRecord.ENERGY_TOTAL),
            batchesWithoutActive[combined],
        )
        assertEquals(
            setOf(BloodPressureRecord.SYSTOLIC_AVG, BloodPressureRecord.DIASTOLIC_AVG),
            batchesWithoutActive[watch],
        )
        assertFalse(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL in batchesWithoutActive.getValue(combined))

        // When active calories IS granted, totalCalories pulls in activeCalories as a stack component.
        val withActive = withoutActive + activeCalories.permission
        val batchesWithActive = dayTotalMetricBatches(
            specs = listOf(totalCalories to combined),
            granted = withActive,
        )
        assertEquals(
            setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
            batchesWithActive[combined],
        )
    }
}
