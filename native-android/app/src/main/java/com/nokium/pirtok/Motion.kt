package com.nokium.pirtok

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.max

private val Glow = Color(0xFFFF4D5E)

/** Новый экран раскрывается кругом из нажатой вкладки, по краю идёт светящееся кольцо. */
internal fun Modifier.liquidReveal(page: String): Modifier = composed {
    val progress = remember(page) { Animatable(0f) }
    LaunchedEffect(page) { progress.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
    val origin = when (page) { "home" -> .12f; "search" -> .31f; "notifications" -> .69f; "profile" -> .88f; else -> .5f }
    drawWithContent {
        val value = progress.value
        if (value >= 1f) drawContent() else {
            val center = Offset(size.width * origin, size.height)
            val radius = hypot(max(center.x, size.width - center.x), size.height) * value
            val circle = Path().apply { addOval(Rect(center, radius)) }
            clipPath(circle) { this@drawWithContent.drawContent() }
            drawCircle(Glow.copy(alpha = (1f - value) * .25f), radius, center, style = Stroke(28.dp.toPx()))
            drawCircle(Glow.copy(alpha = 1f - value), radius, center, style = Stroke(3.dp.toPx()))
        }
    }
}

@Composable
internal fun FeedTabs(page: String, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf("trending" to "Тренды", "friends" to "Друзья", "following" to "Подписки", "home" to "Для вас").forEach { (key, title) ->
            Column(Modifier.clickable { onSelect(key) }.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (page == key) Color.White else Color.Gray)
                Box(Modifier.padding(top = 3.dp).size(24.dp, 3.dp).background(if (page == key) Color.White else Color.Transparent))
            }
        }
    }
}

// ---------- значок приложения возле профиля создателя ----------
internal const val OWNER_EMAIL = "nokium10@gmail.com"

internal object Banner { var shown by mutableStateOf(false) }

@Composable
internal fun OwnerBadge(db: FirebaseFirestore, userId: String) {
    var owner by remember(userId) { mutableStateOf(false) }
    DisposableEffect(userId) {
        val listener = db.collection("badges").document(userId).addSnapshotListener { snap, _ -> owner = snap?.exists() == true }
        onDispose { listener.remove() }
    }
    if (owner) Image(painterResource(R.drawable.ic_pirtok), contentDescription = "Значок Pirtok",
        modifier = Modifier.padding(start = 8.dp).size(26.dp).clip(CircleShape).clickable { Banner.shown = true })
}

/** Плашка внизу экрана, появляется при нажатии на значок. */
@Composable
internal fun BadgeBanner(modifier: Modifier = Modifier) {
    LaunchedEffect(Banner.shown) { if (Banner.shown) { delay(4000); Banner.shown = false } }
    AnimatedVisibility(Banner.shown, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Row(Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xF2222630))
            .clickable { Banner.shown = false }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_pirtok), null, Modifier.size(34.dp).clip(CircleShape))
            Text("🥟", fontSize = 26.sp, modifier = Modifier.padding(horizontal = 10.dp))
            Text("pir", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
    }
}
