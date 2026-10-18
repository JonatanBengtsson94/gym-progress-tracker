package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

@Dao
interface TemplateDao {

    @Transaction
    @Query("SELECT * FROM template ORDER BY position")
    fun observeTemplates(): Flow<List<TemplateWithSets>>

    @Transaction
    suspend fun replaceTemplates(templates: List<TemplateEntity>, sets: List<TemplateSetEntity>) {
        deleteTemplates()
        insertTemplates(templates)
        insertSets(sets)
    }

    /** Deletes their sets too. */
    @Query("DELETE FROM template")
    suspend fun deleteTemplates()

    @Insert
    suspend fun insertTemplates(templates: List<TemplateEntity>)

    @Insert
    suspend fun insertSets(sets: List<TemplateSetEntity>)

    @Query("SELECT * FROM template_rename")
    fun observeRenames(): Flow<List<TemplateRenameEntity>>

    /** Replaces any rename of the same template not yet sent. */
    @Upsert
    suspend fun upsertRename(rename: TemplateRenameEntity)

    /**
     * Stores [rename] as the template's name, as the server now has it, and removes the rename unless the
     * template has been renamed again since.
     */
    @Transaction
    suspend fun applyRename(rename: TemplateRenameEntity) {
        updateName(rename.templateId, rename.name)
        deleteRename(rename.templateId, rename.name)
    }

    @Query("UPDATE template SET name = :name WHERE template_id = :templateId")
    suspend fun updateName(templateId: Uuid, name: String)

    /** Deletes the rename of [templateId] if it's still to [name]. */
    @Query("DELETE FROM template_rename WHERE template_id = :templateId AND name = :name")
    suspend fun deleteRename(templateId: Uuid, name: String)
}
