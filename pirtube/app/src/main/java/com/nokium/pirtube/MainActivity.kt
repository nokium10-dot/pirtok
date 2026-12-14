package com.nokium.pirtube

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nokium.pirtube.data.YouTubeCatalog
import com.nokium.pirtube.data.VideoItem
import com.nokium.pirtube.player.PlayerController
import com.nokium.pirtube.ui.PirTubeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var playback: PlayerController
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playback = PlayerController(this)
        setContent { PirTubeTheme { PirTubeScreen() } }
    }
    override fun onDestroy() { playback.release(); super.onDestroy() }
}

@Composable
private fun PirTubeScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pirtube", 0) }
    var apiKey by remember { mutableStateOf(prefs.getString("youtube_api_key", "") ?: "") }
    var keyInput by remember { mutableStateOf(apiKey) }
    var tab by remember { mutableStateOf("Главная") }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Добавь YouTube Data API key в настройках, чтобы загрузить видео.") }
    val scope = rememberCoroutineScope()
    val catalog = remember { YouTubeCatalog() }
    val history = remember { mutableStateListOf<String>() }

    fun loadPopular() {
        if (apiKey.isBlank()) { message = "Сначала добавь API key в настройках."; return }
        scope.launch {
            loading = true; message = "Загружаем популярные видео…"
            runCatching { catalog.popular(apiKey) }
                .onSuccess { result -> items = result; message = if (result.isEmpty()) "Видео не найдены." else "Популярное сейчас" }
                .onFailure { message = "Не удалось загрузить: ${it.message ?: "ошибка сети"}" }
            loading = false
        }
    }
    fun searchVideos(term: String) {
        if (apiKey.isBlank()) { message = "Сначала добавь API key в настройках."; return }
        if (term.isBlank()) return
        scope.launch {
            loading = true; message = "Ищем видео…"
            runCatching { catalog.search(apiKey, term) }
                .onSuccess { result -> items = result; message = "Результаты поиска: $term" }
                .onFailure { message = "Ошибка поиска: ${it.message ?: "проверь API key"}" }
            loading = false
        }
    }
    LaunchedEffect(tab, apiKey) {
        if (tab == "Главная" && apiKey.isNotBlank()) loadPopular()
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("Главная", "Поиск", "Shorts", "Подписки", "Настройки").forEach { name ->
                    val icon = when (name) {
                        "Главная" -> Icons.Default.Home
                        "Поиск" -> Icons.Default.Search
                        "Shorts" -> Icons.Default.SmartDisplay
                        "Подписки" -> Icons.Default.Subscriptions
                        else -> Icons.Default.Settings
                    }
                    NavigationBarItem(selected = tab == name, onClick = { tab = name }, icon = { Icon(icon, null) }, label = { Text(name) })
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("▶", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text("PirTube", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Text("BETA", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            when (tab) {
                "Настройки" -> {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Подключение YouTube", style = MaterialTheme.typography.titleLarge)
                        Text("Для поиска и популярных видео нужен ключ YouTube Data API v3. Он создаётся в Google Cloud Console.")
                        OutlinedTextField(value = keyInput, onValueChange = { keyInput = it }, modifier = Modifier.fillMaxWidth(), label = { Text("YouTube Data API key") }, singleLine = true)
                        Button(onClick = {
                            apiKey = keyInput.trim()
                            prefs.edit().putString("youtube_api_key", apiKey).apply()
                            message = "Ключ сохранён."
                            tab = "Главная"
                        }, modifier = Modifier.fillMaxWidth()) { Text("Сохранить ключ") }
                        Text("Персональная главная лента Google не доступна через публичный Data API. PirTube использует популярные видео и собственные рекомендации на основе локальной истории.")
                        Text("API key хранится в настройках приложения. Для публичного релиза ограничь его по Android package name и SHA-1 в Google Cloud.")
                    }
                }
                "Поиск" -> {
                    Column(Modifier.padding(16.dp)) {
                        OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Поиск видео") }, singleLine = true)
                        Button(onClick = { searchVideos(query) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Найти") }
                        VideoResults(items, loading, message, history)
                    }
                }
                "Shorts" -> {
                    Column(Modifier.padding(16.dp)) {
                        Text("Shorts", style = MaterialTheme.typography.titleLarge)
                        Text("Вертикальная лента будет добавлена отдельно. Сейчас можно искать короткие видео через поиск.")
                        OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Поиск коротких видео") })
                        Button(onClick = { searchVideos("$query #shorts") }, modifier = Modifier.fillMaxWidth()) { Text("Искать Shorts") }
                        VideoResults(items, loading, message, history)
                    }
                }
                "Подписки" -> {
                    Column(Modifier.padding(16.dp)) {
                        Text("Подписки", style = MaterialTheme.typography.titleLarge)
                        Text("Список подписок требует входа через Google OAuth и отдельной настройки OAuth consent screen. API key сам по себе не даёт доступ к аккаунту.")
                    }
                }
                else -> {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Рекомендации", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { loadPopular() }) { Icon(Icons.Default.Refresh, "Обновить") }
                        }
                        Text("Популярные видео и подборка для знакомства с контентом", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        VideoResults(items, loading, message, history)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoResults(videos: List<VideoItem>, loading: Boolean, message: String, history: MutableList<String>) {
    val context = LocalContext.current
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
    Text(message, modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        items(videos, key = { it.id }) { video ->
            Column(Modifier.fillMaxWidth().clickable {
                if (!history.contains(video.id)) history.add(0, video.id)
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${video.id}"))
                context.startActivity(intent)
            }) {
                AsyncImage(model = video.thumbnail, contentDescription = video.title, modifier = Modifier.fillMaxWidth().height(205.dp))
                Text(video.title, modifier = Modifier.padding(top = 7.dp, start = 4.dp, end = 4.dp), fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text(video.channel, modifier = Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
