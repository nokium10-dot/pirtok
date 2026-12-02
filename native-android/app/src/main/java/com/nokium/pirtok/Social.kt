package com.nokium.pirtok

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Подписка пишется сразу в оба списка: мои подписки и подписчики автора. */
internal suspend fun setFollow(db: FirebaseFirestore, uid: String, target: String, follow: Boolean) {
    val mine = db.collection("users").document(uid).collection("following").document(target)
    val theirs = db.collection("users").document(target).collection("followers").document(uid)
    db.runBatch { batch ->
        if (follow) {
            batch.set(mine, mapOf("at" to FieldValue.serverTimestamp()))
            batch.set(theirs, mapOf("at" to FieldValue.serverTimestamp()))
        } else { batch.delete(mine); batch.delete(theirs) }
    }.await()
}

/** Идентификаторы документов в users/{userId}/{name}, обновляются в реальном времени. */
@Composable
internal fun userIds(db: FirebaseFirestore, userId: String, name: String): Set<String> {
    var ids by remember(userId, name) { mutableStateOf(emptySet<String>()) }
    DisposableEffect(userId, name) {
        if (userId.isBlank()) return@DisposableEffect onDispose { }
        val listener = db.collection("users").document(userId).collection(name)
            .addSnapshotListener { snap, _ -> ids = snap?.documents?.map { it.id }?.toSet() ?: emptySet() }
        onDispose { listener.remove() }
    }
    return ids
}

@Composable
internal fun UserHeader(db: FirebaseFirestore, userId: String, fallbackHandle: String, onUser: (String) -> Unit) {
    var name by remember(userId) { mutableStateOf("") }
    var handle by remember(userId) { mutableStateOf("") }
    var bio by remember(userId) { mutableStateOf("") }
    var avatar by remember(userId) { mutableStateOf("") }
    DisposableEffect(userId) {
        val listener = db.collection("users").document(userId).addSnapshotListener { s, _ ->
            name = s?.getString("name") ?: ""; handle = s?.getString("handle") ?: ""
            bio = s?.getString("bio") ?: ""; avatar = s?.getString("avatarUrl") ?: ""
        }
        onDispose { listener.remove() }
    }
    val followers = userIds(db, userId, "followers")
    val following = userIds(db, userId, "following")
    var list by remember(userId) { mutableStateOf("") }
    if (list.isNotEmpty()) UserList(db, list, if (list == "Подписки") following else followers, { list = ""; onUser(it) }) { list = "" }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (avatar.isNotBlank()) AsyncImage(model = avatar, contentDescription = "Аватар", contentScale = ContentScale.Crop,
            modifier = Modifier.size(84.dp).clip(CircleShape))
        else Icon(Icons.Default.Person, null, Modifier.size(72.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name.ifBlank { fallbackHandle }, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            OwnerBadge(db, userId)
        }
        Text("@" + handle.ifBlank { fallbackHandle }, color = Color.Gray)
        Row {
            TextButton(onClick = { list = "Подписки" }) { Text("${following.size} подписок") }
            TextButton(onClick = { list = "Подписчики" }) { Text("${followers.size} подписчиков") }
        }
        if (bio.isNotBlank()) Text(bio, fontSize = 13.sp, maxLines = 3)
    }
}

@Composable
internal fun Hashtags(title: String, onTag: (String) -> Unit) {
    val tags = remember(title) { Regex("#[\\p{L}\\p{N}_]+").findAll(title).map { it.value }.distinct().toList() }
    if (tags.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
        tags.forEach { tag ->
            Text(tag, color = Color(0xFF7FE9FF), fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onTag(tag) }.padding(end = 10.dp, top = 4.dp, bottom = 4.dp))
        }
    }
}

/** Меню «Ещё»: редкие действия, чтобы не загромождать экран кнопками. */
@Composable
internal fun MoreDialog(actions: List<Pair<String, () -> Unit>>, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text("Ещё") },
        text = {
            Column {
                actions.forEach { (label, action) ->
                    TextButton(onClick = { onClose(); action() }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } })
}

@Composable
internal fun ReportDialog(db: FirebaseFirestore, uid: String, videoId: String, authorUid: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val send: (String) -> Unit = { reason ->
        db.collection("reports").add(mapOf("reporterUid" to uid, "videoId" to videoId, "authorUid" to authorUid,
            "reason" to reason, "at" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { Toast.makeText(context, "Жалоба отправлена", Toast.LENGTH_SHORT).show() }
            .addOnFailureListener { Toast.makeText(context, "Не отправлено: проверь правила Firestore", Toast.LENGTH_LONG).show() }
    }
    MoreDialog(listOf("Спам", "Оскорбления или травля", "Опасный контент", "Чужое видео").map { reason -> reason to { send(reason) } }, onClose)
}

@Composable
private fun UserRow(db: FirebaseFirestore, id: String, onOpen: (String) -> Unit) {
    var title by remember(id) { mutableStateOf("…") }
    LaunchedEffect(id) {
        runCatching { db.collection("users").document(id).get().await() }.onSuccess {
            title = (it.getString("name") ?: "Пользователь") + "  @" + (it.getString("handle") ?: "user_${id.take(6)}")
        }
    }
    TextButton(onClick = { onOpen(id) }, modifier = Modifier.fillMaxWidth()) { Text(title) }
}

@Composable
private fun UserList(db: FirebaseFirestore, title: String, ids: Set<String>, onOpen: (String) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = {
            if (ids.isEmpty()) Text("Пока никого нет")
            else LazyColumn(Modifier.heightIn(max = 400.dp)) { items(ids.toList(), key = { it }) { UserRow(db, it, onOpen) } }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } })
}

@Composable
internal fun UserSearch(db: FirebaseFirestore, query: String, onOpen: (String) -> Unit) {
    var found by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(query) {
        val text = query.trim().removePrefix("@")
        found = if (text.isEmpty()) emptyList() else {
            delay(350)
            runCatching {
                db.collection("users").orderBy("handle").startAt(text).endAt(text + "").limit(10).get().await()
                    .documents.map { it.id to (it.getString("handle") ?: "user") }
            }.getOrDefault(emptyList())
        }
    }
    if (found.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
        found.forEach { (id, handle) -> AssistChip(onClick = { onOpen(id) }, label = { Text("@$handle") }, modifier = Modifier.padding(end = 6.dp)) }
    }
}

@Composable
internal fun ProfileTabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        listOf("Видео", "Репосты", "Лайки").forEachIndexed { index, title ->
            TextButton(onClick = { onSelect(index) }) { Text(title, color = if (selected == index) Color.White else Color.Gray) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SleepAndHistory(db: FirebaseFirestore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Text("Таймер сна, минут", Modifier.padding(top = 12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0, 15, 30, 60).forEach { m ->
            FilterChip(selected = Prefs.sleepMinutes == m, onClick = { Prefs.sleepMinutes = m },
                label = { Text(if (m == 0) "Выкл" else "$m") })
        }
    }
    TextButton(onClick = clear@{
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@clear
        scope.launch {
            runCatching {
                db.collection("users").document(uid).collection("history").get().await().documents.forEach { it.reference.delete() }
            }.onSuccess { Toast.makeText(context, "История очищена", Toast.LENGTH_SHORT).show() }
        }
    }) { Text("Очистить историю просмотров") }
}
