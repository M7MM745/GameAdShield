package com.gameadshield.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gameadshield.Engine
import com.gameadshield.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class FilterUpdateWorker(private val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = if (updateAll(ctx)) Result.success() else Result.retry()

    companion object {
        suspend fun updateAll(ctx: Context): Boolean = withContext(Dispatchers.IO) {
            var ok = true
            val dir = File(ctx.filesDir, "filters").apply { mkdirs() }
            for (u in Settings(ctx).lists) {
                try {
                    require(u.startsWith("https://"))          // HTTPS only
                    val c = URL(u).openConnection() as HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 30000
                    if (c.responseCode != 200) { ok = false; continue }
                    val tmp = File(dir, "${u.hashCode()}.tmp")
                    c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    tmp.renameTo(File(dir, "${u.hashCode()}.txt"))
                } catch (_: Exception) { ok = false }
            }
            Engine.reload(ctx)
            ok
        }
    }
}
