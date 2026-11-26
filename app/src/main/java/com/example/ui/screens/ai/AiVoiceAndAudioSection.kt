package com.example.ui.screens.ai

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.ai.AiStudioViewModel
import com.example.ui.ai.LiveVoiceUiState
import com.example.ui.ai.TranscriptUiState
import com.example.util.LocalAppStrings

@Composable
fun AiVoiceAndAudioSection(
    aiViewModel: AiStudioViewModel,
    onCreateQr: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val liveState by aiViewModel.liveVoiceState.collectAsStateWithLifecycle()
    val transcriptState by aiViewModel.transcriptState.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            pendingAction?.invoke()
        }
        pendingAction = null
    }

    fun runWithMic(action: () -> Unit) {
        if (hasMicPermission) {
            action()
        } else {
            pendingAction = action
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // --- 1. GEMINI LIVE REAL-TIME VOICE CONVERSATION ---
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.liveVoiceTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.liveVoiceSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))

                val isActive = liveState is LiveVoiceUiState.Active
                val isConnecting = liveState is LiveVoiceUiState.Connecting

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .scale(if (isActive) pulseScale else 1f)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            if (isActive || isConnecting) {
                                aiViewModel.stopLiveConversation()
                            } else {
                                runWithMic { aiViewModel.startLiveConversation() }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("live_voice_toggle_button")
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isActive) Icons.Default.CallEnd else Icons.Default.RecordVoiceOver,
                                contentDescription = if (isActive) {
                                    if (strings.isHindi) "बातचीत बंद करें" else "End voice chat"
                                } else {
                                    if (strings.isHindi) "वॉइस बातचीत शुरू करें" else "Start voice chat"
                                },
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when (val s = liveState) {
                        is LiveVoiceUiState.Idle -> strings.tapToStartVoice
                        is LiveVoiceUiState.Connecting -> strings.connectingLive
                        is LiveVoiceUiState.Active -> strings.liveActiveSpeak
                        is LiveVoiceUiState.Error -> s.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (liveState is LiveVoiceUiState.Error) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
        }

        // --- 2. MICROPHONE AUDIO RECORDING & TRANSCRIPTION ---
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.audioTranscribeTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.audioTranscribeSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val isRecording = transcriptState is TranscriptUiState.Recording
                val isTranscribing = transcriptState is TranscriptUiState.Transcribing

                Button(
                    onClick = {
                        if (isRecording) {
                            aiViewModel.stopAndTranscribeAudio()
                        } else {
                            runWithMic { aiViewModel.startAudioRecording() }
                        }
                    },
                    enabled = !isTranscribing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("audio_transcribe_button")
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when {
                            isRecording -> strings.stopAndTranscribeBtn
                            isTranscribing -> strings.transcribingBtn
                            else -> strings.recordAudioBtn
                        }
                    )
                }

                when (val state = transcriptState) {
                    is TranscriptUiState.Idle -> {}
                    is TranscriptUiState.Recording -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.recordingActiveHint)
                        }
                    }
                    is TranscriptUiState.Transcribing -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.transcribingProgress)
                        }
                    }
                    is TranscriptUiState.Success -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = state.transcript,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { onCreateQr(state.transcript.take(500)) }
                                ) {
                                    Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.makeTranscriptQrBtn)
                                }
                            }
                        }
                    }
                    is TranscriptUiState.Error -> {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
