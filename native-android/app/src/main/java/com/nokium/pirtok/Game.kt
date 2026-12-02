package com.nokium.pirtok

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Заголовок «Pirtok»: если быстро нажать 7 раз, открывается секретная мини-игра. */
@Composable
internal fun SecretTitle(text: String) {
    var taps by remember { mutableIntStateOf(0) }
    var last by remember { mutableLongStateOf(0L) }
    var show by remember { mutableStateOf(false) }
    Text(text, fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp,
        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            val now = System.currentTimeMillis()
            taps = if (now - last < 900) taps + 1 else 1
            last = now
            if (taps >= 7) { taps = 0; show = true }
        })
    if (show) PacGame { show = false }
}

private const val W = 13
private const val H = 15
private val MAZE = listOf(
    "#############",
    "#o....#....o#",
    "#.###.#.###.#",
    "#...........#",
    "#.##.###.##.#",
    "#....#.#....#",
    "####.#.#.####",
    "#.....G.....#",
    "####.#.#.####",
    "#....#.#....#",
    "#.##.###.##.#",
    "#.....P.....#",
    "#.###.#.###.#",
    "#o....#....o#",
    "#############"
)

private class Mover(var x: Float, var y: Float, var dx: Int = 0, var dy: Int = 0) {
    private val sx = x
    private val sy = y
    fun reset() { x = sx; y = sy; dx = 0; dy = 0 }
}

private fun free(c: Int, r: Int) = r in 0 until H && c in 0 until W && MAZE[r][c] != '#'

/** Двигает фигуру по клеткам; в центре клетки вызывает choose, чтобы выбрать направление. */
private fun advance(m: Mover, dist: Float, choose: (Mover) -> Unit) {
    var left = dist
    var guard = 0
    while (left > 1e-4f && guard++ < 8) {
        val centered = m.x == m.x.roundToInt().toFloat() && m.y == m.y.roundToInt().toFloat()
        if (centered) {
            choose(m)
            if ((m.dx == 0 && m.dy == 0) || !free(m.x.roundToInt() + m.dx, m.y.roundToInt() + m.dy)) { m.dx = 0; m.dy = 0; return }
        }
        val tx = if (centered) m.x + m.dx else if (m.dx > 0) ceil(m.x) else if (m.dx < 0) floor(m.x) else m.x
        val ty = if (centered) m.y + m.dy else if (m.dy > 0) ceil(m.y) else if (m.dy < 0) floor(m.y) else m.y
        val d = abs(tx - m.x) + abs(ty - m.y)
        val step = min(left, d)
        if (step >= d) { m.x = tx; m.y = ty } else { m.x += m.dx * step; m.y += m.dy * step }
        left -= step
    }
}

private class PacState {
    val dots = Array(H) { r -> BooleanArray(W) { c -> MAZE[r][c] == '.' } }
    val power = Array(H) { r -> BooleanArray(W) { c -> MAZE[r][c] == 'o' } }
    var left = MAZE.sumOf { row -> row.count { it == '.' || it == 'o' } }
    val pac = Mover(6f, 11f)
    val ghosts = listOf(Mover(6f, 7f), Mover(1f, 3f), Mover(11f, 3f))
    var wantX = 0
    var wantY = 0
    var faceX = 1
    var faceY = 0
    var fright = 0f
    var mouth = 0f
    var score by mutableIntStateOf(0)
    var lives by mutableIntStateOf(3)
    var over by mutableStateOf(false)
    var won by mutableStateOf(false)

    fun setWant(x: Int, y: Int) { wantX = x; wantY = y }

    private fun resetPositions() {
        pac.reset(); ghosts.forEach { it.reset() }
        wantX = 0; wantY = 0; fright = 0f
    }

    private fun chooseGhost(g: Mover, index: Int) {
        val cx = g.x.roundToInt()
        val cy = g.y.roundToInt()
        val all = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).filter { free(cx + it.first, cy + it.second) }
        val ahead = all.filter { !(it.first == -g.dx && it.second == -g.dy) }
        val options = if (ahead.isEmpty()) all else ahead
        if (options.isEmpty()) return
        val pick = if (fright > 0f || index == 2 || Random.nextFloat() < .15f) options.random()
        else options.minByOrNull { hypot(cx + it.first - pac.x, cy + it.second - pac.y) }!!
        g.dx = pick.first; g.dy = pick.second
    }

    fun update(dt: Float) {
        if (over || won || dt <= 0f) return
        fright = maxOf(0f, fright - dt)
        mouth += dt * 9f
        if ((pac.dx != 0 || pac.dy != 0) && wantX == -pac.dx && wantY == -pac.dy) { pac.dx = wantX; pac.dy = wantY }
        advance(pac, 4.6f * dt) { m ->
            if ((wantX != 0 || wantY != 0) && free(m.x.roundToInt() + wantX, m.y.roundToInt() + wantY)) { m.dx = wantX; m.dy = wantY }
        }
        if (pac.dx != 0 || pac.dy != 0) { faceX = pac.dx; faceY = pac.dy }
        val cx = pac.x.roundToInt()
        val cy = pac.y.roundToInt()
        if (abs(pac.x - cx) < .3f && abs(pac.y - cy) < .3f) {
            if (dots[cy][cx]) { dots[cy][cx] = false; score += 10; left-- }
            else if (power[cy][cx]) { power[cy][cx] = false; score += 50; left--; fright = 6f }
        }
        ghosts.forEachIndexed { i, g -> advance(g, (if (fright > 0f) 2.4f else 3.5f) * dt) { chooseGhost(it, i) } }
        for (g in ghosts) {
            if (hypot(g.x - pac.x, g.y - pac.y) < .55f) {
                if (fright > 0f) { score += 200; g.reset() }
                else {
                    lives--
                    if (lives <= 0) over = true else resetPositions()
                    break
                }
            }
        }
        if (left <= 0) won = true
    }
}

