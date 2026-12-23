package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultSyncRepositoryTest {

    private val workoutsRepository = FakeWorkoutsRepository()
    private val templatesRepository = FakeTemplatesRepository()
    private val exercisesRepository = FakeExercisesRepository()
    private val measurementsRepository = FakeMeasurementsRepository()
    private val repository =
        DefaultSyncRepository(workoutsRepository, templatesRepository, exercisesRepository, measurementsRepository)

    private fun given(
        sent: SyncResult,
        templates: RefreshResult = RefreshResult.Success,
        exercises: RefreshResult = RefreshResult.Success,
        renames: SyncResult = SyncResult.Success,
        changes: SyncResult = SyncResult.Success,
        workouts: RefreshResult = RefreshResult.Success
    ) {
        templatesRepository.sendRenamesResult.complete(renames)
        exercisesRepository.sendChangesResult.complete(changes)
        workoutsRepository.sendResult.complete(sent)
        templatesRepository.refreshResult.complete(templates)
        workoutsRepository.refreshResult.complete(workouts)
        exercisesRepository.refreshResult.complete(exercises)
    }

    @Test
    fun `sends the renames, exercise changes, workouts and measurements, then downloads everything`() = runTest {
        given(sent = SyncResult.Success)

        assertEquals(SyncResult.Success, repository.sync())

        assertEquals(1, templatesRepository.renameSends)
        assertEquals(1, exercisesRepository.changeSends)
        assertEquals(1, workoutsRepository.sends)
        assertEquals(1, measurementsRepository.sends)
        assertEquals(1, templatesRepository.refreshes)
        assertEquals(1, workoutsRepository.refreshes)
        assertEquals(1, exercisesRepository.refreshes)
        assertEquals(1, measurementsRepository.refreshes)
    }

    @Test
    fun `counts the pending workouts, renames, exercise changes and measurements together`() = runTest {
        workoutsRepository.pendingCount.value = 2
        templatesRepository.pendingCount.value = 1
        exercisesRepository.pendingCount.value = 3
        measurementsRepository.pendingCount.value = 4

        assertEquals(10, repository.pendingCount.first())
    }

    @Test
    fun `a rejected workout still downloads the rest and reports a server error`() = runTest {
        given(sent = SyncResult.ServerError)

        assertEquals(SyncResult.ServerError, repository.sync())

        assertEquals(1, templatesRepository.refreshes)
        assertEquals(1, exercisesRepository.refreshes)
    }

    @Test
    fun `a rejected rename still sends the workouts and downloads the rest, and reports a server error`() = runTest {
        given(sent = SyncResult.Success, renames = SyncResult.ServerError)

        assertEquals(SyncResult.ServerError, repository.sync())

        assertEquals(1, workoutsRepository.sends)
        assertEquals(1, templatesRepository.refreshes)
        assertEquals(1, exercisesRepository.refreshes)
    }

    @Test
    fun `a rejected exercise change still sends the workouts and downloads the rest, and reports a server error`() = runTest {
        given(sent = SyncResult.Success, changes = SyncResult.ServerError)

        assertEquals(SyncResult.ServerError, repository.sync())

        assertEquals(1, workoutsRepository.sends)
        assertEquals(1, exercisesRepository.refreshes)
    }

    @Test
    fun `a network error or missing session sending the exercise changes stops before the workouts`() = runTest {
        for (result in listOf(SyncResult.NetworkError, SyncResult.NotLoggedIn)) {
            exercisesRepository.sendChangesResult = CompletableDeferred()
            given(sent = SyncResult.Success, changes = result)

            assertEquals(result, repository.sync())
        }

        assertEquals(0, workoutsRepository.sends)
        assertEquals(0, exercisesRepository.refreshes)
    }

    @Test
    fun `a network error sending the renames stops before the workouts`() = runTest {
        assertStopsAfterRenames(SyncResult.NetworkError)
    }

    @Test
    fun `no session sending the renames stops before the workouts`() = runTest {
        assertStopsAfterRenames(SyncResult.NotLoggedIn)
    }

    @Test
    fun `a network error sending stops before downloading`() = runTest {
        assertStopsAfterSending(SyncResult.NetworkError)
    }

    @Test
    fun `no session sending stops before downloading`() = runTest {
        assertStopsAfterSending(SyncResult.NotLoggedIn)
    }

    @Test
    fun `a server error downloading the templates still downloads the exercises`() = runTest {
        given(sent = SyncResult.Success, templates = RefreshResult.ServerError)

        assertEquals(SyncResult.ServerError, repository.sync())

        assertEquals(1, exercisesRepository.refreshes)
    }

    @Test
    fun `a network error downloading the templates stops the sync`() = runTest {
        given(sent = SyncResult.Success, templates = RefreshResult.NetworkError)

        assertEquals(SyncResult.NetworkError, repository.sync())

        assertEquals(0, exercisesRepository.refreshes)
    }

    @Test
    fun `no session downloading the templates stops the sync`() = runTest {
        given(sent = SyncResult.Success, templates = RefreshResult.NotLoggedIn)

        assertEquals(SyncResult.NotLoggedIn, repository.sync())

        assertEquals(0, exercisesRepository.refreshes)
    }

    @Test
    fun `a server error downloading the workouts still downloads the exercises`() = runTest {
        given(sent = SyncResult.Success, workouts = RefreshResult.ServerError)

        assertEquals(SyncResult.ServerError, repository.sync())

        assertEquals(1, exercisesRepository.refreshes)
    }

    @Test
    fun `a network error downloading the workouts stops the sync`() = runTest {
        given(sent = SyncResult.Success, workouts = RefreshResult.NetworkError)

        assertEquals(SyncResult.NetworkError, repository.sync())

        assertEquals(0, exercisesRepository.refreshes)
    }

    @Test
    fun `a network error downloading the exercises is reported`() = runTest {
        given(sent = SyncResult.Success, exercises = RefreshResult.NetworkError)

        assertEquals(SyncResult.NetworkError, repository.sync())
    }

    @Test
    fun `a server error downloading the exercises is reported`() = runTest {
        given(sent = SyncResult.Success, exercises = RefreshResult.ServerError)

        assertEquals(SyncResult.ServerError, repository.sync())
    }

    @Test
    fun `no session downloading the exercises is reported`() = runTest {
        given(sent = SyncResult.Success, exercises = RefreshResult.NotLoggedIn)

        assertEquals(SyncResult.NotLoggedIn, repository.sync())
    }

    @Test
    fun `measurements that can't be synced are reported`() = runTest {
        given(sent = SyncResult.Success)

        measurementsRepository.sendResult = SyncResult.ServerError
        assertEquals(SyncResult.ServerError, repository.sync())

        measurementsRepository.sendResult = SyncResult.Success
        measurementsRepository.refreshResult = RefreshResult.NetworkError
        assertEquals(SyncResult.NetworkError, repository.sync())
    }

    private suspend fun assertStopsAfterRenames(result: SyncResult) {
        given(sent = SyncResult.Success, renames = result)

        assertEquals(result, repository.sync())

        assertEquals(0, workoutsRepository.sends)
        assertEquals(0, templatesRepository.refreshes)
    }

    private suspend fun assertStopsAfterSending(result: SyncResult) {
        given(sent = result)

        assertEquals(result, repository.sync())

        assertEquals(0, templatesRepository.refreshes)
        assertEquals(0, workoutsRepository.refreshes)
        assertEquals(0, exercisesRepository.refreshes)
    }
}
