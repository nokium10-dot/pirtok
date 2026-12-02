package com.nokium.pirtok

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class IconStyle(val id: String, val title: String, val alias: String, val bg: Int, val fg: Int)

internal val ICON_STYLES = listOf(
    IconStyle("default", "Классика", "IconDefault", R.drawable.ic_bg_default, R.drawable.ic_fg_default),
    IconStyle("lavender", "Лаванда", "IconLavender", R.drawable.ic_bg_lavender, R.drawable.ic_fg_lavender),
    IconStyle("gold", "Золото", "IconGold", R.drawable.ic_bg_gold, R.drawable.ic_fg_gold),
    IconStyle("graffiti", "Граффити", "IconGraffiti", R.drawable.ic_bg_graffiti, R.drawable.ic_fg_graffiti),
    IconStyle("chrome", "Металл", "IconChrome", R.drawable.ic_bg_chrome, R.drawable.ic_fg_chrome),
    IconStyle("retro", "Ностальгия", "IconRetro", R.drawable.ic_bg_retro, R.drawable.ic_fg_retro),
    IconStyle("glitch", "Глитч", "IconGlitch", R.drawable.ic_bg_glitch, R.drawable.ic_fg_glitch),
    IconStyle("cheese", "Сыр", "IconCheese", R.drawable.ic_bg_cheese, R.drawable.ic_fg_cheese),
    IconStyle("neon", "Неон", "IconNeon", R.drawable.ic_bg_neon, R.drawable.ic_fg_neon)
)

internal val ACCENTS = listOf(0xFF25D9C2, 0xFFFE2C55, 0xFF4361EE, 0xFFE53935, 0xFF2ECC71, 0xFFA23BE8, 0xFFF39C12)

/** Включаем выбранный значок и выключаем остальные. Лаунчер может обновить значок с задержкой. */
internal fun setIconStyle(context: Context, id: String) {
    val pm = context.packageManager
    fun component(s: IconStyle) = ComponentName(context.packageName, "com.nokium.pirtok.${s.alias}")
    ICON_STYLES.filter { it.id == id }.forEach {
        pm.setComponentEnabledSetting(component(it), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    }
    ICON_STYLES.filter { it.id != id }.forEach {
        pm.setComponentEnabledSetting(component(it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

internal fun typographyFor(font: Int): Typography {
    val family = when (font) { 1 -> FontFamily.Serif; 2 -> FontFamily.Monospace; 3 -> FontFamily.Cursive; else -> FontFamily.Default }
    val b = Typography()
    return Typography(
        displayLarge = b.displayLarge.copy(fontFamily = family), displayMedium = b.displayMedium.copy(fontFamily = family),
        displaySmall = b.displaySmall.copy(fontFamily = family), headlineLarge = b.headlineLarge.copy(fontFamily = family),
        headlineMedium = b.headlineMedium.copy(fontFamily = family), headlineSmall = b.headlineSmall.copy(fontFamily = family),
        titleLarge = b.titleLarge.copy(fontFamily = family), titleMedium = b.titleMedium.copy(fontFamily = family),
        titleSmall = b.titleSmall.copy(fontFamily = family), bodyLarge = b.bodyLarge.copy(fontFamily = family),
        bodyMedium = b.bodyMedium.copy(fontFamily = family), bodySmall = b.bodySmall.copy(fontFamily = family),
        labelLarge = b.labelLarge.copy(fontFamily = family), labelMedium = b.labelMedium.copy(fontFamily = family),
        labelSmall = b.labelSmall.copy(fontFamily = family)
    )
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = Color(0xFF9AA7B8), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF151B26)).padding(16.dp), content = content)
}

/** Экран «Внешний вид»: панель вкладок, иконка приложения, акцентный цвет, шрифт. */
@Composable
internal fun AppearanceScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Назад") }
            Text("Внешний вид", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(48.dp))
        }
        LookSection()
        Section("Иконка приложения") {
            ICON_STYLES.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    row.forEach { style ->
                        val selected = Prefs.iconStyle == style.id
                        Column(Modifier.weight(1f).clickable {
                            Prefs.iconStyle = style.id; Prefs.save(context); setIconStyle(context, style.id)
                            android.widget.Toast.makeText(context, "Иконка «${style.title}» включена. Лаунчер обновит её через пару секунд", android.widget.Toast.LENGTH_LONG).show()
                        }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                                .border(if (selected) 3.dp else 0.dp, if (selected) Color(Prefs.accent) else Color.Transparent, RoundedCornerShape(18.dp))) {
                                Image(painterResource(style.bg), null, Modifier.matchParentSize())
                                Image(painterResource(style.fg), null, Modifier.matchParentSize())
                            }
                            Text(style.title, fontSize = 12.sp, maxLines = 1, color = if (selected) Color(Prefs.accent) else Color.Gray,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Section("Акцентный цвет приложения") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ACCENTS.forEach { c ->
                    val selected = Prefs.accent == c
                    Box(Modifier.size(46.dp).clip(CircleShape).background(Color(c))
                        .border(if (selected) 3.dp else 0.dp, Color.White, CircleShape)
                        .clickable { Prefs.accent = c; Prefs.save(context) }, contentAlignment = Alignment.Center) {
                        if (selected) Icon(Icons.Default.Check, null, tint = Color.Black)
                    }
                }
            }
        }
        Section("Шрифт") {
            listOf("По умолчанию", "С засечками", "Моноширинный", "Рукописный").forEachIndexed { index, title ->
                Row(Modifier.fillMaxWidth().clickable { Prefs.font = index; Prefs.save(context) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), fontSize = 17.sp,
                        fontFamily = when (index) { 1 -> FontFamily.Serif; 2 -> FontFamily.Monospace; 3 -> FontFamily.Cursive; else -> FontFamily.Default })
                    RadioButton(selected = Prefs.font == index, onClick = { Prefs.font = index; Prefs.save(context) })
                }
            }
        }
    }
}
