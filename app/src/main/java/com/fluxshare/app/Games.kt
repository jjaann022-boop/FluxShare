package com.fluxshare.app

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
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

@Composable
private fun Tile(text: String, size: Int, color: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(14.dp), color = color) {
        Box(contentAlignment = Alignment.Center) { Text(text, fontSize = size.sp, fontWeight = FontWeight.Bold) }
    }
}

private val LINES = listOf(
    listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), listOf(0, 3, 6),
    listOf(1, 4, 7), listOf(2, 5, 8), listOf(0, 4, 8), listOf(2, 4, 6),
)

private fun winner(b: List<String>): String? =
    LINES.firstOrNull { (a, c, d) -> b[a] != "" && b[a] == b[c] && b[a] == b[d] }?.let { b[it[0]] }

private fun computerMove(b: List<String>): Int {
    val free = b.indices.filter { b[it] == "" }
    fun winning(mark: String) = free.firstOrNull { i -> winner(b.toMutableList().also { it[i] = mark }) == mark }
    return winning("O") ?: winning("X") ?: 4.takeIf { it in free } ?: free.random()
}

@Composable
fun TicTacToe(s: S) {
    var board by remember { mutableStateOf(List(9) { "" }) }
    val win = winner(board)
    val status = when {
        win == "X" -> s.youWin
        win == "O" -> s.youLose
        board.none { it == "" } -> s.draw
        else -> s.yourTurn
    }
    GameScreen(s.xo, status, s, { board = List(9) { "" } }) {
        Grid(3) { i ->
            Tile(board[i], 40, MaterialTheme.colorScheme.surfaceVariant) {
                if (board[i] == "" && win == null) {
                    var next = board.toMutableList().also { it[i] = "X" }
                    if (winner(next) == null && "" in next) {
                        next = next.also { it[computerMove(it)] = "O" }
                    }
                    board = next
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
            delay(700)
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
            Tile(if (shown) cards[i] else "?", 28, if (shown) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                if (!shown && open.size < 2) {
                    open = open + i
                    if (open.size == 2) moves++
                }
            }
        }
    }
}

private fun addTile(b: List<Int>): List<Int> {
    val free = b.indices.filter { b[it] == 0 }
    if (free.isEmpty()) return b
    return b.toMutableList().also { it[free.random()] = if ((1..10).random() == 1) 4 else 2 }
}

private fun newBoard() = addTile(addTile(List(16) { 0 }))

/** dir: 0 left, 1 right, 2 up, 3 down. Returns the new board and points gained. */
private fun slide(b: List<Int>, dir: Int): Pair<List<Int>, Int> {
    val out = b.toMutableList()
    var gained = 0
    for (line in 0 until 4) {
        val idx = List(4) { k ->
            when (dir) {
                0 -> line * 4 + k
                1 -> line * 4 + 3 - k
                2 -> k * 4 + line
                else -> (3 - k) * 4 + line
            }
        }
        val values = idx.map { b[it] }.filter { it != 0 }
        val merged = mutableListOf<Int>()
        var i = 0
        while (i < values.size) {
            if (i + 1 < values.size && values[i] == values[i + 1]) {
                merged += values[i] * 2
                gained += values[i] * 2
                i += 2
            } else {
                merged += values[i]
                i++
            }
        }
        idx.forEachIndexed { k, pos -> out[pos] = merged.getOrElse(k) { 0 } }
    }
    return out to gained
}

@Composable
fun Game2048(s: S) {
    var board by remember { mutableStateOf(newBoard()) }
    var score by remember { mutableStateOf(0) }
    val over = (0..3).all { slide(board, it).first == board }
    val status = if (over) "${s.gameOver}  ${s.score}: $score" else "${s.score}: $score"
    GameScreen("2048", status, s, { board = newBoard(); score = 0 }) {
        Box(
            Modifier.pointerInput(Unit) {
                var x = 0f
                var y = 0f
                detectDragGestures(
                    onDragStart = { x = 0f; y = 0f },
                    onDragEnd = {
                        if (maxOf(abs(x), abs(y)) > 40f) {
                            val dir = if (abs(x) > abs(y)) (if (x < 0) 0 else 1) else (if (y < 0) 2 else 3)
                            val (next, gained) = slide(board, dir)
                            if (next != board) {
                                board = addTile(next)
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
            Grid(4) { i ->
                val v = board[i]
                val color = if (v == 0) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.primary.copy(alpha = (0.15f + Integer.numberOfTrailingZeros(v) * 0.06f).coerceAtMost(0.75f))
                Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(12.dp), color = color) {
                    Box(contentAlignment = Alignment.Center) {
                        if (v != 0) Text("$v", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(s.swipe, fontSize = 12.sp)
    }
}
