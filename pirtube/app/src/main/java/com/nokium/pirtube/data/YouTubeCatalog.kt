package com.nokium.pirtube.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class VideoItem(val id: String, val title: String, val channel: String, val thumbnail: String)

class YouTubeCatalog {
    private val client = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun popular(apiKey: String): List<VideoItem> =
        request("https://www.googleapis.com/youtube/v3/videos?part=snippet&chart=mostPopular&maxResults=25&regionCode=RU&key=${enc(apiKey)}")

    suspend fun search(apiKey: String, query: String): List<VideoItem> =
        request("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=25&q=${enc(query)}&key=${enc(apiKey)}")

    private suspend fun request(url: String): List<VideoItem> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val error = runCatching { JSONObject(body).getJSONObject("error").getString("message") }.getOrNull()
                    throw IllegalStateException(error ?: "HTTP ${response.code}")
                }
                val root = JSONObject(body)
                val array = root.optJSONArray("items") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val idObject = item.optJSONObject("id")
                        val id = idObject?.optString("videoId")?.takeIf { !it.isNullOrBlank() }
                            ?: item.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val snippet = item.optJSONObject("snippet") ?: continue
                        val thumbnails = snippet.optJSONObject("thumbnails")
                        val image = thumbnails?.optJSONObject("high")?.optString("url")
                            ?: thumbnails?.optJSONObject("medium")?.optString("url")
                            ?: thumbnails?.optJSONObject("default")?.optString("url") ?: ""
                        add(VideoItem(id, snippet.optString("title"), snippet.optString("channelTitle"), image))
                    }
                }
            }
        }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
}
