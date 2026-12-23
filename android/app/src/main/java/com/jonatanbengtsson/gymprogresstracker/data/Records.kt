package com.jonatanbengtsson.gymprogresstracker.data

import java.time.Instant
import kotlin.uuid.Uuid

/** A set and when the workout it was done in was completed. */
data class AchievedSet(val set: WorkoutSet, val achievedAt: Instant)

/** A [set] of the exercise [exerciseName] that beat the record [previous], which may be a set of more reps. */
data class BeatenRecord(val exerciseName: String, val set: WorkoutSet, val previous: AchievedSet)

/** The record for [reps] reps: the heaviest set of at least that many, the oldest of equals, or null if there's none. */
fun List<AchievedSet>.recordFor(reps: Int): AchievedSet? =
    filter { it.set.reps >= reps }
        .minWithOrNull(compareByDescending<AchievedSet> { it.set.weightGrams }.thenBy { it.achievedAt })

/**
 * The indexes of these sets of the exercise [exerciseId] that beat a record: those heavier than every set of
 * at least as many reps, both in [earlierWorkouts] and before it in this list. A set of more reps than any in
 * [earlierWorkouts] has no record to beat, so it isn't included.
 */
fun List<WorkoutSet>.recordIndexes(exerciseId: Uuid, earlierWorkouts: List<CompletedWorkout>): Set<Int> {
    val earlierSets = earlierWorkouts.setsOf(exerciseId)
    return indices.filter { index ->
        val set = this[index]
        val record = earlierSets.recordFor(set.reps) ?: return@filter false
        set.weightGrams > record.set.weightGrams &&
            take(index).none { it.reps >= set.reps && it.weightGrams >= set.weightGrams }
    }.toSet()
}

/**
 * The records from [earlierWorkouts] that the sets of these exercises beat. A set that beat one is left out if a
 * later one beat it in turn, so only the best is included when the weight goes up from set to set.
 */
fun List<WorkoutExercise>.beatenRecords(earlierWorkouts: List<CompletedWorkout>): List<BeatenRecord> = flatMap { exercise ->
    val earlierSets = earlierWorkouts.setsOf(exercise.exerciseId)
    val recordSets = exercise.sets.recordIndexes(exercise.exerciseId, earlierWorkouts).map { exercise.sets[it] }
    recordSets
        .filterIndexed { index, set ->
            recordSets.drop(index + 1).none { it.reps >= set.reps && it.weightGrams >= set.weightGrams }
        }
        .mapNotNull { set -> earlierSets.recordFor(set.reps)?.let { BeatenRecord(exercise.name, set, it) } }
}

private fun List<CompletedWorkout>.setsOf(exerciseId: Uuid): List<AchievedSet> = flatMap { workout ->
    workout.exercises.filter { it.exerciseId == exerciseId }.flatMap { it.sets }.map { AchievedSet(it, workout.completedAt) }
}
