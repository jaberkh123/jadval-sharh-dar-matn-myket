package com.aistudio.sharhdarmatn.online

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * رکورد ۱۱۸ — لیدربرد رقابت‌ها (صفحهٔ «🏆 رقابت‌ها»):
 *  • رقابت‌های امروز (به وقت تهران — سرور محاسبه می‌کند)
 *  • رقابت‌های زندهٔ همین الان (از رجیستری اتاق‌های حافظهٔ سرور)
 *  • تاریخچه تا یک ماه با سرچ نام/شناسه
 *
 * endpoint سرور: GET /api/v1/duels/history?app=&q=&days=&limit=&device=
 */
object DuelsHistoryManager {

    private const val TAG = "DuelsHistory"
    private const val BASE_URL = ServerConfig.HTTP

    /** scope داخلی (همان الگوی PollManager) — مستقل از SocialManager */
    private val scope = CoroutineScope(kotlinx.coroutines.Dispatchers.Default)

    /** یک ردیف رقابتِ تمام‌شده */
    data class DuelRow(
        val id: Int,
        val p1Name: String,
        val p1Device: String,
        val p2Name: String,
        val p2Device: String,
        val p1Score: Int,
        val p2Score: Int,
        val winner: String,        // '' = مساوی/بدون برنده
        val reason: String,        // time | leave | complete | disconnect | ...
        val durationS: Int,
        val startedAt: String,     // ISO-UTC سرور
        val mine: Boolean,
    )

    /** یک رقابتِ زنده (در جریان) */
    data class LiveRoom(
        val roomId: String,
        val puzzleId: String,
        val status: String,
        val elapsedS: Int,
        val players: List<LivePlayer>,
    )

    data class LivePlayer(
        val device: String,
        val name: String,
        val score: Int,
        val connected: Boolean,
        val finished: Boolean,
    )

    var today by mutableStateOf<List<DuelRow>>(emptyList())
        private set
    var live by mutableStateOf<List<LiveRoom>>(emptyList())
        private set
    var history by mutableStateOf<List<DuelRow>>(emptyList())
        private set
    var totalToday by mutableIntStateOf(0)
        private set
    var totalHistory by mutableIntStateOf(0)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    /** آخرین عبارت سرچ اجراشده — برای نمایش «نتیجه‌ای برای …» */
    var lastQuery by mutableStateOf("")
        private set

    private var busy = false

    /**
     * دریافت داده — `q` خالی = بدون سرچ (امروز + زنده + کل تاریخچه).
     * رقابت‌های زنده همیشه تازه می‌آیند؛ تاریخچه با `days` (۳۱ = یک ماه).
     */
    fun load(query: String = "", days: Int = 31) {
        if (busy) return
        busy = true
        isLoading = true
        lastError = null
        scope.launch {
            try {
                val me = AccountingManager.getDeviceId()
                val url = buildString {
                    append(BASE_URL)
                    append("/api/v1/duels/history?app=").append(ServerConfig.APP_ID)
                    append("&days=").append(days.coerceIn(1, 31))
                    append("&limit=200")
                    if (query.isNotBlank()) append("&q=").append(java.net.URLEncoder.encode(query.trim(), "UTF-8"))
                    if (me.isNotBlank()) append("&device=").append(me)
                }
                val body = httpGet(url)
                if (body == null) {
                    lastError = "اتصال به سرور برقرار نشد"
                } else {
                    val obj = JSONObject(body)
                    if (obj.optBoolean("ok")) {
                        today = parseRows(obj.optJSONArray("today"))
                        history = parseRows(obj.optJSONArray("history"))
                        totalToday = obj.optInt("total_today", today.size)
                        totalHistory = obj.optInt("total_history", history.size)
                        live = parseLive(obj.optJSONArray("live"))
                        lastQuery = query.trim()
                    } else {
                        lastError = "پاسخ نامعتبر از سرور"
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "load failed: ${e.message}")
                lastError = "خطا در دریافت تاریخچه"
            } finally {
                busy = false
                isLoading = false
            }
        }
    }

    /** فقط رقابت‌های زنده — برای رفرش خودکار تب «زنده» (سبک، بدون سرچ) */
    fun refreshLive() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val me = AccountingManager.getDeviceId()
                val url = BASE_URL + "/api/v1/duels/history?app=" + ServerConfig.APP_ID +
                        "&days=1&limit=1" + (if (me.isNotBlank()) "&device=$me" else "")
                val body = httpGet(url)
                if (body != null) {
                    val obj = JSONObject(body)
                    if (obj.optBoolean("ok")) live = parseLive(obj.optJSONArray("live"))
                }
            } catch (_: Exception) {
            } finally {
                busy = false
            }
        }
    }

    /** پاک کردن همهٔ داده‌ها (مثلاً هنگام خروج از حساب) */
    fun clear() {
        today = emptyList(); live = emptyList(); history = emptyList()
        totalToday = 0; totalHistory = 0; lastQuery = ""; lastError = null
    }

    private fun parseRows(arr: JSONArray?): List<DuelRow> {
        if (arr == null) return emptyList()
        val out = ArrayList<DuelRow>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(DuelRow(
                id = o.optInt("id", 0),
                p1Name = o.optString("p1_name", "بازیکن").ifBlank { "بازیکن" },
                p1Device = o.optString("p1_device", ""),
                p2Name = o.optString("p2_name", "بازیکن").ifBlank { "بازیکن" },
                p2Device = o.optString("p2_device", ""),
                p1Score = o.optInt("p1_score", 0),
                p2Score = o.optInt("p2_score", 0),
                winner = o.optString("winner", ""),
                reason = o.optString("reason", "time"),
                durationS = o.optInt("duration_s", 0),
                startedAt = o.optString("started_at", ""),
                mine = o.optBoolean("mine", false),
            ))
        }
        return out
    }

    private fun parseLive(arr: JSONArray?): List<LiveRoom> {
        if (arr == null) return emptyList()
        val out = ArrayList<LiveRoom>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pl = o.optJSONArray("players")
            val players = ArrayList<LivePlayer>()
            if (pl != null) {
                for (j in 0 until pl.length()) {
                    val p = pl.optJSONObject(j) ?: continue
                    players.add(LivePlayer(
                        device = p.optString("device", ""),
                        name = p.optString("name", "بازیکن").ifBlank { "بازیکن" },
                        score = p.optInt("score", 0),
                        connected = p.optBoolean("connected", true),
                        finished = p.optBoolean("finished", false),
                    ))
                }
            }
            out.add(LiveRoom(
                roomId = o.optString("room_id", ""),
                puzzleId = o.optString("puzzle_id", ""),
                status = o.optString("status", "playing"),
                elapsedS = o.optInt("elapsed_s", 0),
                players = players,
            ))
        }
        return out
    }

    private suspend fun httpGet(url: String): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return@withContext null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Log.d(TAG, "get failed: ${e.message}")
            null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) { }
        }
    }

    // ── نگاشت دلیل پایان رقابت به متن فارسی (همان reasonهای سرور) ──
    fun reasonText(reason: String): String = when (reason) {
        "time" -> "پایان وقت"
        "leave" -> "انصراف"
        "complete" -> "تکمیل جدول"
        "disconnect" -> "قطع اتصال"
        "cancel" -> "لغو"          // v2.63 — بازیِ لغوشده (لِفت/قطعِ طرفِ جلو، کوتاه یا هردو قطع)
        "forfeit" -> "واگذاری"
        "abandon" -> "رها کردن"
        else -> "پایان"
    }
}
