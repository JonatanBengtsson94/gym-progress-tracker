package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutDao
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Stores the workouts in memory. */
class FakeWorkoutDao : WorkoutDao {
    val workouts = MutableStateFlow(emptyList<WorkoutEntity>())

    override fun observeWorkouts() = workouts

    override suspend fun replaceWorkouts(workouts: List<WorkoutEntity>) {
        this.workouts.value = workouts
    }

    override suspend fun upsertWorkout(workout: WorkoutEntity) {
        workouts.update { all -> all.filter { it.workoutId != workout.workoutId } + workout }
    }

    override suspend fun deleteWorkouts() = error("Replaced as a whole by replaceWorkouts")
    override suspend fun insertWorkouts(workouts: List<WorkoutEntity>) = error("Replaced as a whole by replaceWorkouts")
}
