package com.nokium.pirtok

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private val Ink = Color(0xFF080B12)
private val Panel = Color(0xFF151B26)
private val Accent = Color(0xFF25D9C2)
private val Muted = Color(0xFF9AA7B8)

data class VideoPost(val id: String, val url: String, val title: String, val uid: String, val handle: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApplicationId("1:258800404577:web:49ee8fb80c314bb9c7c220")
                .setApiKey("AIzaSyBHTENvOFZH8Jxv0pj7kdqAhARY_jzYwxs")
                .setProjectId("pirtok-42235")
                .build()
            FirebaseApp.initializeApp(this, options)
        }
        setContent { PirtokApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PirtokApp() {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    var uid by remember { mutableStateOf(auth.currentUser?.uid.orEmpty()) }
    var posts by remember { mutableStateOf<List<VideoPost>>(emptyList()) }
    var page by remember { mutableStateOf("home") }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Подключаемся…") }
    var uploadBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            if (auth.currentUser == null) auth.signInAnonymously().await()
            uid = auth.currentUser?.uid.orEmpty()
            db.collection("videos").orderBy("created", Query.Direction.DESCENDING).limit(60)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) status = "Ошибка ленты: " + error.localizedMessage
                    else {
                        posts = snapshot?.documents.orEmpty().mapNotNull { doc ->
                            val data = doc.data ?: return@mapNotNull null
                            val url = data["url"] as? String ?: return@mapNotNull null
                            VideoPost(doc.id, url, data["title"] as? String ?: "", data["uid"] as? String ?: "", data["handle"] as? String ?: "user")
                        }
                        status = if (posts.isEmpty()) "Пока нет видео — загрузи первое" else ""
                    }
                }
        } catch (e: Exception) {
            status = "Не удалось подключиться: " + (e.localizedMessage ?: "ошибка")
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && uid.isNotBlank()) scope.launch {
            uploadBusy = true
            status = "Загружаем видео…"
            try {
                val uploadedUrl = uploadToCloudinary(context, uri)
                db.collection("videos").add(
                    mapOf("url" to uploadedUrl, "title" to (fileName(context, uri) ?: "Видео").take(100),
                        "uid" to uid, "handle" to "user_" + uid.take(6),
                        "created" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                ).await()
                page = "home"
                status = "Видео опубликовано"
            } catch (e: Exception) {
                status = "Ошибка загрузки: " + (e.localizedMessage ?: "попробуй ещё раз")
            } finally { uploadBusy = false }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent, onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(
            containerColor = Ink,
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("Pirtok", fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp) },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Ink, titleContentColor = Color.White),
                    actions = { Text("3.0", color = Accent, modifier = Modifier.padding(end = 18.dp)) }
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Panel, contentColor = Color.White) {
                    NavigationBarItem(page == "home", { page = "home" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Лента") })
                    NavigationBarItem(page == "search", { page = "search" }, icon = { Icon(Icons.Default.Search, null) }, label = { Text("Поиск") })
                    NavigationBarItem(page == "upload", { picker.launch("video/*") }, icon = { Icon(Icons.Default.Add, null) }, label = { Text("Создать") })
                    NavigationBarItem(page == "profile", { page = "profile" }, icon = { Icon(Icons.Default.Person, null) }, label = { Text("Профиль") })
                    NavigationBarItem(page == "settings", { page = "settings" }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Настройки") })
                }
            }
        ) { padding ->
            when (page) {
                "home" -> Feed(posts, uid, status, Modifier.padding(padding), db)
                "search" -> Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Найти видео или автора") }, singleLine = true)
                    Spacer(Modifier.height(12.dp))
                    Feed(posts.filter { it.title.contains(search, true) || it.handle.contains(search, true) }, uid, status, Modifier.weight(1f), db)
                }
                "profile" -> Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(76.dp).background(Accent.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, null, tint = Accent, modifier = Modifier.size(38.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("@user_" + uid.take(6), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Мой профиль · " + posts.count { it.uid == uid } + " видео", color = Muted)
                    Spacer(Modifier.height(20.dp))
                    Text("Профиль будет расширен на следующем этапе.", color = Muted)
                }
                "settings" -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                    Text("Настройки", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Нативный интерфейс Android", color = Muted, modifier = Modifier.padding(top = 12.dp))
                    Text("Тема: тёмная", modifier = Modifier.padding(top = 18.dp))
                    Text("Firebase: " + if (uid.isBlank()) "подключается" else "подключён", color = Muted)
                    Text("Package ID: com.nokium.pirtok", color = Muted)
                }
                else -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(if (uploadBusy) "Загружаем…" else "Выбери видео через кнопку «Создать»")
                }
            }
        }
    }
}

