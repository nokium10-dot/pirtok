package com.nokium.pirtok

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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

/** Настройки внешнего вида. Хранятся на устройстве. */
internal object Look {
    var barStyle by mutableIntStateOf(0)      // 0 жидкое стекло, 1 классика, 2 компактная
    var labels by mutableStateOf(true)
    var glass by mutableFloatStateOf(.55f)
    var round by mutableFloatStateOf(1f)      // скругление панели
    var size by mutableFloatStateOf(.75f)     // высота панели
    var indicator by mutableIntStateOf(0)     // 0 линза, 1 заливка, 2 точка
    var anim by mutableIntStateOf(0)          // 0 упругая, 1 плавная, 2 быстрая
    var glow by mutableStateOf(false)
    var haptics by mutableStateOf(true)
    var switchStyle by mutableIntStateOf(0)   // 0 как в iOS 26, 1 обычные
    var switchGreen by mutableStateOf(true)   // зелёный включённый переключатель, иначе цвет акцента
    private var loaded = false
    private fun store(c: Context) = c.getSharedPreferences("pirtok_look", Context.MODE_PRIVATE)
    fun ensure(c: Context) {
        if (loaded) return
        loaded = true
        store(c).let {
            barStyle = it.getInt("bar", 0); labels = it.getBoolean("labels", true); glass = it.getFloat("glass", .55f)
            round = it.getFloat("round", 1f); size = it.getFloat("size", .75f); indicator = it.getInt("indicator", 0)
            anim = it.getInt("anim", 0); glow = it.getBoolean("glow", false); haptics = it.getBoolean("haptics", true)
            switchStyle = it.getInt("switch", 0); switchGreen = it.getBoolean("swgreen", true)
        }
    }
    fun save(c: Context) {
        store(c).edit().putInt("bar", barStyle).putBoolean("labels", labels).putFloat("glass", glass)
            .putFloat("round", round).putFloat("size", size).putInt("indicator", indicator).putInt("anim", anim)
            .putBoolean("glow", glow).putBoolean("haptics", haptics).putInt("switch", switchStyle)
            .putBoolean("swgreen", switchGreen).apply()
    }
}

/**
 * Переключатель для всего приложения. По умолчанию как в iOS 26: белая «таблетка»-бегунок,
 * при нажатии она раздувается в прозрачное стекло с тёмной окантовкой. В настройках можно вернуть обычный.
 */
@Composable
internal fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Look.ensure(LocalContext.current)
    if (Look.switchStyle == 1) {
        androidx.compose.material3.Switch(checked, onCheckedChange, modifier, enabled = enabled)
        return
    }
    val on = if (Look.switchGreen) Color(0xFF34C759) else Color(Prefs.accent)
    val progress by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = .65f, stiffness = 380f), label = "sw")
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = .7f, stiffness = 600f), label = "sw-press")
    val thumbWidth = (38f + 14f * press).dp
    val track = lerp(Color(0xFF3A3A3C), on, progress)
    Box(
        modifier.size(width = 62.dp, height = 34.dp).alpha(if (enabled) 1f else .5f).clip(CircleShape).background(track)
            .then(if (onCheckedChange != null && enabled) Modifier.clickable(interactionSource = source, indication = null) { onCheckedChange(!checked) } else Modifier)
    ) {
        val x = 3.dp + (62.dp - 6.dp - thumbWidth) * progress
        Box(
            Modifier.offset(x = x, y = (3f - press).dp).size(width = thumbWidth, height = (28f + 2f * press).dp)
                .shadow((5f * (1f - press)).dp, CircleShape).clip(CircleShape)
                .background(Color.White.copy(alpha = 1f - .74f * press))
                .border((2f * press).dp, Color.Black.copy(alpha = .55f), CircleShape)
        )
    }
}

