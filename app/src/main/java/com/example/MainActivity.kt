package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.authStateFlow
import com.example.data.CloudRepository
import com.example.ui.MainViewModel
import com.example.ui.components.SettingsDialog
import com.example.ui.components.SignInRequiredGate
import com.example.ui.screens.AiStudioTab
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GenerateTab
import com.example.ui.screens.HistoryTab
import com.example.ui.screens.MapLaunchTarget
import com.example.ui.screens.MapScreen
import com.example.ui.screens.PlayHubTab
import com.example.ui.screens.ScanTab
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AppThemeMode
import com.example.util.HapticFeedbackManager
import com.example.util.LanguageManager
import com.example.util.LocalAppStrings
import com.example.util.ThemeManager
import com.example.util.configureAppCheck
import com.example.util.stringsFor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)
        LanguageManager.init(this)
        ThemeManager.init(this)
        HapticFeedbackManager.init(this)

        setContent {
            val currentLanguage by LanguageManager.currentLanguage.collectAsStateWithLifecycle()
            val themeMode by ThemeManager.themeMode.collectAsStateWithLifecycle()
            val appStrings = remember(currentLanguage) { stringsFor(currentLanguage) }
            val systemInDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemInDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            CompositionLocalProvider(LocalAppStrings provides appStrings) {
                MyApplicationTheme(darkTheme = isDarkTheme) {
                    val authFlow = remember { Firebase.auth.authStateFlow() }
                    val currentUser by authFlow.collectAsStateWithLifecycle(
                        initialValue = Firebase.auth.currentUser
                    )

                    var isGuestMode by rememberSaveable { mutableStateOf(false) }

                    // Reset guest flag once signed in so signing out returns cleanly to AuthScreen
                    LaunchedEffect(currentUser?.uid) {
                        if (currentUser != null) {
                            isGuestMode = false
                        }
                    }

                    val user = currentUser
                    if (user == null && !isGuestMode) {
                        AuthScreen(
                            onAuthSuccess = { isGuestMode = false },
                            onSkipSignIn = { isGuestMode = true }
                        )
                    } else {
                        key(user?.uid ?: "guest_limited") {
                            MainHubScreen(user = user)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainHubScreen(user: FirebaseUser?) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val viewModel: MainViewModel = viewModel(
        key = user?.uid ?: "guest_limited",
        factory = MainViewModel.provideFactory(user?.uid)
    )
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFullMap by remember { mutableStateOf(false) }
    var mapLaunchTarget by remember { mutableStateOf<MapLaunchTarget?>(null) }
    val openMapScreen: (MapLaunchTarget?) -> Unit = { target ->
        mapLaunchTarget = target
        showFullMap = true
    }

    LaunchedEffect(user?.uid) {
        if (user != null) {
            val cloudRepo = CloudRepository(context.applicationContext)
            cloudRepo.ensureUserProfile(
                userId = user.uid,
                displayName = user.displayName ?: "QR Hub User",
                email = user.email
            )
        }
    }

    BackHandler(enabled = !showFullMap && currentTab != MainViewModel.AppTab.SCAN) {
        viewModel.selectTab(MainViewModel.AppTab.SCAN)
    }

    val navContainerColor = if (LocalIsDarkTheme.current) Color(0xFF191C19) else Color(0xFFF0F5ED)
    val themeMode by ThemeManager.themeMode.collectAsStateWithLifecycle()
    val themeIcon = when (themeMode) {
        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
        AppThemeMode.LIGHT -> Icons.Default.LightMode
        AppThemeMode.DARK -> Icons.Default.DarkMode
    }

    Box(modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = navContainerColor,
                    modifier = Modifier.testTag("side_nav_rail")
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Image(
                        painter = painterResource(id = R.drawable.qr_master_logo),
                        contentDescription = "QR Master Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFFF97316).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    NavigationRailItem(
                        selected = currentTab == MainViewModel.AppTab.SCAN,
                        onClick = { viewModel.selectTab(MainViewModel.AppTab.SCAN) },
                        icon = {
                            Icon(
                                imageVector = if (currentTab == MainViewModel.AppTab.SCAN) Icons.Filled.QrCodeScanner else Icons.Outlined.QrCodeScanner,
                                contentDescription = strings.tabScan
                            )
                        },
                        label = { Text(strings.tabScan, maxLines = 1) },
                        modifier = Modifier.testTag("nav_scan")
                    )
                    NavigationRailItem(
                        selected = currentTab == MainViewModel.AppTab.GENERATE,
                        onClick = { viewModel.selectTab(MainViewModel.AppTab.GENERATE) },
                        icon = {
                            Icon(
                                imageVector = if (currentTab == MainViewModel.AppTab.GENERATE) Icons.Filled.QrCode else Icons.Outlined.QrCode,
                                contentDescription = strings.tabGenerate
                            )
                        },
                        label = { Text(strings.tabGenerate, maxLines = 1) },
                        modifier = Modifier.testTag("nav_generate")
                    )
                    NavigationRailItem(
                        selected = currentTab == MainViewModel.AppTab.HISTORY,
                        onClick = { viewModel.selectTab(MainViewModel.AppTab.HISTORY) },
                        icon = {
                            Icon(
                                imageVector = if (currentTab == MainViewModel.AppTab.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                                contentDescription = strings.tabHistory
                            )
                        },
                        label = { Text(strings.tabHistory, maxLines = 1) },
                        modifier = Modifier.testTag("nav_history")
                    )
                    NavigationRailItem(
                        selected = currentTab == MainViewModel.AppTab.AI_STUDIO,
                        onClick = { viewModel.selectTab(MainViewModel.AppTab.AI_STUDIO) },
                        icon = {
                            Icon(
                                imageVector = if (currentTab == MainViewModel.AppTab.AI_STUDIO) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                                contentDescription = strings.tabAiStudio
                            )
                        },
                        label = { Text(strings.tabAiStudio, maxLines = 1) },
                        modifier = Modifier.testTag("nav_ai_studio")
                    )
                    NavigationRailItem(
                        selected = currentTab == MainViewModel.AppTab.PLAY_HUB,
                        onClick = { viewModel.selectTab(MainViewModel.AppTab.PLAY_HUB) },
                        icon = {
                            Icon(
                                imageVector = if (currentTab == MainViewModel.AppTab.PLAY_HUB) Icons.Filled.SportsEsports else Icons.Outlined.SportsEsports,
                                contentDescription = strings.tabPlayHub
                            )
                        },
                        label = { Text(strings.tabPlayHub, maxLines = 1) },
                        modifier = Modifier.testTag("nav_play_hub")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = { openMapScreen(null) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("rail_map_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Map,
                            contentDescription = strings.openMapDesc
                        )
                    }
                    IconButton(
                        onClick = { ThemeManager.cycleThemeMode(context) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("rail_theme_toggle")
                    ) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = strings.cycleThemeDesc
                        )
                    }
                    IconButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier
                            .padding(bottom = 16.dp)
                            .testTag("rail_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = strings.settingsTitle
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                topBar = {
                    if (currentTab != MainViewModel.AppTab.SCAN) {
                        CenterAlignedTopAppBar(
                            navigationIcon = {
                                Image(
                                    painter = painterResource(id = R.drawable.qr_master_logo),
                                    contentDescription = "QR Master Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .padding(start = 12.dp)
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, Color(0xFFF97316).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                        .testTag("topbar_brand_logo")
                                )
                            },
                            title = {
                                Text(
                                    text = when (currentTab) {
                                        MainViewModel.AppTab.GENERATE -> strings.titleGenerate
                                        MainViewModel.AppTab.HISTORY -> strings.titleHistory
                                        MainViewModel.AppTab.AI_STUDIO -> strings.titleAiStudio
                                        MainViewModel.AppTab.PLAY_HUB -> strings.titlePlayHub
                                        MainViewModel.AppTab.SCAN -> strings.titleScan
                                    },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            actions = {
                                IconButton(
                                    onClick = { openMapScreen(null) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topbar_map_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Map,
                                        contentDescription = strings.openMapDesc
                                    )
                                }
                                IconButton(
                                    onClick = { ThemeManager.cycleThemeMode(context) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("quick_theme_toggle")
                                ) {
                                    Icon(
                                        imageVector = themeIcon,
                                        contentDescription = strings.cycleThemeDesc
                                    )
                                }
                                IconButton(
                                    onClick = { showSettingsDialog = true },
                                    modifier = Modifier.testTag("settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = strings.settingsTitle
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            modifier = Modifier
                                .testTag("bottom_nav_bar")
                                .windowInsetsPadding(WindowInsets.navigationBars),
                            containerColor = navContainerColor
                        ) {
                            NavigationBarItem(
                                selected = currentTab == MainViewModel.AppTab.SCAN,
                                onClick = { viewModel.selectTab(MainViewModel.AppTab.SCAN) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainViewModel.AppTab.SCAN) Icons.Filled.QrCodeScanner else Icons.Outlined.QrCodeScanner,
                                        contentDescription = strings.tabScan
                                    )
                                },
                                label = {
                                    Text(
                                        text = strings.tabScan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_scan")
                            )

                            NavigationBarItem(
                                selected = currentTab == MainViewModel.AppTab.GENERATE,
                                onClick = { viewModel.selectTab(MainViewModel.AppTab.GENERATE) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainViewModel.AppTab.GENERATE) Icons.Filled.QrCode else Icons.Outlined.QrCode,
                                        contentDescription = strings.tabGenerate
                                    )
                                },
                                label = {
                                    Text(
                                        text = strings.tabGenerate,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_generate")
                            )

                            NavigationBarItem(
                                selected = currentTab == MainViewModel.AppTab.HISTORY,
                                onClick = { viewModel.selectTab(MainViewModel.AppTab.HISTORY) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainViewModel.AppTab.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                                        contentDescription = strings.tabHistory
                                    )
                                },
                                label = {
                                    Text(
                                        text = strings.tabHistory,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_history")
                            )

                            NavigationBarItem(
                                selected = currentTab == MainViewModel.AppTab.AI_STUDIO,
                                onClick = { viewModel.selectTab(MainViewModel.AppTab.AI_STUDIO) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainViewModel.AppTab.AI_STUDIO) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                                        contentDescription = strings.tabAiStudio
                                    )
                                },
                                label = {
                                    Text(
                                        text = strings.tabAiStudio,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_ai_studio")
                            )

                            NavigationBarItem(
                                selected = currentTab == MainViewModel.AppTab.PLAY_HUB,
                                onClick = { viewModel.selectTab(MainViewModel.AppTab.PLAY_HUB) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainViewModel.AppTab.PLAY_HUB) Icons.Filled.SportsEsports else Icons.Outlined.SportsEsports,
                                        contentDescription = strings.tabPlayHub
                                    )
                                },
                                label = {
                                    Text(
                                        text = strings.tabPlayHub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_play_hub")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = if (currentTab == MainViewModel.AppTab.SCAN) 0.dp else innerPadding.calculateTopPadding(),
                            bottom = innerPadding.calculateBottomPadding()
                        )
                ) {
                    when (currentTab) {
                        MainViewModel.AppTab.SCAN -> ScanTab(
                            viewModel = viewModel,
                            onOpenSettings = { showSettingsDialog = true },
                            onOpenMap = openMapScreen
                        )
                        MainViewModel.AppTab.GENERATE -> GenerateTab(
                            viewModel = viewModel,
                            onOpenMapPicker = openMapScreen
                        )
                        MainViewModel.AppTab.HISTORY -> HistoryTab(
                            viewModel = viewModel,
                            onOpenMap = openMapScreen
                        )
                        MainViewModel.AppTab.AI_STUDIO -> {
                            if (user == null) {
                                SignInRequiredGate(
                                    icon = Icons.Default.AutoAwesome,
                                    title = strings.unlockAiTitle,
                                    description = strings.unlockAiDesc
                                )
                            } else {
                                AiStudioTab(
                                    mainViewModel = viewModel,
                                    currentUserId = user.uid
                                )
                            }
                        }
                        MainViewModel.AppTab.PLAY_HUB -> {
                            if (user == null) {
                                SignInRequiredGate(
                                    icon = Icons.Default.SportsEsports,
                                    title = strings.unlockPlayTitle,
                                    description = strings.unlockPlayDesc
                                )
                            } else {
                                PlayHubTab(
                                    mainViewModel = viewModel,
                                    currentUserId = user.uid,
                                    onOpenMap = openMapScreen
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullMap) {
        MapScreen(
            initialTarget = mapLaunchTarget,
            onClose = { showFullMap = false },
            onCreateLocationQr = { lat, lng, label ->
                showFullMap = false
                viewModel.openGeneratorWithLocation(lat, lng, label)
            }
        )
    }
    }

    if (showSettingsDialog) {
        SettingsDialog(
            user = user,
            onDismiss = { showSettingsDialog = false }
        )
    }
}