@Composable
internal fun PacGame(onClose: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        key(round) { PacBoard(onClose) { round++ } }
    }
}

@Composable
private fun PacBoard(onClose: () -> Unit, onRestart: () -> Unit) {
    val s = remember { PacState() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                val dt = if (last == 0L) 0f else min(.05f, (t - last) / 1e9f)
                last = t
                s.update(dt)
                tick++
            }
        }
    }
    val wall = Color(Prefs.accent)
    val ghostColors = listOf(Color(0xFFFF4D5E), Color(0xFFFFA6D5), Color(0xFF3DDCFF))
    Box(
        Modifier.fillMaxSize().background(Color(0xFF05070D)).pointerInput(Unit) {
            var ax = 0f
            var ay = 0f
            detectDragGestures(onDragStart = { ax = 0f; ay = 0f }) { change, drag ->
                change.consume()
                ax += drag.x; ay += drag.y
                if (abs(ax) > 36f || abs(ay) > 36f) {
                    if (abs(ax) > abs(ay)) s.setWant(if (ax > 0) 1 else -1, 0) else s.setWant(0, if (ay > 0) 1 else -1)
                    ax = 0f; ay = 0f
                }
            }
        }
    ) {
        Canvas(Modifier.fillMaxSize().padding(top = 96.dp, bottom = 36.dp, start = 8.dp, end = 8.dp)) {
            if (tick < 0) return@Canvas
            val cell = min(size.width / W, size.height / H)
            val ox = (size.width - cell * W) / 2f
            val oy = (size.height - cell * H) / 2f
            fun cx(x: Float) = ox + (x + .5f) * cell
            fun cy(y: Float) = oy + (y + .5f) * cell
            for (r in 0 until H) for (c in 0 until W) {
                val topLeft = Offset(ox + c * cell + 1f, oy + r * cell + 1f)
                val box = Size(cell - 2f, cell - 2f)
                if (MAZE[r][c] == '#') {
                    drawRoundRect(Color(0xFF0B1B4D), topLeft, box, CornerRadius(cell * .3f))
                    drawRoundRect(wall.copy(alpha = .8f), topLeft, box, CornerRadius(cell * .3f), style = Stroke(2f))
                } else if (s.dots[r][c]) drawCircle(Color(0xFFFFE6B0), cell * .08f, Offset(cx(c.toFloat()), cy(r.toFloat())))
                else if (s.power[r][c]) drawCircle(Color(0xFFFFE6B0), cell * (.2f + .05f * sin(s.mouth)), Offset(cx(c.toFloat()), cy(r.toFloat())))
            }
            val angle = when { s.faceX > 0 -> 0f; s.faceX < 0 -> 180f; s.faceY > 0 -> 90f; else -> 270f }
            val mouth = 6f + 34f * abs(sin(s.mouth))
            drawArc(Color(0xFFFFD84D), angle + mouth, 360f - 2 * mouth, true,
                Offset(cx(s.pac.x) - cell * .42f, cy(s.pac.y) - cell * .42f), Size(cell * .84f, cell * .84f))
            s.ghosts.forEachIndexed { i, g ->
                val scared = s.fright > 0f
                val color = if (scared) (if (s.fright < 2f && (s.mouth * 2).toInt() % 2 == 0) Color.White else Color(0xFF3D5AFE)) else ghostColors[i]
                val gx = cx(g.x)
                val gy = cy(g.y)
                val rad = cell * .4f
                drawCircle(color, rad, Offset(gx, gy - rad * .1f))
                drawRect(color, Offset(gx - rad, gy - rad * .1f), Size(rad * 2, rad * 1.1f))
                drawCircle(Color.White, rad * .28f, Offset(gx - rad * .38f, gy - rad * .25f))
                drawCircle(Color.White, rad * .28f, Offset(gx + rad * .38f, gy - rad * .25f))
                drawCircle(Color(0xFF101830), rad * .13f, Offset(gx - rad * .38f + g.dx * rad * .1f, gy - rad * .25f + g.dy * rad * .1f))
                drawCircle(Color(0xFF101830), rad * .13f, Offset(gx + rad * .38f + g.dx * rad * .1f, gy - rad * .25f + g.dy * rad * .1f))
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pir-Man", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color(0xFFFFD84D))
                Text("Счёт ${s.score}   " + "♥".repeat(s.lives.coerceAtLeast(0)), color = Color.White, fontSize = 16.sp)
            }
            Text("Закрыть", color = Color.White.copy(alpha = .8f), modifier = Modifier.clickable { onClose() }.padding(8.dp))
        }
        Text("Проводите пальцем, чтобы поворачивать", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp))
        if (s.over || s.won) Column(
            Modifier.align(Alignment.Center).background(Color(0xEE151B26), androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(if (s.won) "Победа!" else "Игра окончена", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
            Text("Счёт: ${s.score}", color = Color.Gray, modifier = Modifier.padding(vertical = 10.dp))
            Button(onClick = onRestart) { Text("Ещё раз") }
        }
    }
}
