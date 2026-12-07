package de.steppicrew.healthconnectview.health

import android.content.Context
import android.os.Process
import android.util.Log
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.aggregate.AggregationResultGroupedByDuration
import androidx.health.connect.client.aggregate.AggregationResultGroupedByPeriod
import androidx.health.connect.client.changes.Change
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.CyclingPedalingCadenceRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.WheelchairPushesRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.time.TimeRangeFilter
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.lang.reflect.Modifier
import java.time.Duration
import java.time.Instant
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass

private object MetricKeys {
    private val names: Map<AggregateMetric<*>, String> = mapOf(
        ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL to "ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL",
        BasalMetabolicRateRecord.BASAL_CALORIES_TOTAL to "BasalMetabolicRateRecord.BASAL_CALORIES_TOTAL",
        BloodPressureRecord.SYSTOLIC_AVG to "BloodPressureRecord.SYSTOLIC_AVG",
        BloodPressureRecord.SYSTOLIC_MIN to "BloodPressureRecord.SYSTOLIC_MIN",
        BloodPressureRecord.SYSTOLIC_MAX to "BloodPressureRecord.SYSTOLIC_MAX",
        BloodPressureRecord.DIASTOLIC_AVG to "BloodPressureRecord.DIASTOLIC_AVG",
        BloodPressureRecord.DIASTOLIC_MIN to "BloodPressureRecord.DIASTOLIC_MIN",
        BloodPressureRecord.DIASTOLIC_MAX to "BloodPressureRecord.DIASTOLIC_MAX",
        CyclingPedalingCadenceRecord.RPM_AVG to "CyclingPedalingCadenceRecord.RPM_AVG",
        CyclingPedalingCadenceRecord.RPM_MIN to "CyclingPedalingCadenceRecord.RPM_MIN",
        CyclingPedalingCadenceRecord.RPM_MAX to "CyclingPedalingCadenceRecord.RPM_MAX",
        DistanceRecord.DISTANCE_TOTAL to "DistanceRecord.DISTANCE_TOTAL",
        ElevationGainedRecord.ELEVATION_GAINED_TOTAL to "ElevationGainedRecord.ELEVATION_GAINED_TOTAL",
        ExerciseSessionRecord.EXERCISE_DURATION_TOTAL to "ExerciseSessionRecord.EXERCISE_DURATION_TOTAL",
        FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL to "FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL",
        HeartRateRecord.BPM_AVG to "HeartRateRecord.BPM_AVG",
        HeartRateRecord.BPM_MIN to "HeartRateRecord.BPM_MIN",
        HeartRateRecord.BPM_MAX to "HeartRateRecord.BPM_MAX",
        HeightRecord.HEIGHT_AVG to "HeightRecord.HEIGHT_AVG",
        HydrationRecord.VOLUME_TOTAL to "HydrationRecord.VOLUME_TOTAL",
        NutritionRecord.ENERGY_TOTAL to "NutritionRecord.ENERGY_TOTAL",
        NutritionRecord.ENERGY_FROM_FAT_TOTAL to "NutritionRecord.ENERGY_FROM_FAT_TOTAL",
        NutritionRecord.TOTAL_FAT_TOTAL to "NutritionRecord.TOTAL_FAT_TOTAL",
        NutritionRecord.SATURATED_FAT_TOTAL to "NutritionRecord.SATURATED_FAT_TOTAL",
        NutritionRecord.MONOUNSATURATED_FAT_TOTAL to "NutritionRecord.MONOUNSATURATED_FAT_TOTAL",
        NutritionRecord.POLYUNSATURATED_FAT_TOTAL to "NutritionRecord.POLYUNSATURATED_FAT_TOTAL",
        NutritionRecord.UNSATURATED_FAT_TOTAL to "NutritionRecord.UNSATURATED_FAT_TOTAL",
        NutritionRecord.TRANS_FAT_TOTAL to "NutritionRecord.TRANS_FAT_TOTAL",
        NutritionRecord.CHOLESTEROL_TOTAL to "NutritionRecord.CHOLESTEROL_TOTAL",
        NutritionRecord.TOTAL_CARBOHYDRATE_TOTAL to "NutritionRecord.TOTAL_CARBOHYDRATE_TOTAL",
        NutritionRecord.SUGAR_TOTAL to "NutritionRecord.SUGAR_TOTAL",
        NutritionRecord.DIETARY_FIBER_TOTAL to "NutritionRecord.DIETARY_FIBER_TOTAL",
        NutritionRecord.PROTEIN_TOTAL to "NutritionRecord.PROTEIN_TOTAL",
        NutritionRecord.SODIUM_TOTAL to "NutritionRecord.SODIUM_TOTAL",
        NutritionRecord.POTASSIUM_TOTAL to "NutritionRecord.POTASSIUM_TOTAL",
        NutritionRecord.CALCIUM_TOTAL to "NutritionRecord.CALCIUM_TOTAL",
        NutritionRecord.MAGNESIUM_TOTAL to "NutritionRecord.MAGNESIUM_TOTAL",
        NutritionRecord.IRON_TOTAL to "NutritionRecord.IRON_TOTAL",
        NutritionRecord.ZINC_TOTAL to "NutritionRecord.ZINC_TOTAL",
        NutritionRecord.PHOSPHORUS_TOTAL to "NutritionRecord.PHOSPHORUS_TOTAL",
        NutritionRecord.CHLORIDE_TOTAL to "NutritionRecord.CHLORIDE_TOTAL",
        NutritionRecord.IODINE_TOTAL to "NutritionRecord.IODINE_TOTAL",
        NutritionRecord.SELENIUM_TOTAL to "NutritionRecord.SELENIUM_TOTAL",
        NutritionRecord.COPPER_TOTAL to "NutritionRecord.COPPER_TOTAL",
        NutritionRecord.MANGANESE_TOTAL to "NutritionRecord.MANGANESE_TOTAL",
        NutritionRecord.CHROMIUM_TOTAL to "NutritionRecord.CHROMIUM_TOTAL",
        NutritionRecord.MOLYBDENUM_TOTAL to "NutritionRecord.MOLYBDENUM_TOTAL",
        NutritionRecord.VITAMIN_A_TOTAL to "NutritionRecord.VITAMIN_A_TOTAL",
        NutritionRecord.VITAMIN_C_TOTAL to "NutritionRecord.VITAMIN_C_TOTAL",
        NutritionRecord.VITAMIN_D_TOTAL to "NutritionRecord.VITAMIN_D_TOTAL",
        NutritionRecord.VITAMIN_E_TOTAL to "NutritionRecord.VITAMIN_E_TOTAL",
        NutritionRecord.VITAMIN_K_TOTAL to "NutritionRecord.VITAMIN_K_TOTAL",
        NutritionRecord.THIAMIN_TOTAL to "NutritionRecord.THIAMIN_TOTAL",
        NutritionRecord.RIBOFLAVIN_TOTAL to "NutritionRecord.RIBOFLAVIN_TOTAL",
        NutritionRecord.NIACIN_TOTAL to "NutritionRecord.NIACIN_TOTAL",
        NutritionRecord.PANTOTHENIC_ACID_TOTAL to "NutritionRecord.PANTOTHENIC_ACID_TOTAL",
        NutritionRecord.VITAMIN_B6_TOTAL to "NutritionRecord.VITAMIN_B6_TOTAL",
        NutritionRecord.BIOTIN_TOTAL to "NutritionRecord.BIOTIN_TOTAL",
        NutritionRecord.FOLATE_TOTAL to "NutritionRecord.FOLATE_TOTAL",
        NutritionRecord.FOLIC_ACID_TOTAL to "NutritionRecord.FOLIC_ACID_TOTAL",
        NutritionRecord.VITAMIN_B12_TOTAL to "NutritionRecord.VITAMIN_B12_TOTAL",
        NutritionRecord.CAFFEINE_TOTAL to "NutritionRecord.CAFFEINE_TOTAL",
        PowerRecord.POWER_AVG to "PowerRecord.POWER_AVG",
        PowerRecord.POWER_MIN to "PowerRecord.POWER_MIN",
        PowerRecord.POWER_MAX to "PowerRecord.POWER_MAX",
        RestingHeartRateRecord.BPM_AVG to "RestingHeartRateRecord.BPM_AVG",
        RestingHeartRateRecord.BPM_MIN to "RestingHeartRateRecord.BPM_MIN",
        RestingHeartRateRecord.BPM_MAX to "RestingHeartRateRecord.BPM_MAX",
        SleepSessionRecord.SLEEP_DURATION_TOTAL to "SleepSessionRecord.SLEEP_DURATION_TOTAL",
        SpeedRecord.SPEED_AVG to "SpeedRecord.SPEED_AVG",
        SpeedRecord.SPEED_MIN to "SpeedRecord.SPEED_MIN",
        SpeedRecord.SPEED_MAX to "SpeedRecord.SPEED_MAX",
        StepsRecord.COUNT_TOTAL to "StepsRecord.COUNT_TOTAL",
        StepsCadenceRecord.RATE_AVG to "StepsCadenceRecord.RATE_AVG",
        StepsCadenceRecord.RATE_MIN to "StepsCadenceRecord.RATE_MIN",
        StepsCadenceRecord.RATE_MAX to "StepsCadenceRecord.RATE_MAX",
        TotalCaloriesBurnedRecord.ENERGY_TOTAL to "TotalCaloriesBurnedRecord.ENERGY_TOTAL",
        WeightRecord.WEIGHT_AVG to "WeightRecord.WEIGHT_AVG",
        WeightRecord.WEIGHT_MIN to "WeightRecord.WEIGHT_MIN",
        WeightRecord.WEIGHT_MAX to "WeightRecord.WEIGHT_MAX",
        WheelchairPushesRecord.COUNT_TOTAL to "WheelchairPushesRecord.COUNT_TOTAL",
    )

