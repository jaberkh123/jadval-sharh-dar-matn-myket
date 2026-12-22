package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  کانفیگ نردبان مدال از سرور (پورت کامل از جدول بزرگسال v2.54 — رکورد ۱۱۶)
 * ────────────────────────────────────────────────────────────────────────────
 *  ① GET /api/v1/medals ← نردبان کامل پنل‌محور: {"ok":true,"mode":"words",
 *     "version":N,"medals":[{ord,name,min_words,min_puzzles,min_english,media_v},…]}
 *  ② اگر آن جواب نداد: کانفیگ قدیمی تراویا رنک
 *     GET /api/v1/travellia/medal-config → {"ok":true,"config":{…}}
 *
 *  مدیر همه‌چیز را از تب «🏆 قوانین مدال‌ها» پنل ادمین عوض می‌کند — بدون انتشار
 *  نسخهٔ جدید. اپ هر ۳۰ دقیقه تازه می‌کند و بعد از هر تغییر، ارزیابی مدال‌ها
 *  دوباره اجرا می‌شود.
 *
 *  استحکام (هیچ‌وقت کرش نمی‌کند):
 *   • بدون اینترنت / تایم‌اوت / ۴۰۴ / JSON خراب → سکوت؛ نردبان قبلی می‌ماند
 *   • آخرین کانفیگ معتبر در SharedPreferences کش می‌شود (بقای بعد از ری‌استارت)
 *   • قبل از اولین fetch، کش محلی اعمال می‌شود تا بازیکن آفلاین قواعدش را داشته باشد
 *   • فیلدهای نامعتبر داخل JSON هم توسط MedalManager.applyServerJson رد می‌شوند
 */
object MedalConfigManager {

    private const val TAG = "MedalConfig"
    private const val BASE = ServerConfig.HTTP
    private const val PREFS_NAME = "medal_config"
    private const val KEY_JSON = "last_config_json"
    private const val REFRESH_MS = 30 * 60_000L            // هر ۳۰ دقیقه

    private val ENDPOINTS = listOf(
        "/api/v1/medals",                  // ① نردبان کامل پنل (رکورد ۱۱۶)
        "/api/v1/travellia/medal-config",  // ② کانفیگ قدیمی تراویا رنک
    )

    /** بعد از اعمال یک کانفیگ تازه از سرور صدا زده می‌شود (برای ارزیابی دوبارهٔ مدال‌ها) */
    @Volatile
    var onConfigApplied: (() -> Unit)? = null

    private var started = false

    fun ensureStarted(context: Context, scope: CoroutineScope) {
        if (started) return
        started = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // ① کش محلی (آخرین نردبانی که سرور داد)
        try {
            prefs.getString(KEY_JSON, null)?.let { raw ->
                if (MedalManager.applyServerJson(JSONObject(raw))) {
                    Log.d(TAG, "cached config applied")
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "cached config parse failed: ${e.message}")
        }
        // ② حلقهٔ دریافت از سرور — همهٔ خطاها بلعیده می‌شود
        scope.launch {
            while (isActive) {
                fetchOnce(prefs)
                delay(REFRESH_MS)
            }
        }
    }

    private suspend fun fetchOnce(prefs: android.content.SharedPreferences) {
        val applied = withContext(Dispatchers.IO) {
            var changed = false
            for (path in ENDPOINTS) {
                var connection: HttpURLConnection? = null
                try {
                    connection = URL("$BASE$path").openConnection() as HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 10_000
                    connection.setRequestProperty("Accept", "application/json")
                    if (connection.responseCode in 200..299) {
                        val text = connection.inputStream.bufferedReader().use { it.readText() }
                        val obj = JSONObject(text)
                        val cfg = obj.optJSONObject("config") ?: obj   // lenient: بدنهٔ خام هم قبول
                        changed = MedalManager.applyServerJson(cfg)
                        prefs.edit().putString(KEY_JSON, cfg.toString()).apply()
                        if (changed) Log.i(TAG, "server config applied from $path")
                        break
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "fetch $path failed: ${e.message}")
                } finally {
                    try { connection?.disconnect() } catch (_: Exception) { }
                }
            }
            changed
        }
        if (applied) onConfigApplied?.invoke()
    }
}
