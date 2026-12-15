package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

@Dao
interface WorkoutDao {

    /** In no particular order. */
    @Transaction
    @Query("SELECT * FROM workout")
    fun observeWorkouts(): Flow<List<WorkoutWithSets>>

    /** Replaces every stored workout with [workouts] and their [sets]. */
    @Transaction
    suspend fun replaceWorkouts(workouts: List<WorkoutEntity>, sets: List<WorkoutSetEntity>) {
        deleteWorkouts()
        insertWorkouts(workouts)
        insertSets(sets)
    }

    /** Stores the workout and its sets, replacing any stored under the same id. */
    @Transaction
    suspend fun replaceWorkout(workout: WorkoutEntity, sets: List<WorkoutSetEntity>) {
        deleteWorkout(workout.workoutId)
        insertWorkouts(listOf(workout))
        insertSets(sets)
    }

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
