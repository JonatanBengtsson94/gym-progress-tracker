package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

@Dao
interface WorkoutDao {

    /** In no particular order. */
    @Transaction
    @Query("SELECT * FROM workout")
    fun observeWorkouts(): Flow<List<WorkoutWithSets>>

    /** The workouts marked as deleted, which may still be among the stored ones. */
    @Query("SELECT * FROM deleted_workout")
    fun observeDeletedWorkouts(): Flow<List<DeletedWorkoutEntity>>

    @Upsert
    suspend fun markDeleted(workout: DeletedWorkoutEntity)

    @Query("DELETE FROM deleted_workout WHERE workout_id = :workoutId")
    suspend fun unmarkDeleted(workoutId: Uuid)

    /** Replaces every stored workout with [workouts] and their [sets], and unmarks the deleted ones not among them. */
    @Transaction
    suspend fun replaceWorkouts(workouts: List<WorkoutEntity>, sets: List<WorkoutSetEntity>) {
        deleteWorkouts()
        insertWorkouts(workouts)
        insertSets(sets)
        unmarkDeletedNotStored()
    }

    /** Stores the workout and its sets, replacing any stored under the same id. */
    @Transaction
    suspend fun replaceWorkout(workout: WorkoutEntity, sets: List<WorkoutSetEntity>) {
        deleteWorkout(workout.workoutId)
        insertWorkouts(listOf(workout))
        insertSets(sets)
    }

    @Query("DELETE FROM deleted_workout WHERE workout_id NOT IN (SELECT workout_id FROM workout)")
    suspend fun unmarkDeletedNotStored()

    /** Deletes their sets too. */
    @Query("DELETE FROM workout")
    suspend fun deleteWorkouts()

    /** Deletes its sets too. */
    @Query("DELETE FROM workout WHERE workout_id = :workoutId")
    suspend fun deleteWorkout(workoutId: Uuid)

    @Insert
    suspend fun insertWorkouts(workouts: List<WorkoutEntity>)

    @Insert
    suspend fun insertSets(sets: List<WorkoutSetEntity>)
}
