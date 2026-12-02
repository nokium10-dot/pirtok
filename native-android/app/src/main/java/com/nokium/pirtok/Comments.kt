package com.nokium.pirtok

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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

private data class Cm(
    val id: String, val uid: String, val name: String, val avatar: String, val text: String,
    val image: String, val parent: String, val created: Long, val likes: Int
)

private val PanelBg = Color(0xFF1C1C1E)
private val FieldBg = Color(0xFF2C2C2E)
private val Dim = Color(0xFF8E8E93)

/** Панель комментариев под сжатым видео: поиск, сортировка, ответы, лайки, фото. Ссылки запрещены. */
@Composable
internal fun CommentsPanel(
    videoId: String, authorUid: String, uid: String, db: FirebaseFirestore, modifier: Modifier = Modifier,
    onCommented: () -> Unit, onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val collection = remember(videoId) { db.collection("videos").document(videoId).collection("comments") }
    val blocked = userIds(db, uid, "blocked")
    var all by remember { mutableStateOf(emptyList<Cm>()) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableIntStateOf(0) }
    var sortMenu by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Cm?>(null) }
    var emoji by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var sending by remember { mutableStateOf(false) }

    DisposableEffect(videoId) {
        val listener = collection.orderBy("created", Query.Direction.ASCENDING).limit(300).addSnapshotListener { snap, _ ->
            all = snap?.documents?.map { d ->
                Cm(d.id, d.getString("uid") ?: "", d.getString("name") ?: "Пользователь", d.getString("avatar") ?: "",
                    d.getString("text") ?: "", d.getString("image") ?: "", d.getString("parent") ?: "",
                    d.getTimestamp("created")?.toDate()?.time ?: 0L, (d.getLong("likeCount") ?: 0L).toInt().coerceAtLeast(0))
            } ?: emptyList()
        }
        onDispose { listener.remove() }
    }
    // Свой комментарий со ссылкой удаляется.
    LaunchedEffect(all) {
        all.filter { it.uid == uid && containsLink(it.text) }.forEach { collection.document(it.id).delete() }
    }

    val clean = all.filter { it.uid !in blocked && !containsLink(it.text) }
    val needle = query.trim().lowercase()
    fun matches(c: Cm) = needle.isEmpty() || c.text.lowercase().contains(needle) || c.name.lowercase().contains(needle)
    val replies = clean.filter { it.parent.isNotBlank() }.groupBy { it.parent }
    val tops = clean.filter { it.parent.isBlank() && (matches(it) || (replies[it.id] ?: emptyList()).any(::matches)) }
    val ordered = when (sort) {
        1 -> tops.sortedByDescending { it.created }
        2 -> tops.sortedBy { it.created }
        else -> tops.sortedWith(compareByDescending<Cm> { it.likes }.thenByDescending { it.created })
    }

    suspend fun post(message: String, image: String) {
        val me = runCatching { db.collection("users").document(uid).get().await() }.getOrNull()
        val name = me?.getString("name") ?: FirebaseAuth.getInstance().currentUser?.displayName ?: "Пользователь"
        val target = replyTo
        val data = hashMapOf<String, Any>(
            "uid" to uid, "name" to name, "avatar" to (me?.getString("avatarUrl") ?: ""), "text" to message,
            "image" to image, "parent" to (target?.let { r -> r.parent.ifBlank { r.id } } ?: ""),
            "likeCount" to 0L, "created" to FieldValue.serverTimestamp()
        )
        collection.add(data).await()
        target?.let { r -> expanded = expanded + r.parent.ifBlank { r.id } }
        text = ""; replyTo = null; emoji = false
        onCommented()
        if (authorUid.isNotBlank() && authorUid != uid) db.collection("users").document(authorUid)
            .collection("notifications").add(mapOf("text" to "Новый комментарий к вашему видео",
                "fromUid" to uid, "at" to FieldValue.serverTimestamp(), "read" to false)).await()
    }
    val send: () -> Unit = {
        val message = text.trim()
        if (message.isNotEmpty() && !sending) {
            if (containsLink(message)) {
                text = ""
                Toast.makeText(context, "Ссылки запрещены: комментарий удалён", Toast.LENGTH_LONG).show()
            } else scope.launch {
                sending = true
                try { post(message, "") } catch (e: Exception) {
                    Toast.makeText(context, "Ошибка: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                } finally { sending = false }
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !sending) scope.launch {
            sending = true
            try { post("", uploadToCloudinary(context, uri, "image")) } catch (e: Exception) {
                Toast.makeText(context, "Фото не отправлено: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            } finally { sending = false }
        }
    }
    val textStyle = TextStyle(color = Color.White, fontSize = 15.sp)

    Column(modifier.clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(PanelBg)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null, tint = Dim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(query, { query = it.take(60) }, Modifier.weight(1f), singleLine = true, textStyle = textStyle,
                cursorBrush = SolidColor(Color.White),
                decorationBox = { inner ->
                    Box { if (query.isEmpty()) Text("Поиск по комментариям", color = Dim, fontSize = 15.sp); inner() }
                })
            Box(Modifier.size(36.dp).clip(CircleShape).background(FieldBg).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Close, "Закрыть", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { sortMenu = true }) {
                Text("${clean.size} " + plural(clean.size, "комментарий", "комментария", "комментариев"),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.FilterList, "Сортировка", tint = Color.White, modifier = Modifier.size(20.dp))
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    listOf("Популярные", "Новые", "Старые").forEachIndexed { index, title ->
                        DropdownMenuItem(text = { Text(title, fontWeight = if (sort == index) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { sort = index; sortMenu = false })
                    }
                }
            }
        }
        if (ordered.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(if (needle.isNotEmpty()) "Ничего не найдено" else "Пока нет комментариев. Будь первым!", color = Dim)
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp)) {
            items(ordered, key = { it.id }) { top ->
                val children = replies[top.id].orEmpty().filter { needle.isEmpty() || matches(it) || matches(top) }
                Column {
                    CommentRow(top, false, uid, collection, db) { replyTo = top; text = "" }
                    if (children.isNotEmpty()) {
                        if (top.id in expanded || needle.isNotEmpty()) {
                            children.forEach { child -> CommentRow(child, true, uid, collection, db) { replyTo = child; text = "@${child.name}, " } }
                            if (needle.isEmpty()) Text("Скрыть ответы", color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 48.dp, bottom = 10.dp).clickable { expanded = expanded - top.id })
                        } else Row(Modifier.padding(start = 48.dp, bottom = 10.dp).clickable { expanded = expanded + top.id },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Посмотреть ${children.size} " + plural(children.size, "ответ", "ответа", "ответов"),
                                color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Icon(Icons.Default.KeyboardArrowDown, null, tint = Dim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        replyTo?.let { target ->
            Row(Modifier.fillMaxWidth().background(FieldBg).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ответ для ${target.name}", color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Default.Close, "Отмена", tint = Dim, modifier = Modifier.size(16.dp).clickable { replyTo = null })
            }
        }
        if (emoji) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)) {
            listOf("❤️", "😂", "😍", "🔥", "👏", "😭", "🥟", "😮", "🙏", "💀", "🤣", "😎", "🥰", "👍", "🎉").forEach { e ->
                Text(e, fontSize = 26.sp, modifier = Modifier.clickable { text = (text + e).take(200) }.padding(6.dp))
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(FieldBg).padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(text, { text = it.take(200) }, Modifier.weight(1f), textStyle = textStyle, maxLines = 3,
                    cursorBrush = SolidColor(Color.White),
                    decorationBox = { inner -> Box { if (text.isEmpty()) Text("Добавить комментарий…", color = Dim, fontSize = 15.sp); inner() } })
                Icon(Icons.Default.EmojiEmotions, "Эмодзи", tint = Color.White, modifier = Modifier.padding(start = 8.dp).size(24.dp).clickable { emoji = !emoji })
                Icon(Icons.Default.Image, "Фото", tint = Color.White, modifier = Modifier.padding(start = 10.dp).size(24.dp).clickable { picker.launch("image/*") })
                Text("@", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 10.dp).clickable { text = (text + "@").take(200) })
            }
            if (text.isNotBlank()) Box(Modifier.padding(start = 8.dp).size(42.dp).clip(CircleShape).background(Color(Prefs.accent)).clickable(onClick = send),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.ArrowUpward, "Отправить", tint = Color.Black)
            }
        }
    }
}

@Composable
private fun CommentRow(
    c: Cm, isReply: Boolean, uid: String, collection: com.google.firebase.firestore.CollectionReference,
    db: FirebaseFirestore, onReply: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val likeRef = remember(c.id) { collection.document(c.id).collection("likes").document(uid) }
    var liked by remember(c.id) { mutableStateOf(false) }
    DisposableEffect(c.id) {
        val listener = likeRef.addSnapshotListener { s, _ -> liked = s?.exists() == true }
        onDispose { listener.remove() }
    }
    Row(Modifier.fillMaxWidth().padding(start = if (isReply) 48.dp else 0.dp, top = 8.dp, bottom = 8.dp)) {
        val size = if (isReply) 28.dp else 38.dp
        if (c.avatar.isNotBlank()) AsyncImage(model = c.avatar, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape))
        else Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Person, null, tint = Dim, modifier = Modifier.size(size / 2 + 2.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, color = Dim, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (c.text.isNotBlank()) Text(c.text, color = Color.White, fontSize = 15.sp)
            if (c.image.isNotBlank()) AsyncImage(model = c.image, contentDescription = "Фото", contentScale = ContentScale.FillWidth,
                modifier = Modifier.padding(top = 6.dp).width(170.dp).heightIn(max = 260.dp).clip(RoundedCornerShape(10.dp)))
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(agoLabel(c.created), color = Dim, fontSize = 13.sp)
                Text("Ответить", color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 14.dp).clickable(onClick = onReply))
                if (c.uid == uid) Text("Удалить", color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 14.dp).clickable { collection.document(c.id).delete() })
                Spacer(Modifier.weight(1f))
                Icon(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Лайк",
                    tint = if (liked) Color(0xFFFF3B5C) else Dim,
                    modifier = Modifier.size(22.dp).clickable {
                        scope.launch {
                            runCatching {
                                val ref = collection.document(c.id)
                                db.runBatch { b ->
                                    if (liked) { b.delete(likeRef); b.update(ref, "likeCount", FieldValue.increment(-1)) }
                                    else { b.set(likeRef, mapOf("at" to FieldValue.serverTimestamp())); b.update(ref, "likeCount", FieldValue.increment(1)) }
                                }.await()
                            }
                        }
                    })
                Text(if (c.likes > 0) shortCount(c.likes.toLong()) else "", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp).widthIn(min = 12.dp))
                Icon(Icons.Default.Share, "Поделиться", tint = Dim, modifier = Modifier.padding(start = 14.dp).size(20.dp).clickable {
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, c.text.ifBlank { c.image }) }
                    context.startActivity(Intent.createChooser(send, "Поделиться"))
                })
            }
        }
    }
}
