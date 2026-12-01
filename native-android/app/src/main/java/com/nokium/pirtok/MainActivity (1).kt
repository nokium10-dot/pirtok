package com.nokium.pirtok

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
    val handle: String, val created: Long = 0L, val views: Long = 0L, val pinned: Boolean = false
)
private data class UserProfile(
    val name: String = "Пользователь",
    val handle: String = "user",
    val bio: String = "",
    val avatarUrl: String = "",
    val coverColor: Long = 0xFF15343B
)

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
        Prefs.load(this)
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

    var pendingVideo by remember { mutableStateOf<Uri?>(null) }
    var authorUid by remember { mutableStateOf("") }
    var watchIndex by remember { mutableIntStateOf(0) }
    var watchIds by remember { mutableStateOf(emptyList<String>()) }
    var watchBack by remember { mutableStateOf("profile") }
    var trendIds by remember { mutableStateOf(emptyList<String>()) }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pendingVideo = uri
    }
    val publish: (Uri, String) -> Unit = { uri, caption ->
        if (uid.isNotBlank() && !uploadBusy) scope.launch {
            uploadBusy = true
            status = "Загружаем видео…"
            try {
                val uploadedUrl = uploadToCloudinary(context, uri, "video")
                db.collection("videos").add(
                    mapOf("url" to uploadedUrl, "title" to caption.ifBlank { fileName(context, uri) ?: "Видео" }.take(180),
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
                            data["handle"] as? String ?: "user", (data["created"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L,
                            (data["views"] as? Number)?.toLong() ?: 0L, data["pinned"] as? Boolean ?: false)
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

    val openAuthor: (VideoPost) -> Unit = { post ->
        if (post.uid == uid) page = "profile" else { authorUid = post.uid; page = "author" }
    }
    val blockedIds = userIds(db, uid, "blocked")
    val myReposts = userIds(db, uid, "reposts")
    val allowed = posts.filter { it.uid !in blockedIds }
    val shown = allowed.filter { it.id !in Prefs.hidden }
    fun videosOf(owner: String) = allowed.filter { it.uid == owner }.sortedByDescending { it.pinned }
    val watch: (List<VideoPost>, Int) -> Unit = { list, index ->
        watchIds = list.map { it.id }; watchIndex = index; watchBack = page; page = "watch"
    }
    val openTag: (String) -> Unit = { search = it; page = "search" }
    BackHandler(enabled = page != "home") {
        page = when (page) { "chat" -> "messages"; "watch" -> watchBack; else -> "home" }
    }

    val visiblePosts = when (page) {
        "favorites" -> shown.filter { favoriteIds.contains(it.id) }
        "history" -> historyIds.mapNotNull { id -> posts.find { it.id == id } }
        "trending" -> trendIds.mapNotNull { id -> shown.find { it.id == id } }
        "following" -> shown.filter { followingIds.contains(it.uid) }
        "search" -> shown.filter { it.title.contains(search, true) || it.handle.contains(search, true) }
        else -> shown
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
                bottomBar = {
                    if (page != "chat") BottomBar(page) { next ->
                        if (next == "upload") videoPicker.launch("video/*") else page = next
                    }
                },
                topBar = {
                    CenterAlignedTopAppBar(
                        title = { Text(if (page == "chat") selectedChatName else "Pirtok", fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp) },
                        navigationIcon = { if (page == "chat") TextButton(onClick = { page = "messages"; selectedChat = "" }) { Text("Назад") } },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Ink, titleContentColor = Color.White),
                        actions = {
                            if (page == "home" || page == "following" || page == "trending") {
                                TextButton(onClick = {
                                    trendIds = shown.sortedByDescending { it.views }.map { it.id }; page = "trending"
                                }) { Text("Тренды", color = if (page == "trending") Accent else Muted) }
                                TextButton(onClick = { page = "home" }) { Text("Для вас", color = if (page == "home") Accent else Muted) }
                                TextButton(onClick = { page = "following" }) { Text("Подписки", color = if (page == "following") Accent else Muted) }
                            }
                        }
                    )
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (page) {
                        "home", "following", "trending", "favorites", "history" -> key(page) { Feed(visiblePosts, uid, status, db, Modifier.fillMaxSize(), profile.handle,
                            onProfile = openAuthor, onMessage = startChat, onTag = openTag) }
                        "author" -> {
                            val list = videosOf(authorUid)
                            val repostIds = userIds(db, authorUid, "reposts")
                            val reposted = allowed.filter { it.id in repostIds }
                            val handle = list.firstOrNull()?.handle ?: "user"
                            AuthorScreen(list.map { it.url }, reposted.map { it.url }, authorUid != uid, authorUid in followingIds,
                                header = { UserHeader(db, authorUid, handle) },
                                onFollow = { scope.launch { runCatching { setFollow(db, uid, authorUid, authorUid !in followingIds) } } },
                                onMessage = { startChat(authorUid, handle) },
                                onBlock = {
                                    db.collection("users").document(uid).collection("blocked").document(authorUid)
                                        .set(mapOf("at" to FieldValue.serverTimestamp()))
                                    page = "home"
                                },
                                onBack = { page = "home" },
                                onOpen = { index, fromReposts -> watch(if (fromReposts) reposted else list, index) })
                        }
                        "watch" -> Feed(watchIds.mapNotNull { id -> allowed.find { it.id == id } }, uid, status, db, Modifier.fillMaxSize(),
                            profile.handle, onProfile = openAuthor, onMessage = startChat, initialPage = watchIndex, onTag = openTag)
                        "profile" -> ProfileScreen(profile, videosOf(uid), allowed.filter { it.id in myReposts }, db, uid, onSave = { updated ->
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
                            onOpenVideo = watch,
                            modifier = Modifier.fillMaxSize())
                        "notifications" -> SimpleListScreen("Уведомления", notificationItems.map { it.second }, Modifier.fillMaxSize())
                        "messages" -> MessagesScreen(chatItems, onOpen = { id, title -> selectedChat = id; selectedChatName = title; page = "chat" }, modifier = Modifier.fillMaxSize())
                        "chat" -> ChatScreen(uid, selectedChat, selectedChatName, db, Modifier.fillMaxSize())
                        "settings" -> SettingsScreen(status, isSignedIn, blockedCount = blockedIds.size, onUnblock = {
                            blockedIds.forEach { db.collection("users").document(uid).collection("blocked").document(it).delete() }
                        }, onLogout = {
                            auth.signOut(); GoogleSignIn.getClient(context, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
                            uid = ""; page = "home"
                        }, onGuestUpgrade = { showAuth = true }, modifier = Modifier.fillMaxSize())
                        else -> Feed(posts, uid, status, db, Modifier.fillMaxSize(), profile.handle, onProfile = openAuthor, onMessage = startChat)
                    }
                    if (status.isNotBlank() && page != "home" && page != "following" && page != "trending") {
                        Text(status, color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopCenter).padding(8.dp))
                    }
                }
            }
        }
        pendingVideo?.let { uri ->
            CaptionDialog(onPublish = { pendingVideo = null; publish(uri, it) }, onCancel = { pendingVideo = null })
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
private fun BottomBar(page: String, onSelect: (String) -> Unit) {
    val items = listOf(
        Triple("home", Icons.Default.Home, "Лента"),
        Triple("search", Icons.Default.Search, "Поиск"),
        Triple("upload", Icons.Default.Add, "Создать"),
        Triple("notifications", Icons.Default.Notifications, "Входящие"),
        Triple("profile", Icons.Default.Person, "Профиль")
    )
    Row(Modifier.fillMaxWidth().background(Ink).navigationBarsPadding().height(52.dp),
        verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (key, icon, label) ->
            val selected = page == key || (key == "home" && page in listOf("following", "trending", "favorites", "history"))
            Column(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(key) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (key == "upload") Box(Modifier.size(44.dp, 30.dp).clip(RoundedCornerShape(10.dp)).background(Color.White),
                    contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, tint = Ink) }
                else {
                    Icon(icon, contentDescription = label, tint = if (selected) Color.White else Muted, modifier = Modifier.size(24.dp))
                    Text(label, fontSize = 10.sp, color = if (selected) Color.White else Muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Feed(
    posts: List<VideoPost>, uid: String, status: String, db: FirebaseFirestore,
    modifier: Modifier = Modifier, myHandle: String, onProfile: (VideoPost) -> Unit, onMessage: (String, String) -> Unit,
    initialPage: Int = 0, onTag: (String) -> Unit = {}
) {
    if (posts.isEmpty()) Box(modifier, contentAlignment = Alignment.Center) {
        Text(status.ifBlank { "Видео не найдены" }, color = Muted)
    } else {
        val pagerState = rememberPagerState(initialPage = initialPage.coerceIn(0, posts.lastIndex), pageCount = { posts.size })
        val scope = rememberCoroutineScope()
        VerticalPager(state = pagerState, modifier = modifier.fillMaxSize(), beyondViewportPageCount = 1,
            key = { posts[it].id }) { index ->
            VideoCard(posts[index], uid, db, Modifier.fillMaxSize(), pagerState.currentPage == index, myHandle, onProfile, onMessage,
                onTag = onTag, onEnded = { if (index < posts.lastIndex) scope.launch { pagerState.animateScrollToPage(index + 1) } })
        }
    }
}

@Composable
private fun VideoCard(
    post: VideoPost, uid: String, db: FirebaseFirestore, modifier: Modifier = Modifier,
    isActive: Boolean = true, myHandle: String, onProfile: (VideoPost) -> Unit, onMessage: (String, String) -> Unit,
    onEnded: () -> Unit = {}, onTag: (String) -> Unit = {}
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
    var fast by remember(post.id) { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) resumed = false
            if (event == Lifecycle.Event.ON_RESUME) resumed = true
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(isActive, resumed, player) {
        if (isActive && resumed) {
            player.play()
            while (true) {
                position = player.currentPosition.toFloat()
                duration = player.duration.takeIf { it > 0 }?.toFloat() ?: 1f
                delay(100)
            }
        } else player.pause()
    }
    LaunchedEffect(player, Prefs.speed, Prefs.muted, Prefs.autoScroll, fast) {
        player.setPlaybackSpeed(if (fast) 2f else Prefs.speed)
        player.volume = if (Prefs.muted) 0f else 1f
        player.repeatMode = if (Prefs.autoScroll) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
    }
    val ended by rememberUpdatedState(onEnded)
    val active by rememberUpdatedState(isActive)
    LaunchedEffect(isActive) {
        if (isActive && player.playbackState == Player.STATE_ENDED) player.seekTo(0)
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && active) ended()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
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
    val reposted = post.id in userIds(db, uid, "reposts")
    var showMore by remember(post.id) { mutableStateOf(false) }
    var showReport by remember(post.id) { mutableStateOf(false) }
    LaunchedEffect(isActive, post.id) {
        if (isActive && post.id !in Prefs.viewed) {
            delay(2000)
            Prefs.viewed.add(post.id)
            db.collection("videos").document(post.id).update("views", FieldValue.increment(1))
        }
    }
    var commentCount by remember(post.id) { mutableIntStateOf(0) }
    var heart by remember(post.id) { mutableStateOf(false) }
    var confirmDelete by remember(post.id) { mutableStateOf(false) }
    LaunchedEffect(heart) { if (heart) { delay(600); heart = false } }
    val toggleLike: () -> Unit = {
        val ref = db.collection("videos").document(post.id).collection("likes").document(uid)
        scope.launch {
            runCatching {
                if (liked) ref.delete().await() else {
                    ref.set(mapOf("at" to FieldValue.serverTimestamp())).await()
                    if (post.uid.isNotBlank() && post.uid != uid) createNotification(db, post.uid, uid, "Ваше видео понравилось пользователю @$myHandle")
                }
            }
        }
    }
    val doubleTap by rememberUpdatedState({ heart = true; if (!liked) toggleLike() })
    DisposableEffect(post.id) {
        val listener = db.collection("videos").document(post.id).collection("comments")
            .addSnapshotListener { snap, _ -> commentCount = snap?.size() ?: 0 }
        onDispose { listener.remove() }
    }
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
            }
        }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().pointerInput(player) {
            detectTapGestures(
                onTap = { if (player.isPlaying) player.pause() else player.play() },
                onDoubleTap = { doubleTap() },
                onLongPress = { fast = true },
                onPress = { tryAwaitRelease(); fast = false }
            )
        })
        AnimatedVisibility(heart, Modifier.align(Alignment.Center), enter = scaleIn(), exit = fadeOut()) {
            Icon(Icons.Default.Favorite, null, tint = Color(0xFFFF3B5C), modifier = Modifier.size(110.dp))
        }
        if (fast) Text("2× ▶▶", color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp))
        if (!Prefs.cleanScreen) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 70.dp, bottom = 20.dp)) {
                Text("@${post.handle}", fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.clickable { onProfile(post) })
                Text(post.title, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Hashtags(post.title, onTag)
                Text((if (post.pinned) "📌 " else "") + "▶ ${post.views}", color = Color.White.copy(alpha = .75f), fontSize = 11.sp)
            }
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (post.uid.isNotBlank() && post.uid != uid) {
                    SideAction(if (following) Icons.Default.PersonRemove else Icons.Default.PersonAdd, "", if (following) Accent else Color.White) {
                        scope.launch {
                            runCatching {
                                val follow = !following
                                setFollow(db, uid, post.uid, follow)
                                if (follow) createNotification(db, post.uid, uid, "На вас подписался пользователь @$myHandle")
                            }
                        }
                    }
                }
                SideAction(Icons.Default.Favorite, likeCount.toString(), if (liked) Color(0xFFFF3B5C) else Color.White, toggleLike)
                SideAction(Icons.Default.Chat, commentCount.toString()) { showComments = true }
                SideAction(Icons.Default.Bookmark, "", if (saved) Color(0xFFFFD54F) else Color.White) {
                    val ref = db.collection("users").document(uid).collection("favorites").document(post.id)
                    if (saved) ref.delete() else ref.set(mapOf("at" to FieldValue.serverTimestamp(), "videoId" to post.id))
                }
                SideAction(Icons.Default.Repeat, "", if (reposted) Accent else Color.White) {
                    val ref = db.collection("users").document(uid).collection("reposts").document(post.id)
                    if (reposted) ref.delete() else ref.set(mapOf("at" to FieldValue.serverTimestamp()))
                }
                SideAction(Icons.Default.Share, "") { shareVideo(context, post.url) }
                SideAction(Icons.Default.MoreHoriz, "") { showMore = true }
            }
        }
        SeekLine(position / duration.coerceAtLeast(1f), { player.seekTo((it * duration).toLong()) },
            Modifier.align(Alignment.BottomCenter))
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Удалить видео?") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; db.collection("videos").document(post.id).delete() }) { Text("Удалить") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } })
    if (showComments) CommentsSheet(post.id, post.uid, uid, db) { showComments = false }
    if (showReport) ReportDialog(db, uid, post.id, post.uid) { showReport = false }
    if (showMore) {
        val actions = mutableListOf<Pair<String, () -> Unit>>("Скачать видео" to { downloadVideo(context, post.url, post.id) })
        if (post.uid == uid) {
            actions.add((if (post.pinned) "Открепить" else "Закрепить в профиле") to {
                db.collection("videos").document(post.id).update("pinned", !post.pinned); Unit
            })
            actions.add("Удалить видео" to { confirmDelete = true })
        } else {
            if (post.uid.isNotBlank()) actions.add("Написать автору" to { onMessage(post.uid, post.handle) })
            actions.add("Не интересно" to { Prefs.hidden = Prefs.hidden + post.id; Prefs.save(context) })
            actions.add("Пожаловаться" to { showReport = true })
            if (post.uid.isNotBlank()) actions.add("Заблокировать автора" to {
                db.collection("users").document(uid).collection("blocked").document(post.uid)
                    .set(mapOf("at" to FieldValue.serverTimestamp())); Unit
            })
        }
        MoreDialog(actions) { showMore = false }
    }
}

@Composable
private fun ProfileScreen(
    profile: UserProfile, ownPosts: List<VideoPost>, reposted: List<VideoPost>, db: FirebaseFirestore, uid: String,
    onSave: (UserProfile) -> Unit, onAvatar: () -> Unit,
    onFavorites: () -> Unit, onHistory: () -> Unit, onMessages: () -> Unit, onSettings: () -> Unit,
    onOpenVideo: (List<VideoPost>, Int) -> Unit, modifier: Modifier = Modifier
) {
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var handle by remember(profile.handle) { mutableStateOf(profile.handle) }
    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
    var coverColor by remember(profile.coverColor) { mutableLongStateOf(profile.coverColor) }
    Column(modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp)) {
        Text("Мой профиль", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        UserHeader(db, uid, profile.handle)
        var showReposts by remember { mutableStateOf(false) }
        val grid = if (showReposts) reposted else ownPosts
        VideoTabs(showReposts) { showReposts = it }
        VideoGrid(grid.map { it.url }, Modifier.fillMaxWidth().height(300.dp)) { onOpenVideo(grid, it) }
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
private fun SettingsScreen(status: String, signedIn: Boolean, blockedCount: Int, onUnblock: () -> Unit, onLogout: () -> Unit, onGuestUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp)) {
        Text("Настройки", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Аккаунт: ${if (signedIn) "авторизован" else "гостевой"}", color = Muted, modifier = Modifier.padding(top = 12.dp))
        Text("Подключение: ${status.ifBlank { "активно" }}", color = Muted, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(12.dp))
        PlaybackSettings { Prefs.save(context) }
        if (blockedCount > 0) TextButton(onClick = onUnblock) { Text("Разблокировать всех ($blockedCount)") }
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
