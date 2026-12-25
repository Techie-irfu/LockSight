package com.locksight.guard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private enum class ArcadeGame(
    val title: String,
    val subtitle: String,
    val prefKey: String,
    val icon: ImageVector,
    val accent: Color
) {
    G2048("2048", "Slide, merge & undo", "arcade_2048_best", Icons.Rounded.GridView, LSColors.Amber),
    SNAKE("Snake", "Speed-ramping grid", "arcade_snake_best", Icons.Rounded.Timeline, LSColors.Emerald),
    BRICKS("Neon Bricks", "Combos & armored waves", "zen_brick_best", Icons.Rounded.ViewModule, LSColors.Cyan),
    MEMORY("Memory Pulse", "9-color pattern recall", "zen_mem_best", Icons.Rounded.Psychology, LSColors.Violet),
    FLAPPY("Flappy Pulse", "Starfield glide gaps", "arcade_flappy_best", Icons.Rounded.Flight, LSColors.Pink)
}

@Composable
fun ZenArcadeScreen(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val activeGame = ArcadeGame.entries.firstOrNull { it.title == state.activeArcadeGame }

    if (activeGame == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(borderColor = LSColors.Cyan.copy(alpha = 0.35f)) {
                Text("Reset Your Focus", color = LSColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("5 crisp, ad-free offline mini-games designed to redirect boredom and break urges cleanly.", color = LSColors.TextSecondary, fontSize = 13.sp)
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(ArcadeGame.entries) { game ->
                    val bestScore = prefs.getInt(game.prefKey, 0)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(152.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { vm.setActiveArcadeGame(game.title) },
                        shape = RoundedCornerShape(20.dp),
                        color = LSColors.SurfaceCard,
                        border = BorderStroke(1.dp, game.accent.copy(alpha = 0.38f))
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(game.accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) { Icon(game.icon, null, tint = game.accent, modifier = Modifier.size(23.dp)) }

                                if (bestScore > 0) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = game.accent.copy(alpha = 0.14f)) {
                                        Text(
                                            text = "Best $bestScore",
                                            color = game.accent,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Column {
                                Text(game.title, color = LSColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                Text(game.subtitle, color = LSColors.TextSecondary, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeGame) {
                ArcadeGame.G2048 -> Game2048View()
                ArcadeGame.SNAKE -> GameSnakeView()
                ArcadeGame.BRICKS -> GameNeonBricksView()
                ArcadeGame.MEMORY -> GameMemoryPulseView()
                ArcadeGame.FLAPPY -> GameFlappyPulseView()
            }
        }
    }
}

@Composable
private fun ScoreHudRow(
    scoreLabel: String = "SCORE",
    score: Int,
    best: Int,
    paused: Boolean? = null,
    onTogglePause: (() -> Unit)? = null,
    extraIcon: ImageVector? = null,
    extraEnabled: Boolean = false,
    onExtraClick: (() -> Unit)? = null,
    onRestart: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HudStatPill(scoreLabel, score.toString(), LSColors.Cyan, Modifier.weight(1f))
        HudStatPill("BEST", best.toString(), LSColors.Amber, Modifier.weight(1f))
        if (extraIcon != null && onExtraClick != null) {
            FilledTonalIconButton(
                onClick = onExtraClick,
                enabled = extraEnabled,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = LSColors.SurfaceElevated)
            ) { Icon(extraIcon, "Action", tint = if (extraEnabled) LSColors.Cyan else LSColors.TextMuted) }
        }
        if (paused != null && onTogglePause != null) {
            FilledTonalIconButton(
                onClick = onTogglePause,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = LSColors.SurfaceElevated)
            ) { Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, "Pause", tint = LSColors.TextPrimary) }
        }
        FilledTonalIconButton(
            onClick = onRestart,
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = LSColors.SurfaceElevated)
        ) { Icon(Icons.Rounded.Refresh, "Restart", tint = LSColors.Emerald) }
    }
}

@Composable
private fun HudStatPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(14.dp), color = LSColors.SurfaceCard, border = BorderStroke(1.dp, LSColors.BorderSubtle)) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = LSColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