    fun keyOf(metric: AggregateMetric<*>): String = names[metric] ?: metric.toString()
}

/**
 * Debug-only Health Connect IPC & cache tracer.
 *
 * Assigns a monotonic UID (`hc-000001`, ...) to every Health Connect request and cache lookup,
 * correlates requests with their exact responses in Logcat (`HCTrace`) and under
 * `files/hc-trace/<session>/` (`requests.jsonl`, `responses.jsonl`, `paired.log`).
 *
 * Local diagnostic tool only; the release source set replaces this object with a no-op stub.
 */
object HcTrace {
    const val ACTIVE = true

    private const val TAG = "HCTrace"
    private const val MAX_SESSIONS = 10
    private const val LOGCAT_CHUNK = 3400
    private const val MAX_COLLECTION_ITEMS = 50

    private val seq = AtomicLong(0L)
    private val startedAtMs = System.currentTimeMillis()
    private val fileLock = Any()

    @Volatile
    private var sessionDir: File? = null
    private var reqWriter: BufferedWriter? = null
    private var respWriter: BufferedWriter? = null
    private var pairedWriter: BufferedWriter? = null

    fun init(context: Context) {
        if (sessionDir != null) return
        synchronized(fileLock) {
            if (sessionDir != null) return
            val base = runCatching { context.filesDir }.getOrNull() ?: return
            val root = File(base, "hc-trace")
            if (!root.exists()) root.mkdirs()
            pruneOldSessions(root)
            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
                .withZone(ZoneOffset.UTC)
                .format(Instant.now())
            val dir = File(root, "${stamp}_p${Process.myPid()}")
            dir.mkdirs()
            reqWriter = BufferedWriter(FileWriter(File(dir, "requests.jsonl"), true))
            respWriter = BufferedWriter(FileWriter(File(dir, "responses.jsonl"), true))
            pairedWriter = BufferedWriter(FileWriter(File(dir, "paired.log"), true))
            sessionDir = dir
            logcat("SESSION dir=${dir.absolutePath}")
        }
    }

