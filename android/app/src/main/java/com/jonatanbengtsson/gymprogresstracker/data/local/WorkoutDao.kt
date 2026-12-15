package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {

    /** In no particular order. */
    @Query("SELECT * FROM workout")
    fun observeWorkouts(): Flow<List<WorkoutEntity>>

    @Transaction
    suspend fun replaceWorkouts(workouts: List<WorkoutEntity>) {
        deleteWorkouts()
        insertWorkouts(workouts)
    }

    /** Stores [workout], replacing any stored under the same id. */
    @Upsert
    suspend fun upsertWorkout(workout: WorkoutEntity)

    @Query("DELETE FROM workout")
    suspend fun deleteWorkouts()

    @Insert
    suspend fun insertWorkouts(workouts: List<WorkoutEntity>)
}
