package de.steppicrew.healthconnectview.ui.catalog

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.steppicrew.healthconnectview.health.Availability
import de.steppicrew.healthconnectview.health.HealthRepository
import de.steppicrew.healthconnectview.health.ReadPolicy
import de.steppicrew.healthconnectview.health.TimeRange
import de.steppicrew.healthconnectview.health.resolveAvailability
import de.steppicrew.healthconnectview.registry.RecordRegistry
import de.steppicrew.healthconnectview.registry.RecordTypeSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Per-type state in the catalog list.
 *
 * [CHECKING] and [FAILED] are kept apart from [NO_DATA]: a single "unknown" drawn like an
 * empty type made every row read as empty while the probes were still running.
 */
enum class TypeStatus { HAS_DATA, NO_DATA, NOT_GRANTED, CHECKING, FAILED }

data class CatalogUiState(
    val availability: Availability = Availability.Available,
    val granted: Set<String> = emptySet(),
    val status: Map<String, TypeStatus> = emptyMap(),
    val loading: Boolean = true,
    /** Health Connect would not say what is granted: every type failed, none is locked. */
    val grantsUnknown: Boolean = false,
) {
    fun statusOf(spec: RecordTypeSpec<*>): TypeStatus =
        when {
            grantsUnknown -> TypeStatus.FAILED
            spec.permission !in granted -> TypeStatus.NOT_GRANTED
            else -> status[spec.type.simpleName] ?: TypeStatus.CHECKING
        }
}

class CatalogViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = HealthRepository(application)

    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    /** The refresh in flight, cancelled when a newer one starts. */
    private var loadJob: Job? = null
    private var loadStartedAt: Long = 0L
    private var cachedGranted: Set<String>? = null
    private var cachedAt: Long = 0L

    /**
     * Re-reads permissions and probes again, replacing a refresh still running: `init` and the
     * first ON_RESUME both start one, and two probes racing publish in the order they finish.
     */
    fun refresh() {
        val now = System.currentTimeMillis()
        if (loadJob?.isActive == true && now - loadStartedAt < DEBOUNCE_MS) return
        loadJob?.cancel()
        loadStartedAt = now
        loadJob = viewModelScope.launch {
            val shared = repository.sharing()
            val availability = resolveAvailability(getApplication())
            if (availability != Availability.Available) {
                _state.update { it.copy(availability = availability, loading = false) }
                return@launch
            }

            val granted = try {
                shared.grantedPermissions()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not "nothing granted": a padlock on every type would send the user to grant
                // what they already have. The next resume asks again.
                _state.update { it.copy(availability = availability, grantsUnknown = true, loading = false) }
                return@launch
            }
            val grantedNames = RecordRegistry.all
                .filter { it.permission in granted }
                .mapNotNull { it.type.simpleName }
                .toSet()
            _state.update { current ->
                current.copy(
                    availability = availability,
                    granted = granted,
                    status = current.status.filterKeys { it in grantedNames },
                    grantsUnknown = false,
                    loading = false,
                )
            }
            val ttlMs = if (ReadPolicy.fewerReads) FEWER_READS_TTL_MS else CACHE_TTL_MS
            val toProbe = typesToProbe(
                all = RecordRegistry.all,
                granted = granted,
                cached = _state.value.status,
                cachedGranted = cachedGranted,
                now = System.currentTimeMillis(),
                cachedAt = cachedAt,
                ttlMs = ttlMs,
            )
            if (toProbe.isNotEmpty()) {
                probeForData(shared, toProbe)
            }
            cachedGranted = granted
            cachedAt = System.currentTimeMillis()
        }
    }

    /**
     * Marks which granted types actually hold data, so the catalog can distinguish "nothing
     * recorded" from "not allowed to look". Each probe reads a single record; concurrency is
     * capped so that granting everything does not fire forty simultaneous IPC calls.
     */
    private suspend fun probeForData(shared: HealthRepository, specs: List<RecordTypeSpec<*>>) {
        val gate = Semaphore(MAX_CONCURRENT_PROBES)
        val range = TimeRange.YEAR.filter()
        val localRange = TimeRange.YEAR.localFilter()

        coroutineScope {
            specs
                .map { spec ->
                    async {
                        gate.withPermit {
                            // Not runCatching: that would turn a cancelled probe into a failed one.
                            val status = try {
                                val has = shared.hasData(
                                    type = spec.type,
                                    range = range,
                                    aggregateRange = localRange,
                                    metric = spec.aggregate,
                                )
                                if (has) TypeStatus.HAS_DATA else TypeStatus.NO_DATA
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                TypeStatus.FAILED
                            }
                            spec.type.simpleName.orEmpty() to status
                        }
                    }
                }
                .awaitAll()
                .let { results ->
                    _state.update { it.copy(status = it.status + results.toMap()) }
                }
        }
    }

    private companion object {
        const val MAX_CONCURRENT_PROBES = 6
        const val DEBOUNCE_MS = 500L
        const val CACHE_TTL_MS = 30_000L
        const val FEWER_READS_TTL_MS = 5 * 60_000L
    }
}

internal fun typesToProbe(
    all: List<RecordTypeSpec<*>>,
    granted: Set<String>,
    cached: Map<String, TypeStatus>,
    cachedGranted: Set<String>?,
    now: Long,
    cachedAt: Long,
    ttlMs: Long,
): List<RecordTypeSpec<*>> {
    val candidates = all.filter { it.permission in granted }
    if (cachedGranted == null || now - cachedAt >= ttlMs) return candidates
    return candidates.filter { spec ->
        val name = spec.type.simpleName.orEmpty()
        val prev = cached[name]
        spec.permission !in cachedGranted ||
            prev == null ||
            prev == TypeStatus.FAILED ||
            prev == TypeStatus.CHECKING
    }
}
