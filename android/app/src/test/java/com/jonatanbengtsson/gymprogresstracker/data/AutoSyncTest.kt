package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoSyncTest {

    private val syncRepository = FakeSyncRepository()
    private val sessionRepository = FakeSessionRepository(SessionState.LoggedOut("alice"))

    private fun TestScope.autoSync() =
        AutoSync(syncRepository, sessionRepository.session, backgroundScope)

    /** Finishes the sync in flight with [result] and readies the next one. */
    private fun finishSync(result: SyncResult) {
        val current = syncRepository.syncResult
        syncRepository.syncResult = CompletableDeferred()
        current.complete(result)
    }

    @Test
    fun `a request syncs and shows progress until it's done`() = runTest(UnconfinedTestDispatcher()) {
        val autoSync = autoSync()

        autoSync.requestSync()

        assertEquals(1, syncRepository.syncs)
        assertEquals(AutoSyncState(isSyncing = true), autoSync.state.value)

        finishSync(SyncResult.NetworkError)

        assertEquals(AutoSyncState(isSyncing = false, lastResult = SyncResult.NetworkError), autoSync.state.value)
    }

    @Test
    fun `a request while a sync is running is ignored`() = runTest(UnconfinedTestDispatcher()) {
        val autoSync = autoSync()

        autoSync.requestSync()
        autoSync.requestSync()

        assertEquals(1, syncRepository.syncs)
    }

    @Test
    fun `syncs when a session starts, also after the server ended the last one`() = runTest(UnconfinedTestDispatcher()) {
        autoSync()

        sessionRepository.session.value = SessionState.LoggedIn("session-123", "alice")
        finishSync(SyncResult.NotLoggedIn)
        sessionRepository.session.value = SessionState.LoggedOut("alice")
        sessionRepository.session.value = SessionState.LoggedIn("session-456", "alice")

        assertEquals(2, syncRepository.syncs)
    }

    @Test
    fun `logging out doesn't sync`() = runTest(UnconfinedTestDispatcher()) {
        sessionRepository.session.value = SessionState.LoggedIn("session-123", "alice")
        autoSync()
        finishSync(SyncResult.Success)

        sessionRepository.session.value = SessionState.LoggedOut("alice")

        assertEquals(1, syncRepository.syncs)
    }

    @Test
    fun `a change on the device syncs`() = runTest(UnconfinedTestDispatcher()) {
        autoSync()

        syncRepository.pendingCount.value = 1

        assertEquals(1, syncRepository.syncs)
    }

    @Test
    fun `fewer pending changes don't sync`() = runTest(UnconfinedTestDispatcher()) {
        syncRepository.pendingCount.value = 3
        autoSync()
        finishSync(SyncResult.ServerError)

        syncRepository.pendingCount.value = 1

        assertEquals(1, syncRepository.syncs)
    }

    @Test
    fun `syncs again once when something changed while a sync was running`() = runTest(UnconfinedTestDispatcher()) {
        val autoSync = autoSync()
        autoSync.requestSync()
        syncRepository.pendingCount.value = 1

        finishSync(SyncResult.Success)

        assertEquals(2, syncRepository.syncs)
        assertEquals(AutoSyncState(isSyncing = true), autoSync.state.value)

        finishSync(SyncResult.Success)

        assertEquals(2, syncRepository.syncs)
        assertEquals(AutoSyncState(isSyncing = false, lastResult = SyncResult.Success), autoSync.state.value)
    }

    @Test
    fun `a failed sync isn't repeated for the changes it couldn't send`() = runTest(UnconfinedTestDispatcher()) {
        syncRepository.pendingCount.value = 1
        autoSync()

        finishSync(SyncResult.NetworkError)

        assertEquals(1, syncRepository.syncs)
    }
}
