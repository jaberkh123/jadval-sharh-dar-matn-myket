package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  رقابت آنلاین شهر جدول — کلاینت WebSocket (۱به۱، ۱۰ دقیقه، حروف درست بیشتر)
 * ────────────────────────────────────────────────────────────────────────────
 *  قواعد (منبع واحد حقیقت = سرور: services/shahr-jadval/app/routers/duel.py):
 *   • مدت رقابت ۶۰۰ ثانیه (۱۰ دقیقه) — شمارش سمت سرور
 *   • برنده = بیشترین «حرف درست» (هر خانهٔ درست یک‌بار حساب می‌شود)
 *   • چت: هر ۳۰ ثانیه یک پیام، حداکثر ۲۰ کلمه
 *   • ایموجی: هر ۵ ثانیه یک‌بار
 *   • کلاینت فقط (خانه، حرف) می‌فرستد؛ سرور با راه‌حل جدول چک می‌کند (ضدتقلب)
 *
 *  جریان (v2.00): queue(ids) → matched → start «جدول همیشه از سرور می‌آید»
 *  (مخزن جدول‌های پنل ادمین → استخر داخلی سرور) — اپ دیگر جدول از بانک خودش نمی‌فرستد
 *  → حروف/چت/ایموجی → end (time | finish | leave | disconnect)
 *  قطعی: تا ۴۵ ثانیه (rec151) با rejoin(room) برمی‌گردیم؛ بعدش باخت است.
 */
object DuelManager {

    private const val TAG = "Duel"
    private const val BASE_HTTP = ServerConfig.HTTP
    private const val BASE_WS = ServerConfig.WS_DUEL
    private const val WS_DUEL_LOBBY_BASE = ServerConfig.WS_DUEL_LOBBY

    // ── قواعد — باید با سرور هماهنگ بماند ──
    const val DUEL_DURATION_S = 600
    // رکورد ۸۵ — محدودیت ۳۰ ثانیه‌ای چت حذف شد (درخواست کاربر)؛ سرور هم next_in=0 می‌دهد
    const val CHAT_COOLDOWN_S = 0
    const val CHAT_MAX_WORDS = 20
    const val EMOJI_COOLDOWN_S = 5
    // rec151 — پنجرهٔ بازگشت بعد از قطعی: ۱۵ → ۴۵ ثانیه (هم‌پا با DUEL_DISCONNECT_GRACE_S
    // سرور آرنا). بدون این، کلاینت خودش زودتر از سرور دست می‌کشید و بازیکنِ برگشته
    // بازنده می‌شد — بازی نیکپور ۱۴ دسامبر (۱۵-۴ جلو، برگشت ۹ث دیر).
    // عمومی است تا متن‌های راهنما در DuelScreens هم همین عدد را نشان دهند.
    const val DISCONNECT_GRACE_S = 45
    private const val RECONNECT_INTERVAL_MS = 2_000L
    private const val PING_INTERVAL_S = 25L

    /** ایموجی‌های قابل ارسال در رقابت */
    val EMOJIS = listOf("😀", "😂", "😮", "😢", "😎", "🤩", "😤", "😡", "👍", "👏", "🔥", "🎉")

    enum class Phase { IDLE, CONNECTING, QUEUED, MATCHED, PLAYING, ENDED }
    enum class EndResult { WIN, LOSE, DRAW }

    // ── حالت UI (Compose reactive) ──
    var phase by mutableStateOf(Phase.IDLE)
        private set
    var myName by mutableStateOf("جدول‌باز")
        private set
    var oppName by mutableStateOf("")
        private set
    var oppScore by mutableStateOf(0)
        private set
    var serverMyScore by mutableStateOf(0)
        private set
    var totalCells by mutableStateOf(0)
        private set
    var remainingSec by mutableStateOf(DUEL_DURATION_S)
        private set
    var result by mutableStateOf<EndResult?>(null)
        private set
    var endReason by mutableStateOf("")
        private set
    var queueSeconds by mutableStateOf(0)
        private set
    var queuedCount by mutableStateOf(0)
        private set
    var chatCooldownLeft by mutableStateOf(0)
        private set
    var emojiCooldownLeft by mutableStateOf(0)
        private set
    var isReconnecting by mutableStateOf(false)
        private set
    var connectionError by mutableStateOf("")
        private set
    // v2.23 — سرور گفت نسخهٔ اپ برای رقابت آنلاین قدیمی است (گیت نسخه) —
    // در UI دکمهٔ به‌روزرسانی نشان داده می‌شود و لوپ اتصال مجدد کامل قطع می‌شود
    var versionBlocked by mutableStateOf(false)
        private set

    // ── خانه‌های حل‌شده (v2.15.0) ──
    /** خانه‌های قفل‌شدهٔ رقابت: idx → true = حل من (سبز روشن برای من)، false = حل حریف (قرمز روشن برای من).
     *  حروف خانه‌های قفل برای هر دو بازیکن ثابت است و دیگر قابل تغییر نیست. */
    var duelCellOwner by mutableStateOf<Map<Int, Boolean>>(emptyMap())
        private set
    /** جایزهٔ امتیاز رتبه‌بندی که سرور در پایان داد (برنده ۲۰۰ — بقیه ۰) */
    var pointsAwarded by mutableStateOf(0)
        private set
    /** هوک ViewModel: پرکردن حرف سروری در گرید (خانهٔ حل‌شدهٔ حریف/تأیید من) */
    var onRemoteCell: ((idx: Int, ch: Char, mine: Boolean) -> Unit)? = null
    /** هوک ViewModel: بازسازی قفل/رنگ‌ها بعد از برگشت (resumed) از فهرست‌های سرور */
    var onDuelResumed: ((yours: List<Int>, opps: List<Int>) -> Unit)? = null

    // ── آواتار و اکشن‌های ادمین ──

    /** عکس پروفایل خودم (base64) — از سرور یا بعد از آپلود */
    var myAvatarB64 by mutableStateOf<String?>(null)
        private set
    /** عکس پروفایل حریف — از پیام‌های matched/start/resumed سرور */
    var oppAvatarB64 by mutableStateOf<String?>(null)
        private set
    /** اخطار ادمین — دیالوگ نمایش داده می‌شود تا ادمین بسته شود */
    var adminWarn by mutableStateOf<String?>(null)
        private set
    /** رکورد ۸۵ — پیام مدیر (فردی/همگانی از پنل): از سینک یا پوش زندهٔ WS لابی/رقابت */
    data class AdminMsg(val id: Long, val text: String, val allowReply: Boolean = false)
    var adminMsg by mutableStateOf<AdminMsg?>(null)
        private set
    /** رکورد ۱۰۵ — پیام «درخواست اشتراک‌گذاری» از پنل: هر کاربر فقط یک‌بار می‌بیند
     *  (سرور با تحویل، وضعیت را ثبت می‌کند)؛ «اشتراک‌گذاری» همان جریان share را باز می‌کند.
     *  رکورد ۱۱۸ — متن پنل می‌تواند «عنوان\nمتن» باشد: خط اول، عنوان پنجره است
     *  (بدون تغییر سرور — ستون جدا نداریم). */
    data class SharePrompt(val id: Long, val title: String?, val text: String)
    var sharePrompt by mutableStateOf<SharePrompt?>(null)
        private set

    /** تحویل پیام share از پاسخ سینک/پینگ — فقط اگر پیام جاری‌تری باشد */
    fun onSharePrompt(id: Long, text: String) {
        val cur = sharePrompt
        if (cur == null || id > cur.id) {
            val nl = text.indexOf('\n')
            val body = if (nl > 0) text.substring(nl + 1).trim() else ""
            sharePrompt = if (body.isEmpty()) SharePrompt(id, null, text)
            else SharePrompt(id, text.substring(0, nl).trim(), body)
        }
    }

    fun dismissSharePrompt() { sharePrompt = null }
    /** چت توسط ادمین مسکوت شده؟ */
    var isMuted by mutableStateOf(false)

    // v2.24 — خاموش‌کردن چت به انتخاب خود کاربر (پیام‌ها نمایش داده نمی‌شوند و ارسال هم قفل است)
    var chatOff by mutableStateOf(false)
        private set
    /** تیک رفرش آواتار (بعد از آپلود → UI خودش را تازه کند) */
    var avatarTick by mutableStateOf(0)
        private set
    var isAvatarBusy by mutableStateOf(false)
        private set

    /** جدولی که سرور برای start فرستاده — ViewModel آن را باز می‌کند */
    var pendingPuzzle by mutableStateOf<Puzzle?>(null)
        private set

    data class ChatMsg(val from: String, val text: String, val mine: Boolean, val ts: Long)
    var chatLog by mutableStateOf<List<ChatMsg>>(emptyList())
        private set

    /** پیام محو‌شونده روی جدول (۴ ثانیه) */
    data class Bubble(val id: Int, val text: String, val mine: Boolean)
    var bubbles by mutableStateOf<List<Bubble>>(emptyList())
        private set

    /** ایموجی شنارور از پایین جدول به بالا */
    data class EmojiFly(val id: Int, val code: String, val mine: Boolean)
    var emojiFlies by mutableStateOf<List<EmojiFly>>(emptyList())
        private set

    // v2.04 — اعلان شناور «فلانی کلمهٔ فلان را حل کرد» (مثل ایموجی از پایین به بالا می‌رود)
    data class WordFly(val id: Int, val text: String)
    var wordFlies by mutableStateOf<List<WordFly>>(emptyList())
        private set

    // v2.04 — ضربان بورد امتیاز حریف: با هر کلمهٔ کامل‌شدهٔ حریف +۱ می‌شود
    // (رابط کاربری با دیدن تغییرش، سمت حریف را بزرگ‌کوچیک می‌کند)
    var oppPulseTick by mutableStateOf(0)
        private set

    // v2.05 — پیام‌های ناخواندهٔ چت برای بج قرمز گوشهٔ دکمهٔ چت
    var unreadChatCount by mutableStateOf(0)
        private set

    /** دیالوگ چت باز است؟ — پیام‌های حین بازبودن دیالوگ ناخوانده حساب نمی‌شوند */
    var chatDialogOpen by mutableStateOf(false)

    /** باز کردن دیالوگ چت — بج ناخوانده صفر می‌شود */
    fun markChatOpened() {
        unreadChatCount = 0
    }

    // ── آمار رقابت از سرور ──
    data class DuelStats(val total: Int, val wins: Int, val losses: Int, val draws: Int)
    var stats by mutableStateOf<DuelStats?>(null)
        private set
    var isStatsLoading by mutableStateOf(false)
        private set

    // ── لابی رقابت: لیست آنلاین‌ها + دعوت (v2.13) ──
    enum class LobbyPhase { IDLE, CONNECTING, IN_LOBBY, INVITING, AUTO_SEARCHING, PLAYING_RELAY }

    /**
     * یک کاربر آنلاین در لابی — رکورد ۸۹: willing = «تمایل به رقابت» (بنفش)
     * v2.63 — بند ۴: searching = «در جستجوی رقیب» (صف تصادفی یا جستجوی خودکار) تا
     * به‌جای «در رقابت است» نشان داده شود (کلید سرور؛ نسخه‌های قدیمی نادیده می‌گیرند)
     */
    data class LobbyUser(val device: String, val name: String, val avatarB64: String?, val busy: Boolean,
                         val willing: Boolean = false, val searching: Boolean = false)

    /** دعوت ورودی در انتظار پاسخ (پنجرهٔ ۳۰ ثانیه‌ای سرور) */
    data class IncomingInvite(
        val id: String,
        val fromDevice: String,
        val fromName: String,
        val avatarB64: String?,
        val receivedAtMs: Long,
    )

    var lobbyPhase by mutableStateOf(LobbyPhase.IDLE)
        private set
    /** فهرست کاربران آنلاین (بدون خودم — سرور حذف می‌کند؛ ردکننده‌های امروز هم حذف‌اند) */
    var lobbyUsers by mutableStateOf<List<LobbyUser>>(emptyList())
        private set
    /** پیام وضعیت/خطای لابی (اتصال، لغو و…) */
    var lobbyNote by mutableStateOf("")
        private set
    var incomingInvite by mutableStateOf<IncomingInvite?>(null)
        private set
    /** بازخورد دعوتِ خروجی («ارسال شد…»، «رد شد»، «پذیرفت!») */
    var inviteFeedback by mutableStateOf("")
        private set

    // ── انتخاب خودکار (v2.61) — وضعیت برای UI ──
    /** شمارهٔ تلاش جاری (۱..۵) — صفر = جستجو فعال نیست */
    var autoAttempt by mutableStateOf(0)
        private set
    /** متن وضعیت جستجو («🔍 در حال جستجوی حریف… تلاش ۲ از ۵») */
    var autoStatus by mutableStateOf("")
        private set
    /** رویداد یک‌باره برای دیالوگ: finished | low_online | unsupported | stopped */
    var autoEvent by mutableStateOf("")
        private set

    // v2.26 — «داخل چالش تراویا»: سرور ما را از لیست آنلاین‌ها حذف و دعوت‌ها را رد می‌کند
    var triviaBusy = false
        private set

    fun setTriviaBusy(busy: Boolean) {
        if (triviaBusy == busy) return
        triviaBusy = busy
        sendLobby(JSONObject().put("type", "status").put("trivia", busy))
    }

