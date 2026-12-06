package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.health.hasMorePages
import de.steppicrew.healthconnectview.health.nextPageToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginationTokenTest {

    @Test
    fun `hasMorePages treats null and empty string as end of stream`() {
        assertFalse(hasMorePages(null))
        assertFalse(hasMorePages(""))
    }

    @Test
    fun `hasMorePages returns true for non-empty cursor tokens`() {
        assertTrue(hasMorePages("tok1"))
        assertTrue(hasMorePages("12345"))
        assertTrue(hasMorePages("Y3Vyc29yLTE="))
    }

    @Test
    fun `nextPageToken returns null at end of stream for null or empty string`() {
        assertNull(nextPageToken(null, null))
        assertNull(nextPageToken(null, ""))
        assertNull(nextPageToken("tok2", null))
        assertNull(nextPageToken("tok2", ""))
    }

    @Test
    fun `nextPageToken advances across valid cursor transitions`() {
        assertEquals("tok1", nextPageToken(null, "tok1"))
        assertEquals("tok2", nextPageToken("tok1", "tok2"))
        assertEquals("Y3Vyc29yLTI=", nextPageToken("Y3Vyc29yLTE=", "Y3Vyc29yLTI="))
        assertEquals("42", nextPageToken("41", "42"))
    }

    @Test
    fun `nextPageToken returns null when cursor is stuck on the same token`() {
        assertNull(nextPageToken("tok1", "tok1"))
    }
}
