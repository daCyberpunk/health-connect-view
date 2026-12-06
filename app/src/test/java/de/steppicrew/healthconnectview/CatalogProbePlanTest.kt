package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.registry.RecordRegistry
import de.steppicrew.healthconnectview.ui.catalog.TypeStatus
import de.steppicrew.healthconnectview.ui.catalog.typesToProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogProbePlanTest {

    private val all = RecordRegistry.all.take(3)
    private val first = all[0]
    private val second = all[1]
    private val third = all[2]
    private val granted = setOf(first.permission, second.permission)

    @Test
    fun `fresh cache with no failures probes nothing`() {
        val cached = mapOf(
            first.type.simpleName.orEmpty() to TypeStatus.HAS_DATA,
            second.type.simpleName.orEmpty() to TypeStatus.NO_DATA,
        )
        val result = typesToProbe(
            all = all,
            granted = granted,
            cached = cached,
            cachedGranted = granted,
            now = 10_000L,
            cachedAt = 5_000L,
            ttlMs = 30_000L,
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `fresh cache re-probes only failed and checking types`() {
        val threeGranted = setOf(first.permission, second.permission, third.permission)
        val cached = mapOf(
            first.type.simpleName.orEmpty() to TypeStatus.HAS_DATA,
            second.type.simpleName.orEmpty() to TypeStatus.FAILED,
            third.type.simpleName.orEmpty() to TypeStatus.CHECKING,
        )
        val result = typesToProbe(
            all = all,
            granted = threeGranted,
            cached = cached,
            cachedGranted = threeGranted,
            now = 10_000L,
            cachedAt = 5_000L,
            ttlMs = 30_000L,
        )
        assertEquals(listOf(second, third), result)
    }

    @Test
    fun `newly granted permission probes only the newly granted types within ttl`() {
        val cached = mapOf(
            first.type.simpleName.orEmpty() to TypeStatus.HAS_DATA,
        )
        val result = typesToProbe(
            all = all,
            granted = granted,
            cached = cached,
            cachedGranted = setOf(first.permission),
            now = 10_000L,
            cachedAt = 5_000L,
            ttlMs = 30_000L,
        )
        assertEquals(listOf(second), result)
    }

    @Test
    fun `expired ttl re-probes all granted types`() {
        val cached = mapOf(
            first.type.simpleName.orEmpty() to TypeStatus.HAS_DATA,
            second.type.simpleName.orEmpty() to TypeStatus.NO_DATA,
        )
        val result = typesToProbe(
            all = all,
            granted = granted,
            cached = cached,
            cachedGranted = granted,
            now = 40_000L,
            cachedAt = 5_000L,
            ttlMs = 30_000L,
        )
        assertEquals(listOf(first, second), result)
    }

    @Test
    fun `ungranted types are never returned`() {
        val result = typesToProbe(
            all = all,
            granted = setOf(first.permission),
            cached = emptyMap(),
            cachedGranted = null,
            now = 10_000L,
            cachedAt = 0L,
            ttlMs = 30_000L,
        )
        assertEquals(listOf(first), result)
        assertTrue(result.none { it.permission == third.permission })
    }
}
