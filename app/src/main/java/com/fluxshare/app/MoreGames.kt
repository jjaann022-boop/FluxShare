package com.fluxshare.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val GAMES = 15

fun gameNames(s: S): List<String> {
    val names = mapOf(
        "ar" to "إكس أو,الذاكرة,2048,الثعبان,اصطد الخلد,حجر ورقة مقص,خمّن الرقم,تتبّع الألوان,لغز 15,الأضواء,كاسحة الألغام,سرعة البديهة,حساب سريع,أربعة على التوالي,اللون المختلف",
        "en" to "Tic-tac-toe,Memory,2048,Snake,Whack-a-mole,Rock paper,Guess number,Simon,15 puzzle,Lights out,Minesweeper,Reaction,Quick math,Connect 4,Odd colour",
    )
    // Game titles are translated for Arabic and Persian; other languages use the English names.
    return (names[if (s.rtl) "ar" else "en"] ?: "").split(",")
}

private val TILE_COLORS = listOf(
    0xFF7C5CFF, 0xFFFF7A59, 0xFF0EA5A0, 0xFF22C55E, 0xFFB45309,
    0xFF3B82F6, 0xFFEC4899, 0xFF6366F1, 0xFF0284C7, 0xFFCA8A04,
    0xFF475569, 0xFFDC2626, 0xFF9333EA, 0xFF2563EB, 0xFFDB2777,
)

/** Drawn icons, one per game. */
@Composable
fun GameIcon(game: Int) {
    val base = Color(TILE_COLORS[game % GAMES])
    Canvas(
        Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(base.copy(alpha = 0.75f), base))),
    ) {
        val u = size.width / 56f
        val w = Color.White
        val faded = Color.White.copy(alpha = 0.5f)
        val gold = Color(0xFFFFE066)
        fun box(x: Float, y: Float, width: Float, height: Float, c: Color = w) =
            drawRoundRect(c, Offset(x * u, y * u), Size(width * u, height * u), CornerRadius(4 * u))
        fun dot(x: Float, y: Float, r: Float, c: Color = w) = drawCircle(c, r * u, Offset(x * u, y * u))
        fun line(x: Float, y: Float, x2: Float, y2: Float, c: Color = w) =
            drawLine(c, Offset(x * u, y * u), Offset(x2 * u, y2 * u), 5 * u, androidx.compose.ui.graphics.StrokeCap.Round)
        fun grid(n: Int, color: (Int) -> Color) {
            val cell = 38f / n
            for (i in 0 until n * n) box(9 + (i % n) * cell, 9 + (i / n) * cell, cell - 2, cell - 2, color(i))
        }
        when (game) {
            0 -> {
                mark(true, 1f, w, Offset(10 * u, 10 * u), 15 * u, 5 * u)
                mark(false, 1f, w, Offset(30 * u, 30 * u), 17 * u, 5 * u)
            }
            1 -> { box(10f, 14f, 20f, 28f, faded); box(24f, 14f, 22f, 30f); dot(35f, 29f, 6f, base) }
            2 -> grid(2) { if (it == 3) gold else w }
            3 -> {
                line(11f, 40f, 25f, 40f); line(25f, 40f, 25f, 20f); line(25f, 20f, 40f, 20f)
                dot(42f, 20f, 5f); dot(42f, 40f, 4f, gold)
            }
            4 -> { dot(28f, 28f, 14f); dot(23f, 25f, 2.5f, base); dot(33f, 25f, 2.5f, base); dot(28f, 33f, 4f, gold); box(8f, 42f, 40f, 6f, faded) }
            5 -> { dot(19f, 20f, 9f); box(28f, 12f, 17f, 20f, faded); line(20f, 36f, 38f, 48f); line(38f, 36f, 20f, 48f) }
            6 -> { line(20f, 18f, 28f, 12f); line(28f, 12f, 37f, 18f); line(37f, 18f, 28f, 30f); line(28f, 30f, 28f, 34f); dot(28f, 44f, 3.5f) }
            7 -> grid(2) { listOf(w, gold, faded, w)[it] }
            8 -> grid(3) { if (it == 8) Color.Transparent else if (it % 2 == 0) w else faded }
            9 -> grid(3) { if (it == 4 || it % 2 == 1) gold else faded }
            10 -> {
                dot(28f, 30f, 11f)
                line(28f, 13f, 28f, 47f); line(11f, 30f, 45f, 30f); line(16f, 18f, 40f, 42f); line(40f, 18f, 16f, 42f)
                dot(24f, 26f, 3f, base)
            }
            11 -> { line(32f, 9f, 18f, 31f, gold); line(18f, 31f, 36f, 27f, gold); line(36f, 27f, 24f, 47f, gold) }
            12 -> { line(10f, 18f, 24f, 18f); line(17f, 11f, 17f, 25f); line(32f, 18f, 46f, 18f); line(12f, 33f, 22f, 43f); line(22f, 33f, 12f, 43f); line(32f, 35f, 46f, 35f); line(32f, 43f, 46f, 43f) }
            13 -> grid(4) { if (it in listOf(12, 9, 6, 3)) gold else faded }
            else -> grid(3) { if (it == 5) gold else w }
        }
    }
}

