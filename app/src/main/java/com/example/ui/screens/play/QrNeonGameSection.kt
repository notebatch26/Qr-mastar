package com.example.ui.screens.play

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.UiState
import com.example.ui.play.PlayHubViewModel
import com.example.util.LocalAppStrings
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class GamePhase { TITLE, PLAYING, PAUSED, GAME_OVER }
private enum class Dir(val dx: Int, val dy: Int) { UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0) }
private data class GridPt(val x: Int, val y: Int)
private data class Particle(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float, val color: Color)

private const val GRID_SIZE = 14

@Composable
fun QrNeonGameSection(
    playViewModel: PlayHubViewModel,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val scoresState by playViewModel.gameScoresState.collectAsStateWithLifecycle()
    val profileState by playViewModel.userProfileState.collectAsStateWithLifecycle()

    var phase by remember { mutableStateOf(GamePhase.TITLE) }
    var muted by remember { mutableStateOf(false) }

    var snake by remember { mutableStateOf(listOf(GridPt(7, 7), GridPt(6, 7), GridPt(5, 7))) }
    var currentDir by remember { mutableStateOf(Dir.RIGHT) }
    var nextDir by remember { mutableStateOf(Dir.RIGHT) }
    var food by remember { mutableStateOf(GridPt(10, 7)) }
    var bonusFood by remember { mutableStateOf<GridPt?>(null) }
    var obstacles by remember { mutableStateOf<List<GridPt>>(emptyList()) }

    var score by remember { mutableIntStateOf(0) }
    var blocksCollected by remember { mutableIntStateOf(0) }
    var level by remember { mutableIntStateOf(1) }
    var hitFlash by remember { mutableFloatStateOf(0f) }
    val particles = remember { mutableStateListOf<Particle>() }

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { toneGen?.release() }
    }

    fun playTone(tone: Int, durationMs: Int) {
        if (!muted) {
            runCatching { toneGen?.startTone(tone, durationMs) }
        }
    }

    fun spawnFood(occupied: Set<GridPt>): GridPt {
        val candidates = mutableListOf<GridPt>()
        for (x in 0 until GRID_SIZE) {
            for (y in 0 until GRID_SIZE) {
                val p = GridPt(x, y)
                if (p !in occupied) candidates.add(p)
            }
        }
        return if (candidates.isNotEmpty()) candidates[Random.nextInt(candidates.size)] else GridPt(0, 0)
    }

    fun spawnParticles(gx: Int, gy: Int, color: Color) {
        for (i in 0 until 12) {
            val angle = (i * 30.0) * Math.PI / 180.0
            val speed = 0.04f + Random.nextFloat() * 0.08f
            particles.add(
                Particle(
                    x = gx + 0.5f,
                    y = gy + 0.5f,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    life = 1f,
                    color = color
                )
            )
        }
    }

    fun startNewGame() {
        val initialSnake = listOf(GridPt(7, 7), GridPt(6, 7), GridPt(5, 7))
        snake = initialSnake
        currentDir = Dir.RIGHT
        nextDir = Dir.RIGHT
        obstacles = emptyList()
        food = spawnFood(initialSnake.toSet())
        bonusFood = null
        score = 0
        blocksCollected = 0
        level = 1
        hitFlash = 0f
        particles.clear()
        phase = GamePhase.PLAYING
        playTone(ToneGenerator.TONE_PROP_BEEP, 80)
    }

    fun updateDirection(dir: Dir) {
        val opposite = (currentDir == Dir.UP && dir == Dir.DOWN) ||
            (currentDir == Dir.DOWN && dir == Dir.UP) ||
            (currentDir == Dir.LEFT && dir == Dir.RIGHT) ||
            (currentDir == Dir.RIGHT && dir == Dir.LEFT)
        if (!opposite) nextDir = dir
    }

    // Smooth Particle & Flash Animation Loop (~60fps)
    LaunchedEffect(phase) {
        while (phase == GamePhase.PLAYING || particles.isNotEmpty()) {
            delay(16L)
            if (hitFlash > 0f) {
                hitFlash = (hitFlash - 0.08f).coerceAtLeast(0f)
            }
            val iter = particles.listIterator()
            while (iter.hasNext()) {
                val p = iter.next()
                p.x += p.vx
                p.y += p.vy
                p.life -= 0.05f
                if (p.life <= 0f) iter.remove()
            }
        }
    }

    // Simulation Tick Loop
    LaunchedEffect(phase, level) {
        while (phase == GamePhase.PLAYING) {
            val tickMs = (210L - (level - 1) * 18L).coerceAtLeast(85L)
            delay(tickMs)

            currentDir = nextDir
            val head = snake.first()
            val newHead = GridPt(head.x + currentDir.dx, head.y + currentDir.dy)

            val hitWall = newHead.x !in 0 until GRID_SIZE || newHead.y !in 0 until GRID_SIZE
            val hitSelf = newHead in snake.dropLast(1)
            val hitObstacle = newHead in obstacles

            if (hitWall || hitSelf || hitObstacle) {
                hitFlash = 1f
                spawnParticles(head.x, head.y, Color(0xFFFF5252))
                playTone(ToneGenerator.TONE_SUP_ERROR, 260)
                phase = GamePhase.GAME_OVER
                playViewModel.submitGameScore(score = score, level = level, blocksCollected = blocksCollected)
            } else {
                val ateFood = newHead == food
                val ateBonus = newHead == bonusFood
                val updated = if (ateFood || ateBonus) {
                    listOf(newHead) + snake
                } else {
                    listOf(newHead) + snake.dropLast(1)
                }
                snake = updated

                if (ateFood) {
                    blocksCollected += 1
                    score += 10 * level
                    val newLevel = 1 + (blocksCollected / 5)
                    if (newLevel > level) {
                        level = newLevel
                        // Add a deterministic hazard block away from head
                        val occupied = (updated + food + obstacles).toSet()
                        val obs = spawnFood(occupied)
                        if (abs(obs.x - newHead.x) > 2 || abs(obs.y - newHead.y) > 2) {
                            obstacles = obstacles + obs
                        }
                    }
                    spawnParticles(newHead.x, newHead.y, Color(0xFF69F0AE))
                    playTone(ToneGenerator.TONE_PROP_ACK, 70)
                    val occupied = (updated + obstacles).toSet()
                    food = spawnFood(occupied)
                    if (blocksCollected % 4 == 0 && bonusFood == null) {
                        bonusFood = spawnFood(occupied + food)
                    }
                } else if (ateBonus) {
                    blocksCollected += 1
                    score += 35 * level
                    bonusFood = null
                    spawnParticles(newHead.x, newHead.y, Color(0xFFFFD740))
                    playTone(ToneGenerator.TONE_PROP_BEEP2, 120)
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Perimeter HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val highScore = (profileState as? UiState.Success)?.data?.highScore ?: 0L
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("${strings.scoreLabel}: $score", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text("${strings.levelLabel}: $level", color = primaryColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text("${strings.bestLabel}: ${maxOf(highScore.toInt(), score)}", style = MaterialTheme.typography.labelLarge)
                }
            }

            Row {
                IconButton(onClick = { muted = !muted }) {
                    Icon(
                        imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = if (muted) {
                            if (strings.isHindi) "आवाज़ चालू करें" else "Unmute audio"
                        } else {
                            if (strings.isHindi) "म्यूट करें" else "Mute audio"
                        }
                    )
                }
                if (phase == GamePhase.PLAYING || phase == GamePhase.PAUSED) {
                    IconButton(onClick = {
                        phase = if (phase == GamePhase.PLAYING) GamePhase.PAUSED else GamePhase.PLAYING
                    }) {
                        Icon(
                            imageVector = if (phase == GamePhase.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (strings.isHindi) "रोकें / जारी रखें" else "Pause / Resume"
                        )
                    }
                }
            }
        }

        // Playfield Canvas (with swipe gesture support)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .weight(1f, fill = false)
                .background(Color(0xFF0B1410), RoundedCornerShape(20.dp))
                .pointerInput(phase) {
                    var totalDx = 0f
                    var totalDy = 0f
                    detectDragGestures(
                        onDragStart = { totalDx = 0f; totalDy = 0f },
                        onDrag = { _, dragAmount ->
                            totalDx += dragAmount.x
                            totalDy += dragAmount.y
                            if (abs(totalDx) > 36f || abs(totalDy) > 36f) {
                                if (abs(totalDx) > abs(totalDy)) {
                                    updateDirection(if (totalDx > 0) Dir.RIGHT else Dir.LEFT)
                                } else {
                                    updateDirection(if (totalDy > 0) Dir.DOWN else Dir.UP)
                                }
                                totalDx = 0f
                                totalDy = 0f
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            ) {
                val cellW = size.width / GRID_SIZE
                val cellH = size.height / GRID_SIZE

                // Subtle cyber grid
                for (i in 0..GRID_SIZE) {
                    drawLine(
                        color = Color(0xFF1A2F24),
                        start = Offset(i * cellW, 0f),
                        end = Offset(i * cellW, size.height),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color(0xFF1A2F24),
                        start = Offset(0f, i * cellH),
                        end = Offset(size.width, i * cellH),
                        strokeWidth = 1f
                    )
                }

                // Obstacles (Hazard Firewalls)
                obstacles.forEach { obs ->
                    drawRoundRect(
                        color = Color(0xFFE53935),
                        topLeft = Offset(obs.x * cellW + 2f, obs.y * cellH + 2f),
                        size = Size(cellW - 4f, cellH - 4f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }

                // QR Data Block (Food)
                drawRoundRect(
                    color = Color(0xFF69F0AE),
                    topLeft = Offset(food.x * cellW + 2f, food.y * cellH + 2f),
                    size = Size(cellW - 4f, cellH - 4f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRect(
                    color = Color(0xFF0B1410),
                    topLeft = Offset(food.x * cellW + cellW * 0.3f, food.y * cellH + cellH * 0.3f),
                    size = Size(cellW * 0.4f, cellH * 0.4f)
                )

                // Golden Bonus Block
                bonusFood?.let { bf ->
                    drawCircle(
                        color = Color(0xFFFFD740),
                        radius = (cellW * 0.42f),
                        center = Offset(bf.x * cellW + cellW / 2f, bf.y * cellH + cellH / 2f)
                    )
                }

                // Snake Body
                snake.forEachIndexed { idx, pt ->
                    val segColor = if (idx == 0) Color(0xFFBAF0B9) else primaryColor.copy(alpha = (1f - idx * 0.03f).coerceAtLeast(0.45f))
                    drawRoundRect(
                        color = segColor,
                        topLeft = Offset(pt.x * cellW + 2f, pt.y * cellH + 2f),
                        size = Size(cellW - 4f, cellH - 4f),
                        cornerRadius = CornerRadius(if (idx == 0) 8f else 5f, if (idx == 0) 8f else 5f)
                    )
                }

                // Particle Bursts
                particles.forEach { p ->
                    drawCircle(
                        color = p.color.copy(alpha = p.life.coerceIn(0f, 1f)),
                        radius = (cellW * 0.22f) * p.life,
                        center = Offset(p.x * cellW, p.y * cellH)
                    )
                }

                // Hit Flash Overlay
                if (hitFlash > 0f) {
                    drawRect(
                        color = Color.Red.copy(alpha = hitFlash * 0.35f),
                        size = size
                    )
                }

                drawRoundRect(
                    color = primaryContainer.copy(alpha = 0.4f),
                    size = size,
                    style = Stroke(width = 3f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }

            // Title / Pause / Game Over Overlays
            if (phase != GamePhase.PLAYING) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xE60B1410),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when (phase) {
                                GamePhase.TITLE -> "QR NEON DASH"
                                GamePhase.PAUSED -> strings.gamePaused
                                GamePhase.GAME_OVER -> strings.gameOver
                                GamePhase.PLAYING -> ""
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFFBAF0B9),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when (phase) {
                                GamePhase.TITLE -> strings.gameTitleDesc
                                GamePhase.PAUSED -> "${strings.scoreLabel}: $score • ${strings.levelLabel}: $level"
                                GamePhase.GAME_OVER -> "${strings.scoreLabel}: $score • Blocks: $blocksCollected\n${strings.gameOverSaved}"
                                GamePhase.PLAYING -> ""
                            },
                            color = Color(0xFFD5E8DA),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                if (phase == GamePhase.PAUSED) phase = GamePhase.PLAYING
                                else startNewGame()
                            },
                            modifier = Modifier.testTag("game_start_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                when (phase) {
                                    GamePhase.TITLE -> strings.startGameBtn
                                    GamePhase.PAUSED -> strings.resumeGameBtn
                                    GamePhase.GAME_OVER -> strings.playAgainBtn
                                    GamePhase.PLAYING -> ""
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact D-Pad + Recent Cloud Scores
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 48dp+ D-Pad
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledTonalIconButton(
                    onClick = { updateDirection(Dir.UP) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = if (strings.isHindi) "ऊपर" else "Up")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = { updateDirection(Dir.LEFT) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = if (strings.isHindi) "बाएं" else "Left")
                    }
                    FilledTonalIconButton(
                        onClick = { updateDirection(Dir.DOWN) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = if (strings.isHindi) "नीचे" else "Down")
                    }
                    FilledTonalIconButton(
                        onClick = { updateDirection(Dir.RIGHT) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.KeyboardArrowRight, contentDescription = if (strings.isHindi) "दाएं" else "Right")
                    }
                }
            }

            // Cloud Leaderboard Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
                    .height(108.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = strings.cloudTopScores,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tertiaryColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    when (val state = scoresState) {
                        is UiState.Success -> {
                            val top = state.data.take(3)
                            if (top.isEmpty()) {
                                Text(strings.noScoresYet, style = MaterialTheme.typography.bodySmall)
                            } else {
                                LazyColumn {
                                    items(top) { item ->
                                        Text(
                                            text = "# ${item.score} pts (Lvl ${item.level})",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                        is UiState.Loading -> Text(strings.loading, style = MaterialTheme.typography.bodySmall)
                        is UiState.Error -> Text(
                            if (strings.isHindi) "त्रुटि" else "Error",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
