package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

@Dao
interface ExerciseDao {

    @Query("SELECT * FROM exercise")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    /** Replaces the global exercises, or the user's own, with [exercises], keeping the other kind. */
    @Transaction
    suspend fun replaceExercises(isGlobal: Boolean, exercises: List<ExerciseEntity>) {
        deleteExercises(isGlobal)
        insertExercises(exercises)
    }

    @Query("DELETE FROM exercise WHERE is_global = :isGlobal")
    suspend fun deleteExercises(isGlobal: Boolean)

    /** Replaces any stored under the same id. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(exercises: List<ExerciseEntity>)

    @Query("SELECT * FROM created_exercise")
    fun observeCreatedExercises(): Flow<List<CreatedExerciseEntity>>

    @Insert
    suspend fun insertCreatedExercise(exercise: CreatedExerciseEntity)

    /** Stores [stored], the server's exercise for the one created on the device as [createdId], in its place. */
    @Transaction
    suspend fun replaceCreatedExercise(createdId: Uuid, stored: ExerciseEntity) {
        insertExerciseIfMissing(stored)
        deleteCreatedExercise(createdId)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExerciseIfMissing(exercise: ExerciseEntity)

    @Query("DELETE FROM created_exercise WHERE exercise_id = :exerciseId")
    suspend fun deleteCreatedExercise(exerciseId: Uuid)

    @Query("UPDATE created_exercise SET name = :name WHERE exercise_id = :exerciseId")
    suspend fun renameCreatedExercise(exerciseId: Uuid, name: String)

    @Query("SELECT * FROM exercise_rename")
    fun observeRenames(): Flow<List<ExerciseRenameEntity>>

    /** Replaces any rename of the same exercise not yet sent. */
    @Upsert
    suspend fun upsertRename(rename: ExerciseRenameEntity)

    /**
     * Stores [rename] as the exercise's name, as the server now has it, and removes the rename unless the
     * exercise has been renamed again since.
     */
    @Transaction
    suspend fun applyRename(rename: ExerciseRenameEntity) {
        updateName(rename.exerciseId, rename.name)
        deleteRename(rename.exerciseId, rename.name)
    }

    @Query("UPDATE exercise SET name = :name WHERE exercise_id = :exerciseId")
    suspend fun updateName(exerciseId: Uuid, name: String)

    /** Deletes the rename of [exerciseId] if it's still to [name]. */
    @Query("DELETE FROM exercise_rename WHERE exercise_id = :exerciseId AND name = :name")
    suspend fun deleteRename(exerciseId: Uuid, name: String)

    /** Changes the exercise's name in the stored templates and the workouts that are on the server. */
    @Transaction
    suspend fun renameInStoredSets(exerciseId: Uuid, name: String) {
        renameInWorkoutSets(exerciseId, name)
        renameInTemplateSets(exerciseId, name)
    }

    @Query("UPDATE workout_set SET exercise_name = :name WHERE exercise_id = :exerciseId")
    suspend fun renameInWorkoutSets(exerciseId: Uuid, name: String)

    @Query("UPDATE template_set SET exercise_name = :name WHERE exercise_id = :exerciseId")
    suspend fun renameInTemplateSets(exerciseId: Uuid, name: String)

    @Query("SELECT * FROM deleted_exercise")
    fun observeDeletedExercises(): Flow<List<DeletedExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markDeleted(exercise: DeletedExerciseEntity)

    @Query("DELETE FROM deleted_exercise WHERE exercise_id = :exerciseId")
    suspend fun unmarkDeleted(exerciseId: Uuid)

    /** Removes the exercise [exerciseId], marked as deleted, and its rename, once the server has deleted it. */
    @Transaction
    suspend fun applyDeletion(exerciseId: Uuid) {
        deleteExercise(exerciseId)
        deleteRenames(exerciseId)
        unmarkDeleted(exerciseId)
    }

    @Query("DELETE FROM exercise WHERE exercise_id = :exerciseId")
    suspend fun deleteExercise(exerciseId: Uuid)

    @Query("DELETE FROM exercise_rename WHERE exercise_id = :exerciseId")
    suspend fun deleteRenames(exerciseId: Uuid)
}
