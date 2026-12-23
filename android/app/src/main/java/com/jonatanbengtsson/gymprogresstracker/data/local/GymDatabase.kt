package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ActiveWorkoutEntity::class,
        ActiveWorkoutExerciseEntity::class,
        ActiveWorkoutSetEntity::class,
        CreatedExerciseEntity::class,
        DeletedExerciseEntity::class,
        DeletedWorkoutEntity::class,
        ExerciseEntity::class,
        ExerciseRenameEntity::class,
        MeasurementEntity::class,
        PendingMeasurementEntity::class,
        PendingWorkoutEntity::class,
        PendingWorkoutSetEntity::class,
        TemplateEntity::class,
        TemplateSetEntity::class,
        TemplateRenameEntity::class,
        WorkoutEntity::class,
        WorkoutSetEntity::class
    ],
    version = 4,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)]
)
@TypeConverters(Converters::class)
abstract class GymDatabase : RoomDatabase() {
    abstract fun activeWorkoutDao(): ActiveWorkoutDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun measurementDao(): MeasurementDao
    abstract fun pendingWorkoutDao(): PendingWorkoutDao
    abstract fun templateDao(): TemplateDao
    abstract fun workoutDao(): WorkoutDao
}
