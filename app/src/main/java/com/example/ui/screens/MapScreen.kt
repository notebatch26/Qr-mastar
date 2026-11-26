package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.components.InteractiveMapCanvas
import com.example.ui.components.MapGeocoder
import com.example.ui.components.MapPin
import com.example.ui.components.MapTileStyle
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.LocalAppStrings
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class MapLaunchTarget(
    val lat: Double? = null,
    val lng: Double? = null,
    val label: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    initialTarget: MapLaunchTarget? = null,
    onClose: () -> Unit,
    onCreateLocationQr: (lat: Double, lng: Double, label: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current

    BackHandler { onClose() }

    val hasInitialCoords = initialTarget?.lat != null && initialTarget.lng != null
    var centerLat by remember { mutableDoubleStateOf(initialTarget?.lat ?: 28.6139) }
    var centerLon by remember { mutableDoubleStateOf(initialTarget?.lng ?: 77.2090) }
    var zoom by remember { mutableFloatStateOf(if (hasInitialCoords) 15f else 12f) }
    var tileStyle by remember(isDark) {
        mutableStateOf(if (isDark) MapTileStyle.DARK else MapTileStyle.STREETS)
    }

    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var droppedPin by remember {
        mutableStateOf(
            if (hasInitialCoords) {
                MapPin(
                    id = "dropped_pin",
                    title = initialTarget?.label?.ifBlank { strings.mapDroppedPin } ?: strings.mapDroppedPin,
                    subtitle = "${"%.5f".format(Locale.US, initialTarget!!.lat!!)}, ${"%.5f".format(Locale.US, initialTarget.lng!!)}",
                    lat = initialTarget.lat,
                    lng = initialTarget.lng,
                    isDroppedPin = true
                )
            } else {
                null
            }
        )
    }
    var searchPins by remember { mutableStateOf<List<MapPin>>(emptyList()) }
    var selectedPinId by remember { mutableStateOf<String?>(if (hasInitialCoords) "dropped_pin" else null) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentGps(moveCamera: Boolean) {
        scope.launch {
            try {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val loc = runCatching { client.lastLocation.await() }.getOrNull()
                    ?: runCatching {
                        client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                    }.getOrNull()
                if (loc != null) {
                    userLocation = loc.latitude to loc.longitude
                    if (moveCamera) {
                        centerLat = loc.latitude
                        centerLon = loc.longitude
                        zoom = 15f
                        if (droppedPin == null) {
                            droppedPin = MapPin(
                                id = "dropped_pin",
                                title = strings.mapCurrentLocation,
                                subtitle = "${"%.5f".format(Locale.US, loc.latitude)}, ${"%.5f".format(Locale.US, loc.longitude)}",
                                lat = loc.latitude,
                                lng = loc.longitude,
                                isDroppedPin = true
                            )
                            selectedPinId = "dropped_pin"
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep default map coordinates gracefully
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            fetchCurrentGps(moveCamera = !hasInitialCoords)
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            fetchCurrentGps(moveCamera = !hasInitialCoords)
        }
    }

    fun executeSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        scope.launch {
            isSearching = true
            try {
                val results = MapGeocoder.searchPlaces(
                    query = clean,
                    nearLat = userLocation?.first ?: centerLat,
                    nearLng = userLocation?.second ?: centerLon
                )
                searchPins = results
                if (results.isNotEmpty()) {
                    val first = results.first()
                    centerLat = first.lat
                    centerLon = first.lng
                    zoom = 14.5f
                    selectedPinId = first.id
                } else {
                    Toast.makeText(context, strings.mapNoSearchResults, Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, strings.mapSearchFailed, Toast.LENGTH_SHORT).show()
            } finally {
                isSearching = false
            }
        }
    }

    val allPins = remember(searchPins, droppedPin) {
        buildList {
            addAll(searchPins)
            droppedPin?.let { add(it) }
        }
    }
    val activePin = remember(allPins, selectedPinId, droppedPin) {
        allPins.firstOrNull { it.id == selectedPinId } ?: droppedPin ?: allPins.firstOrNull()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("full_map_screen"),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.close
                        )
                    }
                },
                title = {
                    Text(
                        text = strings.titleMap,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (!hasLocationPermission) {
                        TextButton(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier.testTag("map_grant_gps_btn")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.allowBtn)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search & Quick Categories Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.mapsSearchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Place, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = strings.clearBatchBtn)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch(searchQuery) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("full_map_search_input")
                    )
                    FilledIconButton(
                        onClick = { executeSearch(searchQuery) },
                        enabled = searchQuery.isNotBlank() && !isSearching,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("full_map_search_btn")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = strings.openMapDesc)
                        }
                    }
                }

                val presets = remember(strings.isHindi) {
                    if (strings.isHindi) {
                        listOf("रेस्टोरेंट", "कॉफ़ी", "ATM", "पेट्रोल पंप", "अस्पताल", "पार्क")
                    } else {
                        listOf("Restaurants", "Coffee", "ATM", "Fuel", "Hospital", "Parks")
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(presets) { preset ->
                        AssistChip(
                            onClick = {
                                searchQuery = preset
                                executeSearch(preset)
                            },
                            label = { Text(preset, maxLines = 1) }
                        )
                    }
                }
            }

            // Main Interactive Map Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                InteractiveMapCanvas(
                    centerLat = centerLat,
                    centerLon = centerLon,
                    zoom = zoom,
                    onCameraChange = { lat, lon, newZoom ->
                        centerLat = lat
                        centerLon = lon
                        zoom = newZoom
                    },
                    userLocation = userLocation,
                    pins = allPins,
                    selectedPinId = activePin?.id,
                    onPinSelected = { pin ->
                        selectedPinId = pin.id
                        centerLat = pin.lat
                        centerLon = pin.lng
                        if (zoom < 14f) zoom = 14.5f
                    },
                    onMapTap = { lat, lng ->
                        val coordsSub = "${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}"
                        droppedPin = MapPin(
                            id = "dropped_pin",
                            title = strings.mapDroppedPin,
                            subtitle = coordsSub,
                            lat = lat,
                            lng = lng,
                            isDroppedPin = true
                        )
                        selectedPinId = "dropped_pin"
                        scope.launch {
                            val placeName = MapGeocoder.reverseGeocode(lat, lng)
                            if (!placeName.isNullOrBlank()) {
                                droppedPin = droppedPin?.copy(title = placeName)
                            }
                        }
                    },
                    tileStyle = tileStyle,
                    onCycleStyle = { tileStyle = tileStyle.next() },
                    onMyLocationClick = {
                        if (!hasLocationPermission) {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            fetchCurrentGps(moveCamera = true)
                        }
                    },
                    streetsLabel = strings.mapLayerStreets,
                    classicLabel = strings.mapLayerClassic,
                    darkLabel = strings.mapLayerDark,
                    modifier = Modifier.fillMaxSize()
                )

                // Subtle tap hint chip if no pin selected yet
                if (activePin == null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = strings.mapTapToPinHint,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Search Results Strip + Active Pin Card
            AnimatedVisibility(visible = searchPins.isNotEmpty() || activePin != null) {
                Surface(
                    tonalElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (searchPins.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(searchPins, key = { it.id }) { pin ->
                                    FilterChip(
                                        selected = activePin?.id == pin.id,
                                        onClick = {
                                            selectedPinId = pin.id
                                            centerLat = pin.lat
                                            centerLon = pin.lng
                                            zoom = 15f
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = {
                                            Text(
                                                text = pin.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        activePin?.let { pin ->
                            val coordsText = "${"%.5f".format(Locale.US, pin.lat)}, ${"%.5f".format(Locale.US, pin.lng)}"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = pin.title,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pin.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = coordsText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", coordsText))
                                        Toast.makeText(context, strings.copiedToast, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = strings.copy)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        val encodedTitle = Uri.encode(pin.title)
                                        val uri = Uri.parse("geo:${pin.lat},${pin.lng}?q=${pin.lat},${pin.lng}($encodedTitle)")
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        }.onFailure {
                                            val fallback = Uri.parse("https://maps.google.com/?q=${pin.lat},${pin.lng}")
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, fallback)) }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("map_directions_btn")
                                ) {
                                    Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.mapDirectionsBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                Button(
                                    onClick = { onCreateLocationQr(pin.lat, pin.lng, pin.title) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("map_create_qr_btn")
                                ) {
                                    Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.mapCreateQrBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
