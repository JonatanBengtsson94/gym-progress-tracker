package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.uuid.Uuid

@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey @ColumnInfo(name = "exercise_id") val exerciseId: Uuid,
    val name: String,
    /** True for an exercise every user can see, false for one of the user's own. */
    @ColumnInfo(name = "is_global") val isGlobal: Boolean
)

/** One of the user's own exercises, created on the device and not sent to the server yet. */
@Entity(tableName = "created_exercise")
data class CreatedExerciseEntity(
    @PrimaryKey @ColumnInfo(name = "exercise_id") val exerciseId: Uuid,
    val name: String
)

/** A name the user gave their own exercise [exerciseId] on the device that hasn't been sent to the server yet. */
@Entity(tableName = "exercise_rename")
data class ExerciseRenameEntity(
    @PrimaryKey @ColumnInfo(name = "exercise_id") val exerciseId: Uuid,
    val name: String
)

/** One of the user's own exercises that they deleted on the device, which the server hasn't been told yet. */
@Entity(tableName = "deleted_exercise")
data class DeletedExerciseEntity(
    @PrimaryKey @ColumnInfo(name = "exercise_id") val exerciseId: Uuid
)
