package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.Instant
import kotlin.uuid.Uuid

/** A completed workout that's on the server. */
@Entity(tableName = "workout")
data class WorkoutEntity(
    @PrimaryKey @ColumnInfo(name = "workout_id") val workoutId: Uuid,
    @ColumnInfo(name = "template_id") val templateId: Uuid,
    /** The template's name when the workout was stored. */
    val name: String,
    @ColumnInfo(name = "started_at") val startedAt: Instant,
    @ColumnInfo(name = "completed_at") val completedAt: Instant
)

/** A workout the user deleted on the device that may still be on the server. */
@Entity(tableName = "deleted_workout")
data class DeletedWorkoutEntity(
    @PrimaryKey @ColumnInfo(name = "workout_id") val workoutId: Uuid
)

@Entity(
    tableName = "workout_set",
    primaryKeys = ["workout_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["workout_id"],
            childColumns = ["workout_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class WorkoutSetEntity(
    @ColumnInfo(name = "workout_id") val workoutId: Uuid,
    /** Where the set comes in the workout, counting from 0. */
    val position: Int,
    @ColumnInfo(name = "exercise_id") val exerciseId: Uuid,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
    val reps: Int,
    @ColumnInfo(name = "weight_grams") val weightGrams: Int
)

/** [sets] are in no particular order; sort them by [WorkoutSetEntity.position]. */
data class WorkoutWithSets(
    @Embedded val workout: WorkoutEntity,
    @Relation(parentColumn = "workout_id", entityColumn = "workout_id")
    val sets: List<WorkoutSetEntity>
)
