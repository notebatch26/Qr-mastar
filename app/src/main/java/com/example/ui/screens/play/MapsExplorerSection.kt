package com.example.ui.screens.play

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.InteractiveMapCanvas
import com.example.ui.components.MapGeocoder
import com.example.ui.components.MapPin
import com.example.ui.components.MapTileStyle
import com.example.ui.play.MapsExplorerUiState
import com.example.ui.play.PlayHubViewModel
import com.example.ui.screens.MapLaunchTarget
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.LocalAppStrings
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MapsExplorerSection(
    playViewModel: PlayHubViewModel,
    onCreateQr: (String) -> Unit,
    onCreateLocationQr: (lat: Double, lng: Double, label: String) -> Unit = { lat, lng, _ ->
        onCreateQr("https://maps.google.com/?q=$lat,$lng")
    },
    onOpenFullMap: (MapLaunchTarget?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val mapsState by playViewModel.mapsState.collectAsStateWithLifecycle()
    val coords by playViewModel.currentCoordinates.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var centerLat by remember { mutableDoubleStateOf(coords?.first ?: 28.6139) }
    var centerLon by remember { mutableDoubleStateOf(coords?.second ?: 77.2090) }
    var zoom by remember { mutableFloatStateOf(13f) }
    var tileStyle by remember(isDark) {
        mutableStateOf(if (isDark) MapTileStyle.DARK else MapTileStyle.STREETS)
    }
    var droppedPin by remember { mutableStateOf<MapPin?>(null) }
    var geoPins by remember { mutableStateOf<List<MapPin>>(emptyList()) }
    var selectedPinId by remember { mutableStateOf<String?>(null) }
    var hasCenteredOnGps by remember { mutableStateOf(false) }

    LaunchedEffect(coords) {
        val (lat, lng) = coords ?: return@LaunchedEffect
        if (!hasCenteredOnGps) {
            centerLat = lat
            centerLon = lng
            zoom = 14.5f
            hasCenteredOnGps = true
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            playViewModel.refreshDeviceLocation()
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            playViewModel.refreshDeviceLocation()
        }
    }

    fun runSearch(searchText: String) {
        val clean = searchText.trim()
        if (clean.isEmpty()) return
        playViewModel.searchMapsPlaces(clean, hasLocationPermission)
        scope.launch {
            runCatching {
                MapGeocoder.searchPlaces(
                    query = clean,
                    nearLat = coords?.first ?: centerLat,
                    nearLng = coords?.second ?: centerLon
                )
            }.onSuccess { found ->
                if (found.isNotEmpty()) {
                    geoPins = found
                    val first = found.first()
                    centerLat = first.lat
                    centerLon = first.lng
                    zoom = 14f
                    selectedPinId = first.id
                }
            }
        }
    }

    val allPins = remember(geoPins, droppedPin) {
        buildList {
            addAll(geoPins)
            droppedPin?.let { add(it) }
        }
    }
    val activePin = remember(allPins, selectedPinId, droppedPin) {
        allPins.firstOrNull { it.id == selectedPinId } ?: droppedPin
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Location Status Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = if (strings.isHindi) "GPS स्थान" else "GPS Location",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.mapsFinderTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = coords?.let { (lat, lng) ->
                            "GPS: ${"%.4f".format(Locale.US, lat)}, ${"%.4f".format(Locale.US, lng)}"
                        } ?: if (hasLocationPermission) strings.fetchingLocation else strings.grantLocPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!hasLocationPermission) {
                    FilledTonalButton(
                        onClick = {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    ) {
                        Text(strings.allowBtn)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val target = activePin?.let { MapLaunchTarget(it.lat, it.lng, it.title) }
                                ?: coords?.let { (lat, lng) -> MapLaunchTarget(lat, lng, strings.mapCurrentLocation) }
                            onOpenFullMap(target)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.OpenInFull, contentDescription = strings.openMapDesc)
                    }
                }
            }
        }

        // Live Interactive Map Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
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
                userLocation = coords,
                pins = allPins,
                selectedPinId = activePin?.id,
                onPinSelected = { pin ->
                    selectedPinId = pin.id
                    centerLat = pin.lat
                    centerLon = pin.lng
                },
                onMapTap = { lat, lng ->
                    droppedPin = MapPin(
                        id = "dropped_pin",
                        title = strings.mapDroppedPin,
                        subtitle = "${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}",
                        lat = lat,
                        lng = lng,
                        isDroppedPin = true
                    )
                    selectedPinId = "dropped_pin"
                    scope.launch {
                        val name = MapGeocoder.reverseGeocode(lat, lng)
                        if (!name.isNullOrBlank()) {
                            droppedPin = droppedPin?.copy(title = name)
                        }
                    }
                },
                tileStyle = tileStyle,
                onCycleStyle = { tileStyle = tileStyle.next() },
                onMyLocationClick = {
                    if (!hasLocationPermission) {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        playViewModel.refreshDeviceLocation()
                        coords?.let { (lat, lng) ->
                            centerLat = lat
                            centerLon = lng
                            zoom = 15f
                        }
                    }
                },
                streetsLabel = strings.mapLayerStreets,
                classicLabel = strings.mapLayerClassic,
                darkLabel = strings.mapLayerDark,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Selected pin bar (quick Location QR / Full Map)
        activePin?.let { pin ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pin.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${"%.5f".format(Locale.US, pin.lat)}, ${"%.5f".format(Locale.US, pin.lng)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { onCreateLocationQr(pin.lat, pin.lng, pin.title) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.mapCreateQrBtn, maxLines = 1)
                    }
                }
            }
        }

        // Search Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.mapsSearchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("maps_search_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            FilledIconButton(
                onClick = { runSearch(query) },
                enabled = query.isNotBlank() && mapsState !is MapsExplorerUiState.Loading,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("maps_search_button")
            ) {
                Icon(Icons.Default.Search, contentDescription = if (strings.isHindi) "खोजें" else "Search")
            }
        }

        // Quick Category Chips
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf("Coffee & Wi-Fi", "Parks", "Restaurants", "EV Charging")) { preset ->
                AssistChip(
                    onClick = {
                        query = preset
                        runSearch(preset)
                    },
                    label = { Text(preset, maxLines = 1) }
                )
            }
        }

        // Grounded Google Maps Results
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val state = mapsState) {
                is MapsExplorerUiState.Idle -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = strings.mapTapToPinHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
                is MapsExplorerUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is MapsExplorerUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is MapsExplorerUiState.Success -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (state.places.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Google Maps",
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            items(state.places) { place ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(place.uri)))
                                        } catch (_: Exception) {
                                            Toast.makeText(
                                                context,
                                                if (strings.isHindi) "Maps ऐप नहीं खुला" else "Could not open Maps app",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Place,
                                            contentDescription = place.title,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = place.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = place.uri,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onCreateQr(place.uri) }) {
                                            Icon(Icons.Default.QrCode, contentDescription = strings.makeQrBtn)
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