@Composable
private fun Feed(posts: List<VideoPost>, uid: String, status: String, modifier: Modifier = Modifier, db: FirebaseFirestore) {
    if (posts.isEmpty()) Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(status.ifBlank { "Видео не найдены" }, color = Muted)
    } else {
        val pagerState = rememberPagerState(pageCount = { posts.size })
        VerticalPager(state = pagerState, modifier = modifier.fillMaxSize()) { index ->
            VideoCard(posts[index], uid, db, Modifier.fillMaxSize(), pagerState.currentPage == index)
        }
    }
}

@Composable
private fun VideoCard(post: VideoPost, uid: String, db: FirebaseFirestore, modifier: Modifier = Modifier, isActive: Boolean = true) {
    val context = LocalContext.current
    val player = remember(post.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(post.url))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = false
        }
    }
    LaunchedEffect(isActive) {
        player.playWhenReady = isActive
        if (isActive) player.play() else player.pause()
    }
    DisposableEffect(player) { onDispose { player.release() } }
    var liked by remember(post.id) { mutableStateOf(false) }
    var likeCount by remember(post.id) { mutableIntStateOf(0) }
    var showComments by remember(post.id) { mutableStateOf(false) }
    DisposableEffect(post.id, uid) {
        val likes = db.collection("videos").document(post.id).collection("likes")
        val mineListener = likes.document(uid).addSnapshotListener { snap, _ -> liked = snap?.exists() == true }
        val countListener = likes.addSnapshotListener { snap, _ -> likeCount = snap?.size() ?: 0 }
        onDispose { mineListener.remove(); countListener.remove() }
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        this.player = player
                        setOnClickListener { if (player.isPlaying) player.pause() else player.play() }
                    }
                },
                update = { it.player = player },
                modifier = Modifier.fillMaxSize()
            )
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = .48f)).padding(16.dp)) {
                Text("@"+post.handle, fontWeight = FontWeight.Bold, color = Color.White)
                Text(post.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp, bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FilledTonalIconButton(
                    onClick = {
                        val ref = db.collection("videos").document(post.id).collection("likes").document(uid)
                        if (liked) ref.delete() else ref.set(mapOf("at" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Black.copy(alpha = .45f), contentColor = if (liked) Color(0xFFFF5B78) else Color.White)
                ) { Icon(Icons.Default.Favorite, contentDescription = "Нравится") }
                Text(likeCount.toString(), color = Color.White, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                FilledTonalIconButton(onClick = { showComments = true }) { Text("…", fontSize = 24.sp) }
            }
    }
    if (showComments) AlertDialog(
        onDismissRequest = { showComments = false },
        title = { Text("Комментарии") },
        text = { Text("Просмотр и ответы на комментарии подключим следующим этапом.") },
        confirmButton = { TextButton(onClick = { showComments = false }) { Text("Закрыть") } }
    )
}

private fun fileName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

private suspend fun uploadToCloudinary(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    val boundary = "Pirtok-" + UUID.randomUUID().toString()
    val connection = (URL("https://api.cloudinary.com/v1_1/nmbku0wd/video/upload").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 30000
        readTimeout = 120000
        setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
    }
    connection.outputStream.use { output ->
        fun field(name: String, value: String) {
            output.write(("--" + boundary + "\r\n").toByteArray())
            output.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").toByteArray())
            output.write(value.toByteArray())
            output.write("\r\n".toByteArray())
        }
        field("upload_preset", "pirtok")
        output.write(("--" + boundary + "\r\n").toByteArray())
        output.write("Content-Disposition: form-data; name=\"file\"; filename=\"upload.mp4\"\r\n".toByteArray())
        output.write("Content-Type: video/mp4\r\n\r\n".toByteArray())
        context.contentResolver.openInputStream(uri)?.use { it.copyTo(output) } ?: error("Не удалось прочитать видео")
        output.write(("\r\n--" + boundary + "--\r\n").toByteArray())
    }
    val response = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream).bufferedReader().use { it.readText() }
    if (connection.responseCode !in 200..299) {
        val message = runCatching { JSONObject(response).optJSONObject("error")?.optString("message") }.getOrNull()
        error(message ?: "Cloudinary HTTP " + connection.responseCode)
    }
    JSONObject(response).getString("secure_url")
}