    fun begin(
        context: CoroutineContext,
        kind: String,
        method: String,
        params: Map<String, Any?>,
    ): String {
        val uid = nextUid()
        val now = Instant.now()
        val elapsedMs = System.currentTimeMillis() - startedAtMs
        val part = context[CallTally.Part]?.name ?: "?"
        val thread = Thread.currentThread().name

        val json = JSONObject()
            .put("uid", uid)
            .put("type", "REQ")
            .put("ts", now.toString())
            .put("elapsedMs", elapsedMs)
            .put("part", part)
            .put("thread", thread)
            .put("kind", kind)
            .put("method", method)
            .put("params", toJsonValue(params))

        val paired = "$now REQ   [uid=$uid] part=\"$part\" kind=\"$kind\" method=$method params=${json.getJSONObject("params")}"
        writeRequest(json.toString(), paired)
        logcat("REQ   [uid=$uid] part=\"$part\" kind=\"$kind\" method=$method ${json.getJSONObject("params")}")
        return uid
    }

    fun endSuccess(uid: String, startNanos: Long, payload: Map<String, Any?>) {
        val now = Instant.now()
        val durationMs = (System.nanoTime() - startNanos) / 1_000_000L
        val payloadJson = toJsonValue(payload)
        val json = JSONObject()
            .put("uid", uid)
            .put("type", "RESP")
            .put("ts", now.toString())
            .put("durationMs", durationMs)
            .put("status", "OK")
            .put("payload", payloadJson)

        val paired = "$now RESP  [uid=$uid] status=OK (${durationMs}ms) $payloadJson"
        writeResponse(json.toString(), paired)
        logcat("RESP  [uid=$uid] status=OK (${durationMs}ms) $payloadJson")
    }

