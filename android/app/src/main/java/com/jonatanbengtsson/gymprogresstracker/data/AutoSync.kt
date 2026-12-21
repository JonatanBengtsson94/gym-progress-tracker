package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch

data class AutoSyncState(
    val isSyncing: Boolean = false,
    /** How the last sync went, or null before the first one has finished. */
    val lastResult: SyncResult? = null
)

/**
 * Syncs without the user asking: when [requestSync] is called, when a session starts, and when something
 * changes on the device that the server hasn't been told about. A request while a sync is running is
 * ignored. Without a session, a sync finishes at once with [SyncResult.NotLoggedIn].
 */
class AutoSync(
    private val syncRepository: SyncRepository,
    session: Flow<SessionState>,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(AutoSyncState())
    val state: StateFlow<AutoSyncState> = _state.asStateFlow()

    init {
        scope.launch {
            session.filterIsInstance<SessionState.LoggedIn>()
                .map { it.sessionId }
                .distinctUntilChanged()
                .collect { requestSync() }
        }
        scope.launch {
            var previous = 0
            // Only a rise counts: a sync lowers the count as it goes, and changes it can't send stay counted.
            syncRepository.pendingCount.collect { count ->
                if (count > previous) requestSync()
                previous = count
            }
        }
    }

    fun requestSync() {
        val before = _state.getAndUpdate { it.copy(isSyncing = true) }
        if (before.isSyncing) return
        scope.launch {
            var result = syncRepository.sync()
            // What's still pending after a successful sync was changed while it ran.
            if (result == SyncResult.Success && syncRepository.pendingCount.first() > 0) result = syncRepository.sync()
            _state.value = AutoSyncState(isSyncing = false, lastResult = result)
        }
    }
}
