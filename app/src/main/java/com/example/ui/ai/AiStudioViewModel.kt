package com.example.ui.ai

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.CloudAiArtifact
import com.example.data.CloudRepository
import com.example.data.UiState
import com.google.android.gms.location.LocationServices
import com.google.firebase.Firebase
import com.google.firebase.ai.Chat
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.retrievalConfig
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

enum class AiModelOption(val modelId: String, val label: String, val badge: String) {
    FLASH("gemini-3.8-flash", "Gemini 3.8 Flash", "Balanced & Fast"),
    LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Ultra-Fast"),
    ARGON("gemini-4-argon", "Gemini 4 Argon", "Deep Reasoning")
}

enum class GroundingMode(val label: String) {
    NONE("Standard Chat"),
    GOOGLE_SEARCH("Google Search"),
    GOOGLE_MAPS("Google Maps")
}

data class WebSource(val title: String, val uri: String)
data class MapsSource(val title: String, val uri: String, val placeId: String?)

data class ChatUiMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val modelLabel: String = "",
    val searchWidgetHtml: String? = null,
    val webSources: List<WebSource> = emptyList(),
    val mapsSources: List<MapsSource> = emptyList()
)

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap, val prompt: String) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

sealed interface LiveVoiceUiState {
    data object Idle : LiveVoiceUiState
    data object Connecting : LiveVoiceUiState
    data object Active : LiveVoiceUiState
    data class Error(val message: String) : LiveVoiceUiState
}

sealed interface TranscriptUiState {
    data object Idle : TranscriptUiState
    data object Recording : TranscriptUiState
    data object Transcribing : TranscriptUiState
    data class Success(val transcript: String) : TranscriptUiState
    data class Error(val message: String) : TranscriptUiState
}

