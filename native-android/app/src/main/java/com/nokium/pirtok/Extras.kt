package com.nokium.pirtok

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** Настройки воспроизведения, сохраняются на устройстве. */
internal object Prefs {
    var autoScroll by mutableStateOf(false)
    var cleanScreen by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var speed by mutableFloatStateOf(1f)
    var hidden by mutableStateOf(setOf<String>())
    val viewed = mutableSetOf<String>()
    var sleepMinutes by mutableIntStateOf(0)
    var sleeping by mutableStateOf(false)
    var accent by mutableLongStateOf(0xFF25D9C2)
    var font by mutableIntStateOf(0)
    var iconStyle by mutableStateOf("default")
    private fun store(c: Context) = c.getSharedPreferences("pirtok", Context.MODE_PRIVATE)
    fun load(c: Context) = store(c).let {
        autoScroll = it.getBoolean("auto", false); cleanScreen = it.getBoolean("clean", false)
        muted = it.getBoolean("muted", false); speed = it.getFloat("speed", 1f)
        hidden = it.getStringSet("hidden", emptySet())?.toSet() ?: emptySet()
        accent = it.getLong("accent", 0xFF25D9C2); font = it.getInt("font", 0); iconStyle = it.getString("icon", "default") ?: "default"
    }
    fun save(c: Context) = store(c).edit().putBoolean("auto", autoScroll).putBoolean("clean", cleanScreen)
        .putBoolean("muted", muted).putFloat("speed", speed).putStringSet("hidden", hidden)
        .putLong("accent", accent).putInt("font", font).putString("icon", iconStyle).apply()
}

/** Тонкая полоска просмотра: тонкая линия без бегунка, перемотка касанием или свайпом. */
@Composable
internal fun SeekLine(progress: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    Canvas(modifier.fillMaxWidth().height(16.dp)
        .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                onDragEnd = { drag?.let { seek(it) }; drag = null },
                onDragCancel = { drag = null }
            ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
        }) {
        val y = this.size.height - 2.dp.toPx()
        val width = if (drag != null) 4.dp.toPx() else 2.dp.toPx()
        val x = this.size.width * (drag ?: progress).coerceIn(0f, 1f)
        drawLine(Color.White.copy(alpha = .25f), Offset(0f, y), Offset(this.size.width, y), width)
        if (x > 0f) drawLine(Color.White, Offset(0f, y), Offset(x, y), width, StrokeCap.Round)
    }
}

private val CountStyle = TextStyle(shadow = Shadow(Color.Black.copy(alpha = .6f), Offset(0f, 2f), 6f))

/** Кнопки справа от видео в стиле TikTok: крупные значки, жирные счётчики, нажатие «пружинит». */
@Composable
internal fun SideAction(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    if (icon == Icons.Default.PersonAdd || icon == Icons.Default.PersonRemove) {
        FollowBadge(added = icon == Icons.Default.PersonRemove, onClick = onClick)
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .82f else 1f, spring(dampingRatio = .45f, stiffness = 500f), label = "side")
    Column(
        Modifier.width(62.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = source, indication = null, onClick = onClick).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (icon) {
            Icons.Default.Chat -> BubbleIcon()
            Icons.Default.Share -> ArrowIcon()
            else -> Icon(icon, contentDescription = label.ifBlank { null }, tint = tint, modifier = Modifier.size(38.dp))
        }
        if (label.isNotBlank()) Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = CountStyle)
    }
}

/** Аватар-кружок с цветным кольцом и красным плюсом «подписаться». */
@Composable
private fun FollowBadge(added: Boolean, onClick: () -> Unit) {
    val accent = Color(Prefs.accent)
    Box(Modifier.size(width = 62.dp, height = 68.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)) {
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 4.dp).size(52.dp).clip(CircleShape).background(Color(0xFF1C1C1E))
                .border(2.5.dp, Brush.linearGradient(listOf(accent, Color(0xFF3DDCFF))), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Person, null, tint = Color.Gray, modifier = Modifier.size(32.dp)) }
        if (!added) Box(
            Modifier.align(Alignment.BottomCenter).size(24.dp).clip(CircleShape).background(Color(0xFFFE2C55)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun BubbleIcon() {
    Canvas(Modifier.size(38.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            addRoundRect(RoundRect(Rect(w * .06f, h * .1f, w * .94f, h * .76f), CornerRadius(w * .3f)))
            moveTo(w * .3f, h * .7f); lineTo(w * .2f, h * .93f); lineTo(w * .52f, h * .74f); close()
        }
        drawPath(path, Color.White)
        listOf(.3f, .5f, .7f).forEach { drawCircle(Color(0xFF1C1C1E), w * .06f, Offset(w * it, h * .43f)) }
    }
}

@Composable
private fun ArrowIcon() {
    Canvas(Modifier.size(38.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * .62f, h * .08f); lineTo(w * .96f, h * .42f); lineTo(w * .62f, h * .76f); lineTo(w * .62f, h * .58f)
            quadraticBezierTo(w * .28f, h * .58f, w * .12f, h * .92f)
            quadraticBezierTo(w * .14f, h * .34f, w * .62f, h * .26f)
            close()
        }
        drawPath(path, Color.White)
    }
}

internal fun shareVideo(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    context.startActivity(Intent.createChooser(send, "Поделиться видео"))
}

internal fun downloadVideo(context: Context, url: String, id: String) {
    runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            val request = DownloadManager.Request(Uri.parse(url))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "pirtok_$id.mp4")
            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(context, "Скачивание началось", Toast.LENGTH_SHORT).show()
        } else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure { Toast.makeText(context, "Не удалось скачать", Toast.LENGTH_SHORT).show() }
}

