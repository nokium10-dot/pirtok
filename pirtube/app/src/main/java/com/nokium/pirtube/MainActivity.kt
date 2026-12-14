package com.nokium.pirtube
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.nokium.pirtube.download.MediaDownloadWorker
import com.nokium.pirtube.net.PirTubeNetwork
import com.nokium.pirtube.player.PlayerController
import com.nokium.pirtube.ui.PirTubeTheme
class MainActivity:ComponentActivity() {
 private lateinit var playback:PlayerController
 override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState);playback=PlayerController(this)
  setContent { PirTubeTheme { PirTubeScreen(onPlay={playback.play(it)},onDownload={title,url->val work=OneTimeWorkRequestBuilder<MediaDownloadWorker>().setInputData(workDataOf(MediaDownloadWorker.KEY_TITLE to title,MediaDownloadWorker.KEY_URL to url)).build();WorkManager.getInstance(this).enqueue(work)}) } }
 }
 override fun onDestroy(){playback.release();super.onDestroy()}
}
@Composable private fun PirTubeScreen(onPlay:(String)->Unit,onDownload:(String,String)->Unit) {
 var tab by remember { mutableStateOf("Главная") };var url by remember { mutableStateOf("") };var query by remember { mutableStateOf("") };var dynamic by remember { mutableStateOf(true) };var compatibility by remember { mutableStateOf(false) };var speed by remember { mutableFloatStateOf(1f) };var status by remember { mutableStateOf("Вставьте ссылку на YouTube-видео") }
 val tabs=listOf("Главная","Поиск","Shorts","Офлайн","Настройки")
 Scaffold(containerColor=MaterialTheme.colorScheme.background,bottomBar={ NavigationBar(containerColor=Color(0xFF111111)) { val icons=listOf(Icons.Default.Home,Icons.Default.Search,Icons.Default.SmartDisplay,Icons.Default.Download,Icons.Default.Settings);tabs.forEachIndexed { i,name->NavigationBarItem(selected=tab==name,onClick={tab=name},icon={Icon(icons[i],null)},label={Text(name)}) } } }) { padding->
  Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=16.dp)) {
   Row(Modifier.fillMaxWidth().padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically) { Box(Modifier.size(38.dp).background(Color(0xFFE50914),RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center){Text("▶",color=Color.White,fontWeight=FontWeight.Black)};Spacer(Modifier.width(10.dp));Text("PirTube",fontSize=25.sp,fontWeight=FontWeight.ExtraBold);Spacer(Modifier.weight(1f));Text("BETA",color=Color(0xFFFF4752),fontWeight=FontWeight.Bold) }
   when(tab) {
    "Настройки"->{ Text("Внешний вид",fontSize=20.sp,fontWeight=FontWeight.Bold);Row(verticalAlignment=Alignment.CenterVertically){Text("Dynamic Color",Modifier.weight(1f));Switch(dynamic,{dynamic=it})};Text("Сеть",fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=16.dp));Row(verticalAlignment=Alignment.CenterVertically){Text("Совместимый профиль",Modifier.weight(1f));Switch(compatibility,{compatibility=it;PirTubeNetwork.compatibilityMode=it})};Text("DoH DNS включён. Реальная фрагментация TCP/TLS ClientHello не реализована: стандартный Android TLS API не предоставляет безопасного интерфейса для неё.",fontSize=12.sp,color=MaterialTheme.colorScheme.secondary);Text("Скорость плеера: ${"%.2f".format(speed)}x");Slider(speed,{speed=it},valueRange=0.25f..4f) }
    "Поиск"->{OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Поиск видео")});Button(onClick={status="Экстрактор NewPipe подключён; экран выдачи требует интеграции YouTube SearchExtractor."},modifier=Modifier.fillMaxWidth()){Text("Найти")};Text(status,modifier=Modifier.padding(top=12.dp),color=MaterialTheme.colorScheme.secondary)}
    "Shorts"->{Text("Shorts",fontSize=22.sp,fontWeight=FontWeight.Bold);Text("Вертикальный просмотр по ссылкам будет расширен в следующих этапах.",color=MaterialTheme.colorScheme.secondary)}
    "Офлайн"->{Text("Офлайн",fontSize=22.sp,fontWeight=FontWeight.Bold);Text("История файлов хранится в Room; менеджер загружает прямые медиа-URL через WorkManager.",color=MaterialTheme.colorScheme.secondary)}
    else->{Text("Главная",fontSize=22.sp,fontWeight=FontWeight.Bold);OutlinedTextField(url,{url=it},Modifier.fillMaxWidth(),label={Text("Ссылка на видео")});Button(onClick={if(url.startsWith("https://")){onPlay(url);status="Воспроизведение запущено"}else status="Укажите HTTPS-ссылку"},modifier=Modifier.fillMaxWidth()){Text("Смотреть")};OutlinedButton(onClick={onDownload("PirTube video",url)},enabled=url.startsWith("https://"),modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Download,null);Text("Скачать прямой файл")};Text(status,color=MaterialTheme.colorScheme.secondary,modifier=Modifier.padding(top=12.dp))}
   }
  }
 }
}