    fun endError(uid: String, startNanos: Long, error: Throwable) {
        val now = Instant.now()
        val durationMs = (System.nanoTime() - startNanos) / 1_000_000L
        val status = if (error is kotlinx.coroutines.CancellationException) "CANCELLED" else "ERROR"
        val errObj = JSONObject()
            .put("exception", error::class.java.name)
            .put("message", error.message)
        val json = JSONObject()
            .put("uid", uid)
            .put("type", "RESP")
            .put("ts", now.toString())
            .put("durationMs", durationMs)
            .put("status", status)
            .put("error", errObj)

        val paired = "$now RESP  [uid=$uid] status=$status (${durationMs}ms) $errObj"
        writeResponse(json.toString(), paired)
        logcat("RESP  [uid=$uid] status=$status (${durationMs}ms) $errObj")
    }

    fun noteCache(
        context: CoroutineContext,
        store: String,
        hit: Boolean,
        key: String,
        detail: String = "",
    ) {
        val uid = nextUid()
        val now = Instant.now()
        val elapsedMs = System.currentTimeMillis() - startedAtMs
        val part = context[CallTally.Part]?.name ?: "?"
        val json = JSONObject()
            .put("uid", uid)
            .put("type", "CACHE")
            .put("ts", now.toString())
            .put("elapsedMs", elapsedMs)
            .put("part", part)
            .put("store", store)
            .put("hit", hit)
            .put("key", key)
            .put("detail", detail)

        val paired = "$now CACHE [uid=$uid] part=\"$part\" store=$store hit=$hit key=$key${if (detail.isNotEmpty()) " detail=$detail" else ""}"
        writeRequest(json.toString(), paired)
        logcat("CACHE [uid=$uid] part=\"$part\" store=$store hit=$hit key=$key${if (detail.isNotEmpty()) " $detail" else ""}")
    }

    fun readRecordsParams(
        type: KClass<out Record>,
        range: TimeRangeFilter,
        origins: Set<DataOrigin>,
        ascending: Boolean,
        pageSize: Int,
        pageToken: String?,
    ): Map<String, Any?> = linkedMapOf(
        "recordType" to (type.simpleName ?: type.qualifiedName),
        "range" to describeRange(range),
        "origins" to origins.map { it.packageName }.sorted(),
        "ascendingOrder" to ascending,
        "pageSize" to pageSize,
        "pageToken" to pageToken,
    )

    fun readRecordsResult(records: List<Record>, nextPageToken: String?): Map<String, Any?> = linkedMapOf(
        "count" to records.size,
        "nextPageToken" to nextPageToken,
        "records" to records.map { recordToMap(it) },
    )

    fun aggregateParams(
        metrics: Set<AggregateMetric<*>>,
        range: TimeRangeFilter,
        origins: Set<DataOrigin>,
    ): Map<String, Any?> = linkedMapOf(
        "metrics" to metrics.map(MetricKeys::keyOf).sorted(),
        "range" to describeRange(range),
        "origins" to origins.map { it.packageName }.sorted(),
    )

    fun aggregateResult(
        metrics: Set<AggregateMetric<*>>,
        result: AggregationResult,
    ): Map<String, Any?> {
        val values = linkedMapOf<String, Any?>()
        for (metric in metrics.sortedBy(MetricKeys::keyOf)) {
            values[MetricKeys.keyOf(metric)] = result[metric]?.toString()
        }
        return linkedMapOf(
            "dataOrigins" to result.dataOrigins.map { it.packageName }.sorted(),
            "values" to values,
        )
    }