    // ── رکورد ۸۹ — «تمایل به رقابت»: تیک ماندگار کاربر ──
    // روشن = هر وقت آنلاین باشید، در فهرست لابی با رنگ بنفش و نشان «خواهان رقابت»
    // دیده می‌شوید. در duel_prefs دستگاه ماندگار است و با POST /api/v1/duel/prefs
    // به سرور می‌رود (سرور در اسنپ‌شات لابی کلید willing را برمی‌گرداند).
    // باکینگ خصوصی + getter فقط‌خواندنی: var عمودی ستتر JVM هم‌نامِ fun setDuelWilling
    // می‌ساخت (Platform declaration clash) — نام‌های عمودی (duelWilling/setDuelWilling) حفظ شدند
    private var duelWillingState by mutableStateOf(false)
    val duelWilling: Boolean get() = duelWillingState

    private fun restoreDuelWilling() {
        try {
            duelWillingState = chatPrefs?.getBoolean("willing_v1", false) ?: false
        } catch (_: Exception) { }
    }

    /** تغییر تیک «تمایل به رقابت» — ذخیرهٔ محلی + ثبت روی سرور (async، بی‌صدا) */
    fun setDuelWilling(on: Boolean) {
        if (duelWilling == on) return
        duelWillingState = on
        try { chatPrefs?.edit()?.putBoolean("willing_v1", on)?.apply() } catch (_: Exception) { }
        postDuelPrefs(JSONObject().put("device_id", deviceId).put("willing", on))
    }

    /**
     * رکورد ۱۰۳ — شمارش ورود به صفحهٔ رقابت آنلاین (ورود رقابت): اگر تیک «تمایل به
     * رقابت» نخورده باشد، هر پنجمین ورود پنجرهٔ پیشنهاد فعال‌کردن تیک را نشان می‌دهد.
     * شمارنده در duel_prefs ماندگار است؛ با زدن تیک شرط برقرار نمی‌شود و پنجره
     * دیگر نمایش داده نمی‌شود.
     */
    fun duelEntryVisitShouldAskWilling(): Boolean {
        if (duelWilling) return false
        return try {
            val n = (chatPrefs?.getInt("entry_ask_v1", 0) ?: 0) + 1
            chatPrefs?.edit()?.putInt("entry_ask_v1", n)?.apply()
            n % 5 == 0
        } catch (_: Exception) {
            false
        }
    }

