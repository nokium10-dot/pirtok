package com.nokium.pirtok

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

@Composable
private fun rememberAvatar(db: FirebaseFirestore, uid: String): String {
    var url by remember(uid) { mutableStateOf("") }
    LaunchedEffect(uid) {
        if (uid.isNotBlank()) runCatching { url = db.collection("users").document(uid).get().await().getString("avatarUrl").orEmpty() }
    }
    return url
}

@Composable
private fun AvatarCircle(url: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(Color(0xFF1C1C1E)), contentAlignment = Alignment.Center) {
        if (url.isNotBlank()) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Default.Person, null, tint = Color.Gray, modifier = Modifier.size(size * .6f))
    }
}

/** Аватар автора с цветным кольцом и красным плюсом «подписаться» (как в TikTok). */
@Composable
internal fun FollowAvatar(db: FirebaseFirestore, authorUid: String, following: Boolean, onClick: () -> Unit) {
    val accent = Color(Prefs.accent)
    val url = rememberAvatar(db, authorUid)
    Box(Modifier.size(width = 62.dp, height = 68.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)) {
        AvatarCircle(url, 52.dp, Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
            .border(2.5.dp, Brush.linearGradient(listOf(accent, Color(0xFF3DDCFF))), CircleShape))
        if (!following) Box(
            Modifier.align(Alignment.BottomCenter).size(24.dp).clip(CircleShape).background(Color(0xFFFE2C55)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

/** «Репосты: N» с аватарками тех, кто репостнул, и кнопкой репоста. */
@Composable
internal fun RepostRow(db: FirebaseFirestore, videoId: String, reposted: Boolean, onToggle: () -> Unit) {
    var ids by remember(videoId) { mutableStateOf(emptyList<String>()) }
    DisposableEffect(videoId) {
        val listener = db.collection("videos").document(videoId).collection("reposts").addSnapshotListener { snap, _ ->
            ids = snap?.documents?.map { it.id } ?: emptyList()
        }
        onDispose { listener.remove() }
    }
    val accent = Color(Prefs.accent)
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ids.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                ids.take(3).forEach { id ->
                    AvatarCircle(rememberAvatar(db, id), 34.dp, Modifier.border(2.dp, Color(0xFF111111), CircleShape))
                }
            }
            Box(
                Modifier.padding(start = 8.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .88f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text("Репосты: ${ids.size}", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
        Box(
            Modifier.padding(start = 8.dp).size(36.dp).clip(CircleShape).background(if (reposted) accent.copy(alpha = .35f) else Color.Black.copy(alpha = .35f))
                .border(1.dp, if (reposted) accent else Color.White.copy(alpha = .5f), CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Repeat, "Репост", tint = if (reposted) accent else Color.White, modifier = Modifier.size(20.dp)) }
    }
}

/** Полоса «Поиск · …» над перемоткой: нажатие открывает поиск по началу описания. */
@Composable
internal fun SearchHint(title: String, modifier: Modifier = Modifier, onSearch: (String) -> Unit) {
    val query = title.replace("#", " ").trim().split(Regex("\\s+")).take(3).joinToString(" ")
    if (query.isBlank()) return
    Row(
        modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .45f))
            .clickable { onSearch(query) }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text("Поиск · $query", Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.Default.ChevronRight, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