    fun periodParams(
        metrics: Set<AggregateMetric<*>>,
        range: TimeRangeFilter,
        bucket: Period,
        origins: Set<DataOrigin>,
    ): Map<String, Any?> = linkedMapOf(
        "metrics" to metrics.map(MetricKeys::keyOf).sorted(),
        "range" to describeRange(range),
        "slicer" to bucket.toString(),
        "origins" to origins.map { it.packageName }.sorted(),
    )

    fun periodResult(
        metrics: Set<AggregateMetric<*>>,
        buckets: List<AggregationResultGroupedByPeriod>,
    ): Map<String, Any?> = linkedMapOf(
        "bucketCount" to buckets.size,
        "buckets" to buckets.map { bucket ->
            val values = linkedMapOf<String, Any?>()
            for (metric in metrics.sortedBy(MetricKeys::keyOf)) {
                bucket.result[metric]?.let { values[MetricKeys.keyOf(metric)] = it.toString() }
            }
            linkedMapOf(
                "startTime" to bucket.startTime.toString(),
                "endTime" to bucket.endTime.toString(),
                "dataOrigins" to bucket.result.dataOrigins.map { it.packageName }.sorted(),
                "values" to values,
            )
        },
    )

    fun durationParams(
        metrics: Set<AggregateMetric<*>>,
        range: TimeRangeFilter,
        bucket: Duration,
        origins: Set<DataOrigin>,
    ): Map<String, Any?> = linkedMapOf(
        "metrics" to metrics.map(MetricKeys::keyOf).sorted(),
        "range" to describeRange(range),
        "slicer" to bucket.toString(),
        "origins" to origins.map { it.packageName }.sorted(),
    )

    fun durationResult(
        metrics: Set<AggregateMetric<*>>,
        buckets: List<AggregationResultGroupedByDuration>,
    ): Map<String, Any?> = linkedMapOf(
        "bucketCount" to buckets.size,
        "buckets" to buckets.map { bucket ->
            val values = linkedMapOf<String, Any?>()
            for (metric in metrics.sortedBy(MetricKeys::keyOf)) {
                bucket.result[metric]?.let { values[MetricKeys.keyOf(metric)] = it.toString() }
            }
            linkedMapOf(
                "startTime" to bucket.startTime.toString(),
                "endTime" to bucket.endTime.toString(),
                "zoneOffset" to bucket.zoneOffset.toString(),
                "dataOrigins" to bucket.result.dataOrigins.map { it.packageName }.sorted(),
                "values" to values,
            )
        },
    )

    fun recordResult(record: Record): Map<String, Any?> = linkedMapOf(
        "record" to recordToMap(record),
    )

    fun changesResult(
        expired: Boolean,
        hasMore: Boolean,
        nextToken: String?,
        changes: List<Change>,
    ): Map<String, Any?> = linkedMapOf(
        "changesTokenExpired" to expired,
        "hasMore" to hasMore,
        "nextChangesToken" to nextToken,
        "changeCount" to changes.size,
        "changes" to changes.map { change ->
            when (change) {
                is UpsertionChange -> linkedMapOf(
                    "kind" to "upsert",
                    "record" to recordToMap(change.record),
                )
                is DeletionChange -> linkedMapOf(
                    "kind" to "delete",
                    "recordId" to change.recordId,
                )
                else -> linkedMapOf("kind" to change::class.simpleName)
            }
        },
    )

    private fun nextUid(): String = "hc-%06d".format(Locale.US, seq.incrementAndGet())

    private fun describeRange(range: TimeRangeFilter): Map<String, Any?> = linkedMapOf(
        "startTime" to range.startTime?.toString(),
        "endTime" to range.endTime?.toString(),
        "localStartTime" to range.localStartTime?.toString(),
        "localEndTime" to range.localEndTime?.toString(),
    )