// =========================================================================
// GAME 1: 2048 (WITH UNDO, HAPTICS & 2048 MILESTONE BANNER)
// =========================================================================
@Composable
private fun Game2048View() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { PolicyController.prefs(ctx) }

    var board by remember { mutableStateOf(new2048Board()) }
    var prevBoard by remember { mutableStateOf<IntArray?>(null) }
    var prevScore by remember { mutableStateOf(0) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("arcade_2048_best", 0)) }
    var gameOver by remember { mutableStateOf(false) }
    var reached2048 by remember { mutableStateOf(false) }

    fun applyMove(dir: Int) {
        if (gameOver) return
        val (nextBoard, gained, moved) = slide2048(board, dir)
        if (!moved) return
        prevBoard = board.copyOf()
        prevScore = score
        val withSpawn = spawn2048Tile(nextBoard)
        board = withSpawn
        score += gained
        if (gained > 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (score > best) { best = score; prefs.edit().putInt("arcade_2048_best", best).apply() }
        if (!reached2048 && withSpawn.any { it >= 2048 }) reached2048 = true
        if (!canMove2048(withSpawn)) gameOver = true
    }

    fun undo() {
        val pb = prevBoard ?: return
        board = pb
        score = prevScore
        prevBoard = null
        gameOver = false
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreHudRow(
            score = score,
            best = best,
            extraIcon = Icons.Rounded.Undo,
            extraEnabled = prevBoard != null,
            onExtraClick = ::undo,
            onRestart = { board = new2048Board(); prevBoard = null; score = 0; gameOver = false; reached2048 = false }
        )

        if (reached2048 && !gameOver) {
            Surface(shape = RoundedCornerShape(12.dp), color = LSColors.Emerald.copy(alpha = 0.16f), border = BorderStroke(1.dp, LSColors.Emerald.copy(alpha = 0.5f))) {
                Text("2048 Reached! Keep merging for a higher score.", color = LSColors.Emerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }

        var dragX by remember { mutableStateOf(0f) }
        var dragY by remember { mutableStateOf(0f) }
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragX = 0f; dragY = 0f },
                    onDrag = { _, amt -> dragX += amt.x; dragY += amt.y },
                    onDragEnd = {
                        if (abs(dragX) > 32f || abs(dragY) > 32f) {
                            applyMove(if (abs(dragX) > abs(dragY)) { if (dragX > 0) 1 else 0 } else { if (dragY > 0) 3 else 2 })
                        }
                    }
                )
            },
            shape = RoundedCornerShape(20.dp),
            color = LSColors.SurfaceCard,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until 4) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0 until 4) {
                            val v = board[r * 4 + c]
                            val animatedBg by animateColorAsState(targetValue = tile2048Color(v), animationSpec = tween(140), label = "t2048")
                            Surface(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(13.dp),
                                color = animatedBg,
                                border = if (v >= 64) BorderStroke(1.5.dp, Color.White.copy(alpha = 0.28f)) else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (v > 0) {
                                        Text(
                                            text = v.toString(),
                                            color = if (v <= 4) Color(0xFF0F172A) else Color.White,
                                            fontSize = when { v >= 1024 -> 18.sp; v >= 128 -> 22.sp; else -> 26.sp },
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(
            text = if (gameOver) "No more moves! Tap Undo or Restart." else "Swipe anywhere on the board to merge tiles.",
            color = if (gameOver) LSColors.Amber else LSColors.TextSecondary,
            fontWeight = if (gameOver) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp
        )
    }
}

private fun new2048Board(): IntArray = spawn2048Tile(spawn2048Tile(IntArray(16)))
private fun spawn2048Tile(src: IntArray): IntArray {
    val empties = src.indices.filter { src[it] == 0 }
    if (empties.isEmpty()) return src
    return src.copyOf().also { it[empties[Random.nextInt(empties.size)]] = if (Random.nextFloat() < 0.9f) 2 else 4 }
}
private fun slideLine2048(line: IntArray): Pair<IntArray, Int> {
    val nonZero = line.filter { it != 0 }
    val out = IntArray(4); var gained = 0; var w = 0; var i = 0
    while (i < nonZero.size) {
        if (i + 1 < nonZero.size && nonZero[i] == nonZero[i + 1]) {
            val m = nonZero[i] * 2; out[w++] = m; gained += m; i += 2
        } else { out[w++] = nonZero[i]; i++ }
    }
    return out to gained
}
private fun slide2048(board: IntArray, dir: Int): Triple<IntArray, Int, Boolean> {
    val next = IntArray(16); var totalGain = 0
    for (i in 0 until 4) {
        val line = IntArray(4) { j -> when (dir) { 0 -> board[i * 4 + j]; 1 -> board[i * 4 + (3 - j)]; 2 -> board[j * 4 + i]; else -> board[(3 - j) * 4 + i] } }
        val (slid, gain) = slideLine2048(line); totalGain += gain
        for (j in 0 until 4) when (dir) { 0 -> next[i * 4 + j] = slid[j]; 1 -> next[i * 4 + (3 - j)] = slid[j]; 2 -> next[j * 4 + i] = slid[j]; else -> next[(3 - j) * 4 + i] = slid[j] }
    }
    return Triple(next, totalGain, !next.contentEquals(board))
}
private fun canMove2048(board: IntArray): Boolean {
    if (board.any { it == 0 }) return true
    for (r in 0 until 4) for (c in 0 until 4) {
        val v = board[r * 4 + c]
        if (c < 3 && board[r * 4 + c + 1] == v) return true
        if (r < 3 && board[(r + 1) * 4 + c] == v) return true
    }
    return false
}
private fun tile2048Color(v: Int): Color = when (v) {
    0 -> LSColors.SurfaceInput; 2 -> Color(0xFFE2E8F0); 4 -> Color(0xFFBAE6FD); 8 -> Color(0xFF38BDF8)
    16 -> Color(0xFF2563EB); 32 -> Color(0xFF6366F1); 64 -> Color(0xFF8B5CF6); 128 -> Color(0xFFEC4899)
    256 -> Color(0xFFF43F5E); 512 -> Color(0xFFF59E0B); 1024 -> Color(0xFF10B981); else -> Color(0xFF059669)
}

// =========================================================================
// GAME 2: SNAKE (TACTICAL GRID, PULSING FOOD, EYES & DYNAMIC SPEED)
// =========================================================================
@Composable
private fun GameSnakeView() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val gridSize = 16

    var snake by remember { mutableStateOf(listOf(8 to 8, 7 to 8, 6 to 8)) }
    var dir by remember { mutableStateOf(1 to 0) }
    var nextDir by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(12 to 8) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("arcade_snake_best", 0)) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var pulsePhase by remember { mutableStateOf(0f) }

    fun spawnFood(body: List<Pair<Int, Int>>): Pair<Int, Int> {
        val occ = body.toSet()
        val free = buildList { for (x in 0 until gridSize) for (y in 0 until gridSize) if (!occ.contains(x to y)) add(x to y) }
        return if (free.isEmpty()) 0 to 0 else free[Random.nextInt(free.size)]
    }

    fun steer(nx: Int, ny: Int) {
        if (dir.first + nx != 0 || dir.second + ny != 0) nextDir = nx to ny
    }

    LaunchedEffect(paused, gameOver) {
        while (!paused && !gameOver) {
            val stepMs = (155L - (score / 10) * 3L).coerceAtLeast(88L)
            delay(stepMs)
            pulsePhase += 0.7f
            dir = nextDir
            val head = snake.first()
            val next = (head.first + dir.first) to (head.second + dir.second)
            if (next.first !in 0 until gridSize || next.second !in 0 until gridSize || snake.contains(next)) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                gameOver = true
                break
            }
            val ate = next == food
            val updated = listOf(next) + (if (ate) snake else snake.dropLast(1))
            snake = updated
            if (ate) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                score += 10
                if (score > best) { best = score; prefs.edit().putInt("arcade_snake_best", best).apply() }
                food = spawnFood(updated)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScoreHudRow(score = score, best = best, paused = paused, onTogglePause = { if (!gameOver) paused = !paused }) {
            snake = listOf(8 to 8, 7 to 8, 6 to 8); dir = 1 to 0; nextDir = 1 to 0; food = spawnFood(snake); score = 0; paused = false; gameOver = false
        }
        var dx by remember { mutableStateOf(0f) }
        var dy by remember { mutableStateOf(0f) }
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { _, amt -> dx += amt.x; dy += amt.y },
                    onDragEnd = {
                        if (abs(dx) > 24f || abs(dy) > 24f) {
                            if (abs(dx) > abs(dy)) { if (dx > 0) steer(1, 0) else steer(-1, 0) }
                            else { if (dy > 0) steer(0, 1) else steer(0, -1) }
                        }
                    }
                )
            },
            shape = RoundedCornerShape(20.dp),
            color = LSColors.SurfaceInput,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                val cell = size.width / gridSize
                // Subtle tactical grid
                val gridColor = Color(0xFF162034)
                for (i in 1 until gridSize) {
                    drawLine(gridColor, Offset(i * cell, 0f), Offset(i * cell, size.height), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, i * cell), Offset(size.width, i * cell), strokeWidth = 1f)
                }

                // Glowing pulsing food orb
                val fx = food.first * cell + cell * 0.5f
                val fy = food.second * cell + cell * 0.5f
                val pulse = 0.38f + 0.08f * sin(pulsePhase)
                drawCircle(LSColors.Pink.copy(alpha = 0.25f), radius = cell * (pulse + 0.18f), center = Offset(fx, fy))
                drawCircle(LSColors.Pink, radius = cell * pulse, center = Offset(fx, fy))

                // Snake body with smooth emerald gradient fade
                snake.forEachIndexed { idx, (x, y) ->
                    val ratio = 1f - (idx.toFloat() / (snake.size + 4f)).coerceIn(0f, 0.55f)
                    val segColor = if (idx == 0) LSColors.Cyan else LSColors.Emerald.copy(alpha = ratio)
                    drawRoundRect(
                        color = segColor,
                        topLeft = Offset(x * cell + 2f, y * cell + 2f),
                        size = Size(cell - 4f, cell - 4f),
                        cornerRadius = CornerRadius(cell * 0.35f, cell * 0.35f)
                    )
                    if (idx == 0) {
                        val cx = x * cell + cell * 0.5f
                        val cy = y * cell + cell * 0.5f
                        val ex1 = cx + dir.first * cell * 0.16f - dir.second * cell * 0.18f
                        val ey1 = cy + dir.second * cell * 0.16f + dir.first * cell * 0.18f
                        val ex2 = cx + dir.first * cell * 0.16f + dir.second * cell * 0.18f
                        val ey2 = cy + dir.second * cell * 0.16f - dir.first * cell * 0.18f
                        drawCircle(Color(0xFF070B14), radius = cell * 0.09f, center = Offset(ex1, ey1))
                        drawCircle(Color(0xFF070B14), radius = cell * 0.09f, center = Offset(ex2, ey2))
                    }
                }
            }
        }
        if (gameOver) Text("Game Over! Final Score: $score", color = LSColors.Red, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalIconButton(onClick = { steer(0, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Up") }
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                FilledTonalIconButton(onClick = { steer(-1, 0) }) { Icon(Icons.Rounded.KeyboardArrowLeft, "Left") }
                FilledTonalIconButton(onClick = { steer(0, 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Down") }
                FilledTonalIconButton(onClick = { steer(1, 0) }) { Icon(Icons.Rounded.KeyboardArrowRight, "Right") }
            }
        }
    }
}

// =========================================================================
// GAME 3: NEON BRICKS (3 LIVES, 2-HIT ARMORED ROW, COMBO & BALL TRAIL)
// =========================================================================
@Composable
private fun GameNeonBricksView() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val cols = 6; val rows = 5
    val rowColors = remember { listOf(LSColors.Pink, LSColors.Red, LSColors.Amber, LSColors.Emerald, LSColors.Cyan) }

    fun freshWaveBricks() = IntArray(rows * cols) { idx -> if (idx < cols) 2 else 1 }

    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("zen_brick_best", 0)) }
    var wave by remember { mutableStateOf(1) }
    var lives by remember { mutableStateOf(3) }
    var combo by remember { mutableStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    var paddleX by remember { mutableStateOf(0.5f) }
    var ballX by remember { mutableStateOf(0.5f) }
    var ballY by remember { mutableStateOf(0.74f) }
    var vx by remember { mutableStateOf(0.010f) }
    var vy by remember { mutableStateOf(-0.013f) }
    var trail by remember { mutableStateOf(emptyList<Pair<Float, Float>>()) }
    var bricks by remember { mutableStateOf(freshWaveBricks()) }

    fun resetBall(w: Int = wave) {
        ballX = paddleX; ballY = 0.80f; combo = 0; trail = emptyList()
        val boost = 1f + (w - 1) * 0.08f
        vx = (if (Random.nextBoolean()) 1f else -1f) * 0.010f * boost
        vy = -0.013f * boost
    }

    fun restart() {
        score = 0; wave = 1; lives = 3; combo = 0; paused = false; gameOver = false
        paddleX = 0.5f; bricks = freshWaveBricks(); resetBall(1)
    }

    LaunchedEffect(paused, gameOver) {
        while (!paused && !gameOver) {
            delay(16L)
            var nx = ballX + vx; var ny = ballY + vy; var nvx = vx; var nvy = vy
            if (nx < 0.025f) { nx = 0.025f; nvx = abs(nvx) }
            if (nx > 0.975f) { nx = 0.975f; nvx = -abs(nvx) }
            if (ny < 0.03f) { ny = 0.03f; nvy = abs(nvy) }

            val padHalf = 0.145f
            if (nvy > 0f && ny in 0.885f..0.935f && nx in (paddleX - padHalf)..(paddleX + padHalf)) {
                nvx = ((nx - paddleX) / padHalf).coerceIn(-1f, 1f) * 0.018f
                nvy = -abs(nvy)
                ny = 0.88f
                combo = 0
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }

            val updated = bricks.copyOf(); var rem = 0; var hit = false
            for (r in 0 until rows) for (c in 0 until cols) {
                val idx = r * cols + c
                if (updated[idx] <= 0) continue
                rem++
                val bx1 = 0.03f + c * 0.158f; val by1 = 0.06f + r * 0.062f
                if (!hit && nx in bx1..(bx1 + 0.142f) && ny in by1..(by1 + 0.048f)) {
                    updated[idx] = updated[idx] - 1
                    if (updated[idx] == 0) rem--
                    hit = true
                    nvy = -nvy
                    combo++
                    score += (10 * wave) + (combo * 2)
                    if (score > best) { best = score; prefs.edit().putInt("zen_brick_best", best).apply() }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }

            if (rem == 0) {
                wave++
                bricks = freshWaveBricks()
                resetBall(wave)
            } else if (ny > 0.99f) {
                lives--
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (lives <= 0) gameOver = true else resetBall(wave)
            } else {
                bricks = updated
                trail = (trail + (ballX to ballY)).takeLast(6)
                ballX = nx; ballY = ny; vx = nvx; vy = nvy
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScoreHudRow("WAVE $wave", score, best, paused, { if (!gameOver) paused = !paused }, onRestart = ::restart)

        // Lives + Live Combo strip
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { i ->
                    Icon(
                        imageVector = if (i < lives) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = if (i < lives) LSColors.Pink else LSColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (combo >= 2) {
                Text("Combo x$combo!", color = LSColors.Amber, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            } else {
                Text("Top row takes 2 hits", color = LSColors.TextMuted, fontSize = 11.5.sp)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
                detectHorizontalDragGestures { change, amt ->
                    change.consume()
                    paddleX = (paddleX + amt / size.width.toFloat()).coerceIn(0.145f, 0.855f)
                }
            },
            shape = RoundedCornerShape(20.dp),
            color = LSColors.SurfaceInput,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    for (r in 0 until rows) for (c in 0 until cols) {
                        val hp = bricks[r * cols + c]
                        if (hp <= 0) continue
                        val baseColor = rowColors[r % rowColors.size]
                        val left = (0.03f + c * 0.158f) * w
                        val top = (0.06f + r * 0.062f) * h
                        val bw = 0.142f * w
                        val bh = 0.048f * h
                        drawRoundRect(
                            color = if (hp == 2) baseColor else baseColor.copy(alpha = 0.82f),
                            topLeft = Offset(left, top),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        if (hp == 2) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.35f),
                                topLeft = Offset(left + 4f, top + 3f),
                                size = Size(bw - 8f, bh * 0.28f),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }

                    // Glowing paddle with highlight bar
                    val pLeft = (paddleX - 0.145f) * w
                    val pTop = 0.90f * h
                    val pW = 0.29f * w
                    val pH = 0.030f * h
                    drawRoundRect(LSColors.Cyan.copy(alpha = 0.25f), Offset(pLeft - 4f, pTop - 3f), Size(pW + 8f, pH + 6f), CornerRadius(16f, 16f))
                    drawRoundRect(LSColors.Cyan, Offset(pLeft, pTop), Size(pW, pH), CornerRadius(14f, 14f))

                    // Ball motion trail
                    trail.forEachIndexed { idx, (tx, ty) ->
                        val alpha = ((idx + 1f) / (trail.size + 1f)) * 0.45f
                        val radius = w * 0.014f * ((idx + 1f) / trail.size.coerceAtLeast(1))
                        drawCircle(LSColors.Cyan.copy(alpha = alpha), radius, Offset(tx * w, ty * h))
                    }
                    drawCircle(Color.White, w * 0.021f, Offset(ballX * w, ballY * h))
                }

                if (gameOver) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center).clickable { restart() },
                        shape = RoundedCornerShape(16.dp),
                        color = LSColors.SurfaceElevated.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, LSColors.Red.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Wave $wave • Score: $score\nTap here to play again",
                            color = LSColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// GAME 4: MEMORY PULSE (9 DISTINCT NEON PADS + HAPTICS + SPEED SCALING)
// =========================================================================
@Composable
private fun GameMemoryPulseView() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val padPalette = remember {
        listOf(
            Color(0xFF38BDF8), Color(0xFF10B981), Color(0xFFF59E0B),
            Color(0xFFEC4899), Color(0xFF8B5CF6), Color(0xFF06B6D4),
            Color(0xFFF43F5E), Color(0xFF22C55E), Color(0xFF3B82F6)
        )
    }

    var level by remember { mutableStateOf(1) }
    var best by remember { mutableStateOf(prefs.getInt("zen_mem_best", 0)) }
    var sequence by remember { mutableStateOf(List(3) { Random.nextInt(9) }) }
    var playerStep by remember { mutableStateOf(0) }
    var litTile by remember { mutableStateOf(-1) }
    var errorFlash by remember { mutableStateOf(false) }
    var accepting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Watch the glowing sequence...") }
    var roundTrigger by remember { mutableStateOf(0) }
    var tapFeedback by remember { mutableStateOf(0) }

    fun restart() { level = 1; sequence = List(3) { Random.nextInt(9) }; playerStep = 0; errorFlash = false; roundTrigger++ }

    LaunchedEffect(roundTrigger) {
        accepting = false; playerStep = 0; errorFlash = false
        statusText = "Watch closely • Level $level (${sequence.size} pulses)"
        delay(520L)
        val onMs = (350L - level * 14L).coerceAtLeast(180L)
        val gapMs = (170L - level * 6L).coerceAtLeast(95L)
        for (tile in sequence) {
            litTile = tile
            delay(onMs)
            litTile = -1
            delay(gapMs)
        }
        accepting = true
        statusText = "Your turn! Repeat all ${sequence.size} pulses."
    }
    LaunchedEffect(tapFeedback) { if (tapFeedback > 0) { delay(200L); litTile = -1; errorFlash = false } }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreHudRow("LEVEL", level, best, onRestart = ::restart)
        Text(statusText, color = if (errorFlash) LSColors.Red else LSColors.Cyan, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

        Column(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(LSColors.SurfaceCard).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (r in 0 until 3) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in 0 until 3) {
                        val idx = r * 3 + c
                        val isLit = litTile == idx
                        val targetColor = when {
                            isLit && errorFlash -> LSColors.Red
                            isLit -> padPalette[idx]
                            else -> padPalette[idx].copy(alpha = 0.14f)
                        }
                        val bg by animateColorAsState(targetValue = targetColor, animationSpec = tween(110), label = "pad")
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).clickable(enabled = accepting) {
                                if (idx == sequence[playerStep]) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    errorFlash = false; litTile = idx; tapFeedback++; playerStep++
                                    if (playerStep == sequence.size) {
                                        accepting = false
                                        if (level > best) { best = level; prefs.edit().putInt("zen_mem_best", best).apply() }
                                        level++; sequence = sequence + Random.nextInt(9); roundTrigger++
                                    }
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    accepting = false; errorFlash = true; litTile = idx; tapFeedback++
                                    statusText = "Missed! Restarting at Level 1..."
                                    restart()
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = bg,
                            border = BorderStroke(if (isLit) 2.5.dp else 1.dp, if (isLit) Color.White else padPalette[idx].copy(alpha = 0.35f))
                        ) {}
                    }
                }
            }
        }
    }
}

// =========================================================================
// GAME 5: FLAPPY PULSE (STARFIELD, GLOWING PIPES, TRAIL & MEDAL MILESTONES)
// =========================================================================
@Composable
private fun GameFlappyPulseView() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val stars = remember { List(28) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * 2.2f + 1f) } }

    var birdY by remember { mutableStateOf(0.48f) }
    var vel by remember { mutableStateOf(0f) }
    var pipeX by remember { mutableStateOf(1.12f) }
    var gapY by remember { mutableStateOf(0.45f) }
    var scoredPipe by remember { mutableStateOf(false) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("arcade_flappy_best", 0)) }
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var starOffset by remember { mutableStateOf(0f) }
    var orbTrail by remember { mutableStateOf(emptyList<Float>()) }

    fun restart(autoStart: Boolean = true) {
        birdY = 0.48f; vel = if (autoStart) -0.0175f else 0f; pipeX = 1.15f
        gapY = Random.nextFloat() * 0.42f + 0.29f; scoredPipe = false
        score = 0; gameOver = false; running = autoStart; orbTrail = emptyList()
    }

    LaunchedEffect(running, gameOver) {
        while (running && !gameOver) {
            delay(16L)
            vel += 0.00098f
            birdY += vel
            val speed = (0.0092f + score * 0.00012f).coerceAtMost(0.0135f)
            pipeX -= speed
            starOffset = (starOffset + 0.002f) % 1f
            orbTrail = (orbTrail + birdY).takeLast(7)

            if (pipeX < -0.16f) { pipeX = 1.12f; gapY = Random.nextFloat() * 0.42f + 0.29f; scoredPipe = false }
            if (!scoredPipe && pipeX < 0.22f) {
                scoredPipe = true; score++
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (score > best) { best = score; prefs.edit().putInt("arcade_flappy_best", best).apply() }
            }
            val hitBounds = birdY < 0.03f || birdY > 0.97f
            val hitPipe = pipeX in 0.145f..0.335f && (birdY < gapY - 0.142f || birdY > gapY + 0.142f)
            if (hitBounds || hitPipe) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                gameOver = true; running = false
            }
        }
    }

    val medal = when {
        score >= 50 -> "Gold Focus"
        score >= 25 -> "Silver Focus"
        score >= 10 -> "Bronze Focus"
        else -> null
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScoreHudRow(score = score, best = best, onRestart = { restart(false) })
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
                detectTapGestures {
                    if (gameOver) restart(true) else {
                        if (!running) running = true
                        vel = -0.018f
                    }
                }
            },
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF060A14),
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    // Deep sky gradient + drifting starfield
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF070E1E), Color(0xFF050811))))
                    stars.forEach { (sx, sy, r) ->
                        val px = ((sx - starOffset + 1f) % 1f) * w
                        drawCircle(Color.White.copy(alpha = 0.28f), r, Offset(px, sy * h))
                    }

                    val pipeW = 0.14f * w
                    val gapHalf = 0.148f * h
                    val topH = (gapY * h - gapHalf).coerceAtLeast(0f)
                    val botY = (gapY * h + gapHalf).coerceAtMost(h)
                    val pX = pipeX * w

                    // Pipes + glowing flared caps
                    drawRoundRect(LSColors.Cyan.copy(alpha = 0.85f), Offset(pX, 0f), Size(pipeW, topH), CornerRadius(12f, 12f))
                    if (topH > 18f) {
                        drawRoundRect(LSColors.Cyan, Offset(pX - 6f, topH - 20f), Size(pipeW + 12f, 20f), CornerRadius(10f, 10f))
                    }
                    val botH = (h - botY).coerceAtLeast(0f)
                    drawRoundRect(LSColors.Cyan.copy(alpha = 0.85f), Offset(pX, botY), Size(pipeW, botH), CornerRadius(12f, 12f))
                    if (botH > 18f) {
                        drawRoundRect(LSColors.Cyan, Offset(pX - 6f, botY), Size(pipeW + 12f, 20f), CornerRadius(10f, 10f))
                    }

                    // Orb trail
                    orbTrail.forEachIndexed { idx, ty ->
                        val ratio = (idx + 1f) / (orbTrail.size + 1f)
                        val tx = (0.25f - (orbTrail.size - idx) * 0.022f) * w
                        drawCircle(LSColors.Emerald.copy(alpha = ratio * 0.45f), w * 0.022f * ratio, Offset(tx, ty * h))
                    }

                    // Glowing focus orb with eye
                    val bx = 0.25f * w; val by = birdY * h
                    drawCircle(LSColors.Emerald.copy(alpha = 0.25f), w * 0.052f, Offset(bx, by))
                    drawCircle(LSColors.Emerald, w * 0.034f, Offset(bx, by))
                    drawCircle(Color.White, w * 0.010f, Offset(bx + w * 0.013f, by - w * 0.008f))
                }

                if (!running) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        shape = RoundedCornerShape(16.dp),
                        color = LSColors.SurfaceElevated.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, LSColors.BorderSubtle)
                    ) {
                        val badgeLine = if (medal != null) "\nMedal: $medal" else ""
                        Text(
                            text = if (gameOver) "Score: $score$badgeLine\nTap anywhere to fly again" else "Tap anywhere to fly",
                            color = LSColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                        )
                    }
                }
            }
        }
    }
}