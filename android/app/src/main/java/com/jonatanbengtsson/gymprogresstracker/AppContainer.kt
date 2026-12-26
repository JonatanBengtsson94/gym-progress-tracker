package com.jonatanbengtsson.gymprogresstracker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.room.Room
import com.jonatanbengtsson.gymprogresstracker.data.ActiveWorkoutRepository
import com.jonatanbengtsson.gymprogresstracker.data.ApiFeedRepository
import com.jonatanbengtsson.gymprogresstracker.data.ApiFriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.ApiWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.ApiClient
import com.jonatanbengtsson.gymprogresstracker.data.AuthApi
import com.jonatanbengtsson.gymprogresstracker.data.AutoSync
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.DataStoreSessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.DefaultSyncRepository
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.FeedRepository
import com.jonatanbengtsson.gymprogresstracker.data.FriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.HttpAuthApi
import com.jonatanbengtsson.gymprogresstracker.data.HttpExercisesApi
import com.jonatanbengtsson.gymprogresstracker.data.HttpFriendsApi
import com.jonatanbengtsson.gymprogresstracker.data.HttpMeasurementsApi
import com.jonatanbengtsson.gymprogresstracker.data.HttpTemplatesApi
import com.jonatanbengtsson.gymprogresstracker.data.HttpWorkoutsApi
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementsApi
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementsRepository
import com.jonatanbengtsson.gymprogresstracker.data.PendingWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RoomActiveWorkoutRepository
import com.jonatanbengtsson.gymprogresstracker.data.RoomExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.RoomMeasurementsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RoomPendingWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RoomTemplatesRepository
import com.jonatanbengtsson.gymprogresstracker.data.SessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.SyncRepository
import com.jonatanbengtsson.gymprogresstracker.data.TemplatesApi
import com.jonatanbengtsson.gymprogresstracker.data.TemplatesRepository
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsApi
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.local.GymDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** The objects that live as long as the app, shared by the view models that need them. */
class AppContainer(context: Context) {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database = Room.databaseBuilder(context, GymDatabase::class.java, "gym-progress-tracker.db").build()

    val activeWorkoutRepository: ActiveWorkoutRepository =
        RoomActiveWorkoutRepository(database.activeWorkoutDao(), applicationScope)

    private val pendingWorkoutsRepository: PendingWorkoutsRepository =
        RoomPendingWorkoutsRepository(database.pendingWorkoutDao())

    val sessionRepository: SessionRepository = DataStoreSessionRepository(
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("session") },
        applicationScope
    )

    private val apiClient = ApiClient(BuildConfig.BASE_URL, sessionRepository)

    val authApi: AuthApi = HttpAuthApi(apiClient)

    private val templatesApi: TemplatesApi = HttpTemplatesApi(apiClient)

    private val workoutsApi: WorkoutsApi = HttpWorkoutsApi(apiClient)

    private val measurementsApi: MeasurementsApi = HttpMeasurementsApi(apiClient)

    val exercisesRepository: ExercisesRepository = RoomExercisesRepository(
        HttpExercisesApi(apiClient),
        database.exerciseDao(),
        activeWorkoutRepository,
        pendingWorkoutsRepository
    )

    val templatesRepository: TemplatesRepository = RoomTemplatesRepository(
        templatesApi,
        database.templateDao(),
        database.workoutDao(),
        pendingWorkoutsRepository
    )

    val workoutsRepository: WorkoutsRepository =
        ApiWorkoutsRepository(
            workoutsApi,
            templatesApi,
            pendingWorkoutsRepository,
            templatesRepository,
            database.workoutDao()
        )

    val measurementsRepository: MeasurementsRepository =
        RoomMeasurementsRepository(measurementsApi, database.measurementDao())

    val syncRepository: SyncRepository =
        DefaultSyncRepository(workoutsRepository, templatesRepository, exercisesRepository, measurementsRepository)

    val autoSync = AutoSync(syncRepository, sessionRepository.session, applicationScope)

    val friendsRepository: FriendsRepository = ApiFriendsRepository(HttpFriendsApi(apiClient), workoutsApi, measurementsApi)

    val feedRepository: FeedRepository = ApiFeedRepository(workoutsApi, measurementsApi)

    /** The workouts of the friend [friendId], once they have been fetched, or the user's own if it's null. */
    fun completedWorkouts(friendId: Int?): Flow<List<CompletedWorkout>> =
        if (friendId == null) workoutsRepository.completedWorkouts else friendsRepository.workouts(friendId).filterNotNull()

    init {
        applicationScope.launch { exercisesRepository.fetchGlobalIfNoneStored() }
    }
}

/** The app's [AppContainer], for view model factories. */
val CreationExtras.appContainer: AppContainer
    get() = (checkNotNull(this[APPLICATION_KEY]) as GymProgressTrackerApplication).container
