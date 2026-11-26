package com.example.ui.screens.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.LocalAppStrings
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)
private data class Face3D(val indices: IntArray, val baseColor: Color, val isQrTile: Boolean = false)

@Composable
fun Scene3DSection(modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    var yaw by remember { mutableFloatStateOf(0.55f) }
    var pitch by remember { mutableFloatStateOf(0.42f) }
    var autoSpin by remember { mutableStateOf(true) }
    var wireframeOnly by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var orbitPhase by remember { mutableFloatStateOf(0f) }

    // 60fps lossless frame loop
    LaunchedEffect(autoSpin) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    orbitPhase += dt * 1.4f
                    if (autoSpin) {
                        yaw += dt * 0.65f
                    }
                }
                lastNanos = nanos
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = strings.scene3dTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.scene3dSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = autoSpin,
                    onClick = { autoSpin = !autoSpin },
                    label = { Text(strings.spinChip) },
                    leadingIcon = { Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = wireframeOnly,
                    onClick = { wireframeOnly = !wireframeOnly },
                    label = { Text(strings.wireChip) },
                    leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        // Full-bleed 3D Perspective Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF142A20), Color(0xFF080E0B))
                    ),
                    RoundedCornerShape(24.dp)
                )
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        autoSpin = false
                        yaw += dragAmount.x * 0.009f
                        pitch = (pitch + dragAmount.y * 0.009f).coerceIn(-1.25f, 1.25f)
                    }
                }
                .testTag("scene_3d_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val fov = minOf(size.width, size.height) * 0.95f * zoomScale
                val cameraDist = 4.6f

                val cyaw = cos(yaw)
                val syaw = sin(yaw)
                val cpitch = cos(pitch)
                val spitch = sin(pitch)

                fun rotateAndProject(v: Vec3): Pair<Offset, Float> {
                    // Rotate Y (yaw)
                    val x1 = v.x * cyaw - v.z * syaw
                    val z1 = v.x * syaw + v.z * cyaw
                    // Rotate X (pitch)
                    val y2 = v.y * cpitch - z1 * spitch
                    val z2 = v.y * spitch + z1 * cpitch

                    val depth = (cameraDist + z2).coerceAtLeast(0.5f)
                    val scale = fov / depth
                    return Offset(cx + x1 * scale, cy + y2 * scale) to depth
                }

                fun transformOnly(v: Vec3): Vec3 {
                    val x1 = v.x * cyaw - v.z * syaw
                    val z1 = v.x * syaw + v.z * cyaw
                    val y2 = v.y * cpitch - z1 * spitch
                    val z2 = v.y * spitch + z1 * cpitch
                    return Vec3(x1, y2, z2)
                }

                // 1. 3D Perspective Grid Floor
                val floorY = 1.65f
                for (g in -4..4) {
                    val gf = g * 0.7f
                    val (a1, _) = rotateAndProject(Vec3(gf, floorY, -2.8f))
                    val (a2, _) = rotateAndProject(Vec3(gf, floorY, 2.8f))
                    drawLine(Color(0xFF1F4B35), a1, a2, strokeWidth = 1.5f)

                    val (b1, _) = rotateAndProject(Vec3(-2.8f, floorY, gf))
                    val (b2, _) = rotateAndProject(Vec3(2.8f, floorY, gf))
                    drawLine(Color(0xFF1F4B35), b1, b2, strokeWidth = 1.5f)
                }

                // 2. Composite 3D Geometry: Central QR Cube + 3 Orbiting Octahedron Satellites
                val cubeVerts = arrayOf(
                    Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f),
                    Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f),
                    Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f),
                    Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f)
                )
                val cubeFaces = listOf(
                    Face3D(intArrayOf(0, 1, 2, 3), Color(0xFF2F6B38), true),
                    Face3D(intArrayOf(5, 4, 7, 6), Color(0xFF3E8E4B), true),
                    Face3D(intArrayOf(4, 0, 3, 7), Color(0xFF295D3A), true),
                    Face3D(intArrayOf(1, 5, 6, 2), Color(0xFF45A05A), true),
                    Face3D(intArrayOf(3, 2, 6, 7), Color(0xFF69F0AE), false),
                    Face3D(intArrayOf(4, 5, 1, 0), Color(0xFF1D4428), false)
                )

                data class RenderPoly(val pts: List<Offset>, val avgZ: Float, val color: Color, val isCubeFace: Boolean)
                val polys = mutableListOf<RenderPoly>()
                val lightDir = Vec3(0.45f, -0.65f, -0.6f)

                val transformedCube = cubeVerts.map { transformOnly(it) }
                val projectedCube = cubeVerts.map { rotateAndProject(it) }

                cubeFaces.forEach { f ->
                    val v0 = transformedCube[f.indices[0]]
                    val v1 = transformedCube[f.indices[1]]
                    val v2 = transformedCube[f.indices[2]]
                    val ux = v1.x - v0.x; val uy = v1.y - v0.y; val uz = v1.z - v0.z
                    val vx = v2.x - v0.x; val vy = v2.y - v0.y; val vz = v2.z - v0.z
                    val nx = uy * vz - uz * vy
                    val ny = uz * vx - ux * vz
                    val nz = ux * vy - uy * vx
                    val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
                    val dot = ((nx / len) * lightDir.x + (ny / len) * lightDir.y + (nz / len) * lightDir.z)
                    val brightness = (0.45f + 0.55f * (-dot).coerceIn(0f, 1f))
                    val shaded = Color(
                        red = (f.baseColor.red * brightness).coerceIn(0f, 1f),
                        green = (f.baseColor.green * brightness).coerceIn(0f, 1f),
                        blue = (f.baseColor.blue * brightness).coerceIn(0f, 1f),
                        alpha = 1f
                    )
                    val avgZ = f.indices.map { projectedCube[it].second }.average().toFloat()
                    polys.add(
                        RenderPoly(
                            pts = f.indices.map { projectedCube[it].first },
                            avgZ = avgZ,
                            color = shaded,
                            isCubeFace = true
                        )
                    )
                }

                // 3 Orbiting 3D Diamond Satellites
                for (sat in 0 until 3) {
                    val ang = orbitPhase + sat * 2.094f
                    val ox = cos(ang) * 2.15f
                    val oz = sin(ang) * 2.15f
                    val oy = sin(ang * 1.5f) * 0.55f
                    val r = 0.28f
                    val satVerts = arrayOf(
                        Vec3(ox, oy - r, oz),
                        Vec3(ox + r, oy, oz),
                        Vec3(ox, oy, oz + r),
                        Vec3(ox - r, oy, oz),
                        Vec3(ox, oy, oz - r),
                        Vec3(ox, oy + r, oz)
                    )
                    val projSat = satVerts.map { rotateAndProject(it) }
                    val satTris = listOf(
                        intArrayOf(0, 1, 2), intArrayOf(0, 2, 3), intArrayOf(0, 3, 4), intArrayOf(0, 4, 1),
                        intArrayOf(5, 2, 1), intArrayOf(5, 3, 2), intArrayOf(5, 4, 3), intArrayOf(5, 1, 4)
                    )
                    val satColor = if (sat % 2 == 0) Color(0xFF80CBC4) else Color(0xFFFFD740)
                    satTris.forEachIndexed { idx, tri ->
                        val avgZ = tri.map { projSat[it].second }.average().toFloat()
                        val shade = if (idx < 4) 0.95f else 0.65f
                        polys.add(
                            RenderPoly(
                                pts = tri.map { projSat[it].first },
                                avgZ = avgZ,
                                color = satColor.copy(
                                    red = satColor.red * shade,
                                    green = satColor.green * shade,
                                    blue = satColor.blue * shade
                                ),
                                isCubeFace = false
                            )
                        )
                    }
                }

                // Depth sort back-to-front (Painter's Algorithm)
                polys.sortByDescending { it.avgZ }

                polys.forEach { poly ->
                    val path = Path().apply {
                        moveTo(poly.pts[0].x, poly.pts[0].y)
                        for (i in 1 until poly.pts.size) lineTo(poly.pts[i].x, poly.pts[i].y)
                        close()
                    }
                    if (!wireframeOnly) {
                        drawPath(path, poly.color)
                    }
                    drawPath(
                        path,
                        if (wireframeOnly) Color(0xFF69F0AE) else Color(0xFF0A140F),
                        style = Stroke(width = if (wireframeOnly) 2.5f else 1.8f)
                    )

                    // Draw QR-style center finder motif on cube faces
                    if (poly.isCubeFace && !wireframeOnly && poly.pts.size == 4) {
                        val center = Offset(
                            poly.pts.sumOf { it.x.toDouble() }.toFloat() / 4f,
                            poly.pts.sumOf { it.y.toDouble() }.toFloat() / 4f
                        )
                        val innerPts = poly.pts.map { p ->
                            Offset(
                                center.x + (p.x - center.x) * 0.42f,
                                center.y + (p.y - center.y) * 0.42f
                            )
                        }
                        val innerPath = Path().apply {
                            moveTo(innerPts[0].x, innerPts[0].y)
                            for (i in 1 until 4) lineTo(innerPts[i].x, innerPts[i].y)
                            close()
                        }
                        drawPath(innerPath, Color(0xCC0D1B14))
                        drawCircle(Color(0xFFBAF0B9), radius = 6f * zoomScale, center = center)
                    }
                }
            }

            IconButton(
                onClick = {
                    yaw = 0.55f
                    pitch = 0.42f
                    zoomScale = 1.0f
                    autoSpin = true
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = if (strings.isHindi) "रीसेट करें" else "Reset view",
                    tint = Color(0xFFBAF0B9)
                )
            }
        }

        // Zoom Slider Dock
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.zoomLabel, style = MaterialTheme.typography.labelMedium, color = primaryColor)
            Slider(
                value = zoomScale,
                onValueChange = { zoomScale = it },
                valueRange = 0.65f..1.55f,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            )
            Text(
                text = "${(zoomScale * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = tertiaryColor
            )
        }
    }
}
