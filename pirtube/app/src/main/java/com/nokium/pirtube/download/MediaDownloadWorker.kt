package com.nokium.pirtube.download
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.net.URL
class MediaDownloadWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
 override suspend fun doWork():Result {
  val url=inputData.getString(KEY_URL)?:return Result.failure()
  val title=inputData.getString(KEY_TITLE)?: "PirTube media"
  return try {
   val dir=File(applicationContext.getExternalFilesDir(null),"PirTube")
   if(!dir.exists()&&!dir.mkdirs()) return Result.failure()
   val file=File(dir,"${System.currentTimeMillis()}-${title.replace(Regex("[^A-Za-z0-9._-]"),"_").take(40)}.mp4")
   URL(url).openConnection().apply { connectTimeout=20000;readTimeout=60000 }.getInputStream().use { input -> file.outputStream().use { input.copyTo(it) } }
   Result.success(workDataOf(KEY_PATH to file.absolutePath))
  } catch (_:Exception) { Result.retry() }
 }
 companion object { const val KEY_URL="url";const val KEY_TITLE="title";const val KEY_PATH="path" }
}
