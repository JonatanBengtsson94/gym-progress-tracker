package com.jonatanbengtsson.liftnotes

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.room.Room
import com.jonatanbengtsson.liftnotes.data.ActiveWorkoutRepository
import com.jonatanbengtsson.liftnotes.data.ApiFeedRepository
import com.jonatanbengtsson.liftnotes.data.ApiFriendsRepository
import com.jonatanbengtsson.liftnotes.data.ApiWorkoutsRepository
import com.jonatanbengtsson.liftnotes.data.ApiClient
import com.jonatanbengtsson.liftnotes.data.AuthApi
import com.jonatanbengtsson.liftnotes.data.AutoSync
import com.jonatanbengtsson.liftnotes.data.CompletedWorkout
import com.jonatanbengtsson.liftnotes.data.DataStoreSessionRepository
import com.jonatanbengtsson.liftnotes.data.DefaultSyncRepository
import com.jonatanbengtsson.liftnotes.data.ExercisesRepository
import com.jonatanbengtsson.liftnotes.data.FeedRepository
import com.jonatanbengtsson.liftnotes.data.FriendsRepository
import com.jonatanbengtsson.liftnotes.data.HttpAuthApi
import com.jonatanbengtsson.liftnotes.data.HttpExercisesApi
import com.jonatanbengtsson.liftnotes.data.HttpFriendsApi
import com.jonatanbengtsson.liftnotes.data.HttpMeasurementsApi
import com.jonatanbengtsson.liftnotes.data.HttpTemplatesApi
import com.jonatanbengtsson.liftnotes.data.HttpWorkoutsApi
import com.jonatanbengtsson.liftnotes.data.MeasurementsApi
import com.jonatanbengtsson.liftnotes.data.MeasurementsRepository
import com.jonatanbengtsson.liftnotes.data.PendingWorkoutsRepository
import com.jonatanbengtsson.liftnotes.data.RoomActiveWorkoutRepository
import com.jonatanbengtsson.liftnotes.data.RoomExercisesRepository
import com.jonatanbengtsson.liftnotes.data.RoomMeasurementsRepository
import com.jonatanbengtsson.liftnotes.data.RoomPendingWorkoutsRepository
import com.jonatanbengtsson.liftnotes.data.RoomTemplatesRepository
import com.jonatanbengtsson.liftnotes.data.SessionRepository
import com.jonatanbengtsson.liftnotes.data.SyncRepository
import com.jonatanbengtsson.liftnotes.data.TemplatesApi
import com.jonatanbengtsson.liftnotes.data.TemplatesRepository
import com.jonatanbengtsson.liftnotes.data.WorkoutsApi
import com.jonatanbengtsson.liftnotes.data.WorkoutsRepository
import com.jonatanbengtsson.liftnotes.data.local.GymDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** The objects that live as long as the app, shared by the view models that need them. */
class AppContainer(context: Context) {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Installed apps have their data in a file with this name, so with another one they would start out empty.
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
    get() = (checkNotNull(this[APPLICATION_KEY]) as LiftnotesApplication).container
