package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.uuid.Uuid

/**
 * Keeps the templates in memory, renaming them at once. Each refresh suspends until the test completes
 * [refreshResult], and each sending of the renames until it completes [sendRenamesResult].
 */
class FakeTemplatesRepository(templates: List<WorkoutTemplate> = emptyList()) : TemplatesRepository {

    override val templates = MutableStateFlow(templates)
    override val pendingCount = MutableStateFlow(0)
    var refreshResult = CompletableDeferred<RefreshResult>()
    var refreshes = 0
    var sendRenamesResult = CompletableDeferred<SyncResult>()
    var renameSends = 0

    override suspend fun rename(templateId: Uuid, name: String) {
        templates.update { all -> all.map { if (it.id == templateId) it.copy(name = name) else it } }
    }

    override suspend fun sendRenames(): SyncResult {
        renameSends++
        return sendRenamesResult.await()
    }

    override suspend fun refresh(): RefreshResult {
        refreshes++
        return refreshResult.await()
    }
}
