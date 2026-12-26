package com.jonatanbengtsson.liftnotes.data

import java.util.UUID
import kotlin.uuid.Uuid
import kotlin.uuid.toKotlinUuid

/**
 * The global exercises, for the user to pick from until the server's have been fetched. Each server has its
 * own ids for them, so [ExercisesRepository.sendChanges] finds the server's by name.
 */
val builtInExercises: List<Exercise> = listOf(
    "Bayesian Curl (Cable)",
    "Bench Press (Barbell)",
    "Bench Press (Dumbbell)",
    "Bench Press (Smith Machine)",
    "Bicep Curl (Barbell)",
    "Bicep Curl (Dumbbell)",
    "Bicep Curl (EZ-Bar)",
    "Bulgarian Split Squat (Barbell)",
    "Bulgarian Split Squat (Dumbbell)",
    "Bulgarian Split Squat (Smith Machine)",
    "Cable Crunch",
    "Chest Fly (Cable)",
    "Chest Fly (Dumbbell)",
    "Chest Press (Machine)",
    "Chin up",
    "Clean and Jerk (Barbell)",
    "Concentration Curl (Dumbbell)",
    "Deadlift (Barbell)",
    "Dip",
    "Face Pull (Cable)",
    "Front Squat (Barbell)",
    "Good Morning (Barbell)",
    "Hack Squat (Barbell)",
    "Hack Squat (Machine)",
    "Hammer Curl (Dumbbell)",
    "Hanging Leg Raise",
    "Incline Bench Press (Barbell)",
    "Incline Bench Press (Dumbbell)",
    "Incline Bench Press (Smith Machine)",
    "Incline Curl (Dumbbell)",
    "Lat Pulldown (Machine)",
    "Lat Pulldown - Narrow Grip (Cable)",
    "Lat Pulldown - Wide Grip (Cable)",
    "Lateral Raise (Cable)",
    "Lateral Raise (Dumbbell)",
    "Leg Press",
    "Lying Leg Curl (Machine)",
    "Overhead Press (Barbell)",
    "Overhead Press (Dumbbell)",
    "Paused Bench Press (Barbell)",
    "Pendlay Row (Barbell)",
    "Preacher Curl (EZ-Bar)",
    "Preacher Curl (Machine)",
    "Pull up",
    "Reverse Fly (Cable)",
    "Reverse Fly (Machine)",
    "Romanian Deadlift (Barbell)",
    "Seal Row (Barbell)",
    "Seal Row (Dumbbell)",
    "Seated Calf Raise (Machine)",
    "Seated Leg Curl (Machine)",
    "Seated Leg Extension (Machine)",
    "Seated Overhead Press (Barbell)",
    "Seated Overhead Press (Dumbbell)",
    "Seated Row (Cable)",
    "Seated Row (Machine)",
    "Sit up",
    "Skullcrusher (EZ-Bar)",
    "Snatch (Barbell)",
    "Squat (Barbell)",
    "Standing Calf Raise (Machine)",
    "Standing Calf Raise (Smith Machine)",
    "Standing Leg Curl (Machine)",
    "Tricep Overhead Extension (EZ-Bar)",
    "Tricep Overhead Extension (Rope)",
    "Tricep Overhead Extension (Straight Bar)",
    "Tricep Pushdown (EZ-Bar)",
    "Tricep Pushdown (Rope)",
    "Tricep Pushdown (Straight Bar)"
).map { Exercise(builtInExerciseId(it), it) }

/** Always the same for a [name], as it's saved with the workouts logged on the device. */
private fun builtInExerciseId(name: String): Uuid = UUID.nameUUIDFromBytes(name.toByteArray()).toKotlinUuid()
