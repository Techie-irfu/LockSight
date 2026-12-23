package com.locksight.guard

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

private enum class ArcadeGame(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
) {
    G2048("2048", "Slide & merge tiles", Icons.Rounded.GridView, LSColors.Amber),
    SNAKE("Snake", "Classic grid runner", Icons.Rounded.Timeline, LSColors.Emerald),
    BRICKS("Neon Bricks", "Paddle & wave breaker", Icons.Rounded.ViewModule, LSColors.Cyan),
    MEMORY("Memory Pulse", "Repeat the sequence", Icons.Rounded.Psychology, LSColors.Violet),
    FLAPPY("Flappy Pulse", "Tap to glide gaps", Icons.Rounded.Flight, LSColors.Pink)
}

@Composable
fun ZenArcadeScreen(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onBack: () -> Unit
) {
    val activeGame = ArcadeGame.entries.firstOrNull { it.title == state.activeArcadeGame }

    if (activeGame == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(borderColor = LSColors.Cyan.copy(alpha = 0.35f)) {
                Text("Reset Your Focus", color = LSColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Pick a clean, ad-free offline game to ride out an urge and redirect your mind.", color = LSColors.TextSecondary, fontSize = 13.sp)
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(ArcadeGame.entries) { game ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(142.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { vm.setActiveArcadeGame(game.title) },
                        shape = RoundedCornerShape(20.dp),
                        color = LSColors.SurfaceCard,
                        border = BorderStroke(1.dp, game.accent.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Box(
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(game.accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) { Icon(game.icon, null, tint = game.accent, modifier = Modifier.size(24.dp)) }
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
    onRestart: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HudStatPill(scoreLabel, score.toString(), LSColors.Cyan, Modifier.weight(1f))
        HudStatPill("BEST", best.toString(), LSColors.Amber, Modifier.weight(1f))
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

@Composable
private fun Game2048View() {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    var board by remember { mutableStateOf(new2048Board()) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("arcade_2048_best", 0)) }
    var gameOver by remember { mutableStateOf(false) }

    fun applyMove(dir: Int) {
        if (gameOver) return
        val (nextBoard, gained, moved) = slide2048(board, dir)
        if (!moved) return
        val withSpawn = spawn2048Tile(nextBoard)
        board = withSpawn
        score += gained
        if (score > best) { best = score; prefs.edit().putInt("arcade_2048_best", best).apply() }
        if (!canMove2048(withSpawn)) gameOver = true
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreHudRow(score = score, best = best, onRestart = { board = new2048Board(); score = 0; gameOver = false })
        var dragX by remember { mutableStateOf(0f) }
        var dragY by remember { mutableStateOf(0f) }
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragX = 0f; dragY = 0f },
                    onDrag = { _, amt -> dragX += amt.x; dragY += amt.y },
                    onDragEnd = {
                        if (abs(dragX) > 36f || abs(dragY) > 36f) {
                            applyMove(if (abs(dragX) > abs(dragY)) { if (dragX > 0) 1 else 0 } else { if (dragY > 0) 3 else 2 })
                        }
                    }
                )
            },
            shape = RoundedCornerShape(18.dp),
            color = LSColors.SurfaceCard,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until 4) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0 until 4) {
                            val v = board[r * 4 + c]
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(tile2048Color(v)),
                                contentAlignment = Alignment.Center
                            ) {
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
        Text(
            text = if (gameOver) "No more moves! Tap Restart to play again." else "Swipe anywhere on the board to merge matching tiles.",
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

@Composable
private fun GameSnakeView() {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val gridSize = 16
    var snake by remember { mutableStateOf(listOf(8 to 8, 7 to 8, 6 to 8)) }
    var dir by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(12 to 8) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("arcade_snake_best", 0)) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    fun spawnFood(body: List<Pair<Int, Int>>): Pair<Int, Int> {
        val occ = body.toSet()
        val free = buildList { for (x in 0 until gridSize) for (y in 0 until gridSize) if (!occ.contains(x to y)) add(x to y) }
        return if (free.isEmpty()) 0 to 0 else free[Random.nextInt(free.size)]
    }
    fun steer(nx: Int, ny: Int) { if (dir.first + nx != 0 || dir.second + ny != 0) dir = nx to ny }

    LaunchedEffect(paused, gameOver) {
        while (!paused && !gameOver) {
            delay(145L)
            val head = snake.first()
            val next = (head.first + dir.first) to (head.second + dir.second)
            if (next.first !in 0 until gridSize || next.second !in 0 until gridSize || snake.contains(next)) { gameOver = true; break }
            val ate = next == food
            val updated = listOf(next) + (if (ate) snake else snake.dropLast(1))
            snake = updated
            if (ate) {
                score += 10
                if (score > best) { best = score; prefs.edit().putInt("arcade_snake_best", best).apply() }
                food = spawnFood(updated)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScoreHudRow(score = score, best = best, paused = paused, onTogglePause = { if (!gameOver) paused = !paused }) {
            snake = listOf(8 to 8, 7 to 8, 6 to 8); dir = 1 to 0; food = spawnFood(snake); score = 0; paused = false; gameOver = false
        }
        var dx by remember { mutableStateOf(0f) }
        var dy by remember { mutableStateOf(0f) }
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { _, amt -> dx += amt.x; dy += amt.y },
                    onDragEnd = {
                        if (abs(dx) > 28f || abs(dy) > 28f) {
                            if (abs(dx) > abs(dy)) { if (dx > 0) steer(1, 0) else steer(-1, 0) }
                            else { if (dy > 0) steer(0, 1) else steer(0, -1) }
                        }
                    }
                )
            },
            shape = RoundedCornerShape(18.dp),
            color = LSColors.SurfaceInput,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                val cell = size.width / gridSize
                drawRoundRect(LSColors.Pink, Offset(food.first * cell + 3f, food.second * cell + 3f), Size(cell - 6f, cell - 6f), CornerRadius(cell * 0.4f, cell * 0.4f))
                snake.forEachIndexed { idx, (x, y) ->
                    drawRoundRect(if (idx == 0) LSColors.Cyan else LSColors.Emerald, Offset(x * cell + 2f, y * cell + 2f), Size(cell - 4f, cell - 4f), CornerRadius(cell * 0.3f, cell * 0.3f))
                }
            }
        }
        if (gameOver) Text("Game Over! Tap Restart to go again.", color = LSColors.Red, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalIconButton(onClick = { steer(0, -1) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Up") }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                FilledTonalIconButton(onClick = { steer(-1, 0) }) { Icon(Icons.Rounded.KeyboardArrowLeft, "Left") }
                FilledTonalIconButton(onClick = { steer(0, 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Down") }
                FilledTonalIconButton(onClick = { steer(1, 0) }) { Icon(Icons.Rounded.KeyboardArrowRight, "Right") }
            }
        }
    }
}

@Composable
private fun GameNeonBricksView() {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val cols = 6; val rows = 4
    val rowColors = remember { listOf(LSColors.Red, LSColors.Amber, LSColors.Emerald, LSColors.Cyan) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("zen_brick_best", 0)) }
    var wave by remember { mutableStateOf(1) }
    var paused by remember { mutableStateOf(false) }
    var paddleX by remember { mutableStateOf(0.5f) }
    var ballX by remember { mutableStateOf(0.5f) }
    var ballY by remember { mutableStateOf(0.72f) }
    var vx by remember { mutableStateOf(0.011f) }
    var vy by remember { mutableStateOf(-0.013f) }
    var bricks by remember { mutableStateOf(BooleanArray(rows * cols) { true }) }

    fun resetBall(w: Int = wave) {
        ballX = 0.5f; ballY = 0.72f
        val boost = 1f + (w - 1) * 0.10f
        vx = (if (Random.nextBoolean()) 1f else -1f) * 0.010f * boost
        vy = -0.013f * boost
    }

    LaunchedEffect(paused) {
        while (!paused) {
            delay(16L)
            var nx = ballX + vx; var ny = ballY + vy; var nvx = vx; var nvy = vy
            if (nx < 0.025f) { nx = 0.025f; nvx = abs(nvx) }
            if (nx > 0.975f) { nx = 0.975f; nvx = -abs(nvx) }
            if (ny < 0.03f) { ny = 0.03f; nvy = abs(nvy) }
            val padHalf = 0.14f
            if (nvy > 0f && ny in 0.89f..0.94f && nx in (paddleX - padHalf)..(paddleX + padHalf)) {
                nvx = ((nx - paddleX) / padHalf).coerceIn(-1f, 1f) * 0.017f; nvy = -abs(nvy); ny = 0.885f
            }
            val updated = bricks.copyOf(); var rem = 0; var hit = false
            for (r in 0 until rows) for (c in 0 until cols) {
                val idx = r * cols + c
                if (!updated[idx]) continue
                rem++
                val bx1 = 0.03f + c * 0.158f; val by1 = 0.07f + r * 0.068f
                if (!hit && nx in bx1..(bx1 + 0.142f) && ny in by1..(by1 + 0.052f)) {
                    updated[idx] = false; rem--; hit = true; nvy = -nvy; score += 10 * wave
                    if (score > best) { best = score; prefs.edit().putInt("zen_brick_best", best).apply() }
                }
            }
            if (rem == 0) { wave++; bricks = BooleanArray(rows * cols) { true }; resetBall(wave) }
            else if (ny > 0.99f) { score = (score - 15).coerceAtLeast(0); resetBall(wave) }
            else { bricks = updated; ballX = nx; ballY = ny; vx = nvx; vy = nvy }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScoreHudRow("WAVE $wave", score, best, paused, { paused = !paused }) {
            score = 0; wave = 1; paused = false; paddleX = 0.5f; bricks = BooleanArray(rows * cols) { true }; resetBall(1)
        }
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
                detectHorizontalDragGestures { change, amt ->
                    change.consume()
                    paddleX = (paddleX + amt / size.width.toFloat()).coerceIn(0.14f, 0.86f)
                }
            },
            shape = RoundedCornerShape(18.dp),
            color = LSColors.SurfaceInput,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                for (r in 0 until rows) for (c in 0 until cols) {
                    if (!bricks[r * cols + c]) continue
                    drawRoundRect(rowColors[r % rowColors.size], Offset((0.03f + c * 0.158f) * w, (0.07f + r * 0.068f) * h), Size(0.142f * w, 0.052f * h), CornerRadius(10f, 10f))
                }
                drawRoundRect(LSColors.Cyan, Offset((paddleX - 0.14f) * w, 0.90f * h), Size(0.28f * w, 0.03f * h), CornerRadius(14f, 14f))
                drawCircle(Color.White, w * 0.022f, Offset(ballX * w, ballY * h))
            }
        }
        Text("Drag left or right anywhere on the board to steer.", color = LSColors.TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun GameMemoryPulseView() {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    var level by remember { mutableStateOf(1) }
    var best by remember { mutableStateOf(prefs.getInt("zen_mem_best", 0)) }
    var sequence by remember { mutableStateOf(List(3) { Random.nextInt(9) }) }
    var playerStep by remember { mutableStateOf(0) }
    var litTile by remember { mutableStateOf(-1) }
    var litColor by remember { mutableStateOf(LSColors.Cyan) }
    var accepting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Watch the glowing sequence...") }
    var roundTrigger by remember { mutableStateOf(0) }
    var tapFeedback by remember { mutableStateOf(0) }

    fun restart() { level = 1; sequence = List(3) { Random.nextInt(9) }; playerStep = 0; roundTrigger++ }

    LaunchedEffect(roundTrigger) {
        accepting = false; playerStep = 0
        statusText = "Watch closely... (Level $level • ${sequence.size} pulses)"
        delay(500L)
        for (tile in sequence) { litColor = LSColors.Cyan; litTile = tile; delay(360L); litTile = -1; delay(180L) }
        accepting = true
        statusText = "Your turn! Repeat all ${sequence.size} pulses."
    }
    LaunchedEffect(tapFeedback) { if (tapFeedback > 0) { delay(220L); litTile = -1 } }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreHudRow("LEVEL", level, best, onRestart = ::restart)
        Text(statusText, color = LSColors.Cyan, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Column(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(LSColors.SurfaceCard).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (r in 0 until 3) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in 0 until 3) {
                        val idx = r * 3 + c
                        Box(
                            modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                                .background(if (litTile == idx) litColor else Color(0xFF1E293B))
                                .clickable(enabled = accepting) {
                                    if (idx == sequence[playerStep]) {
                                        litColor = LSColors.Emerald; litTile = idx; tapFeedback++; playerStep++
                                        if (playerStep == sequence.size) {
                                            accepting = false
                                            if (level > best) { best = level; prefs.edit().putInt("zen_mem_best", best).apply() }
                                            level++; sequence = sequence + Random.nextInt(9); roundTrigger++
                                        }
                                    } else {
                                        accepting = false; litColor = LSColors.Red; litTile = idx
                                        statusText = "Missed! Restarting at Level 1..."; restart()
                                    }
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameFlappyPulseView() {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    var birdY by remember { mutableStateOf(0.48f) }
    var vel by remember { mutableStateOf(0f) }
    var pipeX by remember { mutableStateOf(1.1f) }
    var gapY by remember { mutableStateOf(0.45f) }
    var scoredPipe by remember { mutableStateOf(false) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getInt("arcade_flappy_best", 0)) }
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    fun restart(autoStart: Boolean = true) {
        birdY = 0.48f; vel = if (autoStart) -0.018f else 0f; pipeX = 1.15f
        gapY = Random.nextFloat() * 0.44f + 0.28f; scoredPipe = false; score = 0; gameOver = false; running = autoStart
    }

    LaunchedEffect(running, gameOver) {
        while (running && !gameOver) {
            delay(16L)
            vel += 0.00105f; birdY += vel; pipeX -= 0.0095f
            if (pipeX < -0.16f) { pipeX = 1.12f; gapY = Random.nextFloat() * 0.44f + 0.28f; scoredPipe = false }
            if (!scoredPipe && pipeX < 0.22f) {
                scoredPipe = true; score++
                if (score > best) { best = score; prefs.edit().putInt("arcade_flappy_best", best).apply() }
            }
            val hitBounds = birdY < 0.03f || birdY > 0.97f
            val hitPipe = pipeX in 0.14f..0.34f && (birdY < gapY - 0.135f || birdY > gapY + 0.135f)
            if (hitBounds || hitPipe) { gameOver = true; running = false }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScoreHudRow(score = score, best = best, onRestart = { restart(false) })
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
                detectTapGestures {
                    if (gameOver) restart(true) else { if (!running) running = true; vel = -0.019f }
                }
            },
            shape = RoundedCornerShape(18.dp),
            color = LSColors.SurfaceInput,
            border = BorderStroke(1.dp, LSColors.BorderSubtle)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val topH = (gapY * h - 0.14f * h).coerceAtLeast(0f)
                    val botY = (gapY * h + 0.14f * h).coerceAtMost(h)
                    drawRoundRect(LSColors.Cyan, Offset(pipeX * w, 0f), Size(0.14f * w, topH), CornerRadius(14f, 14f))
                    drawRoundRect(LSColors.Cyan, Offset(pipeX * w, botY), Size(0.14f * w, (h - botY).coerceAtLeast(0f)), CornerRadius(14f, 14f))
                    drawCircle(LSColors.Emerald, w * 0.036f, Offset(0.25f * w, birdY * h))
                }
                if (!running) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        shape = RoundedCornerShape(14.dp),
                        color = LSColors.SurfaceElevated.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, LSColors.BorderSubtle)
                    ) {
                        Text(
                            text = if (gameOver) "Score: $score\nTap anywhere to try again" else "Tap anywhere to fly",
                            color = LSColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }
}