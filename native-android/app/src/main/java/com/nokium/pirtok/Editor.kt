package com.nokium.pirtok

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

private val TEXT_COLORS = listOf(0xFFFFFFFF, 0xFFFFD54F, 0xFFFF5470, 0xFF25D9C2, 0xFF7C4DFF, 0xFF000000)

/** Редактор перед публикацией: обрезка, фильтры, скорость, текст на видео, громкость, описание. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoEditor(uri: Uri, onPublish: (String, VideoEdit) -> Unit, onCancel: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri)); repeatMode = Player.REPEAT_MODE_ONE; prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    var duration by remember { mutableLongStateOf(0L) }
    var start by remember { mutableLongStateOf(0L) }
    var end by remember { mutableLongStateOf(0L) }
    var filter by remember { mutableStateOf("none") }
    var speed by remember { mutableFloatStateOf(1f) }
    var overlay by remember { mutableStateOf("") }
    var overlayColor by remember { mutableLongStateOf(0xFFFFFFFF) }
    var overlayPos by remember { mutableIntStateOf(1) }
    var volume by remember { mutableFloatStateOf(1f) }
    var caption by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && duration == 0L) {
                    duration = player.duration.coerceAtLeast(0L); end = duration
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, start, end) {
        while (true) {
            if (end > start && (player.currentPosition >= end || player.currentPosition < start)) player.seekTo(start)
            delay(80)
        }
    }
    LaunchedEffect(player, speed, volume) { player.setPlaybackSpeed(speed); player.volume = volume }

    val publish = {
        val trimmed = duration > 0 && (start > 500 || duration - end > 500)
        onPublish(caption.trim(), VideoEdit(if (trimmed) start else 0L, if (trimmed) end else 0L, speed, filter,
            overlay.trim(), overlayColor, overlayPos, volume))
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Закрыть", tint = Color.White) }
                    Text("Редактор", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Button(onClick = { publish() }) { Text("Опубликовать") }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AndroidView(factory = { ctx -> newPlayerView(ctx).also { it.player = player } },
                        update = { applyFilter(it, filter) }, modifier = Modifier.fillMaxSize())
                    if (overlay.isNotBlank()) Text(overlay, Modifier.align(when (overlayPos) { 0 -> Alignment.TopCenter; 1 -> Alignment.Center; else -> Alignment.BottomCenter })
                        .padding(horizontal = 24.dp, vertical = 36.dp),
                        style = TextStyle(color = Color(overlayColor), fontSize = 26.sp, fontWeight = FontWeight.Black,
                            shadow = Shadow(Color.Black, Offset(2f, 2f), 6f)))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                    listOf("Обрезка", "Фильтры", "Скорость", "Текст", "Звук", "Описание").forEachIndexed { index, title ->
                        TextButton(onClick = { tab = index }) {
                            Text(title, color = if (tab == index) Color(Prefs.accent) else Color.Gray, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().height(150.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    when (tab) {
                        0 -> {
                            Text("${clock(start)} — ${clock(end)}   длина ${clock(end - start)}", color = Color.White)
                            RangeSlider(
                                value = start.toFloat()..end.toFloat(),
                                onValueChange = { range ->
                                    val s = range.start.toLong(); val e = range.endInclusive.toLong()
                                    if (e - s >= 1000L || duration < 1000L) { if (s != start) player.seekTo(s); start = s; end = e }
                                },
                                valueRange = 0f..duration.coerceAtLeast(1L).toFloat())
                            Text("Тяни края, чтобы оставить нужный фрагмент", color = Color.Gray, fontSize = 12.sp)
                        }
                        1 -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FILTERS.forEach { (id, title) ->
                                FilterChip(selected = filter == id, onClick = { filter = id }, label = { Text(title) })
                            }
                        }
                        2 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(.5f, .75f, 1f, 1.5f, 2f).forEach { value ->
                                FilterChip(selected = speed == value, onClick = { speed = value }, label = { Text("${value}×") })
                            }
                        }
                        3 -> Column {
                            OutlinedTextField(overlay, { overlay = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Текст на видео") })
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TEXT_COLORS.forEach { c ->
                                    Box(Modifier.padding(end = 8.dp).size(28.dp).clip(CircleShape).background(Color(c))
                                        .border(if (overlayColor == c) 3.dp else 1.dp, if (overlayColor == c) Color(Prefs.accent) else Color.Gray, CircleShape)
                                        .clickable { overlayColor = c })
                                }
                                listOf("Сверху", "Центр", "Снизу").forEachIndexed { index, title ->
                                    FilterChip(selected = overlayPos == index, onClick = { overlayPos = index }, label = { Text(title, fontSize = 11.sp) },
                                        modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                        }
                        4 -> Column {
                            Text("Громкость оригинала: ${(volume * 100).toInt()}%", color = Color.White)
                            Slider(volume, { volume = it }, valueRange = 0f..1f)
                        }
                        else -> OutlinedTextField(caption, { caption = it.take(180) }, Modifier.fillMaxWidth(), maxLines = 4,
                            label = { Text("Описание и #хэштеги") })
                    }
                }
            }
        }
    }
}