@OptIn(PublicPreviewAPI::class)
class AiStudioViewModel(
    private val cloudRepository: CloudRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    companion object {
        private const val TAG = "AiStudioViewModel"
        private const val TIMEOUT_MS = 60_000L
        private const val MAX_INLINE_BYTES = 18 * 1024 * 1024

        fun provideFactory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AiStudioViewModel(
                    cloudRepository = CloudRepository(db),
                    currentUserId = currentUserId,
                    appContext = app.applicationContext
                )
            }
        }
    }

    // --- SAVED CLOUD AI ARTIFACTS ---
    val savedArtifacts: StateFlow<UiState<List<CloudAiArtifact>>> =
        cloudRepository.observeAiArtifacts(currentUserId)
            .map<List<CloudAiArtifact>, UiState<List<CloudAiArtifact>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing AI artifacts", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load saved AI notes."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    // --- LAZY MODELS ---
    private val systemPrompt = content {
        text(
            "You are QR Hub Assistant, a helpful, concise, and accurate AI inside an Android QR Code & Productivity app. " +
                "Help users analyze QR contents, write URLs/messages/emails/vCards, answer questions clearly, and respond in the user's language (Hindi or English)."
        )
    }

    private val defaultChatModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = AiModelOption.FLASH.modelId,
            systemInstruction = systemPrompt
        )
    }

    private val liteChatModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = AiModelOption.LITE.modelId,
            systemInstruction = systemPrompt
        )
    }

    private val argonChatModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = AiModelOption.ARGON.modelId,
            systemInstruction = systemPrompt
        )
    }

    private val imageModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val transcribeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = AiModelOption.FLASH.modelId
        )
    }

    private val liveModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = "gemini-3.1-flash-live-preview",
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
            },
            systemInstruction = systemPrompt
        )
    }

    // --- MULTI-TURN CHAT + GROUNDING ---
    private val _selectedModel = MutableStateFlow(AiModelOption.FLASH)
    val selectedModel: StateFlow<AiModelOption> = _selectedModel.asStateFlow()

    private val _groundingMode = MutableStateFlow(GroundingMode.NONE)
    val groundingMode: StateFlow<GroundingMode> = _groundingMode.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            ChatUiMessage(
                id = "welcome",
                isUser = false,
                text = "Hello! I am your Gemini AI Assistant. Pick Standard Chat, Google Search, or Google Maps grounding and ask me anything.",
                modelLabel = AiModelOption.FLASH.label
            )
        )
    )
    val messages: StateFlow<List<ChatUiMessage>> = _messages.asStateFlow()

    private val _isChatBusy = MutableStateFlow(false)
    val isChatBusy: StateFlow<Boolean> = _isChatBusy.asStateFlow()

    private val chatSessions = mutableMapOf<AiModelOption, Chat>()

    private fun getOrCreateChat(option: AiModelOption): Chat {
        return chatSessions.getOrPut(option) {
            val m: GenerativeModel = when (option) {
                AiModelOption.FLASH -> defaultChatModel
                AiModelOption.LITE -> liteChatModel
                AiModelOption.ARGON -> argonChatModel
            }
            m.startChat()
        }
    }

    fun selectModel(option: AiModelOption) {
        _selectedModel.value = option
    }

    fun selectGroundingMode(mode: GroundingMode) {
        _groundingMode.value = mode
    }

    fun clearChat() {
        chatSessions.clear()
        _messages.value = listOf(
            ChatUiMessage(
                id = "welcome_${System.currentTimeMillis()}",
                isUser = false,
                text = "Started a fresh conversation. How can I help you today?",
                modelLabel = _selectedModel.value.label
            )
        )
    }

    fun sendChatMessage(prompt: String, hasLocationPermission: Boolean) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _isChatBusy.value) return

        val modelOpt = _selectedModel.value
        val mode = _groundingMode.value
        val userMsg = ChatUiMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = cleanPrompt
        )
        val botId = "b_${System.currentTimeMillis()}"
        val placeholderBot = ChatUiMessage(
            id = botId,
            isUser = false,
            text = "",
            isStreaming = true,
            modelLabel = "${modelOpt.label}${if (mode != GroundingMode.NONE) " • ${mode.label}" else ""}"
        )
        _messages.value = _messages.value + userMsg + placeholderBot
        _isChatBusy.value = true

        viewModelScope.launch {
            try {
                when (mode) {
                    GroundingMode.NONE -> {
                        val chat = getOrCreateChat(modelOpt)
                        val sb = StringBuilder()
                        withTimeout(TIMEOUT_MS) {
                            chat.sendMessageStream(cleanPrompt).collect { chunk ->
                                val part = chunk.text.orEmpty()
                                sb.append(part)
                                updateBotMessage(botId) {
                                    it.copy(text = sb.toString(), isStreaming = true)
                                }
                            }
                        }
                        val finalText = sb.toString().ifBlank { "Model returned an empty response." }
                        updateBotMessage(botId) { it.copy(text = finalText, isStreaming = false) }
                    }

                    GroundingMode.GOOGLE_SEARCH -> {
                        val searchModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                            modelName = modelOpt.modelId,
                            tools = listOf(Tool.googleSearch())
                        )
                        val response = withTimeout(TIMEOUT_MS) {
                            searchModel.generateContent(cleanPrompt)
                        }
                        val meta = response.candidates.firstOrNull()?.groundingMetadata
                        val widgetHtml = meta?.searchEntryPoint?.renderedContent
                        val webSources = meta?.groundingChunks?.mapNotNull { chunk ->
                            val web = chunk.web
                            if (web?.uri != null) {
                                WebSource(title = web.title ?: web.uri!!, uri = web.uri!!)
                            } else null
                        }.orEmpty()
                        val text = response.text?.takeIf { it.isNotBlank() }
                            ?: "No response returned from Google Search grounding."
                        updateBotMessage(botId) {
                            it.copy(
                                text = text,
                                isStreaming = false,
                                searchWidgetHtml = widgetHtml,
                                webSources = webSources
                            )
                        }
                    }

                    GroundingMode.GOOGLE_MAPS -> {
                        val coords = if (hasLocationPermission) fetchLastLatLng() else null
                        val toolConfig = coords?.let { (lat, lng) ->
                            ToolConfig(
                                retrievalConfig = retrievalConfig {
                                    latLng = LatLng(latitude = lat, longitude = lng)
                                    languageCode = "en-US"
                                }
                            )
                        }
                        val mapsModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                            modelName = modelOpt.modelId,
                            toolConfig = toolConfig,
                            tools = listOf(Tool.googleMaps())
                        )
                        val response = withTimeout(TIMEOUT_MS) {
                            mapsModel.generateContent(cleanPrompt)
                        }
                        val meta = response.candidates.firstOrNull()?.groundingMetadata
                        val mapsSources = meta?.groundingChunks?.mapNotNull { chunk ->
                            val maps = chunk.maps
                            if (maps?.uri != null) {
                                MapsSource(
                                    title = maps.title ?: "Google Maps Place",
                                    uri = maps.uri!!,
                                    placeId = maps.placeId
                                )
                            } else null
                        }.orEmpty()
                        val text = response.text?.takeIf { it.isNotBlank() }
                            ?: "No places returned from Google Maps grounding."
                        updateBotMessage(botId) {
                            it.copy(
                                text = text,
                                isStreaming = false,
                                mapsSources = mapsSources
                            )
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                updateBotMessage(botId) {
                    it.copy(
                        text = "Request timed out after 60 seconds. Please try again.",
                        isStreaming = false,
                        isError = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                updateBotMessage(botId) {
                    it.copy(
                        text = "Error: ${e.localizedMessage ?: "Failed to get AI response."}",
                        isStreaming = false,
                        isError = true
                    )
                }
            } finally {
                _isChatBusy.value = false
            }
        }
    }

    private fun updateBotMessage(id: String, transform: (ChatUiMessage) -> ChatUiMessage) {
        _messages.value = _messages.value.map { msg -> if (msg.id == id) transform(msg) else msg }
    }

    fun saveArtifactToCloud(category: String, prompt: String, response: String) {
        viewModelScope.launch {
            cloudRepository.addAiArtifact(
                userId = currentUserId,
                category = category,
                prompt = prompt,
                response = response,
                modelName = _selectedModel.value.modelId
            )
        }
    }

    fun deleteArtifact(noteId: String) {
        viewModelScope.launch {
            cloudRepository.deleteAiArtifact(currentUserId, noteId)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLastLatLng(): Pair<Double, Double>? {
        return try {
            val client = LocationServices.getFusedLocationProviderClient(appContext)
            val loc = client.lastLocation.await()
            if (loc != null) loc.latitude to loc.longitude else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // --- IMAGE GENERATION & EDITING (Nano Banana 2.1) ---
    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    fun generateImage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val bitmap = withTimeout(TIMEOUT_MS) {
                    val response = imageModel.generateContent(clean)
                    response.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<ImagePart>()
                        ?.firstOrNull()?.image
                }
                if (bitmap != null) {
                    _imageGenState.value = ImageGenUiState.Success(bitmap, clean)
                } else {
                    _imageGenState.value = ImageGenUiState.Error("Model did not return an image.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _imageGenState.value = ImageGenUiState.Error("Image generation timed out after 60 seconds.")
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Image generation quota exceeded", e)
                _imageGenState.value = ImageGenUiState.Error("Quota exceeded. Please try again later.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = ImageGenUiState.Error(e.localizedMessage ?: "Failed to generate image.")
            }
        }
    }

    fun editImage(sourceBitmap: Bitmap, instruction: String) {
        val clean = instruction.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val bitmap = withTimeout(TIMEOUT_MS) {
                    val response = imageModel.generateContent(
                        content {
                            image(sourceBitmap)
                            text(clean)
                        }
                    )
                    response.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<ImagePart>()
                        ?.firstOrNull()?.image
                }
                if (bitmap != null) {
                    _imageGenState.value = ImageGenUiState.Success(bitmap, clean)
                } else {
                    _imageGenState.value = ImageGenUiState.Error("Model did not return an edited image.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image editing timed out", e)
                _imageGenState.value = ImageGenUiState.Error("Image editing timed out after 60 seconds.")
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Image editing quota exceeded", e)
                _imageGenState.value = ImageGenUiState.Error("Quota exceeded. Please try again later.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image editing failed", e)
                _imageGenState.value = ImageGenUiState.Error(e.localizedMessage ?: "Failed to edit image.")
            }
        }
    }

    // --- GEMINI LIVE VOICE CONVERSATION ---
    private val _liveVoiceState = MutableStateFlow<LiveVoiceUiState>(LiveVoiceUiState.Idle)
    val liveVoiceState: StateFlow<LiveVoiceUiState> = _liveVoiceState.asStateFlow()
    private var activeLiveSession: LiveSession? = null

    @SuppressLint("MissingPermission")
    fun startLiveConversation() {
        if (_liveVoiceState.value is LiveVoiceUiState.Connecting || _liveVoiceState.value is LiveVoiceUiState.Active) return
        viewModelScope.launch {
            _liveVoiceState.value = LiveVoiceUiState.Connecting
            try {
                val session = withTimeout(30_000L) {
                    liveModel.connect()
                }
                activeLiveSession = session
                session.startAudioConversation()
                _liveVoiceState.value = LiveVoiceUiState.Active
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live connection failed", e)
                activeLiveSession = null
                _liveVoiceState.value = LiveVoiceUiState.Error(
                    e.localizedMessage ?: "Unable to start Live voice session."
                )
            }
        }
    }

    fun stopLiveConversation() {
        viewModelScope.launch {
            try {
                activeLiveSession?.stopAudioConversation()
                activeLiveSession?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing Live session: ${e.message}")
            } finally {
                activeLiveSession = null
                _liveVoiceState.value = LiveVoiceUiState.Idle
            }
        }
    }

    // --- AUDIO RECORDING & TRANSCRIPTION ---
    private val _transcriptState = MutableStateFlow<TranscriptUiState>(TranscriptUiState.Idle)
    val transcriptState: StateFlow<TranscriptUiState> = _transcriptState.asStateFlow()
    private var mediaRecorder: MediaRecorder? = null
    private var recordedAudioFile: File? = null

    fun startAudioRecording() {
        if (_transcriptState.value is TranscriptUiState.Recording) return
        try {
            val outFile = File(appContext.cacheDir, "voice_note_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            recordedAudioFile = outFile
            _transcriptState.value = TranscriptUiState.Recording
        } catch (e: Exception) {
            Log.e(TAG, "Audio recording start failed", e)
            cleanupRecorder()
            _transcriptState.value = TranscriptUiState.Error(
                e.localizedMessage ?: "Failed to start microphone recording."
            )
        }
    }

    fun stopAndTranscribeAudio() {
        val file = recordedAudioFile
        try {
            mediaRecorder?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Audio stop failed", e)
        } finally {
            cleanupRecorder()
        }

        if (file == null || !file.exists() || file.length() == 0L) {
            _transcriptState.value = TranscriptUiState.Error("Recorded audio file is empty.")
            return
        }

        viewModelScope.launch {
            _transcriptState.value = TranscriptUiState.Transcribing
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                if (bytes.size > MAX_INLINE_BYTES) {
                    _transcriptState.value = TranscriptUiState.Error("Audio file exceeds 18MB limit. Please record a shorter clip.")
                    return@launch
                }
                val prompt = content {
                    inlineData(bytes, "audio/mp4")
                    text("Transcribe this audio accurately in its spoken language, then add a brief 1-line summary at the end.")
                }
                val response = withTimeout(TIMEOUT_MS) {
                    transcribeModel.generateContent(prompt)
                }
                val text = response.text?.takeIf { it.isNotBlank() }
                if (text != null) {
                    _transcriptState.value = TranscriptUiState.Success(text)
                    cloudRepository.addAiArtifact(
                        userId = currentUserId,
                        category = "TRANSCRIPT",
                        prompt = "Voice Recording Transcript",
                        response = text,
                        modelName = AiModelOption.FLASH.modelId
                    )
                } else {
                    _transcriptState.value = TranscriptUiState.Error("Model did not return a transcript.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio transcription timed out", e)
                _transcriptState.value = TranscriptUiState.Error("Audio transcription timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed", e)
                _transcriptState.value = TranscriptUiState.Error(
                    e.localizedMessage ?: "Audio transcription failed."
                )
            } finally {
                withContext(Dispatchers.IO) { file.delete() }
            }
        }
    }

    private fun cleanupRecorder() {
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
    }

    override fun onCleared() {
        super.onCleared()
        cleanupRecorder()
        val session = activeLiveSession
        activeLiveSession = null
        if (session != null) {
            try {
                session.stopAudioConversation()
            } catch (_: Exception) {
            }
        }
    }
}
