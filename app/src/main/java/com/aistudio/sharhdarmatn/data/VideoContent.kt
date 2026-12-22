package com.aistudio.sharhdarmatn.data

import android.content.Context

/**
 * فهرستِ ویدیوهای همراهِ برنامه (v3.0.0).
 *
 * فایل‌های ویدیو در پوشهٔ `assets/videos/` قرار می‌گیرند و «نامِ فایل بدونِ
 * پسوند» باید دقیقاً شناسهٔ جدول باشد (مثلاً `videos/ferdowsi.mp4` → جدولِ
 * ferdowsi). با این طراحی، افزودنِ ویدیو فقط کپیِ فایلِ فشرده‌شده در assets است
 * و هیچ تغییری در کد لازم نیست — فهرست به‌صورت خودکار از assets خوانده می‌شود.
 *
 * فشرده‌سازی ویدیوها با اسکریپتِ `scripts/compress_videos.sh` انجام می‌شود:
 * H.264 (پروفایلِ baseline تا روی دستگاه‌های قدیمی هم پخش شود)، حداکثر ۴۸۰p،
 * صدا مونوِ ۳۲kbps — حجمِ هر کلیپ کوتاه معمولاً زیرِ ۱-۲ مگابایت می‌ماند.
 */
object VideoContent {

    /** پسوندهای ویدیوییِ پذیرفته‌شده در assets/videos/ */
    private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "webm", "3gp")

    /** نقشهٔ «شناسهٔ جدول → نامِ فایل در assets/videos/» — یک‌بار خوانده می‌شود */
    private val videoMap: MutableMap<String, String> = mutableMapOf()

    @Volatile
    private var loaded = false

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            loaded = true
            try {
                context.assets.list("videos")?.forEach { name ->
                    val dot = name.lastIndexOf('.')
                    if (dot > 0 && name.substring(dot + 1).lowercase() in VIDEO_EXTENSIONS) {
                        videoMap[name.substring(0, dot)] = name
                    }
                }
            } catch (_: Exception) {
                // پوشهٔ videos وجود ندارد → هیچ ویدیویی نیست
            }
        }
    }

    /** نامِ فایلِ ویدیوی این جدول در assets/videos/ (یا null اگر ویدیو ندارد) */
    fun videoAssetFor(context: Context, puzzleId: String): String? {
        ensureLoaded(context)
        return videoMap[puzzleId]
    }
}
