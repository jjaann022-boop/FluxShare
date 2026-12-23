package com.fluxshare.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
private fun GameScreen(title: String, status: String, s: S, reset: () -> Unit, board: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(status, fontSize = 18.sp)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { board() }
        OutlinedButton(reset) { Text(s.again) }
    }
}

@Composable
private fun Grid(side: Int, cell: @Composable (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(side) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(side) { c ->
                    Box(Modifier.weight(1f).aspectRatio(1f)) { cell(r * side + c) }
                }
            }
        }
    }
}

private val RED = Color(0xFFFF5C7A)
private val BLUE = Color(0xFF3B8BFF)

/** Draws an X or O stroke by stroke as [p] goes from 0 to 1. */
private fun DrawScope.mark(x: Boolean, p: Float, color: Color, at: Offset, side: Float, width: Float) {
    if (x) {
        val a = (p * 2).coerceAtMost(1f)
        val b = (p * 2 - 1).coerceIn(0f, 1f)
        if (a > 0f) drawLine(color, at, at + Offset(side * a, side * a), width, StrokeCap.Round)
        if (b > 0f) drawLine(color, at + Offset(side, 0f), at + Offset(side - side * b, side * b), width, StrokeCap.Round)
    } else {
        drawArc(color, -90f, 360f * p, false, at, Size(side, side), style = Stroke(width, cap = StrokeCap.Round))
    }
}

/** Hand-drawn icons for the three games on the home screen. */
@Composable
fun GameIcon(game: Int) {
    val colors = listOf(
        listOf(Color(0xFF7C5CFF), Color(0xFF4A2BD0)),
        listOf(Color(0xFFFF9A5C), Color(0xFFE8456B)),
        listOf(Color(0xFF34D3A6), Color(0xFF0B7F8F)),
    )[game]
    Canvas(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(colors))) {
        val u = size.width / 56f
        fun box(x: Float, y: Float, w: Float, h: Float, c: Color) =
            drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(4 * u))
        when (game) {
            0 -> {
                mark(true, 1f, Color.White, Offset(10 * u, 10 * u), 15 * u, 5 * u)
                mark(false, 1f, Color.White, Offset(30 * u, 30 * u), 17 * u, 5 * u)
            }
            1 -> {
                box(10f, 14f, 20f, 28f, Color.White.copy(alpha = 0.55f))
                box(24f, 14f, 22f, 30f, Color.White)
                drawCircle(colors[1], 6 * u, Offset(35 * u, 29 * u))
            }
            else -> {
                box(10f, 10f, 17f, 17f, Color.White)
                box(29f, 10f, 17f, 17f, Color.White.copy(alpha = 0.5f))
                box(10f, 29f, 17f, 17f, Color.White.copy(alpha = 0.7f))
                box(29f, 29f, 17f, 17f, Color(0xFFFFE066))
            }
        }
    }
}

private val LINES = listOf(
    listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), listOf(0, 3, 6),
    listOf(1, 4, 7), listOf(2, 5, 8), listOf(0, 4, 8), listOf(2, 4, 6),
)

private fun winningLine(b: List<String>): List<Int>? =
    LINES.firstOrNull { (a, c, d) -> b[a] != "" && b[a] == b[c] && b[a] == b[d] }

private fun winner(b: List<String>): String? = winningLine(b)?.let { b[it[0]] }

private fun computerMove(b: List<String>): Int {
    val free = b.indices.filter { b[it] == "" }
    fun winning(mark: String) = free.firstOrNull { i -> winner(b.toMutableList().also { it[i] = mark }) == mark }
    return winning("O") ?: winning("X") ?: 4.takeIf { it in free } ?: free.random()
}

