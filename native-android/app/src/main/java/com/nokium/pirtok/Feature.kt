package com.nokium.pirtok

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import androidx.media3.ui.PlayerView
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random

/** Ссылки в комментариях запрещены. */
private val LINK = Regex("(?i)(https?://|www\\.|\\bt\\.me/|[a-z0-9-]{2,}\\.(com|ru|net|org|io|me|ly|gl|su|ua|by|kz|tk|xyz|site|online|app|cc|co|tv|info|link|club|shop|top)\\b)")
internal fun containsLink(text: String): Boolean = LINK.containsMatchIn(text)

internal fun agoLabel(ms: Long): String {
    if (ms <= 0L) return "сейчас"
    val s = (System.currentTimeMillis() - ms) / 1000
    return when {
        s < 60 -> "сейчас"
        s < 3600 -> "${s / 60}м."
        s < 86400 -> "${s / 3600}ч."
        s < 604800 -> "${s / 86400}д."
        s < 2592000 -> "${s / 604800}нед."
        else -> "${s / 2592000}мес."
    }
}

internal fun plural(n: Int, one: String, few: String, many: String): String {
    val m = n % 100
    val d = n % 10
    return if (m in 11..14) many else when (d) { 1 -> one; 2, 3, 4 -> few; else -> many }
}

internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** Правки видео: хранятся рядом с видео и применяются при просмотре. */
internal data class VideoEdit(
    val start: Long = 0L, val end: Long = 0L, val speed: Float = 1f, val filter: String = "none",
    val text: String = "", val textColor: Long = 0xFFFFFFFF, val textPos: Int = 2, val volume: Float = 1f
) {
    val trimmed: Boolean get() = end > start
    fun toMap(): Map<String, Any> {
        val m = HashMap<String, Any>()
        if (trimmed) { m["trimStart"] = start; m["trimEnd"] = end }
        if (speed != 1f) m["editSpeed"] = speed.toDouble()
        if (filter != "none") m["filter"] = filter
        if (text.isNotBlank()) { m["overlayText"] = text; m["overlayColor"] = textColor; m["overlayPos"] = textPos.toLong() }
        if (volume != 1f) m["editVolume"] = volume.toDouble()
        return m
    }
    companion object {
        fun from(d: Map<String, Any?>) = VideoEdit(
            (d["trimStart"] as? Number)?.toLong() ?: 0L, (d["trimEnd"] as? Number)?.toLong() ?: 0L,
            (d["editSpeed"] as? Number)?.toFloat() ?: 1f, d["filter"] as? String ?: "none",
            d["overlayText"] as? String ?: "", (d["overlayColor"] as? Number)?.toLong() ?: 0xFFFFFFFF,
            (d["overlayPos"] as? Number)?.toInt() ?: 2, (d["editVolume"] as? Number)?.toFloat() ?: 1f
        )
    }
}

internal val FILTERS = listOf(
    "none" to "Оригинал", "bw" to "Ч/Б", "sepia" to "Сепия", "warm" to "Тёплый",
    "cool" to "Холодный", "vivid" to "Яркий", "fade" to "Выцветший", "noir" to "Нуар"
)