    /** هماهنگ‌سازی تیک با سرور (مثلاً بعد از پاک‌شدن دادهٔ اپ) */
    private fun fetchDuelPrefsFromServer() {
        if (deviceId.isBlank()) return
        val s = scope ?: return
        s.launch {
            try {
                val resp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    var connection: java.net.HttpURLConnection? = null
                    try {
                        val url = "$BASE_HTTP/api/v1/duel/prefs/$deviceId"
                        connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 12_000
                        if (connection.responseCode == 200) {
                            connection.inputStream.bufferedReader().use { it.readText() }
                        } else null
                    } catch (e: Exception) {
                        Log.d(TAG, "duel prefs fetch failed: ${e.message}")
                        null
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                }
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok", false)) {
                        val w = obj.optBoolean("willing", false)
                        if (w != duelWilling) {
                            duelWillingState = w
                            try { chatPrefs?.edit()?.putBoolean("willing_v1", w)?.apply() } catch (_: Exception) { }
                        }
                    }
                }
            } catch (_: Exception) { }
        }
    }

    /** POST سبک تنظیمات رقابت (willing / off_today) — fire-and-forget */
    private fun postDuelPrefs(body: JSONObject) {
        val s = scope ?: return
        s.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    var connection: java.net.HttpURLConnection? = null
                    try {
                        connection = java.net.URL("$BASE_HTTP/api/v1/duel/prefs").openConnection()
                            as java.net.HttpURLConnection
                        connection.requestMethod = "POST"
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 12_000
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                        // پاسخ خوانده می‌شود تا اتصال درست بسته شود؛ نتیجه بی‌صدا رد می‌شود
                        try { connection.inputStream.use { it.readBytes() } } catch (_: Exception) { }
                    } catch (e: Exception) {
                        Log.d(TAG, "duel prefs post failed: ${e.message}")
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                }
            } catch (_: Exception) { }
        }
    }
    /** با پذیرفته‌شدن دعوت/شروع رله ++ می‌شود — UI به DUEL_MATCH ناوبری می‌کند */
    var inviteAcceptedTick by mutableStateOf(0)
        private set

    // ── داخلی ──
    private var appContext: Context? = null
    private var scope: CoroutineScope? = null
    private var client: OkHttpClient? = null
    private var ws: WebSocket? = null
    private var deviceId = ""
    private var candidateIds: List<String> = emptyList()
    private var currentRoom = ""
    private var tickerJob: Job? = null
    private var reconnectJob: Job? = null
    private var idCounter = 0
    private var intentionalClose = false
    private var serverTimeoutPending = false
    // چت/ایموجی خوش‌بینانهٔ در انتظار تأیید سرور — در صورت chat_reject/emoji_reject پس گرفته می‌شود
    private var pendingChat: Pair<Int, ChatMsg>? = null
    private var pendingEmojiId: Int? = null

    // v2.25 — صف آفلاین حروف درست (باگ قطعی اینترنت): idx → حرف.
    // هر حرف تا تأیید سرور (cell by you) یا حکم حریف (cell by opp / cell_taken / resumed)
    // در صف می‌ماند و تیکر هر ۵ ثانیه دوباره می‌فرستد؛ با وصل‌شدن دوباره همهٔ حروف
    // درست به سرور می‌رسند و به نام خودمان ثبت می‌شوند (مگر حریف زودتر برده باشد).
    private val pendingLetters = LinkedHashMap<Int, Char>()

    // v2.34 — ضداسپم finish (جدولِ پر روی هر کلید finish می‌فرستد) + ترمیم finish_rejected
    private var lastFinishSentMs = 0L
    private var finishHealTries = 0

    // ── لابی/دعوت (v2.13) — داخلی ──
    private var lobbyWs: WebSocket? = null
    private var lobbyReconnectJob: Job? = null
    private var relayActive = false          // بازی جاری از پل لابی می‌گذرد (send → relay)
    private var awaitingRelayStart = false   // دعوت پذیرفته شده، منتظر relay_start
    private var pendingInviteId = ""
    private var lastInviteMs = 0L
    private var relayIds: List<String> = emptyList()

    // ── انتخاب خودکار (v2.61) — داخلی ──
    private var autoJob: Job? = null
    /** کانال یک‌اندازهٔ نتیجهٔ تلاش جاری: (outcome, to_dev, online_count) */
    private var autoCh: Channel<Triple<String, String, Int>>? = null
    private val autoTried = mutableSetOf<String>()   // هدف‌های امتحان‌شدهٔ این نشست — دیگر به آن‌ها نرفتیم
    private var autoIds: List<String> = emptyList()
    private var autoLowShown = false                 // هشدار «آنلاین کم» یک بار در هر نشست
    private var autoLastServerOnline = -1            // عدد آنلاینِ گزارش‌شدهٔ سرور (در auto_result)

    private fun nextId(): Int = ++idCounter

    // ─────────────────────────── راه‌اندازی ───────────────────────────

    fun init(context: Context, coroutineScope: CoroutineScope) {
        appContext = context.applicationContext
        scope = coroutineScope
        if (deviceId.isBlank()) {
            deviceId = AccountingManager.getDeviceId()
        }
        loadChatPref()        // v2.24 — وضعیت خاموش/روشن چت از تنظیمات قبلی
        restoreDuelWilling()  // رکورد ۸۹ — تیک «تمایل به رقابت» از حافظهٔ دستگاه
        fetchDuelPrefsFromServer()  // رکورد ۸۹ — هماهنگ با سرور (willing امروز)
        startLobbySession()   // v2.24 — لابی ماندگار: کاربر از باز شدن اپ آنلاین و دعوت‌پذیر است
    }

    // ── خاموش/روشن چت (v2.24) — در حافظهٔ دستگاه می‌ماند ──
    private var chatPrefs: SharedPreferences? = null

    private fun loadChatPref() {
        try {
            chatPrefs = appContext?.getSharedPreferences("duel_prefs", Context.MODE_PRIVATE)
            chatOff = chatPrefs?.getBoolean("chat_off", false) ?: false
        } catch (_: Exception) { }
    }

    /** روشن/خاموش‌کردن چت توسط کاربر — وقتی خاموش است پیام حریف نمایش داده نمی‌شود و ارسال هم قفل است */
    // @JvmName: پراپرتی chatOff از قبل setChatOff تولید می‌کند (تداخل JVM signature)
    @JvmName("applyChatOff")
    fun setChatOff(off: Boolean) {
        chatOff = off
        try { chatPrefs?.edit()?.putBoolean("chat_off", off)?.apply() } catch (_: Exception) { }
    }

    /** نام نمایشی فعلی (از اکانتینگ) — قبل از صف تازه می‌شود */
    private fun refreshName() {
        // بی‌نام/پیش‌فرض قدیمی → سینک برای گرفتن «جدول باز N» ترتیبی از سرور (v2.11.3).
        // اگر هنوز نرسیده بود (آفلاین)، سرور خودش در اتصال WS نام ماندگار ترتیبی می‌سازد.
        AccountingManager.ensureDefaultNickname()
        myName = AccountingManager.nickname.trim().ifBlank { "جدول‌باز" }
    }

    /** نسخهٔ اپ برای گیت رقابت (v2.23) — هر خطا = ۰ (سرور رد می‌کند، به‌جای کرش) */
    private fun appVersionCode(): Int = try {
        com.aistudio.sharhdarmatn.BuildConfig.VERSION_CODE
    } catch (_: Exception) { 0 }

    private fun appVersionName(): String = try {
        com.aistudio.sharhdarmatn.BuildConfig.VERSION_NAME ?: ""
    } catch (_: Exception) { "" }

    // ─────────────────────────── ورود به صف ───────────────────────────

    /** شروع پیدا کردن رقیب — ids = شناسهٔ جدول‌های مجاز (ترجیحاً حل‌نشده) */
    fun startQueue(ids: List<String>) {
        if (phase == Phase.QUEUED || phase == Phase.MATCHED || phase == Phase.PLAYING) return
        // v2.13 — هر صف تازه لابی/رلهٔ قبلی را کامل جمع می‌کند (رقابت تصادفی از WS اصلی می‌گذرد)
        teardownLobbyAndRelay()
        candidateIds = ids
        refreshName()
        OpsHeartbeat.ping()   // v2.23 — گزارش فوری نسخه قبل از ورود رقابت (پورت شرح v3.2.3)
        connectionError = ""
        versionBlocked = false   // v2.23 — تلاش تازه؛ اگر باز نسخه قدیمی بود سرور دوباره می‌فرستد
        result = null
        endReason = ""
        pendingPuzzle = null
        oppAvatarB64 = null
        adminWarn = null
        duelCellOwner = emptyMap()
        pointsAwarded = 0
        pendingLetters.clear()   // v2.25 — بازی تازه = صف آفلاین تازه
        lastFinishSentMs = 0L; finishHealTries = 0   // v2.34 — بازی تازه
        // v2.03 — جست‌وجوی تازه هرگز نباید به اتاق قدیمی rejoin شود (باگ پیدا نشدن حریف:
        // بعد از خروج از رقابت قبلی، onOpen به‌جای queue پیام rejoin با اتاق تمام‌شده می‌فرستاد
        // و با rejoin_failed اپ برای همیشه در «جستجو» گیر می‌کرد)
        currentRoom = ""
        phase = Phase.CONNECTING
        intentionalClose = false
        connect()
    }

    fun dismissAdminWarn() {
        adminWarn = null
    }

    // ── رکورد ۸۵ — پیام مدیر (فردی/همگانی از پنل) ──
    // تحویل: پاسخ سینک (admin_messages — حتی کاربر آفلاین در اولین سینک می‌بیند)
    // + پوش زندهٔ سوکت لابی/رقابت. «دیده‌شده» = تا کاربر «دریافت شد» نزند، دوباره
    // نشان داده می‌شود (شناسهٔ پیام در حافظهٔ دستگاه).
    private val adminMsgBacklog = ArrayDeque<AdminMsg>()
    private var lastShownMsgId: Long = -1L

    private fun loadLastShownMsgId() {
        if (lastShownMsgId >= 0L) return
        lastShownMsgId = try {
            chatPrefs?.getLong("last_admin_msg_id", 0L) ?: 0L
        } catch (_: Exception) { 0L }
    }

    /** از پاسخ سینک (AccountingManager) — پیام‌های تحویل‌نشدهٔ سرور */
    fun onAdminMessages(list: List<AdminMsg>) {
        loadLastShownMsgId()
        for (m in list) {
            if (m.id <= 0L || m.id <= lastShownMsgId || m.text.isBlank()) continue
            if (adminMsgBacklog.none { it.id == m.id } && adminMsg?.id != m.id) {
                adminMsgBacklog.addLast(m)
            }
        }
        if (adminMsg == null) {
            adminMsg = adminMsgBacklog.removeFirstOrNull()
        }
    }

    /** دکمهٔ «دریافت شد» دیالوگ — علامت دیده‌شده + نمایش پیام بعدی صف (اگر باشد) */
    fun consumeAdminMessage() {
        adminMsg?.let { shown ->
            if (shown.id > lastShownMsgId) {
                lastShownMsgId = shown.id
                try { chatPrefs?.edit()?.putLong("last_admin_msg_id", lastShownMsgId)?.apply() } catch (_: Exception) { }
            }
        }
        adminMsg = adminMsgBacklog.removeFirstOrNull()
    }

    // ── رکورد ۱۱۵ — پاسخ کاربر به پیام مدیر (فقط وقتی پیام allow_reply دارد) ──
    // وضعیت: null | "sending" | "sent" | متن خطای فارسی
    var adminReplyState by mutableStateOf<String?>(null)
        private set

    fun resetAdminReplyState() { adminReplyState = null }

    fun replyToAdminMessage(text: String) {
        val m = adminMsg ?: return
        if (adminReplyState == "sending" || adminReplyState == "sent") return
        val body = text.trim()
        if (body.isBlank()) { adminReplyState = "متن پاسخ خالی است"; return }
        if (!m.allowReply) { adminReplyState = "این پیام پاسخ نمی‌پذیرد"; return }
        val s = scope
        if (s == null) { adminReplyState = "ارسال نشد — دوباره تلاش کنید"; return }
        if (deviceId.isBlank()) deviceId = AccountingManager.getDeviceId()
        adminReplyState = "sending"
        s.launch {
            val err = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var connection: java.net.HttpURLConnection? = null
                try {
                    val payload = JSONObject()
                        .put("device", deviceId)
                        .put("message_id", m.id)
                        .put("text", body)
                        .put("app", ServerConfig.APP_ID)
                    connection = java.net.URL("$BASE_HTTP/api/v1/message_reply").openConnection()
                        as java.net.HttpURLConnection
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 15_000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    val raw = if (code in 200..299) {
                        connection.inputStream.bufferedReader().use { it.readText() }
                    } else {
                        connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    }
                    if (code in 200..299) null else {
                        val detail = try { JSONObject(raw).optString("detail") } catch (_: Exception) { "" }
                        detail.ifBlank { "ارسال نشد (کد $code)" }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "admin reply failed: ${e.message}")
                    "ارسال نشد — اتصال اینترنت را بررسی کنید"
                } finally {
                    try { connection?.disconnect() } catch (_: Exception) { }
                }
            }
            adminReplyState = err ?: "sent"
        }
    }

    fun cancelQueue() {
        intentionalClose = true
        // v2.13 — در حالت رله‌ای، بستن لابی خودش upstreamهای پل را می‌بندد
        if (relayActive || awaitingRelayStart) {
            teardownLobbyAndRelay()
            stopTicker()
            phase = Phase.IDLE
            return
        }
        currentRoom = ""   // v2.03 — پاکسازی اتاق قدیمی
        send(JSONObject().put("type", "cancel"))
        closeWs()
        stopTicker()
        phase = Phase.IDLE
    }

    /**
     * انصراف/خروج از وسط رقابت (باخت حساب می‌شود)
     * v2.26 — پیام leave قبل از بستن سوکت قطعاً فلاش می‌شود؛ قبلاً cancel()
     * بلافاصله بعد از send ممکن بود پیام را بیندازد و حریف تا تایمر ۱۰ دقیقه‌ای
     * هیچ خبری نمی‌شد. پشتیبان سرور: بعد از ۴۵ ثانیه (rec151) خودش از طرف رفته leave با cause=disconnect می‌زند.
     */
    fun leave() {
        intentionalClose = true
        val wasRelay = relayActive || awaitingRelayStart
        if (wasRelay) sendRelay(JSONObject().put("type", "leave"))
        else send(JSONObject().put("type", "leave"))
        stopTicker()
        phase = Phase.IDLE
        currentRoom = ""
        clearInGameUiState()
        scope?.launch {
            kotlinx.coroutines.delay(300)   // فلاش پیام leave روی سوکت
            relayActive = false
            awaitingRelayStart = false
            if (wasRelay) {
                teardownLobbyAndRelay()     // عضویت پل را کامل جمع می‌کند (لابی دوباره وصل می‌شود)
            } else {
                closeWs()
            }
        }
    }

    fun resetToIdle() {
        intentionalClose = true
        teardownLobbyAndRelay()   // v2.13
        currentRoom = ""   // v2.03 — پاکسازی اتاق قدیمی
        closeWs()
        stopTicker()
        phase = Phase.IDLE
        clearInGameUiState()
        result = null
        endReason = ""
    }

    /** بعد از پایان رقابت: دوباره صف (رقابت مجدد) */
    fun requeue() {
        resetToIdle()
        startQueue(candidateIds)
    }

    private fun clearInGameUiState() {
        bubbles = emptyList()
        emojiFlies = emptyList()
        wordFlies = emptyList()   // v2.04
        oppPulseTick = 0          // v2.04
        unreadChatCount = 0       // v2.05
        chatDialogOpen = false    // v2.05
        chatLog = emptyList()
        chatCooldownLeft = 0
        emojiCooldownLeft = 0
        isReconnecting = false
        isMuted = false
        duelCellOwner = emptyMap()
        pointsAwarded = 0
        pendingLetters.clear()   // v2.25 — صف آفلاین با بازی تمام می‌شود
        lastFinishSentMs = 0L; finishHealTries = 0   // v2.34 — بازی تمام شد
        inviteAcceptedTick = 0   // v2.24 — تیک دعوت قبلی نباید دوباره ناوبری کند (باگ «مستقیم به رقابت تصادفی»)
    }

    // ─────────────────────────── WebSocket ───────────────────────────

    private fun ensureClient(): OkHttpClient {
        if (client == null) {
            client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS) // WS: خواندن بی‌پایان
                .writeTimeout(10, TimeUnit.SECONDS)
                .pingInterval(20, TimeUnit.SECONDS) // پینگ لایهٔ WS برای NAT
                .build()
        }
        return client!!
    }

    private fun connect() {
        val ctx = appContext ?: return
        refreshName()
        // v2.23 — ارسال نسخهٔ اپ برای گیت رقابت (فقط ۲.۲۰ به بالا مجاز است)
        val url = "$BASE_WS?device=$deviceId&name=${java.net.URLEncoder.encode(myName, "UTF-8")}&app=${ServerConfig.APP_ID}" +
                "&vc=${appVersionCode()}&vn=${java.net.URLEncoder.encode(appVersionName(), "UTF-8")}"
        Log.d(TAG, "connecting → $url")
        val request = Request.Builder().url(url).build()
        ws = ensureClient().newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "ws open")
                reconnectJob?.cancel()
                reconnectJob = null
                isReconnecting = false
                if (currentRoom.isNotBlank() &&
                    (phase == Phase.MATCHED || phase == Phase.PLAYING)
                ) {
                    // v2.03 — rejoin فقط برای برگشت به بازی زندهٔ جاری (قطعی واقعی وسط رقابت)؛
                    // اتصال تازه با جست‌وجوی تازه هرگز به اتاق قدیمی rejoin نمی‌شود
                    send(JSONObject().put("type", "rejoin").put("room", currentRoom))
                } else if (phase == Phase.CONNECTING) {
                    // جست‌وجوی تازه — هر اتاق باقی‌مانده معتبر نیست
                    currentRoom = ""
                    phase = Phase.QUEUED
                    queueSeconds = 0
                    send(
                        JSONObject()
                            .put("type", "queue")
                            .put("ids", JSONArray(candidateIds))
                    )
                    startTicker()
                } else if (currentRoom.isNotBlank()) {
                    // حالت نامشخص با اتاق قدیمی — اتاق را رها کن و صف تازه بزن
                    currentRoom = ""
                    phase = Phase.QUEUED
                    queueSeconds = 0
                    send(
                        JSONObject()
                            .put("type", "queue")
                            .put("ids", JSONArray(candidateIds))
                    )
                    startTicker()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    handle(JSONObject(text))
                } catch (e: Exception) {
                    Log.d(TAG, "msg parse failed: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== ws) return   // v2.25 — callback سوکت قدیمی؛ سوکت تازه را نکُش
                Log.d(TAG, "ws failure: ${t.message}")
                onDisconnected()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== ws) return   // v2.25 — callback سوکت قدیمی؛ سوکت تازه را نکُش
                Log.d(TAG, "ws closed code=$code")
                onDisconnected()
            }
        })
    }

    private fun onDisconnected() {
        if (intentionalClose) return
        ws = null
        when (phase) {
            Phase.QUEUED, Phase.CONNECTING -> {
                // صف — اتصال دوباره خودکار
                scheduleReconnect(requeueAfterConnect = true)
            }
            Phase.MATCHED, Phase.PLAYING -> {
                if (currentRoom.isNotBlank()) {
                    isReconnecting = true
                    scheduleReconnect(requeueAfterConnect = false)
                } else {
                    scheduleReconnect(requeueAfterConnect = true)
                }
            }
            else -> { /* IDLE/ENDED — کاری نکن */ }
        }
    }

    private fun scheduleReconnect(requeueAfterConnect: Boolean) {
        if (reconnectJob != null) return
        reconnectJob = scope?.launch {
            var waited = 0
            while (waited < DISCONNECT_GRACE_S * 1000 && !intentionalClose) {
                delay(RECONNECT_INTERVAL_MS)
                waited += RECONNECT_INTERVAL_MS.toInt()
                if (phase == Phase.PLAYING || phase == Phase.MATCHED || phase == Phase.QUEUED
                    || phase == Phase.CONNECTING
                ) {
                    if (requeueAfterConnect && currentRoom.isBlank()) {
                        phase = Phase.CONNECTING
                    }
                    connect()
                    reconnectJob = null
                    return@launch
                }
            }
            // مهلت تمام شد — باخت به دلیل قطعی
            if (phase == Phase.PLAYING || phase == Phase.MATCHED) {
                isReconnecting = false
                phase = Phase.ENDED
                result = EndResult.LOSE
                endReason = "disconnect"
            } else if (phase == Phase.QUEUED || phase == Phase.CONNECTING) {
                phase = Phase.IDLE
                connectionError = "اتصال برقرار نشد — دوباره تلاش کنید"
            }
            reconnectJob = null
        }
    }

    private fun closeWs() {
        try {
            ws?.close(1000, "bye")
        } catch (_: Exception) { }
        try {
            ws?.cancel()
        } catch (_: Exception) { }
        ws = null
    }

    private fun send(obj: JSONObject): Boolean {
        // v2.13 — در رقابتِ دعوتی، همهٔ پیام‌های بازی از پل لابی رله می‌شود
        if (relayActive) return sendRelay(obj)
        return try {
            ws?.send(obj.toString()) ?: false
        } catch (e: Exception) {
            Log.d(TAG, "send failed: ${e.message}")
            false
        }
    }

    // ─────────────────────────── تیکر ثانیه‌ای ───────────────────────────

    private fun startTicker() {
        if (tickerJob != null) return
        tickerJob = scope?.launch {
            var pingCounter = 0
            var flushCounter = 0
            while (isActive) {
                delay(1000)
                if (queueSeconds >= 0 && phase == Phase.QUEUED) queueSeconds++
                if (chatCooldownLeft > 0) chatCooldownLeft--
                if (emojiCooldownLeft > 0) emojiCooldownLeft--
                if (phase == Phase.PLAYING && remainingSec > 0) remainingSec--
                // v2.25 — صف آفلاین: هر ۵ ثانیه حروف تأییدنشده دوباره امتحان می‌شوند
                // (اینترنت کند/قطع — سرور دوباره‌کاری را خودش با cell_taken/dedupe پاس می‌دهد)
                if (++flushCounter >= 5) {
                    flushCounter = 0
                    if (phase == Phase.PLAYING) flushPendingLetters()
                }
                if (++pingCounter >= PING_INTERVAL_S) {
                    pingCounter = 0
                    send(JSONObject().put("type", "ping").put("t", System.currentTimeMillis()))
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    // ─────────────────────────── پیام‌های سرور ───────────────────────────

    private fun handle(msg: JSONObject) {
        when (msg.optString("type")) {
            "hello" -> { /* اتصال سالم است — onOpen خودش queue می‌فرستد */ }

            "queue" -> {
                val state = msg.optString("state")
                if (state == "waiting") {
                    if (phase != Phase.PLAYING) phase = Phase.QUEUED
                    msg.optInt("seconds", -1).takeIf { it >= 0 }?.let { queueSeconds = it }
                    msg.optInt("queued", -1).takeIf { it >= 0 }?.let { queuedCount = it }
                } else if (state == "cancelled") {
                    phase = Phase.IDLE
                    stopTicker()
                }
            }

            "matched" -> {
                currentRoom = msg.optString("room")
                oppName = msg.optString("opponent", "حریف")
                myAvatarB64 = msg.optString("you_avatar", "").ifBlank { myAvatarB64 }
                oppAvatarB64 = msg.optString("opp_avatar", "").ifBlank { null }
                phase = Phase.MATCHED
            }

            "provide_puzzle" -> {
                // v2.00 — دیگر جدول از اپ فرستاده نمی‌شود؛ جدول مسابقه را سرور در «start»
                // می‌فرستد (مخزن جدول‌ها/استخر سرور). این پیام فقط برای سازگاری با سرورهای
                // خیلی قدیمی می‌آمد — نادیده گرفته می‌شود.
            }

            "start" -> {
                currentRoom = msg.optString("room", currentRoom)
                myName = msg.optString("you", myName)
                oppName = msg.optString("opponent", oppName)
                totalCells = msg.optInt("total_cells", 0)
                oppScore = 0
                serverMyScore = 0
                remainingSec = msg.optInt("duration", DUEL_DURATION_S)
                chatLog = emptyList()
                bubbles = emptyList()
                emojiFlies = emptyList()
                wordFlies = emptyList()
                oppPulseTick = 0
                unreadChatCount = 0
                myAvatarB64 = msg.optString("you_avatar", "").ifBlank { myAvatarB64 }
                oppAvatarB64 = msg.optString("opp_avatar", "").ifBlank { null }
                duelCellOwner = emptyMap()
                pointsAwarded = 0
                pendingLetters.clear()   // v2.25 — بازی تازه = صف آفلاین تازه
                lastFinishSentMs = 0L; finishHealTries = 0   // v2.34 — بازی تازه
                pendingPuzzle = parsePuzzle(msg.optJSONObject("puzzle"))
                phase = Phase.PLAYING
                startTicker()   // v2.24 — در بازی دعوتی (رله) هم تایمر/کول‌داون‌ها باید تیک بخورند
            }

            "resumed" -> {
                currentRoom = msg.optString("room", currentRoom)
                myName = msg.optString("you", myName)
                oppName = msg.optString("opponent", oppName)
                totalCells = msg.optInt("total_cells", 0)
                serverMyScore = msg.optInt("you_score", 0)
                oppScore = msg.optInt("opp_score", 0)
                remainingSec = msg.optInt("remaining", DUEL_DURATION_S)
                myAvatarB64 = msg.optString("you_avatar", "").ifBlank { myAvatarB64 }
                oppAvatarB64 = msg.optString("opp_avatar", "").ifBlank { null }
                pendingPuzzle = parsePuzzle(msg.optJSONObject("puzzle"))
                // v2.15.0 — بازسازی خانه‌های حل‌شده بعد از برگشت (قفل + رنگ + پرکردن حروف حریف)
                val yours = msg.optJSONArray("your_cells")?.let { a ->
                    (0 until a.length()).map { a.optInt(it, -1) }.filter { it >= 0 }
                } ?: emptyList()
                val opps = msg.optJSONArray("opp_cells")?.let { a ->
                    (0 until a.length()).map { a.optInt(it, -1) }.filter { it >= 0 }
                } ?: emptyList()
                val rebuilt = mutableMapOf<Int, Boolean>()
                for (i in yours) rebuilt[i] = true
                for (i in opps) rebuilt[i] = false
                duelCellOwner = rebuilt
                onDuelResumed?.invoke(yours, opps)
                isReconnecting = false
                phase = Phase.PLAYING
                // v2.25 — بعد از برگشت: حروفی که سرور تأیید/رد کرده از صف آفلاین حذف و
                // بقیه (حروف نوشته‌شدهٔ حین قطعی) دوباره به سرور می‌روند و به نام خودمان ثبت می‌شوند
                for (i in yours) pendingLetters.remove(i)
                for (i in opps) pendingLetters.remove(i)
                flushPendingLetters()
                startTicker()   // v2.24 — برگشت به بازی (مخصوصاً رله‌ای) — تایمر/کول‌داون دوباره زنده
            }

            "cell" -> {
                // v2.15.0 — خانه‌ای که سرور تأیید کرد: برای «you» سبز روشن، برای «opp» قرمز روشن
                // v2.25 — تأیید سرور = حذف از صف آفلاین + تصحیح علامت خوش‌بینانهٔ غلط
                val idx = msg.optInt("idx", -1)
                val ch = msg.optString("ch", "").firstOrNull()
                if (idx >= 0 && ch != null) {
                    val mine = msg.optString("by", "opp") == "you"
                    if (mine) {
                        pendingLetters.remove(idx)   // تأیید شد — دیگر دوباره نفرست
                        if (!duelCellOwner.containsKey(idx)) {
                            duelCellOwner = duelCellOwner + (idx to true)
                            onRemoteCell?.invoke(idx, ch, true)
                        }
                    } else {
                        pendingLetters.remove(idx)   // حریف زودتر برده — از صف هم حذف
                        if (duelCellOwner[idx] == true) {
                            // علامت خوش‌بینانهٔ من غلط بود (حریف زودتر نوشت) — به قرمز حریف برمی‌گردد
                            duelCellOwner = duelCellOwner + (idx to false)
                            onRemoteCell?.invoke(idx, ch, false)
                            notifyOpponentWordsCompleted(idx)
                        } else if (!duelCellOwner.containsKey(idx)) {
                            duelCellOwner = duelCellOwner + (idx to false)
                            onRemoteCell?.invoke(idx, ch, false)
                            if (!mine) notifyOpponentWordsCompleted(idx)
                        }
                    }
                }
            }

            // v2.34 — سرور finish را رد کرد (شمارش سرور کوتاه‌تر: حروف گم‌شدهٔ حین قطعی یا
            // خانه‌هایی که حریف برده و پیام cell_taken به ما نرسیده): وضعیت واقعی سرور را
            // اعمال کن، حروف باقی‌ماندهٔ صف را flush و یک‌بار finish تازه بفرست — تا قبل از
            // این رد بی‌صدا بود و اتاق تا تایمر ۱۰ دقیقه‌ای «شبح» می‌ماند
            "finish_rejected" -> {
                val yours = msg.optJSONArray("your_cells")?.let { a ->
                    (0 until a.length()).map { a.optInt(it, -1) }.filter { it >= 0 }
                } ?: emptyList()
                val opps = msg.optJSONArray("opp_cells")?.let { a ->
                    (0 until a.length()).map { a.optInt(it, -1) }.filter { it >= 0 }
                } ?: emptyList()
                val rebuilt = duelCellOwner.toMutableMap()
                for (i in yours) {
                    pendingLetters.remove(i)
                    if (rebuilt[i] == null) rebuilt[i] = true
                }
                for (i in opps) {
                    pendingLetters.remove(i)
                    if (rebuilt[i] != false) rebuilt[i] = false
                }
                if (rebuilt != duelCellOwner) duelCellOwner = rebuilt
                if (phase == Phase.PLAYING && finishHealTries < 2) {
                    finishHealTries++
                    flushPendingLetters()
                    scope?.launch {
                        delay(1500)
                        lastFinishSentMs = 0L
                        notifyFinished()
                    }
                }
            }

            // v2.25 — حریف زودتر این خانه را برده (اولین‌نویسنده برنده): علامت خوش‌بینانهٔ من
            // به قرمز حریف تبدیل و از صف آفلاین حذف می‌شود
            "cell_taken" -> {
                val idx = msg.optInt("idx", -1)
                val ch = msg.optString("ch", "").firstOrNull()
                pendingLetters.remove(idx)
                if (idx >= 0 && ch != null && duelCellOwner[idx] != false) {
                    duelCellOwner = duelCellOwner + (idx to false)
                    onRemoteCell?.invoke(idx, ch, false)
                    notifyOpponentWordsCompleted(idx)
                }
            }

            "progress" -> {
                serverMyScore = msg.optInt("you", serverMyScore)
                oppScore = msg.optInt("opp", oppScore)
                totalCells = msg.optInt("total_cells", totalCells)
            }

            "chat" -> {
                if (chatOff) return   // v2.24 — کاربر چت را خاموش کرده؛ پیام حریف نمایش داده نمی‌شود
                val from = msg.optString("from", "حریف")
                val text = msg.optString("text", "")
                if (text.isNotBlank()) {
                    chatLog = (chatLog + ChatMsg(from, text, mine = false, ts = System.currentTimeMillis()))
                        .takeLast(60)
                    addBubble("$from: $text", mine = false)
                    // v2.05 — اگر دیالوگ چت باز نباشد، ناخوانده حساب می‌شود (بج قرمز)
                    if (!chatDialogOpen) unreadChatCount++
                }
            }

            "chat_ack" -> {
                chatCooldownLeft = msg.optInt("next_in", CHAT_COOLDOWN_S)
                pendingChat = null
            }

            "chat_reject" -> {
                chatCooldownLeft = msg.optInt("next_in", CHAT_COOLDOWN_S)
                serverTimeoutPending = false
                // سرور پیام را نپذیرفت (کول‌داون/مسکوت/محتوای نامناسب) — پس‌گرفتن نمایش خوش‌بینانه
                pendingChat?.let { (bubbleId, chatMsg) ->
                    bubbles = bubbles.filter { it.id != bubbleId }
                    chatLog = chatLog.filterNot { it == chatMsg }
                    addBubble("⚠️ پیام شما ارسال نشد", mine = false)
                }
                pendingChat = null
            }

            "emoji" -> {
                val code = msg.optString("code", "😀")
                val fly = EmojiFly(nextId(), code, mine = false)
                emojiFlies = (emojiFlies + fly).takeLast(8)
                scope?.launch {
                    delay(4200)
                    emojiFlies = emojiFlies.filter { it.id != fly.id }
                }
            }

            "emoji_ack" -> {
                emojiCooldownLeft = msg.optInt("next_in", EMOJI_COOLDOWN_S)
                pendingEmojiId = null
            }

            "emoji_reject" -> {
                emojiCooldownLeft = msg.optInt("next_in", EMOJI_COOLDOWN_S)
                // پس‌گرفتن ایموجی خوش‌بینانه — سرور نپذیرفت
                pendingEmojiId?.let { eid -> emojiFlies = emojiFlies.filter { it.id != eid } }
                pendingEmojiId = null
            }

            "admin_warn" -> {
                adminWarn = msg.optString("msg", "لطفاً قوانین رقابت را رعایت کنید.")
                    .ifBlank { "لطفاً قوانین رقابت را رعایت کنید." }
                addBubble("⚠️ اخطار مدیر: ${adminWarn}", mine = false)
            }

            "admin_message" -> {
                // رکورد ۸۵ — پیام مدیر با پوش زندهٔ سوکت رقابت
                onAdminMessages(listOf(AdminMsg(msg.optLong("id", 0L), msg.optString("msg", ""),
                    msg.optBoolean("allow_reply", false))))
            }

            "admin_muted" -> {
                isMuted = true
                addBubble("🔇 چت شما تا اطلاع ثانوی محدود شد", mine = false)
            }

            "admin_unmuted" -> {
                isMuted = false
                addBubble("✅ چت شما دوباره فعال شد", mine = false)
            }

            "banned" -> {
                val reason = msg.optString("reason", "").ifBlank { "نقض قوانین" }
                intentionalClose = true
                lobbySessionStopped = true   // v2.24 — لابی ماندگار هم بسته بماند
                closeWs()
                stopTicker()
                currentRoom = ""
                phase = Phase.IDLE
                clearInGameUiState()
                connectionError = "⛔ حساب شما مسدود شده است: $reason"
            }

            // v2.23 — گیت نسخهٔ سرور: رقابت آنلاین فقط برای اپ ۲.۲۰ (vc45) به بالا
            "version_blocked" -> {
                val serverMsg = msg.optString("msg", "").trim()
                val minVer = msg.optString("min_ver", "2.20").trim()
                intentionalClose = true
                closeWs()
                stopTicker()
                lobbyWs?.let { try { it.close(1000, "version_blocked") } catch (_: Exception) { } }
                lobbyWs = null
                currentRoom = ""
                pendingPuzzle = null
                phase = Phase.IDLE
                lobbyPhase = LobbyPhase.IDLE
                clearInGameUiState()
                versionBlocked = true
                connectionError = serverMsg.ifBlank {
                    "⚔️ رقابت آنلاین فقط برای نسخهٔ $minVer به بالای اپ فعال است — لطفاً اپ را به‌روزرسانی کنید."
                }
            }

            "end" -> {
                currentRoom = ""
                serverMyScore = msg.optInt("you", serverMyScore)
                oppScore = msg.optInt("opp", oppScore)
                endReason = msg.optString("reason", "time")
                result = when (msg.optString("result")) {
                    "win" -> EndResult.WIN
                    "lose" -> EndResult.LOSE
                    else -> EndResult.DRAW
                }
                // رکورد ۱۱۸ — جایزهٔ «سرور» برای همهٔ نتایج اعمال می‌شود (برد/باخت/مساوی).
                // قبلاً فقط برد ثبت می‌شد؛ امتیاز بازنده/مساوی فقط نمایش داده می‌شد و
                // در امتیاز اپ گم می‌شد → ناهماهنگی با سرور. سرور همین مبلغ را در
                // duel_points بازیکن می‌نویسد — اپ فقط همان را برمی‌دارد، بدون محاسبهٔ جدا.
                pointsAwarded = msg.optInt("award", 0)
                if (pointsAwarded > 0) {
                    AccountingManager.addDuelWinPoints(pointsAwarded)
                }
                phase = Phase.ENDED
                stopTicker()
                isReconnecting = false
                refreshStats()
            }

            "error" -> {
                val m = msg.optString("msg", "")
                if (m.startsWith("room_aborted")) {
                    // اتاق ریزید — خودکار دوباره صف شو
                    currentRoom = ""
                    pendingPuzzle = null
                    if (phase == Phase.MATCHED || phase == Phase.PLAYING) {
                        phase = Phase.CONNECTING
                        connect()
                    }
                } else if (m == "rejoin_failed") {
                    // اتاق دیگر وجود ندارد (تمام شده) — به حالت عادی برگرد
                    currentRoom = ""
                    if (phase == Phase.PLAYING || phase == Phase.MATCHED) {
                        phase = Phase.IDLE
                        connectionError = "رقابت قبلی دیگر معتبر نیست"
                        clearInGameUiState()
                    } else if (phase == Phase.CONNECTING || phase == Phase.QUEUED) {
                        // v2.03 — خودبازسازی: به‌جای گیرکردن ابدی در «جستجو»، صف تازه بفرست
                        // (این همان باگ پیدا نشدن حریف بعد از رقابت قبلی بود)
                        phase = Phase.QUEUED
                        queueSeconds = 0
                        send(
                            JSONObject()
                                .put("type", "queue")
                                .put("ids", JSONArray(candidateIds))
                        )
                        startTicker()
                    }
                } else if (m == "already_in_room") {
                    // v2.03 — سرور هنوز ما را در اتاق می‌داند (اتاق زامبی/قطع بی‌خبر):
                    // انصراف سمت سرور، پاکسازی محلی و صف تازه روی همین اتصال
                    if (phase == Phase.CONNECTING || phase == Phase.QUEUED) {
                        send(JSONObject().put("type", "leave"))
                        currentRoom = ""
                        phase = Phase.QUEUED
                        queueSeconds = 0
                        send(
                            JSONObject()
                                .put("type", "queue")
                                .put("ids", JSONArray(candidateIds))
                        )
                        startTicker()
                    }
                } else if (m == "duel_off") {
                    // گیت سرور: رقابت برای این دستگاه بسته است (فلگ عمومی خاموش و در لیست آزمایشی هم نیست)
                    // — بستن کامل و بدون لوپ اتصال دوباره
                    // v2.01 — شناسهٔ دستگاه در پیام می‌آید تا آزمایشگر ببیند کدام شناسه باید
                    // در پنل ریموت ثبت شود (تپ روی پیام = کپی — در DuelScreens)
                    intentionalClose = true
                    closeWs()
                    stopTicker()
                    currentRoom = ""
                    pendingPuzzle = null
                    phase = Phase.IDLE
                    connectionError = "⚔️ رقابت آنلاین فعلاً غیرفعال است — این دستگاه مجاز نیست (شناسه: $deviceId)"
                }
            }

            "peer_left" -> {
                // v2.26 — حریف سوکتش را از دست داد؛ اگر تا مهلت برنگردد
                // سرور نتیجه را طبق قوانین ثبت می‌کند و پیام «end» می‌رسد
                // rec151 — مهلت از grace_s پیام سرور خوانده می‌شود (۴۵ ثانیه؛ فعلاً فال‌بک ثابت کلاینت)
                // v2.63 — بند ۳: سرور حالا reason صریح می‌فرستد (disconnect = قطع اتصال)
                // تا پیام روی جدول دقیق باشد؛ نتیجهٔ نهایی (برد/لغو) در دیالوگ end است
                if (phase == Phase.PLAYING || phase == Phase.MATCHED) {
                    val reason = msg.optString("reason", "")
                    val what = if (reason == "disconnect") "اتصال حریف قطع شد"
                               else "حریف لحظه‌ای از رقابت خارج شد"
                    val grace = msg.optInt("grace_s", DISCONNECT_GRACE_S)
                    val note = "⚠️ $what — ${faNum(grace)} ثانیه مهلت بازگشت دارد؛ در صورت عدم بازگشت، " +
                        "نتیجه طبق قوانین رقابت ثبت می‌شود"
                    addBubble(note, mine = false)
                    chatLog = (chatLog + ChatMsg("سیستم", note, mine = false, ts = System.currentTimeMillis())).takeLast(60)
                }
            }

            "pong" -> { /* سلامت */ }
        }
    }

    private fun addBubble(text: String, mine: Boolean): Bubble {
        val b = Bubble(nextId(), text, mine)
        bubbles = (bubbles + b).takeLast(3)
        scope?.launch {
            delay(4000) // ۴ ثانیه روی جدول، بعد محو
            bubbles = bubbles.filter { it.id != b.id }
        }
        return b
    }

    // ─────────────────────────── ارسال‌های داخل بازی ───────────────────────────

    /** خانه‌ای که محلی درست تشخیص داده شد — قفل سبز فوری (تأیید سرور با پیام cell می‌آید) */
    fun markLocalCorrect(idx: Int) {
        if (phase != Phase.PLAYING) return
        if (!duelCellOwner.containsKey(idx)) {
            duelCellOwner = duelCellOwner + (idx to true)
        }
    }

    /** یک خانه درست شد — به سرور اعلام کن (سرور خودش چک و شمارش می‌کند)
     *  v2.25 — حرف تا تأیید سرور در صف آفلاین می‌ماند؛ ارسال ناموفق هرگز گم نمی‌شود */
    fun notifyCorrectCell(idx: Int, ch: Char) {
        if (phase != Phase.PLAYING) return
        if (pendingLetters.containsKey(idx)) return   // در انتظار تأیید — دوباره نفرست
        pendingLetters[idx] = ch
        send(
            JSONObject()
                .put("type", "letter")
                .put("idx", idx)
                .put("ch", ch.toString())
        )
    }

    /** v2.25 — flush صف آفلاین: حروف تأییدنشده دوباره به سرور می‌روند.
     *  خانه‌های حریف‌شده حذف می‌شوند (اولین‌نویسنده برنده — حکم نهایی با سرور). */
    private fun flushPendingLetters() {
        if (phase != Phase.PLAYING) return
        if (pendingLetters.isEmpty()) return
        for ((idx, ch) in pendingLetters.toMap()) {
            if (duelCellOwner[idx] == false) {
                pendingLetters.remove(idx)   // حریف زودتر برده
                continue
            }
            send(
                JSONObject()
                    .put("type", "letter")
                    .put("idx", idx)
                    .put("ch", ch.toString())
            )
        }
    }

    /** جدول کامل شد — v2.34: throttle محلی (۳ث) چون جدولِ پر روی هر کلید اینجا را صدا می‌زند */
    fun notifyFinished() {
        if (phase != Phase.PLAYING) return
        val now = System.currentTimeMillis()
        if (now - lastFinishSentMs < 3000) return
        lastFinishSentMs = now
        send(JSONObject().put("type", "finish"))
    }

    /** چت — سقف ۲۰ کلمه (کول‌داون هم سمت سرور است)
     *  v2.25 — اگر ارسال واقعاً ممکن نبود (سوکت مرده)، نمایش خوش‌بینانه پس گرفته می‌شود */
    fun sendChat(text: String): Boolean {
        if (phase != Phase.PLAYING) return false
        if (chatOff) return false            // v2.24 — چت خاموش است
        if (chatCooldownLeft > 0) return false
        val clean = text.trim().take(240)
        if (clean.isEmpty()) return false
        if (countWords(clean) > CHAT_MAX_WORDS) return false
        val msg = ChatMsg(myName, clean, mine = true, ts = System.currentTimeMillis())
        chatLog = (chatLog + msg).takeLast(60)
        val bubble = addBubble(clean, mine = true)
        pendingChat = bubble.id to msg
        chatCooldownLeft = CHAT_COOLDOWN_S // خوش‌بینانه؛ chat_ack تنظیم می‌کند
        val ok = send(JSONObject().put("type", "chat").put("text", clean))
        if (!ok) {
            pendingChat = null
            chatCooldownLeft = 0
            bubbles = bubbles.filter { it.id != bubble.id }
            chatLog = chatLog.filterNot { it == msg }
            addBubble("⚠️ پیام شما ارسال نشد — اتصال را بررسی کنید", mine = false)
        }
        return ok
    }

    /** ایموجی — کول‌داون ۵ ثانیه
     *  v2.25 — اگر ارسال واقعاً ممکن نبود، نمایش خوش‌بینانه پس گرفته می‌شود */
    fun sendEmoji(code: String): Boolean {
        if (phase != Phase.PLAYING) return false
        if (emojiCooldownLeft > 0) return false
        emojiCooldownLeft = EMOJI_COOLDOWN_S
        val fly = EmojiFly(nextId(), code, mine = true)
        emojiFlies = (emojiFlies + fly).takeLast(8)
        pendingEmojiId = fly.id
        scope?.launch {
            delay(4200)
            emojiFlies = emojiFlies.filter { it.id != fly.id }
        }
        val ok = send(JSONObject().put("type", "emoji").put("code", code))
        if (!ok) {
            pendingEmojiId = null
            emojiCooldownLeft = 0
            emojiFlies = emojiFlies.filter { it.id != fly.id }
            addBubble("⚠️ ایموجی ارسال نشد — اتصال را بررسی کنید", mine = false)
        }
        return ok
    }

    fun countWords(text: String): Int = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    // ─────────────────────────── آواتار (عکس پروفایل) ───────────────────────────

    /** دیکود base64 → Bitmap برای نمایش در UI (null = عکس نامعتبر) */
    fun decodeAvatarB64(b64: String?): Bitmap? {
        if (b64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            Log.d(TAG, "avatar decode failed: ${e.message}")
            null
        }
    }

    /** عکس پروفایل فعلی را از سرور بگیر (اگر داشته باشیم) */
    fun fetchMyAvatar() {
        if (deviceId.isBlank()) return
        val s = scope ?: return
        if (isAvatarBusy) return
        isAvatarBusy = true
        s.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    var connection: java.net.HttpURLConnection? = null
                    try {
                        val url = "$BASE_HTTP/api/v1/avatar/$deviceId"
                        connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 12_000
                        if (connection.responseCode == 200) {
                            val bytes = connection.inputStream.use { it.readBytes() }
                            if (bytes.isNotEmpty()) {
                                myAvatarB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                avatarTick++
                            }
                        }
                        // 404 = هنوز عکس ندارد — مشکلی نیست
                    } catch (e: Exception) {
                        Log.d(TAG, "avatar fetch failed: ${e.message}")
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                }
            } finally {
                isAvatarBusy = false
            }
        }
    }

    /**
     * عکس انتخاب‌شدهٔ کاربر را برش مربعی ۵۱۲px داده، JPEG فشرده و روی سرور آپلود کن.
     * سرور (v1.3.2+) خودش خروجی را به JPEG ۵۱۲px و نهایتاً ۲۰۰KB نهایی می‌کند؛
     * ما با حداکثر کیفیت ممکن می‌فرستیم.
     * onResult(ok, دلیل) — دلیلِ خطا فارسی و دقیق است تا «ناموفق بود» مبهم نماند
     * (دیکود، فرمت، شبکه یا کد HTTP). اگر ok=true دلیل رشتهٔ خالی است.
     */
    fun uploadAvatar(context: Context, uri: android.net.Uri, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "بازی هنوز آماده نیست — چند ثانیه بعد تلاش کنید"); return }
        if (isAvatarBusy) { onResult(false, "کار قبلی هنوز تمام نشده — چند ثانیه بعد تلاش کنید"); return }
        isAvatarBusy = true
        s.launch {
            var res: Pair<Boolean, String> = false to "خطای ناشناخته"
            try {
                res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        decodeAndUpload(context, uri)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (t: Throwable) {  // حتی OOM هم پرچم اشغال را گره نزند و اپ نپرد
                        Log.e(TAG, "avatar upload crashed", t)
                        false to when (t) {
                            is java.io.FileNotFoundException -> "عکس دیگر در دسترس نیست — دوباره از گالری انتخاب کنید"
                            is SecurityException -> "اجازهٔ خواندن عکس داده نشد — دوباره انتخاب کنید"
                            is OutOfMemoryError -> "حافظهٔ گوشی کم آمد — عکس کوچک‌تری انتخاب کنید"
                            else -> "خطای غیرمنتظره: ${t.javaClass.simpleName}"
                        }
                    }
                }
            } finally {
                isAvatarBusy = false  // در هر حالتی آزاد شود — قبلاً اگر استثنا فرار می‌کرد تا ریستارت اپ گیر می‌کرد
            }
            onResult(res.first, res.second)
        }
    }

    /** دیکود (با فال‌بک ImageDecoder برای HEIC/WEBP روی اندروید ۹+) + برش + فشرده + POST */
    private fun decodeAndUpload(context: Context, uri: android.net.Uri): Pair<Boolean, String> {
        // ① ابعاد و فرمت واقعی عکس
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val first = context.contentResolver.openInputStream(uri)
            ?: return false to "عکس باز نشد — دوباره از گالری انتخاب کنید"
        first.use { BitmapFactory.decodeStream(it, null, bounds) }
        // ② اگر BitmapFactory نشناخت (HEIC/فرمت خاص) و اندروید ۹+ داریم، ImageDecoder امتحان شود
        if (bounds.outWidth <= 0) {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                return try {
                    val bmp = android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                    ) { dec, _, _ -> dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE }
                    cropCompressUpload(bmp)
                } catch (e: Exception) {
                    Log.e(TAG, "ImageDecoder fallback failed", e)
                    val heic = (bounds.outMimeType ?: "").contains("he", ignoreCase = true)
                    false to if (heic) "فرمت HEIC این عکس روی گوشی شما خوانده نمی‌شود — عکس را با فرمت JPEG ذخیره کنید"
                             else "فرمت عکس خوانده نشد — JPEG یا PNG انتخاب کنید"
                }
            }
            return false to "فرمت عکس پشتیبانی نمی‌شود — JPEG یا PNG انتخاب کنید"
        }
        // ③ دیکود نهایی با نمونه‌برداری متناسب (عکس‌های خیلی بزرگ حافظه را نپُرند)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val src = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return false to "خواندن عکس ناموفق بود — دوباره تلاش کنید"
        return cropCompressUpload(src)
    }

    /** برش مربعی مرکزی + فشرده‌سازی تدریجی + POST با پیام دقیق خطا */
    private fun cropCompressUpload(src: Bitmap): Pair<Boolean, String> {
        // برش مربعی مرکزی
        val side = minOf(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val cropped = Bitmap.createBitmap(src, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, 512, 512, true)
        // فشرده‌سازی تدریجی — سقف نهایی ۲۰۰KB را سرور تضمین می‌کند
        var quality = 92
        var bytes: ByteArray
        do {
            val bos = java.io.ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, bos)
            bytes = bos.toByteArray()
            quality -= 10
        } while (bytes.size > 300_000 && quality > 40)
        if (scaled != cropped) scaled.recycle()
        if (cropped != src) cropped.recycle()
        // آپلود
        val body = JSONObject()
            .put("device_id", deviceId)
            .put("image_b64", Base64.encodeToString(bytes, Base64.NO_WRAP))
        var connection: java.net.HttpURLConnection? = null
        return try {
            connection = java.net.URL("$BASE_HTTP/api/v1/avatar").openConnection()
                as java.net.HttpURLConnection
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            if (code in 200..299) {
                myAvatarB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                avatarTick++
                true to ""
            } else {
                Log.d(TAG, "avatar upload http=$code")
                when (code) {
                    429 -> false to "هر دقیقه فقط یک‌بار می‌توان عکس گذاشت — یک دقیقه دیگر تلاش کنید"
                    413 -> false to "عکس خیلی بزرگ است (کد ۴۱۳) — عکس دیگری انتخاب کنید"
                    415 -> false to "فرمت عکس مجاز نیست (کد ۴۱۵) — JPEG یا PNG بفرستید"
                    else -> false to "سرور کد $code برگرداند — کمی بعد تلاش کنید"
                }
            }
        } catch (e: java.io.IOException) {
            Log.e(TAG, "avatar upload network", e)
            false to "اتصال به سرور برقرار نشد — اینترنت را بررسی کنید"
        } finally {
            try { connection?.disconnect() } catch (_: Exception) { }
        }
    }

    // ─────────────────────────── جدول: پارس ───────────────────────────
    // v2.00 — serializePuzzle حذف شد: جدول رقابت همیشه سرور می‌فرستد (مخزن جدول‌ها/استخر)

    /**
     * v2.04 — با هر خانهٔ درستِ حریف بررسی می‌کند آیا کلمه‌ای کامل شده یا نه؛
     * اگر شده: ① تیک ضربان بورد امتیاز حریف ② اعلان شناور
     * «فلانی کلمهٔ «X» را حل کرد» (اگر کلمه ترکیبی از خانه‌های من و حریف باشد: «تکمیل کرد»).
     * خانه‌های قدیمی مسیر resumed هرگز اینجا نمی‌آیند (فقط پیام cell تازه).
     */
    private fun notifyOpponentWordsCompleted(idx: Int) {
        if (phase != Phase.PLAYING) return
        val p = pendingPuzzle ?: return
        val justNow = mutableListOf<Pair<Clue, Boolean>>() // clue → تماماً حلِ حریف؟
        for (c in p.acrossClues + p.downClues) {
            if (c.length <= 0) continue
            val span = clueCellIndexes(c, p)
            if (idx in span && span.all { duelCellOwner.containsKey(it) }) {
                val fullyOpp = span.all { duelCellOwner[it] == false }
                justNow.add(c to fullyOpp)
            }
        }
        if (justNow.isEmpty()) return
        oppPulseTick++
        val name = oppName.ifBlank { "حریف" }
        for ((c, fullyOpp) in justNow.distinctBy { it.first.number to it.first.direction }) {
            val answer = c.answer.trim()
            if (answer.isBlank()) continue
            val verb = if (fullyOpp) "حل کرد" else "تکمیل کرد"
            val fly = WordFly(nextId(), "✍️ $name کلمهٔ «$answer» را $verb")
            wordFlies = (wordFlies + fly).takeLast(3)
            scope?.launch {
                delay(4600)
                wordFlies = wordFlies.filter { it.id != fly.id }
            }
        }
    }

    /** اندیس‌های خانه‌های یک سرنخ (across افقی، down عمودی) — row*cols+col
     *  v2.06 — فیکس «اعلان حل کردن رقیب از ابتدای بازی نمی‌آید»: جدول‌های فارسی
     *  راست‌به‌چپ‌اند؛ کلمهٔ افقی از ستونِ شروع (لبهٔ راست کلمه) به سمت چپ می‌رود
     *  (ستون کاهشی)، نه افزایشی. فرمول قبلی (ستون افزایشی) اسپنِ همهٔ کلمات افقی را
     *  اشتباه می‌ساخت و چون اعلان فقط وقتی کل اسپن در duelCellOwner پر شده باشد
     *  می‌آید، اعلان‌های کلمات افقی هرگز اجرا نمی‌شدند و فقط کلمات عمودیِ
     *  دیرکامل‌شونده (وسط/آخر بازی) اعلان می‌دادند. جهت واقعی از خود گرید تشخیص
     *  داده می‌شود تا اگر روزی جدول چپ‌به‌راست هم از سرور آمد درست کار کند. */
    private fun clueCellIndexes(c: Clue, p: Puzzle): List<Int> {
        fun build(leftward: Boolean): List<Int> {
            val out = ArrayList<Int>(c.length)
            for (i in 0 until c.length) {
                val r = c.startRow + if (c.direction == "down") i else 0
                val step = if (c.direction == "across") i else 0
                val col = if (leftward) c.startCol - step else c.startCol + step
                out.add(r * p.cols + col)
            }
            return out
        }
        val lastIdx = p.rows * p.cols - 1
        fun usable(span: List<Int>): Boolean = span.all { idx ->
            idx in 0..lastIdx &&
                p.gridSolutions.getOrNull(idx)?.let { it.isNotEmpty() && it != "■" } == true
        }
        val rtl = build(leftward = true)
        if (usable(rtl)) return rtl
        val ltr = build(leftward = false)
        return if (usable(ltr)) ltr else rtl
    }

    fun parsePuzzle(o: JSONObject?): Puzzle? {
        if (o == null) return null
        return try {
            fun clues(key: String): List<Clue> {
                val arr = o.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length()).mapNotNull { i ->
                    val c = arr.optJSONObject(i) ?: return@mapNotNull null
                    Clue(
                        number = c.optInt("number", 0),
                        answer = c.optString("answer", ""),
                        clueText = c.optString("clueText", ""),
                        category = c.optString("category", "عمومی"),
                        direction = c.optString("direction", "across"),
                        startRow = c.optInt("startRow", 0),
                        startCol = c.optInt("startCol", 0),
                        length = c.optInt("length", 0),
                    )
                }
            }
            val grid = mutableListOf<String>()
            val gArr = o.optJSONArray("gridSolutions") ?: return null
            for (i in 0 until gArr.length()) grid.add(gArr.optString(i, "■"))
            Puzzle(
                id = o.optString("id", "duel"),
                title = o.optString("title", "جدول رقابت"),
                difficulty = o.optString("difficulty", "متوسط"),
                rows = o.optInt("rows", 10),
                cols = o.optInt("cols", 10),
                gridSolutions = grid,
                acrossClues = clues("acrossClues"),
                downClues = clues("downClues"),
            )
        } catch (e: Exception) {
            Log.d(TAG, "parsePuzzle failed: ${e.message}")
            null
        }
    }

    // ─────────────────────────── لابی و دعوت (v2.13) ───────────────────────────
    // صفحهٔ «انتخاب حریف»: کاربر در این صفحه به WS لابی وصل است و در فهرست
    // آنلاین‌ها دیده می‌شود. رقابتِ «رقیب تصادفی» مثل قبل از WS اصلی می‌گذرد؛
    // رقابتِ «دعوتی» بعد از پذیرش، از پل سرور (relay_start) رله می‌شود و همین
    // کلاس با همان handle() بازی می‌کند — فقط مسیر send عوض می‌شود.

    // ── تیک «دیگر نشان نده» پنجرهٔ قوانین ──
    fun rulesSuppressed(): Boolean = appContext
        ?.getSharedPreferences("duel_prefs", Context.MODE_PRIVATE)
        ?.getBoolean("rules_suppressed_v1", false) ?: false

    fun suppressRules() {
        appContext?.getSharedPreferences("duel_prefs", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("rules_suppressed_v1", true)?.apply()
    }

    /** ورود به «صفحهٔ» لابی (باز شدن صفحهٔ انتخاب حریف) — جلسهٔ ماندگار از قبل باز است
     *  v2.24 — لابی ماندگار: سوکت از شروع اپ باز است؛ اینجا فقط UI و فهرست تازه می‌شود */
    /** ورود به «صفحهٔ» لابی (باز شدن صفحهٔ انتخاب حریف) — جلسهٔ ماندگار از قبل باز است
     *  v2.24 — لابی ماندگار: سوکت از شروع اپ باز است؛ اینجا فقط UI و فهرست تازه می‌شود */
    fun enterLobby() {
        if (relayActive || awaitingRelayStart) return   // وسط بازی دعوتی — لابی بازی است
        if (lobbyPhase == LobbyPhase.CONNECTING || lobbyPhase == LobbyPhase.IN_LOBBY ||
            lobbyPhase == LobbyPhase.INVITING || lobbyPhase == LobbyPhase.AUTO_SEARCHING
        ) return
        refreshName()
        OpsHeartbeat.ping()   // v2.23 — گزارش فوری نسخه (قبل از گیت سرور، کش حد نسخه تازه شود)
        lobbyNote = ""
        versionBlocked = false   // v2.23 — تلاش تازهٔ لابی
        lobbyUsers = emptyList()
        incomingInvite = null
        inviteFeedback = ""
        pendingInviteId = ""
        if (lobbyWs != null) {
            // جلسهٔ ماندگار زنده است — فقط فهرست بگیر
            lobbyPhase = LobbyPhase.IN_LOBBY
            sendLobby(JSONObject().put("type", "list"))
        } else {
            lobbyPhase = LobbyPhase.CONNECTING
            connectLobby()
        }
    }

    /** خروج از صفحهٔ لابی — v2.24: اتصال ماندگار باز می‌ماند تا کاربر آنلاین و دعوت‌پذیر بماند */
    fun leaveLobby() {
        if (relayActive || awaitingRelayStart) return
        stopAutoMatch(silent = true)   // v2.61 — خروج از صفحه = پایان جستجوی خودکار
        lobbyPhase = LobbyPhase.IDLE
        // عمداً سوکت بسته نمی‌شود — جلسهٔ لابی ماندگار است (v2.24)
    }

    /** صفحهٔ انتخاب حریف بسته شد (onDispose) — فقط UI عوض می‌شود؛ حضور آنلاین می‌ماند (v2.24) */
    fun onLeftPicker() {
        if (relayActive || awaitingRelayStart) return
        leaveLobby()
    }

    /** جمع‌کردن کامل لابی + حالت رله — قبل از صف تازه/خروج از بازی
     *  v2.24 — فقط وقتی پل بازی دعوتی در کار است سوکت واقعاً بسته می‌شود؛
     *  جلسهٔ ماندگار خودش تا چند ثانیه بعد دوباره وصل می‌شود */
    private fun teardownLobbyAndRelay() {
        val hadBridge = relayActive || awaitingRelayStart || currentRoom.isNotBlank()
        stopAutoMatch(silent = true)   // v2.61 — هر جستجوی خودکارِ باز تمام شود
        relayActive = false
        awaitingRelayStart = false
        lobbyReconnectJob?.cancel()
        lobbyReconnectJob = null
        if (hadBridge) {
            try { lobbyWs?.close(1000, "bye") } catch (_: Exception) { }
            try { lobbyWs?.cancel() } catch (_: Exception) { }
            lobbyWs = null
        }
        lobbyPhase = LobbyPhase.IDLE
        lobbyUsers = emptyList()
        incomingInvite = null
        inviteFeedback = ""
        pendingInviteId = ""
        inviteAcceptedTick = 0   // v2.24 — باگ «مستقیم به رقابت تصادفی»: تیک دعوت قبلی مانده نباشد
    }

    // ── انتخاب خودکار حریف (v2.61) ──────────────────────────────────────────────
    // سرورداری: هر تلاش = پیام ws «auto_match» → سرور بین برترین‌های «زیاد-قبول-کنندهٔ»
    // آنلاین رندومِ وزنی انتخاب می‌کند، دعوت را با TTL ۱۵ثانیه می‌فرستد و نتیجهٔ هر
    // تلاش را با «auto_result» برمی‌گرداند. با سرورِ فعلیِ بدون پشتیبانی، سکوت مطلق
    // است → تایم‌اوتِ تلاش رویداد «unsupported» می‌دهد و کاربر با توضیح به دعوتِ
    // دستی برمی‌گردد؛ هیچ رفتار قدیمی‌ای عوض نمی‌شود.

    private const val AUTO_MAX_ATTEMPTS = 5            // حداکثر دعوتِ هر نشست (پیش از پرسش «ادامه دهم؟»)
    private const val AUTO_ATTEMPT_TIMEOUT_MS = 20_000L  // > TTL سرورِ ۱۵ثانیه‌ای
    private const val AUTO_NONE_WAIT_MS = 8_000L       // «کاندیدا نبود» → صبر و تلاش دوباره
    private const val AUTO_NONE_STREAK_STOP = 3        // سه بارِ پشت‌سرهم «کسی نیست» = دیالوگ پایان
    private const val AUTO_LOW_ONLINE = 10             // زیر ۱۰ آنلاین = هشدار «افراد آنلاین کم است»

    /** شروع جستجوی خودکار — حداکثر ۵ تلاش، سپس دیالوگ «فعلاً کسی پیدا نشد؛ ادامه دهم؟» */
    fun startAutoMatch(ids: List<String>) {
        if (lobbyPhase != LobbyPhase.IN_LOBBY || autoJob != null) return
        autoIds = ids
        autoTried.clear()
        autoLowShown = false
        autoEvent = ""
        runAutoLoop()
    }

    /** ادامهٔ جستجو بعد از دیالوگ پایان — هدف‌های امتحان‌شده حفظ می‌شوند */
    fun continueAutoMatch() {
        if (lobbyPhase != LobbyPhase.IN_LOBBY || autoJob != null) return
        runAutoLoop()
    }

    /** توقف جستجو (انصراف کاربر یا تمیزکاری) — دعوتِ معلقِ auto با مسیر موجود لغو می‌شود */
    fun stopAutoMatch(silent: Boolean = false) {
        autoJob?.cancel()
        autoJob = null
        autoCh?.close()
        autoCh = null
        if (pendingInviteId.isNotBlank()) {
            sendLobby(
                JSONObject()
                    .put("type", "invite_cancel")
                    .put("invite_id", pendingInviteId)
            )
            pendingInviteId = ""
        }
        if (lobbyPhase == LobbyPhase.AUTO_SEARCHING) lobbyPhase = LobbyPhase.IN_LOBBY
        autoStatus = ""
        autoAttempt = 0
        if (!silent) lobbyNote = "جستجوی خودکار متوقف شد"
    }

    /** دیالوگِ رویداد بسته شد */
    fun clearAutoEvent() {
        autoEvent = ""
    }

    private fun fireAutoEvent(name: String) {
        autoEvent = name
    }

    /** تعداد آنلاین‌ها: عدد سرور (auto_result) اگر رسیده، وگرنه تخمین فهرست لابی */
    private fun autoOnlineCount(): Int {
        val guess = lobbyUsers.size + 1
        return if (autoLastServerOnline >= 0) autoLastServerOnline else guess
    }

    /** خروجی هر تلاش از هندلرهای پیام به حلقهٔ جستجو می‌رسد */
    private fun notifyAuto(outcome: String, toDev: String = "", onlineCount: Int = -1) {
        if (toDev.isNotBlank()) autoTried.add(toDev)   // هدف حذف می‌شود — دیگر مزاحمش نمی‌شویم
        if (onlineCount >= 0) autoLastServerOnline = onlineCount
        autoCh?.trySend(Triple(outcome, toDev, onlineCount))
    }

    private fun runAutoLoop() {
        lobbyPhase = LobbyPhase.AUTO_SEARCHING
        autoJob = scope?.launch {
            var attempts = 0
            var noneStreak = 0
            try {
                while (attempts < AUTO_MAX_ATTEMPTS && isActive) {
                    autoAttempt = attempts + 1
                    autoStatus = "🔍 در حال جستجوی حریف… تلاش ${faNum(attempts + 1)} از ${faNum(AUTO_MAX_ATTEMPTS)}"
                    // هشدار «آنلاین کم» — فقط یک بار در هر نشست جستجو
                    if (!autoLowShown) {
                        val online = autoOnlineCount()
                        if (online in 1 until AUTO_LOW_ONLINE) {
                            autoLowShown = true
                            fireAutoEvent("low_online")
                        }
                    }
                    autoCh = Channel(capacity = 1)
                    val sent = sendLobby(
                        JSONObject()
                            .put("type", "auto_match")
                            .put("ids", JSONArray(autoIds))
                            .put("tried", JSONArray(autoTried.toList()))
                    )
                    if (!sent) {
                        fireAutoEvent("stopped")
                        return@launch
                    }
                    val res = withTimeoutOrNull(AUTO_ATTEMPT_TIMEOUT_MS) { autoCh?.receive() }
                    if (lobbyPhase != LobbyPhase.AUTO_SEARCHING) return@launch   // انصراف/دعوت ورودی/قطعی
                    if (res == null) {
                        // سرورِ فعلی auto_match را نمی‌شناسد (سکوت مطلق) — بعد از به‌روزرسانی سرور جواب می‌گیرد
                        fireAutoEvent("unsupported")
                        return@launch
                    }
                    when (res.first) {
                        "accepted" -> return@launch   // پذیرفته شد — relay_start مسیر ناوبری را رفته
                        "none" -> {
                            // کاندیدای آزاد نبود — تلاش نمی‌سوزد؛ کمی صبر و دوباره
                            noneStreak++
                            if (noneStreak >= AUTO_NONE_STREAK_STOP) {
                                fireAutoEvent("finished")
                                return@launch
                            }
                            delay(AUTO_NONE_WAIT_MS)
                        }
                        else -> { attempts++; noneStreak = 0 }   // rejected/timeout/busy/… = یک تلاش سوخت
                    }
                }
                fireAutoEvent("finished")   // ۵ تلاش ناموفق → «ادامه دهم؟»
            } finally {
                autoCh?.close()
                autoCh = null
                autoStatus = ""
                autoAttempt = 0
                if (lobbyPhase == LobbyPhase.AUTO_SEARCHING) {
                    lobbyPhase = LobbyPhase.IN_LOBBY
                }
                autoJob = null
            }
        }
    }

    /** ارقام فارسی برای وضعیت جستجو */
    private fun faNum(n: Int): String = n.toString().map { c ->
        when (c) {
            '0' -> '۰'; '1' -> '۱'; '2' -> '۲'; '3' -> '۳'; '4' -> '۴'
            '5' -> '۵'; '6' -> '۶'; '7' -> '۷'; '8' -> '۸'; '9' -> '۹'
            else -> c
        }
    }.joinToString("")

    // ── دعوت خروجی ──

    /** دعوت کاربر انتخاب‌شده — ids برای جدول رقابتِ آینده */
    fun inviteSelected(device: String, ids: List<String>) {
        if (lobbyPhase != LobbyPhase.IN_LOBBY) return
        if (System.currentTimeMillis() - lastInviteMs < 4000) {
            inviteFeedback = "⏳ کمی صبر کنید و دوباره تلاش کنید"
            return
        }
        lastInviteMs = System.currentTimeMillis()
        relayIds = ids
        lobbyPhase = LobbyPhase.INVITING
        inviteFeedback = ""
        sendLobby(
            JSONObject()
                .put("type", "invite")
                .put("to", device)
                .put("ids", JSONArray(ids))
        )
    }

    /** لغو دعوتِ در انتظار پاسخ */
    fun cancelInvite() {
        if (pendingInviteId.isNotBlank()) {
            sendLobby(JSONObject().put("type", "invite_cancel").put("invite_id", pendingInviteId))
        }
        pendingInviteId = ""
        if (lobbyPhase == LobbyPhase.INVITING) lobbyPhase = LobbyPhase.IN_LOBBY
        inviteFeedback = ""
    }

    // ── دعوت ورودی ──

    /** پذیرش دعوت — بعد از آن منتظر relay_start می‌مانیم و به صفحهٔ مچ می‌رویم */
    fun acceptIncomingInvite(ids: List<String>) {
        val inv = incomingInvite ?: return
        awaitingRelayStart = true
        relayIds = ids
        incomingInvite = null
        sendLobby(
            JSONObject()
                .put("type", "invite_accept")
                .put("invite_id", inv.id)
                .put("ids", JSONArray(ids))
        )
    }

    /** رد دعوت — رکورد ۱۱۱:
     *  پیش‌فرض (offToday=false) → ردِ ساده: فقط همین دعوت رد می‌شود؛ کاربر در فهرست
     *  حریف‌ها می‌ماند (سرور فقط کول‌داون ۱۲۰ث ضداسپم می‌گذارد).
     *  blockUser=true → گزینهٔ «امروز تمایلی به رقابت با این کاربر رو ندارم»:
     *  فقط همین دعوت‌کننده تا پایان امروز بلاک می‌شود (مسدودسازی جفتی سمت سرور).
     *  offToday=true → مسیر قدیمی rec89 (دیگر از UI استفاده نمی‌شود؛ برای
     *  سازگاری نگه داشته شده): DND کامل تا نیمه‌شب تهران. */
    fun rejectIncomingInvite(offToday: Boolean = false, blockUser: Boolean = false) {
        val inv = incomingInvite ?: return
        incomingInvite = null
        if (offToday) postDuelPrefs(JSONObject().put("device_id", deviceId).put("off_today", true))
        val o = JSONObject().put("type", "invite_reject").put("invite_id", inv.id).put("off_today", offToday)
        if (blockUser) o.put("kind", "user")
        sendLobby(o)
    }

    /** بستن پنجرهٔ دعوت بدون رد (اتمای زمان — محرومیتی در کار نیست) */
    fun dismissIncomingInvite() {
        incomingInvite = null
    }

    // ── اتصال WebSocket لابی ──

    // v2.24 — لابی ماندگار: از شروع اپ تا بستن آن، سوکت لابی باز می‌ماند تا
    // «همهٔ آنلاین‌ها» همدیگر را ببینند و دعوت‌ها حتی بیرون صفحهٔ رقابت هم برسند
    private var lobbySessionJob: Job? = null
    private var lobbySessionStopped = false   // banned/گیت نسخه → نگه‌دارنده متوقف می‌شود

    /** حلقهٔ نگه‌دارندهٔ جلسهٔ لابی — با فاصلهٔ افزایشی (۳..۳۰ ثانیه) دوباره وصل می‌شود */
    private fun startLobbySession() {
        if (lobbySessionJob != null) return
        lobbySessionJob = scope?.launch {
            var delayMs = 3_000L
            while (isActive) {
                if (lobbySessionStopped || versionBlocked) {
                    delay(30_000L)
                    continue
                }
                if (relayActive || awaitingRelayStart) {
                    delay(2_000L)   // بازی دعوتی در جریان — سوکت لابی خودِ پل است، دست نمی‌زنیم
                    continue
                }
                // v2.29 — فلگ پنل «رقابت آنلاین نسخه‌های جدید» (duel_v2_enabled یا لیست
                // آزمایشی duel_v2_test): اگر خاموش باشد کاربر نباید آنلاین/دعوت‌پذیر دیده
                // شود — لابی بسته می‌شود و با روشن‌شدن فلگ (حداکثر ۵ دقیقه بعد) خودبه‌خود
                // دوباره باز می‌شود، بدون ری‌استارت اپ.
                if (!OnlineHelpers.isDuelAllowedHere(deviceId)) {
                    if (lobbyWs != null) {
                        try { lobbyWs?.close(1000, "duel_disabled") } catch (_: Exception) { }
                        try { lobbyWs?.cancel() } catch (_: Exception) { }
                        lobbyWs = null
                    }
                    if (lobbyPhase != LobbyPhase.IDLE) lobbyPhase = LobbyPhase.IDLE
                    delay(5_000L)
                    continue
                }
                if (lobbyWs == null) {
                    try { connectLobby() } catch (_: Exception) { }
                    delay(delayMs)
                    delayMs = if (lobbyWs == null) (delayMs * 2).coerceAtMost(30_000L) else 3_000L
                } else {
                    delay(5_000L)
                }
            }
        }
    }

    private fun connectLobby() {
        val ctx = appContext ?: return
        refreshName()
        // v2.23 — ارسال نسخهٔ اپ برای گیت لابی (فقط ۲.۲۰ به بالا مجاز است)
        val url = "$WS_DUEL_LOBBY_BASE?device=$deviceId&name=${java.net.URLEncoder.encode(myName, "UTF-8")}&app=${ServerConfig.APP_ID}" +
                "&vc=${appVersionCode()}&vn=${java.net.URLEncoder.encode(appVersionName(), "UTF-8")}"
        Log.d(TAG, "lobby connecting → $url")
        val request = Request.Builder().url(url).build()
        lobbyWs = ensureClient().newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "lobby ws open")
                lobbyReconnectJob?.cancel()
                lobbyReconnectJob = null
                if (relayActive || awaitingRelayStart) {
                    // برگشت به بازی دعوتی بعد از قطعی — پل سمت سرور هنوز زنده است
                    sendLobby(
                        JSONObject()
                            .put("type", "relay_resume")
                            .put("room", currentRoom)
                    )
                } else {
                    lobbyPhase = LobbyPhase.IN_LOBBY
                    sendLobby(JSONObject().put("type", "list"))
                    if (triviaBusy) sendLobby(JSONObject().put("type", "status").put("trivia", true))   // v2.26
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    handleLobby(JSONObject(text))
                } catch (e: Exception) {
                    Log.d(TAG, "lobby msg parse failed: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== lobbyWs) return   // v2.25 — callback سوکت قدیمی؛ سوکت تازه را نکُش
                Log.d(TAG, "lobby ws failure: ${t.message}")
                onLobbyDisconnected()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== lobbyWs) return   // v2.25 — callback سوکت قدیمی؛ سوکت تازه را نکُش
                Log.d(TAG, "lobby ws closed code=$code")
                onLobbyDisconnected()
            }
        })
    }

    private fun onLobbyDisconnected() {
        lobbyWs = null
        if (relayActive || awaitingRelayStart) {
            // وسط بازی دعوتی — مثل قطعی WS اصلی ۴۵ ثانیه فرصت برگشت (rec151)
            if (phase == Phase.MATCHED || phase == Phase.PLAYING) isReconnecting = true
            if (lobbyReconnectJob != null) return
            lobbyReconnectJob = scope?.launch {
                var waited = 0
                while (waited < DISCONNECT_GRACE_S * 1000 && !intentionalClose) {
                    delay(RECONNECT_INTERVAL_MS)
                    waited += RECONNECT_INTERVAL_MS.toInt()
                    if (relayActive || awaitingRelayStart) {
                        connectLobby()
                        lobbyReconnectJob = null
                        return@launch
                    }
                }
                if (relayActive || awaitingRelayStart) {
                    isReconnecting = false
                    relayActive = false
                    awaitingRelayStart = false
                    lobbyPhase = LobbyPhase.IDLE
                    if (phase == Phase.MATCHED || phase == Phase.PLAYING) {
                        phase = Phase.ENDED
                        result = EndResult.LOSE
                        endReason = "disconnect"
                    } else {
                        lobbyNote = "اتصال برقرار نشد — دوباره تلاش کنید"
                    }
                }
                lobbyReconnectJob = null
            }
        } else if (lobbyPhase == LobbyPhase.CONNECTING || lobbyPhase == LobbyPhase.IN_LOBBY ||
            lobbyPhase == LobbyPhase.INVITING || lobbyPhase == LobbyPhase.AUTO_SEARCHING
        ) {
            // v2.24 — نگه‌دارندهٔ جلسه تا ۳ ثانیه دیگر دوباره وصل می‌شود؛ فقط وضعیت UI تازه شود
            // v2.61 — جستجوی خودکار با قطعی نیمه‌تمام می‌ماند؛ کاربر بعد از وصل شدن دوباره می‌زند
            stopAutoMatch(silent = true)
            lobbyPhase = LobbyPhase.CONNECTING
        }
    }

    private fun sendLobby(obj: JSONObject): Boolean {
        return try {
            lobbyWs?.send(obj.toString()) ?: false
        } catch (e: Exception) {
            Log.d(TAG, "lobby send failed: ${e.message}")
            false
        }
    }

    /** پیام بازی داخل پاکت relay — سرور آن را به WS اصلی می‌رساند */
    private fun sendRelay(payload: JSONObject): Boolean {
        return sendLobby(
            JSONObject()
                .put("type", "relay")
                .put("payload", payload)
        )
    }

    /** v2.25 — بازگشت مستقیم به WS اصلی بعد از مرگ پل دعوتی: اتاق سمت سرور هنوز زنده است
     *  (۴۵ ثانیه مهلت برگشت دارد — rec151) — با rejoin ادامه می‌دهیم؛ حروف صف‌شده بعد از resumed می‌روند.
     *  همین مسیر، باگ «حریف همه‌چیزش می‌آید ولی پیام‌های من نمی‌رود» را خودترمیم می‌کند. */
    private fun connectDirectForRejoin() {
        intentionalClose = false
        reconnectJob?.cancel()   // v2.25 — لوپ اتصال‌مجدد موازی، دوباره connect نزند
        reconnectJob = null
        closeWs()
        connect()   // onOpen: phase==PLAYING/MATCHED + currentRoom → خودش rejoin می‌فرستد
    }

    /** پیام‌های لابی — جدای از پیام‌های بازی */
    private fun handleLobby(msg: JSONObject) {
        when (msg.optString("type")) {
            "hello" -> { /* onOpen خودش list می‌فرستد */ }

            // v2.33 — اخطار ادمین از سوکت لابی هم می‌آید (سرور هنگام اتصال لابی،
            // اخطارِ منتظر‌ماندهٔ پنل را همین‌جا تحویل می‌دهد؛ قبلاً فقط duel connect
            // می‌گرفت و کاربری که فقط داخل لابی بود هرگز نمی‌دید)
            "admin_warn" -> {
                adminWarn = msg.optString("msg", "لطفاً قوانین رقابت را رعایت کنید.")
                    .ifBlank { "لطفاً قوانین رقابت را رعایت کنید." }
            }

            "admin_message" -> {
                // رکورد ۸۵ — پیام مدیر با پوش زندهٔ سوکت لابی
                onAdminMessages(listOf(AdminMsg(msg.optLong("id", 0L), msg.optString("msg", ""),
                    msg.optBoolean("allow_reply", false))))
            }

            "lobby" -> {
                val users = mutableListOf<LobbyUser>()
                msg.optJSONArray("users")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val u = arr.optJSONObject(i) ?: continue
                        val d = u.optString("device", "")
                        if (d.isBlank() || d == deviceId) continue
                        users.add(
                            LobbyUser(
                                device = d,
                                name = u.optString("name", "جدول‌باز").ifBlank { "جدول‌باز" },
                                avatarB64 = u.optString("avatar", "").ifBlank { null },
                                busy = u.optBoolean("busy", false),
                                // رکورد ۸۹ — «تمایل به رقابت»: کلید اضافهٔ سرور؛ نسخه‌های
                                // قدیمی این فیلد را نمی‌شناسند و نادیده می‌گیرند
                                willing = u.optBoolean("willing", false),
                                // v2.63 — بند ۴: «در جستجوی رقیب» (کلید جدید سرور v2.63)
                                searching = u.optBoolean("searching", false),
                            )
                        )
                    }
                }
                lobbyUsers = users
            }

            "invite_sent" -> {
                pendingInviteId = msg.optString("invite_id")
                // v2.61 — در جستجوی خودکار نام هدف فاش نمی‌شود؛ فقط بگوید رفت
                inviteFeedback = if (lobbyPhase == LobbyPhase.AUTO_SEARCHING) "📨 درخواست ارسال شد — در انتظار پاسخ…"
                else "📨 درخواست برای «${msg.optString("to_name", "حریف")}» ارسال شد — در انتظار پاسخ…"
            }

            "invite_incoming" -> {
                // v2.61 — دعوتِ ورودی وسط جستجوی خودکار = اولویت با انسان؛ جستجو بی‌سروصدا تمام می‌شود
                if (lobbyPhase == LobbyPhase.AUTO_SEARCHING) stopAutoMatch(silent = true)
                incomingInvite = IncomingInvite(
                    id = msg.optString("invite_id"),
                    fromDevice = msg.optString("from_device"),
                    fromName = msg.optString("from_name", "حریف").ifBlank { "حریف" },
                    avatarB64 = msg.optString("from_avatar", "").ifBlank { null },
                    receivedAtMs = System.currentTimeMillis(),
                )
            }

            "invite_gone" -> {
                val iid = msg.optString("invite_id")
                if (incomingInvite?.id == iid) {
                    incomingInvite = null
                    if (msg.optString("reason") == "cancelled") lobbyNote = "درخواست دعوت لغو شد"
                }
                if (pendingInviteId == iid) pendingInviteId = ""
            }

            "invite_result" -> {
                val accepted = msg.optBoolean("accepted", false)
                val reason = msg.optString("reason", "")
                if (accepted) {
                    awaitingRelayStart = true
                    inviteFeedback = "✅ پذیرفت! در حال آماده‌سازی رقابت…"
                } else {
                    pendingInviteId = ""
                    awaitingRelayStart = false   // v2.25 — دعوت رد/رد شد؛ منتظر relay_start نمان
                    if (lobbyPhase == LobbyPhase.INVITING) lobbyPhase = LobbyPhase.IN_LOBBY
                    // v2.61 — در جستجوی خودکار هر پاسخِ رد = سوختن یک تلاش؛ حلقه ادامه می‌دهد
                    if (lobbyPhase == LobbyPhase.AUTO_SEARCHING) {
                        notifyAuto(reason.ifBlank { "rejected" })
                    }
                    inviteFeedback = when (reason) {
                        // رکورد ۱۱۱ — ردِ ساده دیگر حذف از فهرست ندارد؛ متن قدیمی اصلاح شد
                        "rejected" -> "❌ دعوت رد شد"
                        "dnd" -> "⛔ این کاربر امروز حاضر به رقابت نیست"
                        "pair_blocked" -> "⛔ این کاربر امروز تمایلی به رقابت با شما ندارد"
                        "offline" -> "⚠️ کاربر آنلاین نبود"
                        "busy" -> "⚠️ کاربر الان در رقابت دیگری است"
                        "trivia" -> "🧠 این کاربر داخل چالش تراویا است — بعداً تلاش کنید"
                        "timeout" -> "⌛ پاسخی نداد (۳۰ ثانیه)"
                        "cooldown" -> "⏳ چند لحظه دیگر تلاش کنید"
                        else -> "⚠️ دعوت انجام نشد — دوباره تلاش کنید"
                    }
                }
            }

            "relay_start" -> {
                // پل سرور آماده شد — از اینجا همهٔ پیام‌های بازی wrapped می‌آیند
                relayActive = true
                awaitingRelayStart = false
                lobbyPhase = LobbyPhase.PLAYING_RELAY
                incomingInvite = null
                inviteFeedback = ""
                connectionError = ""
                result = null
                endReason = ""
                pendingPuzzle = null
                oppAvatarB64 = null
                duelCellOwner = emptyMap()
                pointsAwarded = 0
                inviteAcceptedTick++   // UI → صفحهٔ مچ
                notifyAuto("accepted")   // v2.61 — جستجوی خودکار با موفقیت تمام شد
            }

            "auto_result" -> {
                // v2.61 — پاسخ هر تلاشِ انتخاب خودکار از سروردارِ آینده:
                // {"type":"auto_result","outcome":"rejected|timeout|none|busy","to_dev":"…","online_count":N}
                notifyAuto(
                    msg.optString("outcome", "rejected"),
                    msg.optString("to_dev", ""),
                    if (msg.has("online_count")) msg.optInt("online_count", -1) else -1
                )
            }

            "relay" -> {
                val p = msg.optJSONObject("payload")
                if (p != null) {
                    // v2.25 — سرور در حال رلهٔ بازی است؛ حالت رله دوباره تأیید می‌شود
                    // (خودترمیمی بعد از relay_closed زودهنگام/پنجرهٔ ساخت پل)
                    when (p.optString("type")) {
                        "matched", "start", "resumed" -> {
                            relayActive = true
                            awaitingRelayStart = false
                        }
                    }
                    handle(p)   // همان هندلر کامل بازی — بدون تغییر
                }
            }

            "relay_closed" -> {
                // upstream بسته شد (بعد از end یا خطا) — لابی دوباره عادی می‌شود
                val wasRelay = relayActive
                relayActive = false
                awaitingRelayStart = false
                if (lobbyPhase == LobbyPhase.PLAYING_RELAY) lobbyPhase = LobbyPhase.IN_LOBBY
                // v2.25 — مرگ پل وسط بازی دعوتی: مستقیم به WS اصلی برگرد و به اتاق rejoin کن
                // (باگ یک‌طرفه‌شدن بازی بعد از رد دعوت/قطعی — حریف همچنان از پل خودش بازی می‌کند
                //  و اتاق سمت سرور حالت مختلط (یک نفر پل، یک نفر مستقیم) را کاملاً پشتیبانی می‌کند)
                if (wasRelay && (phase == Phase.PLAYING || phase == Phase.MATCHED)
                    && currentRoom.isNotBlank()
                ) {
                    isReconnecting = true
                    connectDirectForRejoin()
                }
            }

            "pong" -> { /* سلامت */ }

            // v2.23 — گیت نسخهٔ لابی (سرور قبل از هر چیز می‌فرستد)
            "version_blocked" -> {
                val serverMsg = msg.optString("msg", "").trim()
                val minVer = msg.optString("min_ver", "2.20").trim()
                intentionalClose = true
                try { lobbyWs?.close(1000, "bye") } catch (_: Exception) { }
                lobbyWs = null
                relayActive = false
                awaitingRelayStart = false
                lobbyPhase = LobbyPhase.IDLE
                versionBlocked = true
                connectionError = serverMsg.ifBlank {
                    "⚔️ رقابت آنلاین فقط برای نسخهٔ $minVer به بالای اپ فعال است — لطفاً اپ را به‌روزرسانی کنید."
                }
            }

            "error" -> {
                val m = msg.optString("msg", "")
                if (m == "duel_off") {
                    intentionalClose = true
                    try { lobbyWs?.close(1000, "bye") } catch (_: Exception) { }
                    lobbyWs = null
                    relayActive = false
                    awaitingRelayStart = false
                    lobbyPhase = LobbyPhase.IDLE
                    connectionError = "⚔️ رقابت آنلاین فعلاً غیرفعال است — این دستگاه مجاز نیست (شناسه: $deviceId)"
                } else if (m.startsWith("version_blocked")) {
                    // شکل قدیمی پیام (بعضی مسیرها به‌صورت error می‌دهند)
                    intentionalClose = true
                    try { lobbyWs?.close(1000, "bye") } catch (_: Exception) { }
                    lobbyWs = null
                    relayActive = false
                    awaitingRelayStart = false
                    lobbyPhase = LobbyPhase.IDLE
                    versionBlocked = true
                    connectionError = "⚔️ رقابت آنلاین فقط برای نسخهٔ ۲.۲۰ به بالای اپ فعال است — لطفاً اپ را به‌روزرسانی کنید."
                } else {
                    val wasAwaiting = awaitingRelayStart
                    awaitingRelayStart = false
                    if (lobbyPhase == LobbyPhase.INVITING) lobbyPhase = LobbyPhase.IN_LOBBY
                    lobbyNote = m
                    // v2.25 — خطای پل وسط بازی دعوتی → بازگشت مستقیم به WS اصلی (مثل relay_closed)
                    val bridgeErr = m.startsWith("bridge_failed") || m == "bridge_unavailable" ||
                            m.startsWith("pair_failed") || m.startsWith("queue_failed") ||
                            m.startsWith("connect_failed") || m.startsWith("no_websockets")
                    if (bridgeErr) {
                        if ((phase == Phase.PLAYING || phase == Phase.MATCHED) && currentRoom.isNotBlank()) {
                            relayActive = false
                            isReconnecting = true
                            connectDirectForRejoin()
                        } else if (wasAwaiting) {
                            inviteFeedback = "⚠️ رقابت راه نیفتاد — دوباره تلاش کنید"
                        }
                    }
                }
            }
        }
    }

    // ─────────────────────────── آمار رقابت ───────────────────────────

    fun refreshStats() {
        if (deviceId.isBlank()) return
        val s = scope ?: return
        if (isStatsLoading) return
        isStatsLoading = true
        s.launch {
            try {
                val resp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    var connection: java.net.HttpURLConnection? = null
                    try {
                        val url = "$BASE_HTTP/api/v1/duel/stats/$deviceId"
                        connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                        connection.requestMethod = "GET"
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 15_000
                        connection.setRequestProperty("Accept", "application/json")
                        if (connection.responseCode !in 200..299) return@withContext null
                        connection.inputStream.bufferedReader().use { it.readText() }
                    } catch (e: Exception) {
                        Log.d(TAG, "stats fetch failed: ${e.message}")
                        null
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                }
                if (resp != null) {
                    val obj = JSONObject(resp)
                    stats = DuelStats(
                        total = obj.optInt("total", 0),
                        wins = obj.optInt("wins", 0),
                        losses = obj.optInt("losses", 0),
                        draws = obj.optInt("draws", 0),
                    )
                }
            } finally {
                isStatsLoading = false
            }
        }
    }
}
