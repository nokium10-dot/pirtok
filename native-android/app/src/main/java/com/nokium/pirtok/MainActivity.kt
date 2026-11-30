package com.nokium.pirtok

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import coil.compose.AsyncImage
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

private data class VideoPost(
    val id: String, val url: String, val title: String, val uid: String,
    val handle: String, val created: Long = 0L
)
private data class UserProfile(
    val name: String = "Пользователь",
    val handle: String = "user",
    val bio: String = "",
    val avatarUrl: String = "",
    val coverColor: Long = 0xFF15343B
)
private data class CommentItem(val id: String, val uid: String, val name: String, val text: String)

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
    val scope = rememberCoroutineScope()
    var uid by remember { mutableStateOf(auth.currentUser?.uid.orEmpty()) }
    var isSignedIn by remember { mutableStateOf(auth.currentUser != null && auth.currentUser?.isAnonymous == false) }
    var posts by remember { mutableStateOf<List<VideoPost>>(emptyList()) }
    var profile by remember { mutableStateOf(UserProfile()) }
    var profiles by remember { mutableStateOf<Map<String, UserProfile>>(emptyMap()) }
    var page by remember { mutableStateOf("home") }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Подключаемся…") }
    var uploadBusy by remember { mutableStateOf(false) }
    var showAuth by remember { mutableStateOf(false) }
    var selectedChat by remember { mutableStateOf("") }
    var selectedChatName by remember { mutableStateOf("") }
    var followingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var favoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var historyIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var notificationItems by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var chatItems by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && uid.isNotBlank()) scope.launch {
            uploadBusy = true
            status = "Загружаем видео…"
            try {
                val uploadedUrl = uploadToCloudinary(context, uri, "video")
                db.collection("videos").add(
                    mapOf("url" to uploadedUrl, "title" to (fileName(context, uri) ?: "Видео").take(100),
                        "uid" to uid, "handle" to profile.handle,
                        "created" to FieldValue.serverTimestamp())
                ).await()
                page = "home"
                status = "Видео опубликовано"
            } catch (e: Exception) {
                status = "Ошибка загрузки: " + (e.localizedMessage ?: "попробуй ещё раз")
            } finally { uploadBusy = false }
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && uid.isNotBlank()) scope.launch {
            status = "Загружаем фото профиля…"
            try {
                val url = uploadToCloudinary(context, uri, "image")
                profile = profile.copy(avatarUrl = url)
                db.collection("users").document(uid).set(mapOf("avatarUrl" to url), com.google.firebase.firestore.SetOptions.merge()).await()
                status = "Фото профиля обновлено"
            } catch (e: Exception) { status = "Не удалось загрузить фото: ${e.localizedMessage}" }
        }
    }
    val googleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) scope.launch {
            try {
                val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
                val credential = GoogleAuthProvider.getCredential(account.idToken, null)
                val current = auth.currentUser
                if (current?.isAnonymous == true) current.linkWithCredential(credential).await()
                else auth.signInWithCredential(credential).await()
                uid = auth.currentUser?.uid.orEmpty()
                showAuth = false
                isSignedIn = true
                page = "home"
            } catch (e: Exception) { status = "Ошибка Google-входа: ${e.localizedMessage}" }
        }
    }

    LaunchedEffect(Unit) {
        auth.addAuthStateListener { firebaseAuth ->
            uid = firebaseAuth.currentUser?.uid.orEmpty()
            isSignedIn = firebaseAuth.currentUser != null && firebaseAuth.currentUser?.isAnonymous == false
        }
        if (auth.currentUser == null) status = "Войди или создай аккаунт"
    }
    DisposableEffect(uid) {
        if (uid.isBlank()) return@DisposableEffect onDispose { }
        val videosListener = db.collection("videos").orderBy("created", Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) status = "Ошибка ленты: ${error.localizedMessage}"
                else {
                    posts = snapshot?.documents.orEmpty().mapNotNull { doc ->
                        val data = doc.data ?: return@mapNotNull null
                        val url = data["url"] as? String ?: return@mapNotNull null
                        VideoPost(doc.id, url, data["title"] as? String ?: "", data["uid"] as? String ?: "",
                            data["handle"] as? String ?: "user", (data["created"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L)
                    }
                    status = if (posts.isEmpty()) "Пока нет видео — загрузи первое" else ""
                }
            }
        val profileListener = db.collection("users").document(uid).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                profile = UserProfile(
                    snap.getString("name") ?: auth.currentUser?.displayName ?: "Пользователь",
                    snap.getString("handle") ?: "user_${uid.take(6)}",
                    snap.getString("bio") ?: "", snap.getString("avatarUrl") ?: "",
                    snap.getLong("coverColor") ?: 0xFF15343B
                )
            } else {
                profile = UserProfile(name = auth.currentUser?.displayName ?: "Пользователь", handle = "user_${uid.take(6)}")
            }
        }
        val followListener = db.collection("users").document(uid).collection("following").addSnapshotListener { snap, _ ->
            followingIds = snap?.documents?.map { it.id }?.toSet() ?: emptySet()
        }
        val favoriteListener = db.collection("users").document(uid).collection("favorites").addSnapshotListener { snap, _ ->
            favoriteIds = snap?.documents?.map { it.id }?.toSet() ?: emptySet()
        }
        val historyListener = db.collection("users").document(uid).collection("history")
            .orderBy("at", Query.Direction.DESCENDING).limit(100).addSnapshotListener { snap, _ ->
                historyIds = snap?.documents?.map { it.id } ?: emptyList()
            }
        val notificationsListener = db.collection("users").document(uid).collection("notifications")
            .orderBy("at", Query.Direction.DESCENDING).limit(50).addSnapshotListener { snap, _ ->
                notificationItems = snap?.documents?.map { it.id to (it.getString("text") ?: "Новое уведомление") } ?: emptyList()
            }
        val chatsListener = db.collection("users").document(uid).collection("chats")
            .orderBy("at", Query.Direction.DESCENDING).addSnapshotListener { snap, _ ->
                chatItems = snap?.documents?.map { it.id to (it.getString("title") ?: "Диалог") } ?: emptyList()
            }
        onDispose {
            videosListener.remove(); profileListener.remove(); followListener.remove()
            favoriteListener.remove(); historyListener.remove(); notificationsListener.remove(); chatsListener.remove()
        }
    }

    val startChat: (String, String) -> Unit = { targetUid, targetHandle ->
        if (targetUid.isNotBlank() && targetUid != uid) scope.launch {
            try {
                val chatId = listOf(uid, targetUid).sorted().joinToString("_")
                db.collection("chats").document(chatId).set(
                    mapOf("participants" to listOf(uid, targetUid), "updatedAt" to FieldValue.serverTimestamp()),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
                db.collection("users").document(uid).collection("chats").document(chatId).set(
                    mapOf("title" to "@$targetHandle", "otherUid" to targetUid, "at" to FieldValue.serverTimestamp()),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
                db.collection("users").document(targetUid).collection("chats").document(chatId).set(
                    mapOf("title" to "@${profile.handle}", "otherUid" to uid, "at" to FieldValue.serverTimestamp()),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
                selectedChat = chatId
                selectedChatName = "@$targetHandle"
                page = "chat"
            } catch (e: Exception) { status = "Не удалось открыть диалог: ${e.localizedMessage}" }
        }
    }

    val visiblePosts = when (page) {
        "favorites" -> posts.filter { favoriteIds.contains(it.id) }
        "history" -> historyIds.mapNotNull { id -> posts.find { it.id == id } }
        "following" -> posts.filter { followingIds.contains(it.uid) }
        "search" -> posts.filter { it.title.contains(search, true) || it.handle.contains(search, true) }
        else -> posts
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent, onBackground = Color.White, onSurface = Color.White)) {
        if (uid.isBlank() || auth.currentUser == null || showAuth) {
            AuthScreen(
                status = status,
                onLogin = { email, password -> scope.launch {
                    try { auth.signInWithEmailAndPassword(email.trim(), password).await(); page = "home"; showAuth = false; status = "" }
                    catch (e: Exception) { status = "Не удалось войти: ${e.localizedMessage}" }
                } },
                onRegister = { name, email, password -> scope.launch {
                    try {
                        val existing = auth.currentUser
                        val result = if (existing?.isAnonymous == true) {
                            existing.linkWithCredential(EmailAuthProvider.getCredential(email.trim(), password)).await()
                        } else auth.createUserWithEmailAndPassword(email.trim(), password).await()
                        result.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build())?.await()
                        val newUid = result.user?.uid ?: error("Аккаунт не создан")
                        db.collection("users").document(newUid).set(mapOf(
                            "name" to name.trim(), "handle" to "user_${newUid.take(6)}", "bio" to "",
                            "created" to FieldValue.serverTimestamp()
                        ), com.google.firebase.firestore.SetOptions.merge()).await()
                        page = "home"; showAuth = false; isSignedIn = true; status = ""
                    } catch (e: Exception) { status = "Не удалось зарегистрироваться: ${e.localizedMessage}" }
                } },
                onGoogle = {
                    val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
                    if (clientId.isBlank()) status = "Добавь PIRTOK_GOOGLE_WEB_CLIENT_ID в GitHub Secrets и включи Google в Firebase"
                    else {
                        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestEmail().requestIdToken(clientId).build()
                        googleLauncher.launch(GoogleSignIn.getClient(context, options).signInIntent)
                    }
                },
                onGuest = { scope.launch { try { auth.signInAnonymously().await() } catch (e: Exception) { status = e.localizedMessage ?: "Ошибка входа" } } }
            )
        } else {
            Scaffold(
                containerColor = Ink,
                topBar = {
                    CenterAlignedTopAppBar(
                        title = { Text(if (page == "chat") selectedChatName else "Pirtok", fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp) },
                        navigationIcon = { if (page == "chat") TextButton(onClick = { page = "messages"; selectedChat = "" }) { Text("Назад") } },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Ink, titleContentColor = Color.White),
                        actions = {
                            if (page == "home" || page == "following") {
                                TextButton(onClick = { page = "home" }) { Text("Для вас", color = if (page == "home") Accent else Muted) }
                                TextButton(onClick = { page = "following" }) { Text("Подписки", color = if (page == "following") Accent else Muted) }
                            } else Text("3.1", color = Accent, modifier = Modifier.padding(end = 18.dp))
                        }
                    )
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (page) {
                        "home", "following", "favorites", "history" -> Feed(visiblePosts, uid, status, db, Modifier.fillMaxSize(), profile.handle,
                            onProfile = { page = "profile" }, onMessage = startChat)
                        "search" -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Найти видео или автора") }, singleLine = true)
                            Spacer(Modifier.height(8.dp))
                            Feed(visiblePosts, uid, status, db, Modifier.weight(1f), profile.handle, onProfile = { page = "profile" }, onMessage = startChat)
                        }
                        "profile" -> ProfileScreen(profile, posts.filter { it.uid == uid }, uid, onSave = { updated ->
                            scope.launch {
                                try {
                                    db.collection("users").document(uid).set(mapOf(
                                        "name" to updated.name, "handle" to updated.handle.removePrefix("@"),
                                        "bio" to updated.bio, "avatarUrl" to updated.avatarUrl, "coverColor" to updated.coverColor
                                    ), com.google.firebase.firestore.SetOptions.merge()).await()
                                    profile = updated.copy(handle = updated.handle.removePrefix("@"))
                                    status = "Профиль сохранён"
                                } catch (e: Exception) { status = "Ошибка сохранения: ${e.localizedMessage}" }
                            }
                        }, onAvatar = { avatarPicker.launch("image/*") },
                            onFavorites = { page = "favorites" }, onHistory = { page = "history" },
                            onMessages = { page = "messages" }, onSettings = { page = "settings" },
                            modifier = Modifier.fillMaxSize())
                        "notifications" -> SimpleListScreen("Уведомления", notificationItems.map { it.second }, Modifier.fillMaxSize())
                        "messages" -> MessagesScreen(chatItems, onOpen = { id, title -> selectedChat = id; selectedChatName = title; page = "chat" }, modifier = Modifier.fillMaxSize())
                        "chat" -> ChatScreen(uid, selectedChat, selectedChatName, db, Modifier.fillMaxSize())
                        "settings" -> SettingsScreen(status, isSignedIn, onLogout = {
                            auth.signOut(); GoogleSignIn.getClient(context, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
                            uid = ""; page = "home"
                        }, onGuestUpgrade = { showAuth = true }, modifier = Modifier.fillMaxSize())
                        else -> Feed(posts, uid, status, db, Modifier.fillMaxSize(), profile.handle, onProfile = { page = "profile" }, onMessage = startChat)
                    }
                    if (page != "chat") FloatingBar(page, onSelect = { next ->
                        when (next) {
                            "upload" -> videoPicker.launch("video/*")
                            else -> page = next
                        }
                    }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
                    if (status.isNotBlank() && page != "home" && page != "following") {
                        Text(status, color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopCenter).padding(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthScreen(
    status: String,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onGoogle: () -> Unit,
    onGuest: () -> Unit
) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Ink).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Pirtok", fontSize = 38.sp, fontWeight = FontWeight.Black, color = Accent)
        Text(if (register) "Создать аккаунт" else "С возвращением", fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
        if (register) OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Пароль") }, singleLine = true)
        Spacer(Modifier.height(14.dp))
        Button(onClick = { if (register) onRegister(name, email, password) else onLogin(email, password) }, Modifier.fillMaxWidth(),
            enabled = email.contains("@") && password.length >= 6 && (!register || name.isNotBlank())) {
            Text(if (register) "Зарегистрироваться" else "Войти")
        }
        OutlinedButton(onClick = { register = !register }, Modifier.fillMaxWidth()) {
            Text(if (register) "Уже есть аккаунт? Войти" else "Создать аккаунт")
        }
        OutlinedButton(onClick = onGoogle, Modifier.fillMaxWidth()) { Text("Продолжить с Google") }
        TextButton(onClick = onGuest, Modifier.align(Alignment.CenterHorizontally)) { Text("Продолжить как гость") }
        if (status.isNotBlank()) Text(status, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Text("Пароль должен содержать не менее 6 символов.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun FloatingBar(page: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(
        Triple("home", Icons.Default.Home, "Лента"),
        Triple("search", Icons.Default.Search, "Поиск"),
        Triple("upload", Icons.Default.Add, "Создать"),
        Triple("notifications", Icons.Default.Notifications, "Оповещения"),
        Triple("profile", Icons.Default.Person, "Профиль")
    )
    Row(modifier.height(58.dp).clip(RoundedCornerShape(30.dp)).background(Panel.copy(alpha = .96f))
        .padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (key, icon, label) ->
            val selected = page == key || (key == "home" && page in listOf("following", "favorites", "history"))
            Column(Modifier.width(54.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                .background(if (selected) Accent.copy(alpha = .16f) else Color.Transparent)
                .clickable { onSelect(key) }.padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Icon(icon, contentDescription = label, tint = if (selected) Accent else Color.White, modifier = Modifier.size(20.dp))
                Text(label, fontSize = 8.sp, color = if (selected) Accent else Muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Feed(
    posts: List<VideoPost>, uid: String, status: String, db: FirebaseFirestore,
    modifier: Modifier = Modifier, myHandle: String, onProfile: () -> Unit, onMessage: (String, String) -> Unit
) {
    if (posts.isEmpty()) Box(modifier, contentAlignment = Alignment.Center) {
        Text(status.ifBlank { "Видео не найдены" }, color = Muted)
    } else {
        val pagerState = rememberPagerState(pageCount = { posts.size })
        VerticalPager(state = pagerState, modifier = modifier.fillMaxSize()) { index ->
            VideoCard(posts[index], uid, db, Modifier.fillMaxSize(), pagerState.currentPage == index, myHandle, onProfile, onMessage)
        }
    }
}

@Composable
private fun VideoCard(
    post: VideoPost, uid: String, db: FirebaseFirestore, modifier: Modifier = Modifier,
    isActive: Boolean = true, myHandle: String, onProfile: () -> Unit, onMessage: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(post.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(post.url))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = false
        }
    }
    var position by remember(post.id) { mutableFloatStateOf(0f) }
    var duration by remember(post.id) { mutableFloatStateOf(1f) }
    LaunchedEffect(isActive) {
        player.playWhenReady = isActive
        if (isActive) {
            player.play()
            while (true) {
                position = player.currentPosition.toFloat()
                duration = player.duration.takeIf { it > 0 }?.toFloat() ?: 1f
                delay(400)
            }
        } else player.pause()
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(isActive, post.id, uid) {
        if (isActive && uid.isNotBlank()) {
            runCatching {
                db.collection("users").document(uid).collection("history").document(post.id)
                    .set(mapOf("at" to FieldValue.serverTimestamp(), "videoId" to post.id))
            }
        }
    }
    var liked by remember(post.id) { mutableStateOf(false) }
    var saved by remember(post.id) { mutableStateOf(false) }
    var following by remember(post.uid) { mutableStateOf(false) }
    var likeCount by remember(post.id) { mutableIntStateOf(0) }
    var showComments by remember(post.id) { mutableStateOf(false) }
    DisposableEffect(post.id, uid) {
        val likes = db.collection("videos").document(post.id).collection("likes")
        val mine = likes.document(uid).addSnapshotListener { snap, _ -> liked = snap?.exists() == true }
        val count = likes.addSnapshotListener { snap, _ -> likeCount = snap?.size() ?: 0 }
        val fav = db.collection("users").document(uid).collection("favorites").document(post.id)
            .addSnapshotListener { snap, _ -> saved = snap?.exists() == true }
        val follow = if (post.uid.isNotBlank() && post.uid != uid) {
            db.collection("users").document(uid).collection("following").document(post.uid)
                .addSnapshotListener { snap, _ -> following = snap?.exists() == true }
        } else null
        onDispose { mine.remove(); count.remove(); fav.remove(); follow?.remove() }
    }
    Box(modifier.background(Color.Black)) {
        AndroidView(factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
                setOnClickListener { if (player.isPlaying) player.pause() else player.play() }
            }
        }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .background(Color.Black.copy(alpha = .55f)).padding(start = 16.dp, end = 82.dp, top = 12.dp, bottom = 100.dp)) {
            Text("@${post.handle}", fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.clickable { onProfile() })
            Text(post.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Slider(value = position.coerceIn(0f, duration.coerceAtLeast(1f)), onValueChange = {
                position = it
                player.seekTo(it.toLong())
            }, valueRange = 0f..duration.coerceAtLeast(1f), modifier = Modifier.fillMaxWidth().height(28.dp))
            Text("${formatTime(position.toLong())} / ${formatTime(duration.toLong())}", color = Color.White.copy(alpha = .8f), fontSize = 10.sp)
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp, bottom = 82.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FilledTonalIconButton(onClick = {
                val ref = db.collection("videos").document(post.id).collection("likes").document(uid)
                scope.launch {
                    if (liked) ref.delete() else {
                        ref.set(mapOf("at" to FieldValue.serverTimestamp()))
                        if (post.uid.isNotBlank() && post.uid != uid) createNotification(db, post.uid, uid, "Ваше видео понравилось пользователю @${myHandle}")
                    }
                }
            }, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Black.copy(alpha = .5f),
                contentColor = if (liked) Color(0xFFFF5B78) else Color.White)) { Icon(Icons.Default.Favorite, null) }
            Text(likeCount.toString(), color = Color.White, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            FilledTonalIconButton(onClick = { showComments = true }) { Icon(Icons.Default.Chat, null) }
            Spacer(Modifier.height(10.dp))
            FilledTonalIconButton(onClick = {
                val ref = db.collection("users").document(uid).collection("favorites").document(post.id)
                scope.launch { if (saved) ref.delete() else ref.set(mapOf("at" to FieldValue.serverTimestamp(), "videoId" to post.id)) }
            }, colors = IconButtonDefaults.filledTonalIconButtonColors(contentColor = if (saved) Accent else Color.White)) {
                Icon(Icons.Default.Bookmark, null)
            }
            if (post.uid.isNotBlank() && post.uid != uid) {
                Spacer(Modifier.height(8.dp))
                FilledTonalIconButton(onClick = {
                    val ref = db.collection("users").document(uid).collection("following").document(post.uid)
                    scope.launch {
                        if (following) ref.delete() else {
                            ref.set(mapOf("at" to FieldValue.serverTimestamp()))
                            createNotification(db, post.uid, uid, "На вас подписался пользователь @$myHandle")
                        }
                    }
                }, colors = IconButtonDefaults.filledTonalIconButtonColors(contentColor = if (following) Accent else Color.White)) {
                    Icon(if (following) Icons.Default.PersonRemove else Icons.Default.PersonAdd, contentDescription = "Подписка")
                }
                Spacer(Modifier.height(8.dp))
                Spacer(Modifier.height(8.dp))
                FilledTonalIconButton(onClick = { onMessage(post.uid, post.handle) }) {
                    Icon(Icons.Default.Send, contentDescription = "Написать автору")
                }
            }
        }
    }
    if (showComments) CommentsDialog(post, uid, db, onClose = { showComments = false })
}

private fun formatTime(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@Composable
private fun CommentsDialog(post: VideoPost, uid: String, db: FirebaseFirestore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    DisposableEffect(post.id) {
        val listener = db.collection("videos").document(post.id).collection("comments")
            .orderBy("created", Query.Direction.ASCENDING).limit(100).addSnapshotListener { snap, _ ->
                comments = snap?.documents?.map { CommentItem(it.id, it.getString("uid") ?: "",
                    it.getString("name") ?: "Пользователь", it.getString("text") ?: "") } ?: emptyList()
            }
        onDispose { listener.remove() }
    }
    AlertDialog(onDismissRequest = onClose, title = { Text("Комментарии") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(comments) { comment ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(comment.name, color = Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(comment.text, color = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text("Написать комментарий") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val message = text.trim()
                if (message.isNotEmpty() && uid.isNotBlank()) scope.launch {
                    try {
                        db.collection("videos").document(post.id).collection("comments").add(mapOf(
                            "uid" to uid, "name" to (FirebaseAuth.getInstance().currentUser?.displayName ?: "Пользователь"),
                            "text" to message.take(200), "created" to FieldValue.serverTimestamp()
                        )).await()
                        if (post.uid != uid) createNotification(db, post.uid, uid, "Новое сообщение к вашему видео")
                        text = ""
                    } catch (_: Exception) { }
                }
            }) { Text("Отправить") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}

@Composable
private fun ProfileScreen(
    profile: UserProfile, ownPosts: List<VideoPost>, uid: String,
    onSave: (UserProfile) -> Unit, onAvatar: () -> Unit,
    onFavorites: () -> Unit, onHistory: () -> Unit, onMessages: () -> Unit, onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var handle by remember(profile.handle) { mutableStateOf(profile.handle) }
    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
    var coverColor by remember(profile.coverColor) { mutableLongStateOf(profile.coverColor) }
    Column(modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp)) {
        Text("Мой профиль", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (profile.avatarUrl.isNotBlank()) AsyncImage(model = profile.avatarUrl, contentDescription = "Аватар",
                    modifier = Modifier.size(92.dp).clip(CircleShape))
                else Box(Modifier.size(92.dp).background(Accent.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, null, tint = Accent, modifier = Modifier.size(46.dp))
                }
                TextButton(onClick = onAvatar) { Text("Изменить фото") }
            }
        }
        Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(Color(coverColor))) {
            Text("Обложка профиля", Modifier.align(Alignment.Center), color = Color.White, fontWeight = FontWeight.Bold)
        }
        Text("Цвет обложки", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(0xFF15343B, 0xFF26365F, 0xFF512E5F, 0xFF68452D, 0xFF30343B).forEach { color ->
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(color)).clickable { coverColor = color })
            }
        }
        Text("Настройка профиля", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(handle, { handle = it }, Modifier.fillMaxWidth(), label = { Text("Имя пользователя") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(bio, { bio = it }, Modifier.fillMaxWidth(), label = { Text("О себе") }, minLines = 3)
        Button(onClick = { onSave(profile.copy(name = name.trim(), handle = handle.trim().removePrefix("@"), bio = bio.trim(), coverColor = coverColor)) },
            Modifier.fillMaxWidth().padding(top = 12.dp), enabled = name.isNotBlank() && handle.isNotBlank()) { Text("Сохранить профиль") }
        Spacer(Modifier.height(20.dp))
        Text("@${profile.handle}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("${ownPosts.size} видео · ID: ${uid.take(8)}", color = Muted)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onFavorites, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Bookmark, null); Text("Избранное") }
            OutlinedButton(onClick = onHistory, modifier = Modifier.weight(1f)) { Icon(Icons.Default.History, null); Text("История") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onMessages, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Chat, null); Text("Сообщения") }
            OutlinedButton(onClick = onSettings, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Settings, null); Text("Настройки") }
        }
        ownPosts.forEach { Text(it.title, color = Color.White, modifier = Modifier.padding(vertical = 6.dp)) }
    }
}

@Composable
private fun SimpleListScreen(title: String, rows: List<String>, modifier: Modifier = Modifier) {
    Column(modifier.padding(18.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        if (rows.isEmpty()) Text("Пока ничего нет", color = Muted, modifier = Modifier.padding(top = 20.dp))
        else LazyColumn { items(rows) { Text(it, Modifier.fillMaxWidth().padding(vertical = 12.dp), color = Color.White) } }
    }
}

@Composable
private fun MessagesScreen(chats: List<Pair<String, String>>, onOpen: (String, String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(18.dp)) {
        Text("Сообщения", fontSize = 25.sp, fontWeight = FontWeight.Bold)
        if (chats.isEmpty()) Text("Диалогов пока нет. Начать переписку можно из профиля автора.", color = Muted, modifier = Modifier.padding(top = 20.dp))
        LazyColumn { items(chats) { (id, title) ->
            Text(title, Modifier.fillMaxWidth().clickable { onOpen(id, title) }.padding(vertical = 14.dp), color = Color.White)
            HorizontalDivider(color = Panel)
        } }
    }
}

@Composable
private fun ChatScreen(uid: String, chatId: String, title: String, db: FirebaseFirestore, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    DisposableEffect(chatId) {
        if (chatId.isBlank()) return@DisposableEffect onDispose { }
        val listener = db.collection("chats").document(chatId).collection("messages")
            .orderBy("at", Query.Direction.ASCENDING).limit(200).addSnapshotListener { snap, _ ->
                messages = snap?.documents?.map { (it.getString("uid") ?: "") to (it.getString("text") ?: "") } ?: emptyList()
            }
        onDispose { listener.remove() }
    }
    Column(modifier.padding(14.dp)) {
        LazyColumn(Modifier.weight(1f), reverseLayout = false) {
            items(messages) { (sender, message) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (sender == uid) Arrangement.End else Arrangement.Start) {
                    Text(message, Modifier.padding(5.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (sender == uid) Accent.copy(alpha = .2f) else Panel).padding(10.dp), color = Color.White)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("Сообщение") })
            IconButton(onClick = {
                val value = draft.trim()
                if (value.isNotEmpty() && chatId.isNotBlank()) scope.launch {
                    try {
                        db.collection("chats").document(chatId).collection("messages").add(mapOf(
                            "uid" to uid, "text" to value.take(2000), "at" to FieldValue.serverTimestamp()
                        )).await()
                        draft = ""
                    } catch (_: Exception) { }
                }
            }) { Icon(Icons.Default.Add, null, tint = Accent) }
        }
    }
}

@Composable
private fun SettingsScreen(status: String, signedIn: Boolean, onLogout: () -> Unit, onGuestUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(20.dp)) {
        Text("Настройки", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Аккаунт: ${if (signedIn) "авторизован" else "гостевой"}", color = Muted, modifier = Modifier.padding(top = 12.dp))
        Text("Подключение: ${status.ifBlank { "активно" }}", color = Muted, modifier = Modifier.padding(top = 8.dp))
        Text("Видео: перемотка, автоповтор и пауза вне экрана", modifier = Modifier.padding(top = 16.dp))
        Text("Данные аккаунта хранятся в Firebase", color = Muted, modifier = Modifier.padding(top = 8.dp))
        if (!signedIn) OutlinedButton(onClick = onGuestUpgrade, Modifier.fillMaxWidth().padding(top = 20.dp)) { Text("Привязать аккаунт") }
        Button(onClick = onLogout, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Выйти из аккаунта") }
    }
}

private suspend fun createNotification(db: FirebaseFirestore, targetUid: String, fromUid: String, text: String) {
    if (targetUid.isBlank()) return
    db.collection("users").document(targetUid).collection("notifications").add(mapOf(
        "text" to text, "fromUid" to fromUid, "at" to FieldValue.serverTimestamp(), "read" to false
    )).await()
}

private fun fileName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

private suspend fun uploadToCloudinary(context: Context, uri: Uri, resourceType: String): String = withContext(Dispatchers.IO) {
    val boundary = "Pirtok-" + UUID.randomUUID().toString()
    val connection = (URL("https://api.cloudinary.com/v1_1/nmbku0wd/$resourceType/upload").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; doOutput = true; connectTimeout = 30000; readTimeout = 120000
        setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
    }
    connection.outputStream.use { output ->
        fun field(name: String, value: String) {
            output.write(("--" + boundary + "\r\n").toByteArray())
            output.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").toByteArray())
            output.write(value.toByteArray()); output.write("\r\n".toByteArray())
        }
        field("upload_preset", "pirtok")
        output.write(("--" + boundary + "\r\n").toByteArray())
        val mime = context.contentResolver.getType(uri) ?: if (resourceType == "image") "image/jpeg" else "video/mp4"
        output.write(("Content-Disposition: form-data; name=\"file\"; filename=\"upload\"\r\n").toByteArray())
        output.write(("Content-Type: $mime\r\n\r\n").toByteArray())
        context.contentResolver.openInputStream(uri)?.use { it.copyTo(output) } ?: error("Не удалось прочитать файл")
        output.write(("\r\n--" + boundary + "--\r\n").toByteArray())
    }
    val response = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream).bufferedReader().use { it.readText() }
    if (connection.responseCode !in 200..299) {
        val message = runCatching { JSONObject(response).optJSONObject("error")?.optString("message") }.getOrNull()
        error(message ?: "Cloudinary HTTP " + connection.responseCode)
    }
    JSONObject(response).getString("secure_url")
}