internal fun filterMatrix(id: String): ColorMatrix? = when (id) {
    "bw" -> ColorMatrix().apply { setSaturation(0f) }
    "sepia" -> ColorMatrix(floatArrayOf(
        .393f, .769f, .189f, 0f, 0f, .349f, .686f, .168f, 0f, 0f, .272f, .534f, .131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    "warm" -> ColorMatrix(floatArrayOf(
        1.12f, 0f, 0f, 0f, 8f, 0f, 1.02f, 0f, 0f, 0f, 0f, 0f, .85f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    "cool" -> ColorMatrix(floatArrayOf(
        .9f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1.15f, 0f, 10f, 0f, 0f, 0f, 1f, 0f))
    "vivid" -> ColorMatrix().apply { setSaturation(1.7f) }
    "fade" -> ColorMatrix(floatArrayOf(
        .85f, 0f, 0f, 0f, 30f, 0f, .85f, 0f, 0f, 30f, 0f, 0f, .85f, 0f, 30f, 0f, 0f, 0f, 1f, 0f))
    "noir" -> ColorMatrix().apply {
        setSaturation(0f)
        postConcat(ColorMatrix(floatArrayOf(
            1.5f, 0f, 0f, 0f, -40f, 0f, 1.5f, 0f, 0f, -40f, 0f, 0f, 1.5f, 0f, -40f, 0f, 0f, 0f, 1f, 0f)))
    }
    else -> null
}

/** Плеер на TextureView: на нём работают цветовые фильтры и обрезка по кругу. */
internal fun newPlayerView(context: Context): PlayerView =
    LayoutInflater.from(context).inflate(R.layout.player_texture, null) as PlayerView

internal fun applyFilter(view: PlayerView, id: String) {
    if (view.tag == id) return
    view.tag = id
    val texture = view.videoSurfaceView as? TextureView ?: return
    val matrix = filterMatrix(id)
    if (matrix == null) texture.setLayerType(View.LAYER_TYPE_NONE, null)
    else texture.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
}

/** Рекомендации: вес интересов растёт от лайков, досмотров, комментариев и падает от быстрых пролистываний. */
internal object Reco {
    private val weights = HashMap<String, Float>()
    private val noise = HashMap<String, Float>()
    private val seen = LinkedHashSet<String>()
    private val random = Random(System.nanoTime())
    private var appContext: Context? = null
    private val tagRegex = Regex("#[\\p{L}\\p{N}_]+")
    private val wordRegex = Regex("\\p{L}{4,}")

    fun load(context: Context) {
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences("pirtok_reco", Context.MODE_PRIVATE)
        runCatching {
            prefs.getString("w", null)?.let { raw -> JSONObject(raw).let { o -> o.keys().forEach { weights[it] = o.getDouble(it).toFloat() } } }
            prefs.getString("s", null)?.split(",")?.filter { it.isNotBlank() }?.let { seen.addAll(it) }
        }
    }

    private fun save() {
        val context = appContext ?: return
        val json = JSONObject()
        weights.forEach { (k, v) -> json.put(k, v.toDouble()) }
        context.getSharedPreferences("pirtok_reco", Context.MODE_PRIVATE).edit()
            .putString("w", json.toString()).putString("s", seen.joinToString(",")).apply()
    }

    private fun keys(title: String, uid: String): List<Pair<String, Float>> {
        val text = title.lowercase()
        val out = ArrayList<Pair<String, Float>>()
        tagRegex.findAll(text).forEach { out.add("t:" + it.value to 1f) }
        if (uid.isNotBlank()) out.add("a:$uid" to 0.8f)
        wordRegex.findAll(tagRegex.replace(text, " ")).take(6).forEach { out.add("w:" + it.value to 0.3f) }
        return out
    }

    fun event(title: String, uid: String, amount: Float) {
        weights.replaceAll { _, v -> v * 0.995f }
        keys(title, uid).forEach { (key, share) ->
            weights[key] = ((weights[key] ?: 0f) + amount * share).coerceIn(-10f, 30f)
        }
        if (weights.size > 400) {
            val keep = weights.entries.sortedByDescending { kotlin.math.abs(it.value) }.take(300).associate { it.key to it.value }
            weights.clear(); weights.putAll(keep)
        }
        save()
    }

    /** Время просмотра: быстрый пролистыватель = минус, досмотр = плюс. */
    fun watched(title: String, uid: String, spentMs: Long, durationMs: Long) {
        if (spentMs < 1500) event(title, uid, -0.8f)
        else if (durationMs > 0) event(title, uid, (spentMs.toFloat() / durationMs).coerceAtMost(1.5f) * 1.5f)
    }

    fun markSeen(id: String) {
        seen.add(id)
        while (seen.size > 300) seen.remove(seen.first())
        save()
    }

    fun <T> rank(items: List<T>, id: (T) -> String, title: (T) -> String, uid: (T) -> String,
                 views: (T) -> Long, created: (T) -> Long): List<T> {
        val now = System.currentTimeMillis()
        val scored = items.map { item ->
            var score = 0f
            keys(title(item), uid(item)).forEach { (key, share) -> score += (weights[key] ?: 0f) * share }
            val ageHours = if (created(item) > 0) (now - created(item)) / 3_600_000.0 else 500.0
            score += (2.5 * exp(-ageHours / 72.0)).toFloat() + (0.35 * ln(1.0 + views(item))).toFloat()
            if (id(item) in seen) score -= 4f
            score += noise.getOrPut(id(item)) { random.nextFloat() * 2f }
            item to score
        }.sortedByDescending { it.second }.map { it.first }
        // Не ставим подряд два видео одного автора.
        val rest = ArrayList(scored)
        val out = ArrayList<T>()
        while (rest.isNotEmpty()) {
            val last = out.lastOrNull()?.let(uid)
            val index = rest.indexOfFirst { uid(it) != last }.let { if (it < 0) 0 else it }
            out.add(rest.removeAt(index))
        }
        return out
    }
}
