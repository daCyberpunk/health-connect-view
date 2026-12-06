package de.steppicrew.healthconnectview

import de.steppicrew.healthconnectview.health.CallTally
import de.steppicrew.healthconnectview.health.HcTrace
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class HcTraceTest {
    @Test
    fun `begin and endSuccess correlate by uid across log files`() {
        val tmp = Files.createTempDirectory("hctrace-test").toFile()
        try {
            val field = HcTrace::class.java.getDeclaredField("sessionDir")
            field.isAccessible = true
            val prevDir = field.get(HcTrace)

            // Only initialize if not already initialized in this JVM
            if (prevDir == null) {
                val reqF = HcTrace::class.java.getDeclaredField("reqWriter")
                val respF = HcTrace::class.java.getDeclaredField("respWriter")
                val pairF = HcTrace::class.java.getDeclaredField("pairedWriter")
                reqF.isAccessible = true
                respF.isAccessible = true
                pairF.isAccessible = true
                reqF.set(HcTrace, File(tmp, "requests.jsonl").bufferedWriter())
                respF.set(HcTrace, File(tmp, "responses.jsonl").bufferedWriter())
                pairF.set(HcTrace, File(tmp, "paired.log").bufferedWriter())
                field.set(HcTrace, tmp)
            }

            val ctx = CallTally.Part("tile ExerciseSessionRecord")
            val uid = HcTrace.begin(
                context = ctx,
                kind = "readNewest ExerciseSessionRecord",
                method = "readRecords",
                params = mapOf("recordType" to "ExerciseSessionRecord", "pageSize" to 500),
            )
            val t0 = System.nanoTime()
            HcTrace.endSuccess(uid, t0, mapOf("count" to 0, "records" to emptyList<Any>()))
            HcTrace.noteCache(ctx, "SharedReads", hit = true, key = "k1")

            assertTrue(uid.startsWith("hc-"))
            val dir = field.get(HcTrace) as File
            val reqLines = File(dir, "requests.jsonl").readLines().map { JSONObject(it) }
            val respLines = File(dir, "responses.jsonl").readLines().map { JSONObject(it) }
            val pairedText = File(dir, "paired.log").readText()

            assertTrue(reqLines.any { it.getString("uid") == uid && it.getString("method") == "readRecords" })
            assertTrue(respLines.any { it.getString("uid") == uid && it.getString("status") == "OK" })
            assertEquals(1, respLines.count { it.getString("uid") == uid })
            assertTrue(pairedText.contains("REQ   [uid=$uid]"))
            assertTrue(pairedText.contains("RESP  [uid=$uid]"))
            assertTrue(pairedText.contains("store=SharedReads hit=true"))
        } finally {
            tmp.deleteRecursively()
        }
    }
}
