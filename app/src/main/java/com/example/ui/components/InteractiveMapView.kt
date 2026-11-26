package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.math.*

enum class MapTileStyle {
    STREETS,
    CLASSIC,
    DARK;

    fun next(): MapTileStyle = when (this) {
        STREETS -> CLASSIC
        CLASSIC -> DARK
        DARK -> STREETS
    }
}

data class MapPin(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val lat: Double,
    val lng: Double,
    val isDroppedPin: Boolean = false
)

object MapProjection {
    private const val MAX_LAT = 85.05112878

    fun clampLat(lat: Double): Double = lat.coerceIn(-MAX_LAT, MAX_LAT)

    fun wrapLon(lon: Double): Double {
        var x = (lon + 180.0) % 360.0
        if (x < 0.0) x += 360.0
        return x - 180.0
    }

    fun lonToNormX(lon: Double): Double = (wrapLon(lon) + 180.0) / 360.0

    fun latToNormY(lat: Double): Double {
        val clamped = clampLat(lat)
        val rad = Math.toRadians(clamped)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
    }

    fun normXToLon(normX: Double): Double {
        var wrapped = normX % 1.0
        if (wrapped < 0.0) wrapped += 1.0
        return wrapped * 360.0 - 180.0
    }

    fun normYToLat(normY: Double): Double {
        val clamped = normY.coerceIn(0.0, 1.0)
        val n = PI - 2.0 * PI * clamped
        return clampLat(Math.toDegrees(atan(0.5 * (exp(n) - exp(-n)))))
    }
}

object MapTileLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = LruCache<String, ImageBitmap>(120)
    private val inFlight: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val _tileReadyFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    val tileReadyFlow = _tileReadyFlow.asSharedFlow()

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun tileUrl(style: MapTileStyle, z: Int, x: Int, y: Int): String = when (style) {
        MapTileStyle.STREETS -> "https://basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y.png"
        MapTileStyle.CLASSIC -> "https://tile.openstreetmap.org/$z/$x/$y.png"
        MapTileStyle.DARK -> "https://basemaps.cartocdn.com/dark_all/$z/$x/$y.png"
    }

    fun getOrFetchTile(
        context: Context,
        style: MapTileStyle,
        z: Int,
        x: Int,
        y: Int
    ): ImageBitmap? {
        val key = "${style.name}_${z}_${x}_${y}"
        cache.get(key)?.let { return it }

        if (!inFlight.add(key)) return null

        val diskDir = File(context.cacheDir, "map_tiles/${style.name}/$z/$x")
        val diskFile = File(diskDir, "$y.png")

        scope.launch {
            try {
                val bitmap = if (diskFile.exists() && diskFile.length() > 0L) {
                    BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()
                } else {
                    val req = Request.Builder()
                        .url(tileUrl(style, z, x, y))
                        .header("User-Agent", "QRMasterAndroid/1.0 (com.aistudio.qrscanner.qrhub)")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val bytes = resp.body?.bytes() ?: return@use null
                        runCatching {
                            if (!diskDir.exists()) diskDir.mkdirs()
                            diskFile.writeBytes(bytes)
                        }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }
                if (bitmap != null) {
                    cache.put(key, bitmap)
                    _tileReadyFlow.tryEmit(Unit)
                }
            } catch (_: Exception) {
                // Ignore transient network errors; grid fallback stays visible
            } finally {
                inFlight.remove(key)
            }
        }
        return null
    }
}

object MapGeocoder {
    suspend fun searchPlaces(
        query: String,
        nearLat: Double? = null,
        nearLng: Double? = null
    ): List<MapPin> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val viewboxParam = if (nearLat != null && nearLng != null) {
            val dLat = 0.6
            val dLng = 0.6
            "&viewbox=${nearLng - dLng},${nearLat + dLat},${nearLng + dLng},${nearLat - dLat}&bounded=0"
        } else {
            ""
        }
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=jsonv2&limit=8$viewboxParam"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "QRMasterAndroid/1.0 (com.aistudio.qrscanner.qrhub)")
            .build()

