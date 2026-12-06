package de.steppicrew.healthconnectview.health

import android.content.Context
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.aggregate.AggregationResultGroupedByDuration
import androidx.health.connect.client.aggregate.AggregationResultGroupedByPeriod
import androidx.health.connect.client.changes.Change
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Period
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass

/**
 * Release build: Health Connect IPC tracing is absent, so nothing is logged or written to disk.
 */
object HcTrace {
    const val ACTIVE = false

    fun init(context: Context) = Unit

    fun begin(
        context: CoroutineContext,
        kind: String,
        method: String,
        params: Map<String, Any?>,
    ): String = ""

    fun endSuccess(uid: String, startNanos: Long, payload: Map<String, Any?>) = Unit

    fun endError(uid: String, startNanos: Long, error: Throwable) = Unit

    fun noteCache(
        context: CoroutineContext,
        store: String,
        hit: Boolean,
        key: String,
        detail: String = "",
    ) = Unit

    fun readRecordsParams(
        type: KClass<out Record>,
        range: TimeRangeFilter,
        origins: Set<DataOrigin>,
        ascending: Boolean,
        pageSize: Int,
        pageToken: String?,
    ): Map<String, Any?> = emptyMap()

    fun readRecordsResult(records: List<Record>, nextPageToken: String?): Map<String, Any?> = emptyMap()

    fun aggregateParams(
        metrics: Set<AggregateMetric<*>>,
        range: TimeRangeFilter,
        origins: Set<DataOrigin>,
    ): Map<String, Any?> = emptyMap()

    fun aggregateResult(
        metrics: Set<AggregateMetric<*>>,
        result: AggregationResult,
    ): Map<String, Any?> = emptyMap()

    fun periodParams(
        metrics: Set<AggregateMetric<*>>,
        range: TimeRangeFilter,
        bucket: Period,
        origins: Set<DataOrigin>,
    ): Map<String, Any?> = emptyMap()

    fun periodResult(
        metrics: Set<AggregateMetric<*>>,
        buckets: List<AggregationResultGroupedByPeriod>,
    ): Map<String, Any?> = emptyMap()

    fun durationParams(
        metrics: Set<AggregateMetric<*>>,
        range: TimeRangeFilter,
        bucket: Duration,
        origins: Set<DataOrigin>,
    ): Map<String, Any?> = emptyMap()

    fun durationResult(
        metrics: Set<AggregateMetric<*>>,
        buckets: List<AggregationResultGroupedByDuration>,
    ): Map<String, Any?> = emptyMap()

    fun recordResult(record: Record): Map<String, Any?> = emptyMap()

    fun changesResult(
        expired: Boolean,
        hasMore: Boolean,
        nextToken: String?,
        changes: List<Change>,
    ): Map<String, Any?> = emptyMap()
}
