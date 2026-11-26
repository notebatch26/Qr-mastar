package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.play.PlayHubViewModel
import com.example.ui.screens.play.MapsExplorerSection
import com.example.ui.screens.play.QrNeonGameSection
import com.example.ui.screens.play.Scene3DSection
import com.example.util.LocalAppStrings

private enum class PlaySubTab {
    GAME_2D,
    SCENE_3D,
    MAPS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayHubTab(
    mainViewModel: MainViewModel,
    currentUserId: String,
    onOpenMap: (MapLaunchTarget?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val playViewModel: PlayHubViewModel = viewModel(
        key = "play_hub_$currentUserId",
        factory = PlayHubViewModel.provideFactory(currentUserId)
    )

    var selectedSubTab by remember { mutableStateOf(PlaySubTab.GAME_2D) }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedSubTab.ordinal) {
            PlaySubTab.entries.forEach { tab ->
                val tabLabel = when (tab) {
                    PlaySubTab.GAME_2D -> strings.playSubGame
                    PlaySubTab.SCENE_3D -> strings.playSub3D
                    PlaySubTab.MAPS -> strings.playSubMaps
                }
                Tab(
                    selected = selectedSubTab == tab,
                    onClick = { selectedSubTab = tab },
                    text = { Text(tabLabel, maxLines = 1) },
                    modifier = Modifier.testTag("play_subtab_${tab.name.lowercase()}")
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSubTab) {
                PlaySubTab.GAME_2D -> QrNeonGameSection(playViewModel = playViewModel)
                PlaySubTab.SCENE_3D -> Scene3DSection()
                PlaySubTab.MAPS -> MapsExplorerSection(
                    playViewModel = playViewModel,
                    onCreateQr = { url -> mainViewModel.openGeneratorWithContent(url, isUrl = true) },
                    onCreateLocationQr = { lat, lng, label ->
                        mainViewModel.openGeneratorWithLocation(lat, lng, label)
                    },
                    onOpenFullMap = onOpenMap
                )
            }
        }
    }
}