private fun thumbnail(url: String) = url.replace("/upload/", "/upload/so_0,w_360,q_auto/").substringBeforeLast('.') + ".jpg"

@Composable
internal fun VideoGrid(urls: List<String>, modifier: Modifier = Modifier, views: List<Long> = emptyList(), onOpen: (Int) -> Unit) {
    LazyVerticalGrid(GridCells.Fixed(3), modifier, horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(urls) { index, url ->
            Box(Modifier.aspectRatio(.75f).background(Color(0xFF151B26)).clickable { onOpen(index) }) {
                AsyncImage(model = thumbnail(url), contentDescription = "Видео", contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
                views.getOrNull(index)?.let {
                    Text("▷ ${shortCount(it)}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
                }
            }
        }
    }
}

internal fun shortCount(value: Long): String = when {
    value >= 1_000_000 -> String.format("%.1f млн", value / 1_000_000.0)
    value >= 1000 -> String.format("%.1f тыс.", value / 1000.0)
    else -> value.toString()
}

internal fun dateLabel(time: Long): String =
    if (time <= 0) "" else " · " + java.text.SimpleDateFormat("d MMM", java.util.Locale("ru")).format(java.util.Date(time))

@Composable
internal fun AuthorScreen(urls: List<String>, repostUrls: List<String>, views: List<Long>, repostViews: List<Long>, canFollow: Boolean, following: Boolean,
                          header: @Composable () -> Unit, onFollow: () -> Unit, onMessage: () -> Unit, onBlock: () -> Unit,
                          onBack: () -> Unit, onOpen: (Int, Boolean) -> Unit) {
    var reposts by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack) { Text("← Назад") }
        header()
        if (canFollow) Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onFollow) { Text(if (following) "Отписаться" else "Подписаться") }
            OutlinedButton(onClick = onMessage) { Text("Написать") }
            TextButton(onClick = onBlock) { Text("Блок") }
        }
        VideoTabs(reposts) { reposts = it }
        VideoGrid(if (reposts) repostUrls else urls, Modifier.weight(1f), if (reposts) repostViews else views) { onOpen(it, reposts) }
    }
}

@Composable
internal fun VideoTabs(reposts: Boolean, onSelect: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = { onSelect(false) }) { Text("Видео", color = if (!reposts) Color.White else Color.Gray) }
        TextButton(onClick = { onSelect(true) }) { Text("Репосты", color = if (reposts) Color.White else Color.Gray) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackSettings(onChange: () -> Unit) {
    @Composable fun toggle(title: String, value: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f))
            Switch(value, { set(it); onChange() })
        }
    }
    toggle("Автопрокрутка", Prefs.autoScroll) { Prefs.autoScroll = it }
    toggle("Чистый экран", Prefs.cleanScreen) { Prefs.cleanScreen = it }
    toggle("Без звука", Prefs.muted) { Prefs.muted = it }
    Text("Скорость видео", Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(.5f, 1f, 1.5f, 2f).forEach { value ->
            FilterChip(selected = Prefs.speed == value, onClick = { Prefs.speed = value; onChange() }, label = { Text("${value}×") })
        }
    }
    if (Prefs.hidden.isNotEmpty()) TextButton(onClick = { Prefs.hidden = emptySet(); onChange() }) {
        Text("Вернуть скрытые видео (${Prefs.hidden.size})")
    }
    Text("Жесты: двойной тап ставит лайк, удержание ускоряет видео.", color = Color.Gray, fontSize = 12.sp)
}
