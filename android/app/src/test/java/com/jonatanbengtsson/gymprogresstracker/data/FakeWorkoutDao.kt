package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutDao
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutSetEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutWithSets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.uuid.Uuid

/** Stores the workouts in memory, handing sets back in reverse since Room doesn't promise their order. */
class FakeWorkoutDao : WorkoutDao {
    private val workouts = MutableStateFlow(emptyList<WorkoutWithSets>())

    override fun observeWorkouts() = workouts

    override suspend fun replaceWorkouts(workouts: List<WorkoutEntity>, sets: List<WorkoutSetEntity>) {
        this.workouts.value = workouts.map { it.with(sets) }
    }

    override suspend fun replaceWorkout(workout: WorkoutEntity, sets: List<WorkoutSetEntity>) {
        workouts.update { all -> all.filter { it.workout.workoutId != workout.workoutId } + workout.with(sets) }
    }

    private fun WorkoutEntity.with(sets: List<WorkoutSetEntity>) =
        WorkoutWithSets(this, sets.filter { it.workoutId == workoutId }.reversed())

    override suspend fun deleteWorkouts() = error("Replaced as a whole by replaceWorkouts")
    override suspend fun deleteWorkout(workoutId: Uuid) = error("Replaced as a whole by replaceWorkout")
    override suspend fun insertWorkouts(workouts: List<WorkoutEntity>) = error("Replaced as a whole by replaceWorkouts")
    override suspend fun insertSets(sets: List<WorkoutSetEntity>) = error("Replaced as a whole by replaceWorkouts")
}