/** Плавающая панель вкладок в стиле iOS 26: «линза» едет к новой вкладке и растягивается в пути. Лежит поверх видео. */
@Composable
internal fun GlassBar(page: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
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
    val corner = (16f + 22f * Look.round).dp
    val shape = RoundedCornerShape(corner)
    val lensShape = RoundedCornerShape(corner)
    val barHeight = ((50f + 20f * Look.size).dp) - (if (compact) 10.dp else 0.dp)
    val position = remember { Animatable(current.toFloat()) }
    LaunchedEffect(current) {
        when (Look.anim) {
            1 -> position.animateTo(current.toFloat(), tween(480, easing = FastOutSlowInEasing))
            2 -> position.animateTo(current.toFloat(), spring(dampingRatio = .8f, stiffness = Spring.StiffnessMedium))
            else -> position.animateTo(current.toFloat(), spring(dampingRatio = .62f, stiffness = Spring.StiffnessLow))
        }
    }
    val stretch = if (liquid) min(1f, abs(current - position.value)) else 0f
    val bgAlpha = .4f + .5f * Look.glass

    val outer = if (liquid) modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = if (compact) 56.dp else 26.dp, vertical = 10.dp)
    else modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
    Box(outer, contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(barHeight)
                .then(if (liquid) Modifier.shadow(if (Look.glow) 18.dp else 10.dp, shape, ambientColor = if (Look.glow) accent else Color.Black, spotColor = if (Look.glow) accent else Color.Black) else Modifier)
                .background(
                    if (liquid) Brush.verticalGradient(listOf(Color(0xFF2A2F3D).copy(alpha = bgAlpha), Color(0xFF0C0F16).copy(alpha = bgAlpha)))
                    else Brush.verticalGradient(listOf(Color(0xFF14171F), Color(0xFF14171F))),
                    shape
                )
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .08f))), shape)
                .padding(4.dp)
        ) {
            val cell = maxWidth / items.size
            when (Look.indicator) {
                2 -> Box(
                    Modifier.align(Alignment.BottomStart).offset(x = cell * position.value + cell / 2 - 3.dp, y = (-1).dp)
                        .size(6.dp).clip(CircleShape).background(accent)
                )
                else -> {
                    val lensWidth = cell * (1f + .85f * stretch)
                    val lensX = cell * position.value + cell / 2 - lensWidth / 2
                    Box(
                        Modifier.offset(x = lensX).width(lensWidth).fillMaxHeight()
                            .graphicsLayer { scaleY = 1f + .16f * stretch; scaleX = 1f }
                            .background(
                                if (Look.indicator == 1) Brush.verticalGradient(listOf(accent.copy(alpha = .35f), accent.copy(alpha = .2f)))
                                else Brush.verticalGradient(listOf(Color.White.copy(alpha = .24f), Color.White.copy(alpha = .07f))),
                                lensShape
                            )
                            .border(1.5.dp, Color.Black.copy(alpha = .55f), lensShape)
                            .padding(1.5.dp)
                            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .05f))), lensShape)
                    )
                }
            }
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { index, (key, icon, label) ->
                    val near = (1f - min(1f, abs(index - position.value))).coerceIn(0f, 1f)
                    val tint = lerp(Color.White.copy(alpha = .9f), accent, near)
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (Look.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(key)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            icon, contentDescription = label, tint = tint,
                            modifier = Modifier.size(if (key == "upload") 28.dp else 22.dp)
                                .graphicsLayer { val s = 1f + .18f * near; scaleX = s; scaleY = s }
                        )
                        if (key != "upload" && showLabels) Text(label, fontSize = 10.sp, color = tint, maxLines = 1, fontWeight = if (near > .5f) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val accent = Color(Prefs.accent)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, title ->
            val on = i == selected
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) accent.copy(alpha = .25f) else Color.White.copy(alpha = .08f))
                    .border(1.dp, if (on) accent else Color.Transparent, RoundedCornerShape(50))
                    .clickable { onSelect(i) }.padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text(title, fontSize = 14.sp, color = if (on) accent else Color.White) }
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, fontSize = 15.sp, color = Color(0xFF9AA7B8), modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun ToggleRow(title: String, value: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 17.sp)
        Switch(value, set)
    }
}

@Composable
private fun LookCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = Color(0xFF9AA7B8), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF151B26)).padding(16.dp), content = content)
}

/** Настройки панели вкладок и переключателей на экране «Внешний вид». */
@Composable
internal fun LookSection() {
    val context = LocalContext.current
    Look.ensure(context)
    fun save() = Look.save(context)
    LookCard("Панель вкладок") {
        Caption("Стиль")
        Chips(listOf("Жидкое стекло", "Классика", "Компактная"), Look.barStyle) { Look.barStyle = it; save() }
        Caption("Индикатор")
        Chips(listOf("Линза", "Заливка", "Точка"), Look.indicator) { Look.indicator = it; save() }
        Caption("Анимация")
        Chips(listOf("Упругая", "Плавная", "Быстрая"), Look.anim) { Look.anim = it; save() }
        Caption("Скругление")
        Slider(Look.round, { Look.round = it }, valueRange = 0f..1f, onValueChangeFinished = { save() })
        Caption("Высота панели")
        Slider(Look.size, { Look.size = it }, valueRange = 0f..1f, onValueChangeFinished = { save() })
        Caption("Прозрачность стекла")
        Slider(Look.glass, { Look.glass = it }, valueRange = 0f..1f, onValueChangeFinished = { save() })
        ToggleRow("Подписи под значками", Look.labels) { Look.labels = it; save() }
        ToggleRow("Свечение панели", Look.glow) { Look.glow = it; save() }
        ToggleRow("Вибрация при переключении", Look.haptics) { Look.haptics = it; save() }
    }
    LookCard("Переключатели") {
        Chips(listOf("Как в iOS 26", "Обычные (TikTok)"), Look.switchStyle) { Look.switchStyle = it; save() }
        Caption("Цвет включённого")
        Chips(listOf("Зелёный", "Акцентный"), if (Look.switchGreen) 0 else 1) { Look.switchGreen = it == 0; save() }
        var sample by remember { mutableStateOf(true) }
        ToggleRow("Пример переключателя", sample) { sample = it }
    }
}
