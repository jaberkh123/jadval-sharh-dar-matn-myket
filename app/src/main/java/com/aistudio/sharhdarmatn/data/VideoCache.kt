package com.aistudio.sharhdarmatn.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * v3.5 — کشِ بی‌صدای ویدیوهای جدول‌های داخلی («دانلود مخفیانه» از پنل).
 *
 * فایل‌ها در `filesDir/videos/<id>.mp4` با نشانگر `<id>.src` (آدرسِ دانلودشده) نگه داشته
 * می‌شوند؛ اگر آدرس در پنل عوض شود نشانگر نمی‌خواند و دانلود تازه آغاز می‌شود. دانلود در
 * تک‌نخستِ جدا (daemon) انجام می‌شود تا هیچ‌جا از رونمایی UI کند نشود و شکستش بی‌صدا
 * بماند — در آن صورت پخش استریمیِ URL جایگزین می‌ماند.
 */
object VideoCache {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "video-cache").apply { isDaemon = true }
    }

    private fun dir(context: Context): File =
        File(context.filesDir, "videos").apply { mkdirs() }

    fun fileFor(context: Context, id: String): File = File(dir(context), "$id.mp4")
    private fun srcFor(context: Context, id: String): File = File(dir(context), "$id.src")

    /** فایل محلیِ هم‌آدرس و تازه (درست همان URL) — یا null */
    fun localFile(context: Context, id: String, url: String): File? {
        if (url.isBlank()) return null
        val f = fileFor(context, id)
        val src = srcFor(context, id)
        return if (f.exists() && f.length() > 0 && src.exists() && src.readText() == url) f else null
    }

    /** دانلود در پس‌زمینه اگر لازم باشد (idempotent — از دانلود تکراری جلوگیری می‌شود) */
    fun ensure(context: Context, id: String, url: String) {
        if (url.isBlank() || id.isBlank()) return
        if (localFile(context, id, url) != null) return
        val appContext = context.applicationContext
        executor.execute {
            try {
                if (localFile(appContext, id, url) != null) return@execute
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 60_000
                conn.instanceFollowRedirects = true
                conn.connect()
                if (conn.responseCode !in 200..299) return@execute
                val tmp = File(dir(appContext), "$id.mp4.part")
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmp.length() <= 0) {
                    tmp.delete()
                    return@execute
                }
                val target = fileFor(appContext, id)
                if (!tmp.renameTo(target)) {
                    target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.delete()
                        return@execute
                    }
                }
                srcFor(appContext, id).writeText(url)
            } catch (_: Exception) {
                // بی‌صدا شکست بخورد — پخش استریمی جایگزین می‌ماند
            }
        }
    }

    /** حذف فایل محلی (وقتی پنل ویدیو را پاک کرد) */
    fun clear(context: Context, id: String) {
        fileFor(context, id).delete()
        srcFor(context, id).delete()
        File(dir(context), "$id.mp4.part").delete()
    }
}
