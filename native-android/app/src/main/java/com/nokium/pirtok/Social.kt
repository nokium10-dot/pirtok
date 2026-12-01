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
internal fun UserHeader(db: FirebaseFirestore, userId: String, fallbackHandle: String) {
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
    val followers = userIds(db, userId, "followers").size
    val following = userIds(db, userId, "following").size
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (avatar.isNotBlank()) AsyncImage(model = avatar, contentDescription = "Аватар", contentScale = ContentScale.Crop,
            modifier = Modifier.size(84.dp).clip(CircleShape))
        else Icon(Icons.Default.Person, null, Modifier.size(72.dp))
        if (name.isNotBlank()) Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("@" + handle.ifBlank { fallbackHandle }, color = Color.Gray)
        Text("$following подписок · $followers подписчиков", fontSize = 13.sp)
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

private data class Comment(val id: String, val uid: String, val name: String, val text: String)

@Composable
internal fun CommentsSheet(videoId: String, authorUid: String, uid: String, db: FirebaseFirestore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf(emptyList<Comment>()) }
    val blocked = userIds(db, uid, "blocked")
    val collection = db.collection("videos").document(videoId).collection("comments")
    DisposableEffect(videoId) {
        val listener = collection.orderBy("created", Query.Direction.ASCENDING).limit(100).addSnapshotListener { snap, _ ->
            comments = snap?.documents?.map {
                Comment(it.id, it.getString("uid") ?: "", it.getString("name") ?: "Пользователь", it.getString("text") ?: "")
            } ?: emptyList()
        }
        onDispose { listener.remove() }
    }
    AlertDialog(onDismissRequest = onClose, title = { Text("Комментарии: ${comments.size}") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(comments.filter { it.uid !in blocked }, key = { it.id }) { comment ->
                        val likesRef = collection.document(comment.id).collection("likes")
                        var likes by remember { mutableStateOf(emptySet<String>()) }
                        DisposableEffect(comment.id) {
                            val l = likesRef.addSnapshotListener { s, _ -> likes = s?.documents?.map { it.id }?.toSet() ?: emptySet() }
                            onDispose { l.remove() }
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(comment.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Gray)
                                Text(comment.text)
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("Ответить", fontSize = 11.sp, color = Color.Gray,
                                        modifier = Modifier.clickable { text = "@${comment.name}, " })
                                    if (comment.uid == uid) Text("Удалить", fontSize = 11.sp, color = Color.Gray,
                                        modifier = Modifier.clickable { collection.document(comment.id).delete() })
                                }
                            }
                            Column(Modifier.clickable {
                                if (uid in likes) likesRef.document(uid).delete()
                                else likesRef.document(uid).set(mapOf("at" to FieldValue.serverTimestamp()))
                            }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Favorite, "Лайк", Modifier.size(18.dp),
                                    tint = if (uid in likes) Color(0xFFFF3B5C) else Color.Gray)
                                Text(likes.size.toString(), fontSize = 10.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(text, { text = it.take(200) }, Modifier.fillMaxWidth(), placeholder = { Text("Написать комментарий") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val message = text.trim()
                if (message.isNotEmpty()) scope.launch {
                    try {
                        collection.add(mapOf("uid" to uid, "name" to (FirebaseAuth.getInstance().currentUser?.displayName ?: "Пользователь"),
                            "text" to message, "created" to FieldValue.serverTimestamp())).await()
                        text = ""
                        if (authorUid.isNotBlank() && authorUid != uid) db.collection("users").document(authorUid)
                            .collection("notifications").add(mapOf("text" to "Новый комментарий к вашему видео",
                                "fromUid" to uid, "at" to FieldValue.serverTimestamp(), "read" to false)).await()
                    } catch (e: Exception) { Toast.makeText(context, "Ошибка: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
                }
            }) { Text("Отправить") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Закрыть") } })
}