    private fun recordToMap(record: Record): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>(
            "recordType" to (record::class.simpleName ?: record::class.qualifiedName),
            "id" to record.metadata.id,
            "clientRecordId" to record.metadata.clientRecordId,
            "dataOrigin" to record.metadata.dataOrigin.packageName,
            "lastModifiedTime" to record.metadata.lastModifiedTime.toString(),
            "recordingMethod" to record.metadata.recordingMethod,
        )
        record.metadata.device?.let { device ->
            out["device"] = "${device.type}:${device.manufacturer.orEmpty()}:${device.model.orEmpty()}"
        }
        when (record) {
            is ExerciseSessionRecord -> {
                out["startTime"] = record.startTime.toString()
                out["startZoneOffset"] = record.startZoneOffset?.toString()
                out["endTime"] = record.endTime.toString()
                out["endZoneOffset"] = record.endZoneOffset?.toString()
                out["exerciseType"] = record.exerciseType
                out["title"] = record.title
                out["notes"] = record.notes
                out["lapsCount"] = record.laps.size
                out["segmentsCount"] = record.segments.size
                out["exerciseRouteResult"] = record.exerciseRouteResult::class.simpleName
            }
            is SleepSessionRecord -> {
                out["startTime"] = record.startTime.toString()
                out["startZoneOffset"] = record.startZoneOffset?.toString()
                out["endTime"] = record.endTime.toString()
                out["endZoneOffset"] = record.endZoneOffset?.toString()
                out["title"] = record.title
                out["notes"] = record.notes
                out["stagesCount"] = record.stages.size
                out["stages"] = record.stages.take(MAX_COLLECTION_ITEMS).map { stage ->
                    "${stage.stage}@${stage.startTime}..${stage.endTime}"
                }
            }
            else -> extractRecordGetters(record, out)
        }
        return out
    }

    private fun extractRecordGetters(record: Record, out: MutableMap<String, Any?>) {
        val methods = record::class.java.methods
            .filter { m ->
                Modifier.isPublic(m.modifiers) &&
                    !Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 0 &&
                    m.name.startsWith("get") &&
                    m.name.length > 3 &&
                    m.name != "getClass" &&
                    m.name != "getMetadata"
            }
            .sortedBy { it.name }
        for (method in methods) {
            val rawName = method.name.removePrefix("get")
            val propName = rawName.replaceFirstChar { it.lowercase(Locale.US) }
            if (out.containsKey(propName)) continue
            val value = runCatching { method.invoke(record) }.getOrNull() ?: continue
            out[propName] = summarizeFieldValue(value)
        }
    }

    private fun summarizeFieldValue(value: Any): Any = when (value) {
        is Number, is Boolean, is String -> value
        is Instant, is ZoneOffset, is Enum<*> -> value.toString()
        is Collection<*> -> linkedMapOf(
            "size" to value.size,
            "items" to value.take(MAX_COLLECTION_ITEMS).map { item -> item?.toString() },
        )
        else -> value.toString()
    }

    private fun toJsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is JSONObject, is JSONArray, is Boolean, is Number, is String -> value
        is Map<*, *> -> JSONObject().apply {
            for ((k, v) in value) {
                put(k?.toString() ?: "null", toJsonValue(v))
            }
        }
        is Iterable<*> -> JSONArray().apply {
            for (item in value) put(toJsonValue(item))
        }
        else -> value.toString()
    }

    private fun writeRequest(jsonLine: String, pairedLine: String) {
        synchronized(fileLock) {
            try {
                reqWriter?.apply { write(jsonLine); newLine(); flush() }
                pairedWriter?.apply { write(pairedLine); newLine(); flush() }
            } catch (_: Throwable) {
            }
        }
    }

    private fun writeResponse(jsonLine: String, pairedLine: String) {
        synchronized(fileLock) {
            try {
                respWriter?.apply { write(jsonLine); newLine(); flush() }
                pairedWriter?.apply { write(pairedLine); newLine(); flush() }
            } catch (_: Throwable) {
            }
        }
    }

    private fun logcat(message: String) {
        if (message.length <= LOGCAT_CHUNK) {
            try {
                Log.i(TAG, message)
            } catch (_: Throwable) {
            }
            return
        }
        val chunks = message.chunked(LOGCAT_CHUNK)
        chunks.forEachIndexed { index, part ->
            try {
                Log.i(TAG, "[chunk ${index + 1}/${chunks.size}] $part")
            } catch (_: Throwable) {
            }
        }
    }

    private fun pruneOldSessions(root: File) {
        val dirs = root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: return
        val toDelete = dirs.size - (MAX_SESSIONS - 1)
        if (toDelete <= 0) return
        dirs.take(toDelete).forEach { it.deleteRecursively() }
    }
}
