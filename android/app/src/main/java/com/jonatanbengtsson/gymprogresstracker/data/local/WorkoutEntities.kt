package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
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