@Composable
fun TicTacToe(s: S) {
    var board by remember { mutableStateOf(List(9) { "" }) }
    var thinking by remember { mutableStateOf(false) }
    val line = winningLine(board)
    val win = winner(board)
    val status = when {
        win == "X" -> s.youWin
        win == "O" -> s.youLose
        board.none { it == "" } -> s.draw
        else -> s.yourTurn
    }
    LaunchedEffect(thinking) {
        if (thinking) {
            delay(450)
            board = board.toMutableList().also { it[computerMove(it)] = "O" }
            thinking = false
        }
    }
    val strike by animateFloatAsState(if (line != null) 1f else 0f, tween(450, delayMillis = 250), label = "strike")
    GameScreen(s.xo, status, s, { board = List(9) { "" }; thinking = false }) {
        Box {
            Grid(3) { i ->
                val value = board[i]
                val draw by animateFloatAsState(
                    if (value == "") 0f else 1f,
                    if (value == "") snap() else tween(350, easing = FastOutSlowInEasing),
                    label = "mark",
                )
                Surface(
                    onClick = {
                        if (value == "" && !thinking && win == null) {
                            board = board.toMutableList().also { it[i] = "X" }
                            thinking = winner(board) == null && "" in board
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        if (value != "") {
                            val side = size.width * 0.5f
                            val pad = (size.width - side) / 2
                            mark(value == "X", draw, if (value == "X") BLUE else RED, Offset(pad, pad), side, size.width * 0.11f)
                        }
                    }
                }
            }
            if (line != null) {
                val ink = MaterialTheme.colorScheme.onSurface
                Canvas(Modifier.matchParentSize()) {
                    val gap = 8.dp.toPx()
                    val cell = (size.width - 2 * gap) / 3
                    fun center(i: Int) = Offset((i % 3) * (cell + gap) + cell / 2, (i / 3) * (cell + gap) + cell / 2)
                    val from = center(line.first())
                    val to = center(line.last())
                    drawLine(ink, from, from + (to - from) * strike, 7.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}

private fun deck() = listOf("🍎", "🚀", "🐱", "⚽", "🌙", "🎧", "🌵", "🎁").flatMap { listOf(it, it) }.shuffled()

@Composable
fun Memory(s: S) {
    var cards by remember { mutableStateOf(deck()) }
    var open by remember { mutableStateOf(listOf<Int>()) }
    var found by remember { mutableStateOf(setOf<Int>()) }
    var moves by remember { mutableStateOf(0) }
    LaunchedEffect(open) {
        if (open.size == 2) {
            delay(800)
            if (cards[open[0]] == cards[open[1]]) found = found + open
            open = emptyList()
        }
    }
    val status = if (found.size == cards.size) "${s.youWin}  ${s.moves}: $moves" else "${s.moves}: $moves"
    GameScreen(s.memory, status, s, {
        cards = deck(); open = emptyList(); found = emptySet(); moves = 0
    }) {
        Grid(4) { i ->
            val shown = i in open || i in found
            val turn by animateFloatAsState(if (shown) 180f else 0f, tween(400, easing = FastOutSlowInEasing), label = "flip")
            val scale by animateFloatAsState(if (i in found) 0.92f else 1f, spring(dampingRatio = 0.4f), label = "found")
            val face = turn > 90f
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        rotationY = turn
                        scaleX = scale
                        scaleY = scale
                        cameraDistance = 12f * density
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (face) Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD9E8FF)))
                        else Brush.linearGradient(listOf(Color(0xFF4AA8FF), Color(0xFF1A52E0))),
                    )
                    .clickable {
                        if (!shown && open.size < 2) {
                            open = open + i
                            if (open.size == 2) moves++
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // counter-rotate so the picture is not mirrored
                if (face) Text(cards[i], fontSize = 30.sp, modifier = Modifier.graphicsLayer { rotationY = 180f })
                else Image(painterResource(R.drawable.ic_fg), null, Modifier.fillMaxSize())
            }
        }
    }
}

/** A 2048 tile keeps its id while it moves, so it can slide instead of jumping. */
private data class Block(val id: Int, val value: Int, val pos: Int, val gone: Boolean = false)

private var nextId = 0

private fun spawn(blocks: List<Block>): List<Block> {
    val used = blocks.filter { !it.gone }.map { it.pos }.toSet()
    val free = (0 until 16).filter { it !in used }
    if (free.isEmpty()) return blocks
    return blocks + Block(nextId++, if ((1..10).random() == 1) 4 else 2, free.random())
}

private fun newBlocks() = spawn(spawn(emptyList()))

/** dir: 0 left, 1 right, 2 up, 3 down. Returns null if nothing moves. */
private fun slide(blocks: List<Block>, dir: Int): Pair<List<Block>, Int>? {
    val live = blocks.filter { !it.gone }.associateBy { it.pos }
    val out = mutableListOf<Block>()
    var gained = 0
    var moved = false
    for (line in 0 until 4) {
        val idx = List(4) { k ->
            when (dir) {
                0 -> line * 4 + k
                1 -> line * 4 + 3 - k
                2 -> k * 4 + line
                else -> (3 - k) * 4 + line
            }
        }
        val row = idx.mapNotNull { live[it] }
        var i = 0
        var slot = 0
        while (i < row.size) {
            val to = idx[slot++]
            val first = row[i]
            val second = row.getOrNull(i + 1)
            if (second != null && second.value == first.value) {
                out += first.copy(value = first.value * 2, pos = to)
                out += second.copy(pos = to, gone = true)
                gained += first.value * 2
                moved = true
                i += 2
            } else {
                if (first.pos != to) moved = true
                out += first.copy(pos = to)
                i++
            }
        }
    }
    return if (moved) out to gained else null
}

private fun tileColor(v: Int) = when (v) {
    2 -> Color(0xFFDCEBFF)
    4 -> Color(0xFFBBD8FF)
    8 -> Color(0xFF8CC0FF)
    16 -> Color(0xFF5AA5FF)
    32 -> Color(0xFF3B86F5)
    64 -> Color(0xFF2563EB)
    128 -> Color(0xFF34D3A6)
    256 -> Color(0xFF14B8A6)
    512 -> Color(0xFF8B5CF6)
    1024 -> Color(0xFFEC4899)
    else -> Color(0xFFF59E0B)
}

@Composable
fun Game2048(s: S) {
    var blocks by remember { mutableStateOf(newBlocks()) }
    var score by remember { mutableStateOf(0) }
    val over = (0..3).all { slide(blocks, it) == null }
    val status = if (over) "${s.gameOver}  ${s.score}: $score" else "${s.score}: $score"
    GameScreen("2048", status, s, { blocks = newBlocks(); score = 0 }) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                var x = 0f
                var y = 0f
                detectDragGestures(
                    onDragStart = { x = 0f; y = 0f },
                    onDragEnd = {
                        if (maxOf(abs(x), abs(y)) > 40f) {
                            val dir = if (abs(x) > abs(y)) (if (x < 0) 0 else 1) else (if (y < 0) 2 else 3)
                            slide(blocks, dir)?.let { (next, gained) ->
                                blocks = spawn(next)
                                score += gained
                            }
                        }
                    },
                ) { change, drag ->
                    change.consume()
                    x += drag.x
                    y += drag.y
                }
            },
        ) {
            val gap = 8.dp
            val cell = (maxWidth - gap * 3) / 4
            val empty = MaterialTheme.colorScheme.surfaceVariant
            repeat(16) { p ->
                Box(
                    Modifier.offset((cell + gap) * (p % 4), (cell + gap) * (p / 4)).size(cell)
                        .background(empty, RoundedCornerShape(12.dp)),
                )
            }
            // merged-away tiles are drawn first so the surviving tile covers them
            blocks.sortedByDescending { it.gone }.forEach { block ->
                key(block.id) {
                    val motion = tween<Dp>(160, easing = FastOutSlowInEasing)
                    val x by animateDpAsState((cell + gap) * (block.pos % 4), motion, label = "x")
                    val y by animateDpAsState((cell + gap) * (block.pos / 4), motion, label = "y")
                    val pop = remember { Animatable(0.3f) }
                    LaunchedEffect(block.value) {
                        if (pop.value >= 1f) {
                            delay(120)
                            pop.animateTo(1.15f, tween(80))
                        }
                        pop.animateTo(1f, tween(140))
                    }
                    Box(
                        Modifier.offset(x, y).size(cell)
                            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                            .background(tileColor(block.value), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${block.value}", fontSize = 24.sp, fontWeight = FontWeight.Bold,
                            color = if (block.value <= 8) Color(0xFF12356B) else Color.White,
                        )
                    }
                }
            }
        }
        Text(s.swipe, fontSize = 12.sp)
    }
}
