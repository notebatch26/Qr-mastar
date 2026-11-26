package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.UiState
import com.example.ui.MainViewModel
import com.example.ui.ai.AiStudioViewModel
import com.example.ui.screens.ai.AiChatSection
import com.example.ui.screens.ai.AiImageSection
import com.example.ui.screens.ai.AiVoiceAndAudioSection
import com.example.util.LocalAppStrings

private enum class AiSubTab {
    CHAT,
    IMAGE,
    VOICE,
    SAVED
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiStudioTab(
    mainViewModel: MainViewModel,
    currentUserId: String,
    modifier: Modifier = Modifier
) {
    val aiViewModel: AiStudioViewModel = viewModel(
        key = "ai_studio_$currentUserId",
        factory = AiStudioViewModel.provideFactory(currentUserId)
    )

    val strings = LocalAppStrings.current
    var selectedSubTab by remember { mutableStateOf(AiSubTab.CHAT) }
    val savedArtifactsState by aiViewModel.savedArtifacts.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedSubTab.ordinal,
            edgePadding = 12.dp
        ) {
            AiSubTab.entries.forEach { tab ->
                val tabLabel = when (tab) {
                    AiSubTab.CHAT -> strings.aiSubChat
                    AiSubTab.IMAGE -> strings.aiSubImage
                    AiSubTab.VOICE -> strings.aiSubVoice
                    AiSubTab.SAVED -> strings.aiSubSaved
                }
                Tab(
                    selected = selectedSubTab == tab,
                    onClick = { selectedSubTab = tab },
                    text = { Text(tabLabel, maxLines = 1) },
                    modifier = Modifier.testTag("ai_subtab_${tab.name.lowercase()}")
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSubTab) {
                AiSubTab.CHAT -> {
                    AiChatSection(
                        aiViewModel = aiViewModel,
                        onCreateQr = { text -> mainViewModel.openGeneratorWithContent(text) }
                    )
                }
                AiSubTab.IMAGE -> {
                    AiImageSection(aiViewModel = aiViewModel)
                }
                AiSubTab.VOICE -> {
                    AiVoiceAndAudioSection(
                        aiViewModel = aiViewModel,
                        onCreateQr = { text -> mainViewModel.openGeneratorWithContent(text) }
                    )
                }
                AiSubTab.SAVED -> {
                    when (val state = savedArtifactsState) {
                        is UiState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        is UiState.Error -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(state.message, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        is UiState.Success -> {
                            if (state.data.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = strings.savedNotesEmpty,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(items = state.data, key = { it.id }) { item ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    AssistChip(
                                                        onClick = {},
                                                        label = { Text(item.category) }
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = item.prompt,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(onClick = { aiViewModel.deleteArtifact(item.id) }) {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = strings.deleteDesc,
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = item.response,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 5,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                TextButton(onClick = { mainViewModel.openGeneratorWithContent(item.response.take(500)) }) {
                                                    Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(strings.makeQrBtn)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
