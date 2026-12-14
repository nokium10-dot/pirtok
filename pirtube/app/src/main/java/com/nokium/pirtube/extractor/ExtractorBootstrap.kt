package com.nokium.pirtube.extractor
import okhttp3.OkHttpClient
import okhttp3.Request as HttpRequest
import okhttp3.RequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
class ExtractorBootstrap {
 companion object {
  fun initialize(client: OkHttpClient) {
   NewPipe.init(object : Downloader() {
    override fun execute(request: Request): Response {
     val builder = HttpRequest.Builder().url(request.url()).header("User-Agent","Mozilla/5.0 (Android) PirTube/1.0")
     request.headers().forEach { (key, values) -> values.forEach { builder.addHeader(key,it) } }
     val payload = request.dataToSend()?.let { RequestBody.create(null,it) }
     builder.method(request.httpMethod(),payload)
     return client.newCall(builder.build()).execute().use { response ->
      Response(response.code,response.message,response.headers.toMultimap(),response.body?.string(),response.request.url.toString())
     }
    }
   })
  }
 }
}