@Composable
fun PlayGame(game: Int, s: S) {
    val name = gameNames(s)[game]
    LaunchedEffect(game) { Records.markPlayed(game) }
    key(game) {
        when (game) {
            0 -> TicTacToe(s)
            1 -> Memory(s)
            2 -> Game2048(s)
            3 -> Snake(name, s)
            4 -> Mole(name, s)
            6 -> GuessNumber(name, s)
            7 -> Simon(name, s)
            8 -> Puzzle15(name, s)
            9 -> LightsOut(name, s)
            10 -> Mines(name, s)
            11 -> Reaction(name, s)
            12 -> QuickMath(name, s)
            13 -> ConnectFour(name, s)
            else -> OddColour(name, s)
        }
    }
}

@Composable
private fun Cell(color: Color, text: String = "", size: Int = 24, onClick: () -> Unit) {
    val shade by animateColorAsState(color, tween(220), label = "cell")
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(shade).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = size.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Snake(name: String, s: S) {
    val n = 15
    var body by remember { mutableStateOf(listOf(112, 111, 110)) }
    var dir by remember { mutableStateOf(1 to 0) }
    var moved by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(40) }
    var dead by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf(0) }
    LaunchedEffect(run) {
        while (!dead) {
            delay(180)
            val x = body[0] % n + dir.first
            val y = body[0] / n + dir.second
            val head = y * n + x
            moved = dir
            if (x !in 0 until n || y !in 0 until n || head in body.dropLast(1)) {
                dead = true
            } else if (head == food) {
                body = listOf(head) + body
                food = (0 until n * n).filter { it !in body }.randomOrNull() ?: 0
            } else {
                body = listOf(head) + body.dropLast(1)
            }
        }
    }
    val attempt = remember(run) { System.currentTimeMillis() }
    LaunchedEffect(body.size - 3) { if (body.size - 3 > 0) Records.score(3, (body.size - 3).toLong(), attempt) }
    val status = (if (dead) "${s.gameOver}  " else "") + "${s.score}: ${body.size - 3}"
    GameScreen(name, status, s, {
        body = listOf(112, 111, 110); dir = 1 to 0; moved = 1 to 0; food = 40; dead = false; run++
    }) {
        val empty = MaterialTheme.colorScheme.surfaceVariant
        val skin = MaterialTheme.colorScheme.primary
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(empty)
                .pointerInput(Unit) {
                    var x = 0f
                    var y = 0f
                    detectDragGestures(onDragStart = { x = 0f; y = 0f }) { change, drag ->
                        change.consume()
                        x += drag.x
                        y += drag.y
                        if (maxOf(abs(x), abs(y)) > 30f) {
                            val next = if (abs(x) > abs(y)) (if (x > 0) 1 else -1) to 0 else 0 to (if (y > 0) 1 else -1)
                            if (next.first != -moved.first || next.second != -moved.second) dir = next
                            x = 0f
                            y = 0f
                        }
                    }
                },
        ) {
            val c = size.width / n
            fun at(i: Int) = Offset((i % n + 0.5f) * c, (i / n + 0.5f) * c)
            drawCircle(Color(0xFFEF4444), c * 0.45f, at(food))
            body.forEachIndexed { i, p -> drawCircle(skin, c * (if (i == 0) 0.55f else 0.46f), at(p)) }
        }
        Text("← ↑ ↓ →")
    }
}