        MapTileLoader.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Geocoder HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            val array = JSONArray(body)
            val results = mutableListOf<MapPin>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lng = obj.optString("lon").toDoubleOrNull() ?: continue
                val displayName = obj.optString("display_name")
                val name = obj.optString("name").takeIf { it.isNotBlank() }
                    ?: displayName.substringBefore(",").trim().ifBlank { "Place" }
                results.add(
                    MapPin(
                        id = obj.optString("place_id", "$lat,$lng,$i"),
                        title = name,
                        subtitle = displayName,
                        lat = lat,
                        lng = lng,
                        isDroppedPin = false
                    )
                )
            }
            results
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        try {
            val url = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lng&format=jsonv2"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "QRMasterAndroid/1.0 (com.aistudio.qrscanner.qrhub)")
                .build()
            MapTileLoader.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                val obj = JSONObject(body)
                val name = obj.optString("name")
                val display = obj.optString("display_name")
                when {
                    name.isNotBlank() -> name
                    display.isNotBlank() -> display.split(",").take(2).joinToString(",").trim()
                    else -> null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun InteractiveMapCanvas(
    centerLat: Double,
    centerLon: Double,
    zoom: Float,
    onCameraChange: (lat: Double, lon: Double, zoom: Float) -> Unit,
    userLocation: Pair<Double, Double>?,
    pins: List<MapPin>,
    selectedPinId: String?,
    onPinSelected: (MapPin) -> Unit,
    onMapTap: (lat: Double, lon: Double) -> Unit,
    tileStyle: MapTileStyle,
    onCycleStyle: () -> Unit,
    onMyLocationClick: () -> Unit,
    modifier: Modifier = Modifier,
    showControls: Boolean = true,
    streetsLabel: String = "Streets",
    classicLabel: String = "OSM",
    darkLabel: String = "Night"
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    var tileRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        MapTileLoader.tileReadyFlow.collect {
            tileRevision++
        }
    }

    val latestCenterLat by rememberUpdatedState(centerLat)
    val latestCenterLon by rememberUpdatedState(centerLon)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPins by rememberUpdatedState(pins)
    val latestOnCameraChange by rememberUpdatedState(onCameraChange)
    val latestOnPinSelected by rememberUpdatedState(onPinSelected)
    val latestOnMapTap by rememberUpdatedState(onMapTap)

    val baseTilePx = with(density) { 256.dp.toPx() }
    val hitRadiusPx = with(density) { 28.dp.toPx() }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val mapBgColor = when (tileStyle) {
        MapTileStyle.DARK -> Color(0xFF14181C)
        else -> Color(0xFFE7ECE7)
    }
    val gridColor = when (tileStyle) {
        MapTileStyle.DARK -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.06f)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .background(mapBgColor)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val oldZoom = latestZoom
                        val newZoom = (oldZoom + ln(gestureZoom.coerceAtLeast(0.2f)) / ln(2f)).coerceIn(2f, 18.5f)

                        val oldWorldPx = baseTilePx * 2f.pow(oldZoom)
                        val newWorldPx = baseTilePx * 2f.pow(newZoom)

                        // Keep focal centroid anchored during pinch-zoom while applying pan
                        val centerNormX = MapProjection.lonToNormX(latestCenterLon)
                        val centerNormY = MapProjection.latToNormY(latestCenterLat)

                        val focalNormX = centerNormX + ((centroid.x - pan.x) - w / 2f) / oldWorldPx
                        val focalNormY = centerNormY + ((centroid.y - pan.y) - h / 2f) / oldWorldPx

                        val nextCenterNormX = focalNormX - (centroid.x - w / 2f) / newWorldPx
                        val nextCenterNormY = focalNormY - (centroid.y - h / 2f) / newWorldPx

                        latestOnCameraChange(
                            MapProjection.normYToLat(nextCenterNormY),
                            MapProjection.normXToLon(nextCenterNormX),
                            newZoom
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val worldPx = baseTilePx * 2f.pow(latestZoom)
                        val centerNormX = MapProjection.lonToNormX(latestCenterLon)
                        val centerNormY = MapProjection.latToNormY(latestCenterLat)

                        // Check if tap hits an existing pin first
                        val hitPin = latestPins.minByOrNull { pin ->
                            val px = w / 2f + ((MapProjection.lonToNormX(pin.lng) - centerNormX) * worldPx).toFloat()
                            val py = h / 2f + ((MapProjection.latToNormY(pin.lat) - centerNormY) * worldPx).toFloat()
                            hypot(tapOffset.x - px, tapOffset.y - py)
                        }?.takeIf { pin ->
                            val px = w / 2f + ((MapProjection.lonToNormX(pin.lng) - centerNormX) * worldPx).toFloat()
                            val py = h / 2f + ((MapProjection.latToNormY(pin.lat) - centerNormY) * worldPx).toFloat()
                            hypot(tapOffset.x - px, tapOffset.y - py) <= hitRadiusPx
                        }

                        if (hitPin != null) {
                            latestOnPinSelected(hitPin)
                        } else {
                            val tapNormX = centerNormX + (tapOffset.x - w / 2f) / worldPx
                            val tapNormY = centerNormY + (tapOffset.y - h / 2f) / worldPx
                            latestOnMapTap(
                                MapProjection.normYToLat(tapNormY),
                                MapProjection.normXToLon(tapNormX)
                            )
                        }
                    }
                }
        ) {
            // Read tileRevision so Compose invalidates the draw pass whenever new tiles arrive
            @Suppress("UNUSED_VARIABLE")
            val rev = tileRevision

            val tileZoom = floor(zoom).toInt().coerceIn(2, 18)
            val n = 1 shl tileZoom
            val tileSizePx = baseTilePx * 2f.pow(zoom - tileZoom)
            val worldPx = tileSizePx * n

            val centerNormX = MapProjection.lonToNormX(centerLon)
            val centerNormY = MapProjection.latToNormY(centerLat)
            val centerWorldX = centerNormX * worldPx
            val centerWorldY = centerNormY * worldPx

            val topLeftWorldX = centerWorldX - size.width / 2f
            val topLeftWorldY = centerWorldY - size.height / 2f

            val minTileX = floor(topLeftWorldX / tileSizePx).toInt()
            val maxTileX = floor((topLeftWorldX + size.width) / tileSizePx).toInt()
            val minTileY = floor(topLeftWorldY / tileSizePx).toInt().coerceIn(0, n - 1)
            val maxTileY = floor((topLeftWorldY + size.height) / tileSizePx).toInt().coerceIn(0, n - 1)

            // Draw subtle gridlines & cached/live map tiles
            for (ty in minTileY..maxTileY) {
                for (tx in minTileX..maxTileX) {
                    val wrappedTx = ((tx % n) + n) % n
                    val dstLeft = (tx * tileSizePx - topLeftWorldX).roundToInt()
                    val dstTop = (ty * tileSizePx - topLeftWorldY).roundToInt()
                    val dstRight = ((tx + 1) * tileSizePx - topLeftWorldX).roundToInt()
                    val dstBottom = ((ty + 1) * tileSizePx - topLeftWorldY).roundToInt()
                    val dstW = (dstRight - dstLeft).coerceAtLeast(1)
                    val dstH = (dstBottom - dstTop).coerceAtLeast(1)

                    val tileBitmap = MapTileLoader.getOrFetchTile(
                        context = context,
                        style = tileStyle,
                        z = tileZoom,
                        x = wrappedTx,
                        y = ty
                    )
                    if (tileBitmap != null) {
                        drawImage(
                            image = tileBitmap,
                            dstOffset = IntOffset(dstLeft, dstTop),
                            dstSize = IntSize(dstW, dstH)
                        )
                    } else {
                        drawLine(
                            color = gridColor,
                            start = Offset(dstLeft.toFloat(), dstTop.toFloat()),
                            end = Offset(dstRight.toFloat(), dstTop.toFloat()),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(dstLeft.toFloat(), dstTop.toFloat()),
                            end = Offset(dstLeft.toFloat(), dstBottom.toFloat()),
                            strokeWidth = 1f
                        )
                    }
                }
            }

            // Helper converting geo coords to screen offset (handling horizontal wrap closest to center)
            fun toScreen(lat: Double, lng: Double): Offset {
                var dxNorm = MapProjection.lonToNormX(lng) - centerNormX
                if (dxNorm > 0.5) dxNorm -= 1.0
                if (dxNorm < -0.5) dxNorm += 1.0
                val dyNorm = MapProjection.latToNormY(lat) - centerNormY
                return Offset(
                    x = size.width / 2f + (dxNorm * worldPx).toFloat(),
                    y = size.height / 2f + (dyNorm * worldPx).toFloat()
                )
            }

            // Draw user live GPS beacon
            userLocation?.let { (uLat, uLng) ->
                val gpsPos = toScreen(uLat, uLng)
                if (gpsPos.x in -60f..(size.width + 60f) && gpsPos.y in -60f..(size.height + 60f)) {
                    val gpsColor = Color(0xFF1A73E8)
                    drawCircle(
                        color = gpsColor.copy(alpha = 0.22f),
                        radius = 22.dp.toPx(),
                        center = gpsPos
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8.5.dp.toPx(),
                        center = gpsPos
                    )
                    drawCircle(
                        color = gpsColor,
                        radius = 6.dp.toPx(),
                        center = gpsPos
                    )
                }
            }

            // Draw non-selected pins first, then selected pin on top
            val sortedPins = pins.sortedBy { if (it.id == selectedPinId || it.isDroppedPin) 1 else 0 }
            sortedPins.forEach { pin ->
                val pos = toScreen(pin.lat, pin.lng)
                if (pos.x in -80f..(size.width + 80f) && pos.y in -80f..(size.height + 80f)) {
                    val isSelected = pin.id == selectedPinId
                    val pinColor = when {
                        pin.isDroppedPin -> Color(0xFFF97316)
                        isSelected -> primaryColor
                        else -> tertiaryColor
                    }
                    drawMapMarker(
                        pos = pos,
                        color = pinColor,
                        isSelected = isSelected,
                        label = if (isSelected || pin.isDroppedPin) pin.title else null,
                        textMeasurer = textMeasurer,
                        labelBgColor = surfaceColor.copy(alpha = 0.94f),
                        labelTextColor = onSurfaceColor
                    )
                }
            }
        }

        // OpenStreetMap attribution pill (bottom-start)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        if (showControls) {
            // Map Layer Style Switcher (top-end)
            val styleLabel = when (tileStyle) {
                MapTileStyle.STREETS -> streetsLabel
                MapTileStyle.CLASSIC -> classicLabel
                MapTileStyle.DARK -> darkLabel
            }
            FilledTonalButton(
                onClick = onCycleStyle,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("map_style_toggle")
            ) {
                Icon(Icons.Default.Layers, contentDescription = styleLabel, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(styleLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }

            // Zoom In / Zoom Out / My Location Column (bottom-end)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FilledIconButton(
                    onClick = { onCameraChange(centerLat, centerLon, (zoom + 1f).coerceAtMost(18.5f)) },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_zoom_in")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In")
                }
                FilledIconButton(
                    onClick = { onCameraChange(centerLat, centerLon, (zoom - 1f).coerceAtLeast(2f)) },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_zoom_out")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out")
                }
                FilledIconButton(
                    onClick = onMyLocationClick,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("map_my_location")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "My Location")
                }
            }
        }
    }
}

