package com.example.ui.play

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.CloudRepository
import com.example.data.GameScore
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.ai.MapsSource
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.retrievalConfig
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

sealed interface MapsExplorerUiState {
    data object Idle : MapsExplorerUiState
    data object Loading : MapsExplorerUiState
    data class Success(
        val summary: String,
        val places: List<MapsSource>,
        val usedLatLng: Pair<Double, Double>?
    ) : MapsExplorerUiState
    data class Error(val message: String) : MapsExplorerUiState
}

@OptIn(PublicPreviewAPI::class)
class PlayHubViewModel(
    private val cloudRepository: CloudRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    companion object {
        private const val TAG = "PlayHubViewModel"

        fun provideFactory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                PlayHubViewModel(
                    cloudRepository = CloudRepository(db),
                    currentUserId = currentUserId,
                    appContext = app.applicationContext
                )
            }
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        cloudRepository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing profile", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val gameScoresState: StateFlow<UiState<List<GameScore>>> =
        cloudRepository.observeGameScores(currentUserId)
            .map<List<GameScore>, UiState<List<GameScore>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing scores", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load scores."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun submitGameScore(score: Int, level: Int, blocksCollected: Int) {
        viewModelScope.launch {
            cloudRepository.recordGameScore(
                userId = currentUserId,
                score = score.toLong(),
                level = level.toLong(),
                blocksCollected = blocksCollected.toLong()
            )
        }
    }

    // --- GOOGLE MAPS EXPLORER ---
    private val _currentCoordinates = MutableStateFlow<Pair<Double, Double>?>(null)
    val currentCoordinates: StateFlow<Pair<Double, Double>?> = _currentCoordinates.asStateFlow()

    private val _mapsState = MutableStateFlow<MapsExplorerUiState>(MapsExplorerUiState.Idle)
    val mapsState: StateFlow<MapsExplorerUiState> = _mapsState.asStateFlow()

    @SuppressLint("MissingPermission")
    fun refreshDeviceLocation() {
        viewModelScope.launch {
            try {
                val client = LocationServices.getFusedLocationProviderClient(appContext)
                val loc = runCatching { client.lastLocation.await() }.getOrNull()
                    ?: runCatching {
                        client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                    }.getOrNull()
                if (loc != null) {
                    _currentCoordinates.value = loc.latitude to loc.longitude
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to fetch lastLocation: ${e.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun searchMapsPlaces(query: String, hasLocationPermission: Boolean) {
        val clean = query.trim()
        if (clean.isEmpty()) return

        viewModelScope.launch {
            _mapsState.value = MapsExplorerUiState.Loading
            try {
                if (hasLocationPermission && _currentCoordinates.value == null) {
                    val client = LocationServices.getFusedLocationProviderClient(appContext)
                    val loc = runCatching { client.lastLocation.await() }.getOrNull()
                        ?: runCatching {
                            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                        }.getOrNull()
                    if (loc != null) {
                        _currentCoordinates.value = loc.latitude to loc.longitude
                    }
                }
                val coords = _currentCoordinates.value
                val toolConfig = coords?.let { (lat, lng) ->
                    ToolConfig(
                        retrievalConfig = retrievalConfig {
                            latLng = LatLng(latitude = lat, longitude = lng)
                            languageCode = "en-US"
                        }
                    )
                }

                val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    modelName = "gemini-3.8-flash",
                    toolConfig = toolConfig,
                    tools = listOf(Tool.googleMaps())
                )

                val response = withTimeout(60_000L) {
                    model.generateContent(clean)
                }
                val meta = response.candidates.firstOrNull()?.groundingMetadata
                val places = meta?.groundingChunks?.mapNotNull { chunk ->
                    val maps = chunk.maps
                    if (maps?.uri != null) {
                        MapsSource(
                            title = maps.title ?: "Google Maps Place",
                            uri = maps.uri!!,
                            placeId = maps.placeId
                        )
                    } else null
                }.orEmpty()

                val summary = response.text?.takeIf { it.isNotBlank() }
                    ?: "Google Maps results received."
                _mapsState.value = MapsExplorerUiState.Success(
                    summary = summary,
                    places = places,
                    usedLatLng = coords
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Maps search timed out", e)
                _mapsState.value = MapsExplorerUiState.Error("Search timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Maps search failed", e)
                _mapsState.value = MapsExplorerUiState.Error(
                    e.localizedMessage ?: "Google Maps search failed."
                )
            }
        }
    }
}
