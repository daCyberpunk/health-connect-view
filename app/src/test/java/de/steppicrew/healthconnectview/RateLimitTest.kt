package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.health.RateLimit
import de.steppicrew.healthconnectview.health.RateLimitCooldownException
import de.steppicrew.healthconnectview.health.isBackgroundRefusal
import de.steppicrew.healthconnectview.health.isRateLimited
import de.steppicrew.healthconnectview.health.rethrowRefusal
import de.steppicrew.healthconnectview.util.catching
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitTest {
    @After
    fun clearCooldown() {
        RateLimit.clearCooldown()
    }
    /** Word for word what the Health Connect app on Android 13 sent, 01.12.2026. */
    private val android13 = "Request rejected. Rate limited request quota has been exceeded. " +
        "Please wait until quota has replenished before making further requests."

    @Test
    fun `the Health Connect app's refusal is recognised by its message`() {
        assertTrue(IllegalStateException(android13).isRateLimited())
    }

    @Test
    fun `a refusal wrapped in another exception is still recognised`() {
        assertTrue(RuntimeException("read failed", IllegalStateException(android13)).isRateLimited())
    }

    @Test
    fun `other failures are not taken for a refusal`() {
        assertFalse(SecurityException("Caller does not have permission").isRateLimited())
        assertFalse(IllegalArgumentException("Either use TimeRangeFilter with LocalDateTime").isRateLimited())
        assertFalse(IllegalStateException().isRateLimited())
    }

    @Test
    fun `a refusal counts as recent for a quarter of an hour`() {
        val at = 1_000_000L
        assertTrue(RateLimit.recentlyRefused(at, now = at + 14 * 60_000))
        assertFalse(RateLimit.recentlyRefused(at, now = at + 16 * 60_000))
        assertFalse(RateLimit.recentlyRefused(null, now = at))
    }

    /** As a user's screenshot showed it after leaving the app mid-load, 30.11.2026. */
    @Test
    fun `a refusal for being in the background is recognised and is not a quota refusal`() {
        val background = IllegalStateException(
            "android.health.connect.HealthConnectException: java.lang.SecurityException: " +
                "de.steppicrew.healthconnectviewmust be in foreground to call aggregate method: " +
                "uid 10013 does not have android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND.",
        )
        assertTrue(background.isBackgroundRefusal())
        assertFalse(background.isRateLimited())
        assertFalse(IllegalStateException(android13).isBackgroundRefusal())
    }

    @Test
    fun `cooldown exception is recognised as rate-limited and not a background refusal`() {
        val ex = RateLimitCooldownException()
        assertTrue(ex.isRateLimited())
        assertFalse(ex.isBackgroundRefusal())
    }

    @Test
    fun `noteRefused activates cooldown for COOLDOWN_MS and expires afterwards`() {
        val at = 2_000_000L
        RateLimit.noteRefused(at)
        assertTrue(RateLimit.isCoolingDown(at))
        assertTrue(RateLimit.isCoolingDown(at + RateLimit.COOLDOWN_MS - 1))
        assertFalse(RateLimit.isCoolingDown(at + RateLimit.COOLDOWN_MS))
    }

    @Test
    fun `clearCooldown ends the circuit breaker while keeping the recent refusal notice`() {
        val at = 3_000_000L
        RateLimit.noteRefused(at)
        RateLimit.clearCooldown()
        assertFalse(RateLimit.isCoolingDown(at))
        assertTrue(RateLimit.recentlyRefused(RateLimit.lastRefusedAt.value, now = at + 1_000L))
    }

    @Test
    fun `rethrowRefusal rethrows Android 13 quota refusal`() {
        val ex = IllegalStateException(android13)
        val thrown = assertThrows(IllegalStateException::class.java) {
            catching<String> { throw ex }.rethrowRefusal()
        }
        assertEquals(ex, thrown)
    }

    @Test
    fun `rethrowRefusal rethrows RateLimitCooldownException`() {
        val ex = RateLimitCooldownException()
        val thrown = assertThrows(RateLimitCooldownException::class.java) {
            catching<String> { throw ex }.rethrowRefusal()
        }
        assertEquals(ex, thrown)
    }

    @Test
    fun `rethrowRefusal rethrows background refusal`() {
        val background = IllegalStateException(
            "android.health.connect.HealthConnectException: java.lang.SecurityException: " +
                "de.steppicrew.healthconnectviewmust be in foreground to call aggregate method: " +
                "uid 10013 does not have android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND.",
        )
        val thrown = assertThrows(IllegalStateException::class.java) {
            catching<String> { throw background }.rethrowRefusal()
        }
        assertEquals(background, thrown)
    }

    @Test
    fun `rethrowRefusal lets non-refusal exceptions fall through to getOrDefault`() {
        val result = catching<String> { throw IllegalArgumentException("unsupported") }
            .rethrowRefusal()
            .getOrDefault("fallback")
        assertEquals("fallback", result)
    }

    @Test
    fun `rethrowRefusal passes successes through unchanged`() {
        val result = catching { "ok" }
            .rethrowRefusal()
            .getOrDefault("fallback")
        assertEquals("ok", result)
    }
}
