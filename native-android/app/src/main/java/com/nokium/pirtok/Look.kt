package com.nokium.pirtok

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.min

/** Настройки внешнего вида панели вкладок. Хранятся на устройстве. */
internal object Look {
    var barStyle by mutableIntStateOf(0) // 0 жидкое стекло, 1 классика, 2 компактная
    var labels by mutableStateOf(true)
    var glass by mutableFloatStateOf(.55f)
    private var loaded = false
    private fun store(c: Context) = c.getSharedPreferences("pirtok_look", Context.MODE_PRIVATE)
    fun ensure(c: Context) {
        if (loaded) return
        loaded = true
        store(c).let { barStyle = it.getInt("bar", 0); labels = it.getBoolean("labels", true); glass = it.getFloat("glass", .55f) }
    }
    fun save(c: Context) {
        store(c).edit().putInt("bar", barStyle).putBoolean("labels", labels).putFloat("glass", glass).apply()
    }
}

/** Плавающая панель вкладок в стиле «жидкого стекла»: пятно-индикатор течёт и растягивается при переключении. */
@Composable
internal fun GlassBar(page: String, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    Look.ensure(context)
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        Triple("home", Icons.Default.Home, "Лента"),
        Triple("search", Icons.Default.Search, "Поиск"),
        Triple("upload", Icons.Default.Add, "Создать"),
        Triple("notifications", Icons.Default.Notifications, "Входящие"),
        Triple("profile", Icons.Default.Person, "Профиль")
    )
    val current = when (page) {
        "search" -> 1
        "notifications" -> 3
        "profile", "settings", "messages", "appearance" -> 4
        else -> 0
    }
    val accent = Color(Prefs.accent)
    val style = Look.barStyle
    val liquid = style != 1
    val compact = style == 2
    val showLabels = Look.labels && !compact
    val shape = RoundedCornerShape(if (liquid) 34.dp else 30.dp)
    val position = remember { Animatable(current.toFloat()) }
    LaunchedEffect(current) { position.animateTo(current.toFloat(), spring(dampingRatio = .58f, stiffness = Spring.StiffnessLow)) }
    val stretch = if (liquid) min(1f, abs(current - position.value)) else 0f
    val bgAlpha = .45f + .5f * Look.glass

    val outer = if (liquid) Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = if (compact) 56.dp else 18.dp, vertical = 10.dp)
    else Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
    Box(outer, contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(if (compact) 52.dp else 62.dp)
                .then(if (liquid) Modifier.shadow(18.dp, shape, ambientColor = accent, spotColor = accent) else Modifier)
                .clip(shape)
                .background(
                    if (liquid) Brush.verticalGradient(listOf(Color(0xFF2A3042).copy(alpha = bgAlpha), Color(0xFF0E111A).copy(alpha = bgAlpha)))
                    else Brush.verticalGradient(listOf(Color(0xFF14171F), Color(0xFF14171F)))
                )
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .5f), Color.White.copy(alpha = .06f))), shape)
                .padding(4.dp)
        ) {
            val cell = maxWidth / items.size
            val blobWidth = cell * (1f + .55f * stretch)
            val blobX = cell * position.value + cell / 2 - blobWidth / 2
            Box(
                Modifier.offset(x = blobX).width(blobWidth).fillMaxHeight()
                    .graphicsLayer { scaleY = 1f - .1f * stretch }
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), accent.copy(alpha = .12f))))
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .6f), accent.copy(alpha = .25f))), RoundedCornerShape(28.dp))
            )
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { index, (key, icon, label) ->
                    val near = (1f - min(1f, abs(index - position.value))).coerceIn(0f, 1f)
                    val tint = lerp(Color.White.copy(alpha = .85f), accent, near)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(key)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            icon, contentDescription = label, tint = tint,
                            modifier = Modifier.size(if (key == "upload") 30.dp else 23.dp)
                                .graphicsLayer { val s = 1f + .2f * near; scaleX = s; scaleY = s }
                        )
                        if (key != "upload" && showLabels) Text(label, fontSize = 9.sp, color = tint, maxLines = 1, fontWeight = if (near > .5f) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/** Блок настроек панели вкладок на экране «Внешний вид». */
@Composable
internal fun LookSection() {
    val context = LocalContext.current
    Look.ensure(context)
    Text("Панель вкладок", color = Color(0xFF9AA7B8), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF151B26)).padding(16.dp)) {
        listOf("Жидкое стекло (плавающая)", "Классическая", "Компактная").forEachIndexed { index, title ->
            Row(
                Modifier.fillMaxWidth().clickable { Look.barStyle = index; Look.save(context) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, Modifier.weight(1f), fontSize = 17.sp)
                RadioButton(selected = Look.barStyle == index, onClick = { Look.barStyle = index; Look.save(context) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Подписи под значками", Modifier.weight(1f), fontSize = 17.sp)
            Switch(checked = Look.labels, onCheckedChange = { Look.labels = it; Look.save(context) })
        }
        Text("Прозрачность стекла", fontSize = 15.sp, color = Color(0xFF9AA7B8), modifier = Modifier.padding(top = 12.dp))
        Slider(value = Look.glass, onValueChange = { Look.glass = it }, valueRange = 0f..1f, onValueChangeFinished = { Look.save(context) })
    }
}