private fun DrawScope.drawMapMarker(
    pos: Offset,
    color: Color,
    isSelected: Boolean,
    label: String?,
    textMeasurer: TextMeasurer,
    labelBgColor: Color,
    labelTextColor: Color
) {
    val headRadius = if (isSelected) 13.dp.toPx() else 10.dp.toPx()
    val pinHeight = if (isSelected) 32.dp.toPx() else 25.dp.toPx()
    val headCy = pos.y - pinHeight + headRadius

    // Soft ground shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(pos.x - 8.dp.toPx(), pos.y - 3.dp.toPx()),
        size = androidx.compose.ui.geometry.Size(16.dp.toPx(), 6.dp.toPx())
    )

    // Teardrop pin path anchored at `pos`
    val path = Path().apply {
        moveTo(pos.x, pos.y)
        lineTo(pos.x - headRadius * 0.85f, headCy + headRadius * 0.4f)
        lineTo(pos.x + headRadius * 0.85f, headCy + headRadius * 0.4f)
        close()
    }
    drawPath(path = path, color = color)
    drawCircle(color = Color.White, radius = headRadius + 1.8.dp.toPx(), center = Offset(pos.x, headCy))
    drawCircle(color = color, radius = headRadius, center = Offset(pos.x, headCy))
    drawCircle(color = Color.White, radius = headRadius * 0.42f, center = Offset(pos.x, headCy))
    drawCircle(
        color = Color.Black.copy(alpha = 0.25f),
        radius = headRadius + 1.8.dp.toPx(),
        center = Offset(pos.x, headCy),
        style = Stroke(width = 1.dp.toPx())
    )

    if (!label.isNullOrBlank()) {
        val measured = textMeasurer.measure(
            text = label,
            style = TextStyle(
                color = labelTextColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = 170.dp.roundToPx())
        )
        val padH = 7.dp.toPx()
        val padV = 3.dp.toPx()
        val pillW = measured.size.width + padH * 2
        val pillH = measured.size.height + padV * 2
        val pillLeft = pos.x - pillW / 2f
        val pillTop = headCy - headRadius - pillH - 6.dp.toPx()

        drawRoundRect(
            color = labelBgColor,
            topLeft = Offset(pillLeft, pillTop),
            size = androidx.compose.ui.geometry.Size(pillW, pillH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx())
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(pillLeft + padH, pillTop + padV)
        )
    }
}
