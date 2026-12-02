package com.nokium.pirtok

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File

private data class Msg(val id: String, val sender: String, val text: String, val image: String, val audio: String, val audioMs: Long)

/** Запись голосового сообщения в m4a. */
private class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    fun start(): Boolean = try {
        val target = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION")
        val r = MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioEncodingBitRate(64000)
        r.setAudioSamplingRate(44100)
        r.setOutputFile(target.absolutePath)
        r.prepare(); r.start()
        recorder = r; file = target; startedAt = SystemClock.elapsedRealtime()
        true
    } catch (e: Exception) {
        runCatching { recorder?.release() }
        recorder = null
        false
    }

    /** Возвращает файл и длительность, либо null, если запись слишком короткая или сломалась. */
    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        recorder = null
        val ms = SystemClock.elapsedRealtime() - startedAt
        val f = file
        return try {
            r.stop(); r.release()
            if (f != null && ms >= 800) f to ms else { f?.delete(); null }
        } catch (e: Exception) {
            runCatching { r.release() }; f?.delete(); null
        }
    }
}

@Composable
private fun VoiceBubble(url: String, ms: Long) {
    val player = remember(url) { MediaPlayer() }
    var playing by remember(url) { mutableStateOf(false) }
    var prepared by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(false) }
    var progress by remember(url) { mutableFloatStateOf(0f) }
    DisposableEffect(url) { onDispose { runCatching { player.release() } } }
    LaunchedEffect(playing) {
        while (playing) {
            val total = runCatching { player.duration }.getOrDefault(0)
            progress = if (total > 0) runCatching { player.currentPosition }.getOrDefault(0).toFloat() / total else 0f
            delay(100)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color(Prefs.accent)).pointerInput(url) {
            detectTapGestures {
                when {
                    playing -> { runCatching { player.pause() }; playing = false }
                    prepared -> { runCatching { player.start() }; playing = true }
                    !loading -> {
                        loading = true
                        runCatching {
                            player.setDataSource(url)
                            player.setOnPreparedListener { mp -> prepared = true; loading = false; mp.start(); playing = true }
                            player.setOnCompletionListener { mp -> playing = false; progress = 0f; runCatching { mp.seekTo(0) } }
                            player.prepareAsync()
                        }.onFailure { loading = false }
                    }
                    else -> Unit
                }
            }
        }, contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.Black)
        }
        Spacer(Modifier.width(10.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.width(110.dp), color = Color(Prefs.accent), trackColor = Color.White.copy(alpha = .2f))
        Spacer(Modifier.width(10.dp))
        Text(clock(ms), color = Color.White, fontSize = 12.sp)
    }
}

@Composable
internal fun ChatScreen(uid: String, chatId: String, title: String, db: FirebaseFirestore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(emptyList<Msg>()) }
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordedMs by remember { mutableLongStateOf(0L) }
    var toDelete by remember { mutableStateOf<Msg?>(null) }
    val list = rememberLazyListState()
    val recorder = remember { VoiceRecorder(context) }
    val collection = remember(chatId) { db.collection("chats").document(chatId).collection("messages") }

    DisposableEffect(chatId) {
        if (chatId.isBlank()) return@DisposableEffect onDispose { }
        val listener = collection.orderBy("at", Query.Direction.ASCENDING).limit(300).addSnapshotListener { snap, _ ->
            messages = snap?.documents?.map {
                Msg(it.id, it.getString("uid") ?: "", it.getString("text") ?: "", it.getString("image") ?: "",
                    it.getString("audio") ?: "", it.getLong("audioMs") ?: 0L)
            } ?: emptyList()
        }
        onDispose { listener.remove() }
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.lastIndex) }
    LaunchedEffect(recording) {
        val started = SystemClock.elapsedRealtime()
        while (recording) { recordedMs = SystemClock.elapsedRealtime() - started; delay(200) }
    }

    suspend fun add(text: String, image: String, audio: String, audioMs: Long) {
        collection.add(mapOf("uid" to uid, "text" to text.take(2000), "image" to image, "audio" to audio,
            "audioMs" to audioMs, "at" to FieldValue.serverTimestamp())).await()
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && chatId.isNotBlank() && !busy) scope.launch {
            busy = true
            try { add("", uploadToCloudinary(context, uri, "image"), "", 0L) }
            catch (e: Exception) { Toast.makeText(context, "Фото не отправлено: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
            finally { busy = false }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Toast.makeText(context, "Теперь удерживай микрофон и говори", Toast.LENGTH_SHORT).show()
    }
    val sendText: () -> Unit = {
        val value = draft.trim()
        if (value.isNotEmpty() && chatId.isNotBlank()) scope.launch {
            try { add(value, "", "", 0L); draft = "" } catch (_: Exception) { }
        }
    }

    Column(modifier.padding(horizontal = 12.dp).imePadding()) {
        LazyColumn(Modifier.weight(1f), state = list) {
            items(messages, key = { it.id }) { m ->
                val mine = m.sender == uid
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Column(Modifier.padding(vertical = 4.dp).widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (mine) Color(Prefs.accent).copy(alpha = .22f) else Color(0xFF151B26))
                        .pointerInput(m.id) { detectTapGestures(onLongPress = { if (mine) toDelete = m }) }
                        .padding(10.dp)) {
                        if (m.image.isNotBlank()) AsyncImage(model = m.image, contentDescription = "Фото", contentScale = ContentScale.FillWidth,
                            modifier = Modifier.width(220.dp).heightIn(max = 320.dp).clip(RoundedCornerShape(12.dp)))
                        if (m.audio.isNotBlank()) VoiceBubble(m.audio, m.audioMs)
                        if (m.text.isNotBlank()) Text(m.text, color = Color.White)
                    }
                }
            }
        }
        if (recording) Text("● Запись ${clock(recordedMs)} — отпусти, чтобы отправить", color = Color(0xFFFF5470),
            fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
        Row(Modifier.navigationBarsPadding().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { imagePicker.launch("image/*") }) { Icon(Icons.Default.Image, "Фото", tint = Color(Prefs.accent)) }
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("Сообщение") }, maxLines = 4)
            if (draft.isNotBlank()) IconButton(onClick = sendText) { Icon(Icons.Default.ArrowUpward, "Отправить", tint = Color(Prefs.accent)) }
            else Box(Modifier.size(48.dp).pointerInput(chatId) {
                detectTapGestures(onPress = {
                    val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (!allowed) { micPermission.launch(Manifest.permission.RECORD_AUDIO); return@detectTapGestures }
                    if (recorder.start()) {
                        recording = true
                        tryAwaitRelease()
                        recording = false
                        val result = recorder.stop()
                        if (result != null) scope.launch {
                            busy = true
                            try {
                                val url = uploadToCloudinary(context, Uri.fromFile(result.first), "video", "audio/mp4")
                                add("", "", url, result.second)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Голосовое не отправлено: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            } finally { busy = false; result.first.delete() }
                        } else Toast.makeText(context, "Слишком коротко — держи дольше", Toast.LENGTH_SHORT).show()
                    }
                })
            }, contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Mic, "Голосовое", tint = if (recording) Color(0xFFFF5470) else Color(Prefs.accent), modifier = Modifier.size(if (recording) 34.dp else 26.dp))
            }
        }
    }
    toDelete?.let { target ->
        AlertDialog(onDismissRequest = { toDelete = null }, title = { Text("Удалить сообщение?") },
            confirmButton = { TextButton(onClick = { collection.document(target.id).delete(); toDelete = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Отмена") } })
    }
}