@Composable
private fun Mole(name: String, s: S) {
    var spot by remember { mutableStateOf(-1) }
    var score by remember { mutableStateOf(0) }
    var left by remember { mutableStateOf(30) }
    var run by remember { mutableStateOf(0) }
    val view = LocalView.current
    LaunchedEffect(run) {
        var ticks = 0
        while (left > 0) {
            spot = (0..8).filter { it != spot }.random()
            delay(750)
            ticks += 750
            while (ticks >= 1000 && left > 0) { ticks -= 1000; left-- }
        }
        spot = -1
    }
    val attempt = remember(run) { System.currentTimeMillis() }
    LaunchedEffect(score) { if (score > 0) Records.score(4, (score).toLong(), attempt) }
    GameScreen(name, "${s.score}: $score   ⏱ $left", s, { score = 0; left = 30; run++ }) {
        Grid(3) { i ->
            Cell(if (i == spot) Color(0xFFB45309) else MaterialTheme.colorScheme.surfaceVariant, if (i == spot) "🐹" else "", 44) {
                if (i == spot) { score++; spot = -1; buzz(view) }
            }
        }
    }
}

@Composable
private fun GuessNumber(name: String, s: S) {
    var target by remember { mutableStateOf((1..100).random()) }
    var text by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("1 - 100") }
    var tries by remember { mutableStateOf(0) }
    GameScreen(name, "${s.moves}: $tries", s, { target = (1..100).random(); text = ""; hint = "1 - 100"; tries = 0 }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(hint, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(text.ifEmpty { "_" }, fontSize = 36.sp)
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        FilledTonalButton({
                            when (k) {
                                "⌫" -> text = text.dropLast(1)
                                "✓" -> text.toIntOrNull()?.let { guess ->
                                    tries++
                                    if (guess == target && hint != s.youWin) Records.score(6, tries.toLong(), System.currentTimeMillis())
                                    hint = if (guess == target) s.youWin else if (guess < target) s.higher else s.lower
                                    text = ""
                                }
                                else -> if (text.length < 3) text += k
                            }
                        }, Modifier.weight(1f)) { Text(k, fontSize = 20.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Simon(name: String, s: S) {
    var sequence by remember { mutableStateOf(listOf<Int>()) }
    var step by remember { mutableStateOf(0) }
    var lit by remember { mutableStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf(0) }
    LaunchedEffect(sequence) {
        if (sequence.isNotEmpty()) {
            playing = true
            delay(600)
            for (i in sequence) {
                lit = i
                delay(380)
                lit = -1
                delay(180)
            }
            playing = false
        }
    }
    val colors = listOf(Color(0xFF22C55E), Color(0xFFEF4444), Color(0xFFF59E0B), Color(0xFF3B82F6))
    val round = (sequence.size - 1).coerceAtLeast(0)
    val attempt = remember(run) { System.currentTimeMillis() }
    LaunchedEffect(round) { if (round > 0) Records.score(7, (round).toLong(), attempt) }
    val status = (if (over) "${s.gameOver}  " else "") + "${s.score}: $round"
    GameScreen(name, status, s, { run++; over = false; step = 0; sequence = listOf((0..3).random()) }) {
        Grid(2) { i ->
            Cell(colors[i].copy(alpha = if (lit == i) 1f else 0.35f)) {
                if (!playing && !over && sequence.isNotEmpty()) {
                    if (sequence[step] != i) over = true
                    else if (step == sequence.lastIndex) { step = 0; sequence = sequence + (0..3).random() }
                    else step++
                }
            }
        }
        if (sequence.isEmpty()) Button({ sequence = listOf((0..3).random()) }) { Text(s.start) }
    }
}

private fun neighbours(i: Int, n: Int): List<Int> =
    listOfNotNull(
        (i - n).takeIf { it >= 0 }, (i + n).takeIf { it < n * n },
        (i - 1).takeIf { i % n > 0 }, (i + 1).takeIf { i % n < n - 1 },
    )

/** Built from random legal moves, so it can always be solved. 0 is the gap. */
private fun shuffledPuzzle(): List<Int> {
    val tiles = ((1..15).toList() + 0).toMutableList()
    repeat(200) {
        val gap = tiles.indexOf(0)
        val from = neighbours(gap, 4).random()
        tiles[gap] = tiles[from]
        tiles[from] = 0
    }
    return tiles
}

@Composable
private fun Puzzle15(name: String, s: S) {
    var tiles by remember { mutableStateOf(shuffledPuzzle()) }
    var moves by remember { mutableStateOf(0) }
    val solved = tiles == (1..15).toList() + 0
    LaunchedEffect(solved) { if (solved) Records.score(8, moves.toLong(), System.currentTimeMillis()) }
    GameScreen(name, (if (solved) "${s.youWin}  " else "") + "${s.moves}: $moves", s, { tiles = shuffledPuzzle(); moves = 0 }) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val gap = 6.dp
            val cell = (maxWidth - gap * 3) / 4
            (1..15).forEach { value ->
                key(value) {
                    val pos = tiles.indexOf(value)
                    val x by animateDpAsState((cell + gap) * (pos % 4), tween(160), label = "x")
                    val y by animateDpAsState((cell + gap) * (pos / 4), tween(160), label = "y")
                    Box(Modifier.offset(x, y).size(cell)) {
                        Cell(MaterialTheme.colorScheme.primaryContainer, "$value") {
                            val empty = tiles.indexOf(0)
                            if (!solved && empty in neighbours(pos, 4)) {
                                tiles = tiles.toMutableList().also { it[empty] = value; it[pos] = 0 }
                                moves++
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun press(lights: List<Boolean>, i: Int): List<Boolean> {
    val flip = neighbours(i, 5) + i
    return lights.mapIndexed { p, on -> if (p in flip) !on else on }
}

private fun newLights(): List<Boolean> {
    var lights = List(25) { false }
    (0 until 25).shuffled().take(7).forEach { lights = press(lights, it) }
    return lights
}

@Composable
private fun LightsOut(name: String, s: S) {
    var lights by remember { mutableStateOf(newLights()) }
    var moves by remember { mutableStateOf(0) }
    val solved = lights.none { it }
    LaunchedEffect(solved) { if (solved) Records.score(9, moves.toLong(), System.currentTimeMillis()) }
    GameScreen(name, (if (solved) "${s.youWin}  " else "") + "${s.moves}: $moves", s, { lights = newLights(); moves = 0 }) {
        Grid(5) { i ->
            Cell(if (lights[i]) Color(0xFFFFD54A) else MaterialTheme.colorScheme.surfaceVariant) {
                if (!solved) { lights = press(lights, i); moves++ }
            }
        }
    }
}

private fun around(i: Int): List<Int> = (-1..1).flatMap { dy -> (-1..1).map { dx -> dx to dy } }
    .mapNotNull { (dx, dy) ->
        val x = i % 8 + dx
        val y = i / 8 + dy
        if ((dx != 0 || dy != 0) && x in 0..7 && y in 0..7) y * 8 + x else null
    }

@Composable
private fun Mines(name: String, s: S) {
    var mines by remember { mutableStateOf(setOf<Int>()) }
    var open by remember { mutableStateOf(setOf<Int>()) }
    var dead by remember { mutableStateOf(false) }
    val won = !dead && open.size == 64 - 10
    LaunchedEffect(won) { if (won) Records.win(10) }
    val status = if (dead) s.gameOver else if (won) s.youWin else "💣 10"
    GameScreen(name, status, s, { mines = emptySet(); open = emptySet(); dead = false }) {
        Grid(8) { i ->
            val shown = i in open
            val count = around(i).count { it in mines }
            val bomb = dead && i in mines
            Cell(
                if (bomb) Color(0xFFEF4444) else if (shown) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                if (bomb) "💣" else if (shown && count > 0) "$count" else "",
                14,
            ) {
                if (!dead && !won && !shown) {
                    // mines are placed after the first tap, so it is always safe
                    if (mines.isEmpty()) mines = (0 until 64).filter { it != i && it !in around(i) }.shuffled().take(10).toSet()
                    if (i in mines) dead = true
                    else {
                        val seen = open.toMutableSet()
                        val todo = mutableListOf(i)
                        while (todo.isNotEmpty()) {
                            val p = todo.removeAt(todo.lastIndex)
                            if (seen.add(p) && around(p).none { it in mines }) todo += around(p)
                        }
                        open = seen
                    }
                }
            }
        }
    }
}

@Composable
private fun Reaction(name: String, s: S) {
    var state by remember { mutableStateOf(0) } // 0 idle, 1 waiting, 2 go, 3 too soon, 4 result
    var since by remember { mutableStateOf(0L) }
    var result by remember { mutableStateOf(0L) }
    var best by remember { mutableStateOf(0L) }
    LaunchedEffect(state) {
        if (state == 1) {
            delay((1500L..4000L).random())
            since = System.nanoTime()
            state = 2
        }
    }
    val text = when (state) { 1 -> s.wait; 2 -> s.tapNow; 3 -> s.tooSoon; 4 -> "$result ms"; else -> s.start }
    val color = when (state) { 1 -> Color(0xFFDC2626); 2 -> Color(0xFF16A34A); else -> Color(0xFF2563EB) }
    GameScreen(name, if (best > 0) "★ $best ms" else "", s, { state = 0; best = 0 }) {
        Box(
            Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp)).background(color)
                .clickable {
                    state = when (state) {
                        1 -> 3
                        2 -> {
                            result = (System.nanoTime() - since) / 1_000_000
                            if (best == 0L || result < best) best = result
                            Records.score(11, result, System.currentTimeMillis())
                            4
                        }
                        else -> 1
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Text(text, color = Color.White, fontSize = 28.sp, textAlign = TextAlign.Center) }
    }
}

private class Question(val text: String, val answer: Int, val choices: List<Int>)

private fun question(): Question {
    val a = (2..20).random()
    val b = (2..12).random()
    val (text, answer) = when ((0..2).random()) {
        0 -> "$a + $b" to a + b
        1 -> "${a + b} - $b" to a
        else -> "$a × $b" to a * b
    }
    val wrong = listOf(-10, -2, -1, 1, 2, 10).shuffled().take(3).map { answer + it }
    return Question(text, answer, (wrong + answer).shuffled())
}

@Composable
private fun QuickMath(name: String, s: S) {
    var q by remember { mutableStateOf(question()) }
    var score by remember { mutableStateOf(0) }
    var left by remember { mutableStateOf(45) }
    var run by remember { mutableStateOf(0) }
    LaunchedEffect(run) {
        while (left > 0) { delay(1000); left-- }
    }
    val attempt = remember(run) { System.currentTimeMillis() }
    LaunchedEffect(score) { if (score > 0) Records.score(12, (score).toLong(), attempt) }
    GameScreen(name, "${s.score}: $score   ⏱ $left", s, { q = question(); score = 0; left = 45; run++ }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(if (left > 0) q.text else s.gameOver, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Grid(2) { i ->
                Cell(MaterialTheme.colorScheme.primaryContainer, "${q.choices[i]}", 32) {
                    if (left > 0) {
                        score = if (q.choices[i] == q.answer) score + 1 else (score - 1).coerceAtLeast(0)
                        q = question()
                    }
                }
            }
        }
    }
}

private const val COLS = 7
private const val ROWS = 6

private fun landing(b: List<Int>, col: Int): Int? = (ROWS - 1 downTo 0).map { it * COLS + col }.firstOrNull { b[it] == 0 }

private fun fourFrom(b: List<Int>, who: Int): Boolean = b.indices.any { i ->
    listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1).any { (dx, dy) ->
        (0..3).all { k ->
            val x = i % COLS + dx * k
            val y = i / COLS + dy * k
            x in 0 until COLS && y in 0 until ROWS && b[y * COLS + x] == who
        }
    }
}

private fun put(b: List<Int>, at: Int, who: Int) = b.toMutableList().also { it[at] = who }

private fun aiColumn(b: List<Int>): Int {
    val free = (0 until COLS).filter { landing(b, it) != null }
    fun winning(who: Int) = free.firstOrNull { fourFrom(put(b, landing(b, it)!!, who), who) }
    return winning(2) ?: winning(1) ?: listOf(3, 2, 4).filter { it in free }.randomOrNull() ?: free.random()
}

@Composable
private fun ConnectFour(name: String, s: S) {
    var board by remember { mutableStateOf(List(COLS * ROWS) { 0 }) }
    var thinking by remember { mutableStateOf(false) }
    val won = fourFrom(board, 1)
    val lost = fourFrom(board, 2)
    val full = board.none { it == 0 }
    LaunchedEffect(thinking) {
        if (thinking) {
            delay(500)
            val col = aiColumn(board)
            board = put(board, landing(board, col)!!, 2)
            thinking = false
        }
    }
    LaunchedEffect(won) { if (won) Records.win(13) }
    val status = if (won) s.youWin else if (lost) s.youLose else if (full) s.draw else s.yourTurn
    GameScreen(name, status, s, { board = List(COLS * ROWS) { 0 }; thinking = false }) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(ROWS) { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(COLS) { c ->
                        val v = board[r * COLS + c]
                        val drop by animateFloatAsState(if (v == 0) 0f else 1f, spring(dampingRatio = 0.55f), label = "drop")
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                .clickable {
                                    val at = landing(board, c)
                                    if (at != null && !thinking && !won && !lost) {
                                        board = put(board, at, 1)
                                        thinking = !fourFrom(board, 1) && board.any { it == 0 }
                                    }
                                },
                        ) {
                            if (v != 0) Box(
                                Modifier.fillMaxSize().graphicsLayer { translationY = -(1f - drop) * size.height * (r + 1) }
                                    .background(if (v == 1) Color(0xFF3B82F6) else Color(0xFFEF4444), CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OddColour(name: String, s: S) {
    var score by remember { mutableStateOf(0) }
    var round by remember { mutableStateOf(0) }
    var left by remember { mutableStateOf(30) }
    var run by remember { mutableStateOf(0) }
    LaunchedEffect(run) {
        while (left > 0) { delay(1000); left-- }
    }
    val side = (2 + score / 3).coerceAtMost(6)
    val odd = remember(round, run) { (0 until side * side).random() }
    val hue = remember(round, run) { (0..359).random().toFloat() }
    val base = Color.hsv(hue, 0.7f, 0.75f)
    val other = Color.hsv(hue, 0.7f, (0.95f - score * 0.006f).coerceAtLeast(0.83f))
    val attempt = remember(run) { System.currentTimeMillis() }
    LaunchedEffect(score) { if (score > 0) Records.score(14, (score).toLong(), attempt) }
    val status = (if (left == 0) "${s.gameOver}  " else "") + "${s.score}: $score   ⏱ $left"
    GameScreen(name, status, s, { score = 0; left = 30; round++; run++ }) {
        Grid(side) { i ->
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(if (i == odd) other else base)
                    .clickable { if (left > 0 && i == odd) { score++; round++ } },
            )
        }
    }
}
