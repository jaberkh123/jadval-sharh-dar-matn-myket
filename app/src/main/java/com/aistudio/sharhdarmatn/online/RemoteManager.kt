package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aistudio.sharhdarmatn.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  اسلاگ‌های ریموت اپ شرح در متن — GET /api/v1/remote?app=sharh&vc=…
 * ────────────────────────────────────────────────────────────────────────────
 *  پیام‌های هدفمند پنل (slugهای «msg_*» — همان قواعد جدول بزرگسال):
 *   {
 *     "id": "…", "title": "…", "body": "…",
 *     "button": "…", "link": "https://… | bazaar://details?id=PKG | intent://…",
 *     "sections": ["general","duel",…],      ← پیش‌فرض ["general"]
 *     "min_vc": 0, "max_vc": 9999, "vcs": [45],
 *     "repeat": "once" | "session" | "always",
 *     "priority": 0
 *   }
 *  قواعد کامل بخش‌ها و تکرار در MessagesManager.kt.
 *  دریافت اول بعد از init و سپس هر ۵ دقیقه؛ آخرین پاسخ در prefs کش می‌شود
 *  تا بدون اینترنت هم پیام‌های «یک‌بار» از دست نروند.
 */
object RemoteManager {

    private const val TAG = "RemoteConfig"
    private const val PREFS_NAME = "sharh_remote_prefs"
    private const val CACHE_KEY = "cache_remote_json"
    private const val FETCH_INTERVAL_MS = 5L * 60L * 1000L

    private var prefs: SharedPreferences? = null
    private var initialized = false

    /** کلیدهای «دیده‌شده» — State قابل‌مشاهده برای Compose (بستن فوری پنجره) */
    var seenKeys by mutableStateOf<Set<String>>(emptySet())
        private set

    fun shouldShow(kind: String, id: String): Boolean =
        "${kind}_$id" !in seenKeys

    fun markShown(kind: String, id: String) {
        val k = "${kind}_$id"
        if (k in seenKeys) return
        seenKeys = seenKeys + k
        prefs?.edit()?.putStringSet("seen_keys", seenKeys)?.apply()
    }

    /** راه‌اندازی از MainActivity (با lifecycleScope) — idempotent */
    fun init(context: Context, coroutineScope: CoroutineScope) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        seenKeys = prefs?.getStringSet("seen_keys", emptySet())?.toSet() ?: emptySet()
        prefs?.getString(CACHE_KEY, null)?.let { parse(it) }
        coroutineScope.launch {
            fetchOnce()
            while (isActive) {
                delay(FETCH_INTERVAL_MS)
                fetchOnce()
            }
        }
    }

    private suspend fun fetchOnce() = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = ServerConfig.HTTP + "/api/v1/remote?app=" + ServerConfig.APP_ID +
                "&vc=" + BuildConfig.VERSION_CODE
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.d(TAG, "fetch http ${connection.responseCode}")
                return@withContext
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            prefs?.edit()?.putString(CACHE_KEY, body)?.apply()
            parse(body)
        } catch (e: Exception) {
            Log.d(TAG, "fetch failed: ${e.message}")
        } finally {
            try { connection?.disconnect() } catch (_: Exception) { }
        }
    }

    private fun parse(body: String) {
        try {
            val obj = JSONObject(body)
            val slugs = obj.optJSONObject("slugs") ?: return
            val msgs = ArrayList<SectionMessage>()
            val keys = slugs.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!key.startsWith("msg_")) continue
                val s = slugs.optJSONObject(key) ?: continue
                val p = s.optJSONObject("payload") ?: continue
                val title = p.optStringOrNull("title")
                val text = p.optStringOrNull("body")
                if (title.isNullOrBlank() && text.isNullOrBlank()) continue
                val sections = p.optJSONArray("sections")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optStringOrNull(i.toString()) }
                        .map { it.trim() }.filter { it.isNotEmpty() }
                } ?: listOf("general")
                val vcs = p.optJSONArray("vcs")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optStringOrNull(i.toString())?.trim()?.toIntOrNull()
                    }
                } ?: emptyList()
                val rep = p.optStringOrNull("repeat")?.trim()?.lowercase()
                msgs.add(
                    SectionMessage(
                        id = p.optStringOrNull("id").takeIf { !it.isNullOrBlank() }
                            ?: s.optStringOrNull("updated_at").takeIf { !it.isNullOrBlank() }
                            ?: key,
                        title = title,
                        body = text ?: "",
                        link = p.optStringOrNull("link")?.takeIf { it.isNotBlank() },
                        button = p.optStringOrNull("button")?.takeIf { it.isNotBlank() },
                        sections = sections,
                        minVc = p.optStringOrNull("min_vc")?.trim()?.toIntOrNull() ?: 0,
                        maxVc = p.optStringOrNull("max_vc")?.trim()?.toIntOrNull() ?: Int.MAX_VALUE,
                        vcs = vcs,
                        repeat = if (rep == "session" || rep == "always") rep else "once",
                        priority = p.optStringOrNull("priority")?.trim()?.toIntOrNull() ?: 0,
                    )
                )
            }
            MessagesManager.onMessages(msgs)
        } catch (e: Exception) {
            Log.d(TAG, "parse failed: ${e.message}")
        }
    }

    /** باز کردن لینک پیام: مایکت/بازار، intent، یا مرورگر */
    fun openLink(context: Context, link: String?) {
        val l = link?.trim()?.takeIf { !it.isNullOrBlank() } ?: return
        val marketPkg = marketPackageFromLink(l)
        if (marketPkg != null) {
            val openedMyket = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$marketPkg"))
                        .setPackage("ir.mservices.market")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
            if (openedMyket) return
            val openedBazaar = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://details?id=$marketPkg"))
                        .setPackage("com.farsitel.bazaar")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
            if (openedBazaar) return
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$marketPkg"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        if (l.startsWith("intent://", true) || l.startsWith("intent:", true)) {
            runCatching {
                context.startActivity(
                    Intent.parseUri(l, Intent.URI_INTENT_SCHEME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(l))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun marketPackageFromLink(link: String): String? {
        val m = Regex("details\\?id=([A-Za-z0-9_.]+)").find(link) ?: return null
        return m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return try { getString(key) } catch (_: Exception) { null }
    }

    private fun JSONArray.optStringOrNull(index: String): String? {
        val i = index.toIntOrNull() ?: return null
        if (i < 0 || i >= length()) return null
        if (isNull(i)) return null
        return try { getString(i) } catch (_: Exception) { null }
    }
}
