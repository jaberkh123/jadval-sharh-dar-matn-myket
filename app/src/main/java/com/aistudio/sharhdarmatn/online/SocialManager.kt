package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
 *  پروفایل اجتماعی شهر جدول — بیو، لایک/دیسلایک، نظر/ریپلای/گزارش، پروفایل عمومی
 * ────────────────────────────────────────────────────────────────────────────
 *  همهٔ محدودیت‌ها (کول‌داون، سقف روزانه، واژه‌های نامناسب) سمت سرور اعمال می‌شود؛
 *  اینجا فقط پاسخ سرور را به کاربر نشان می‌دهیم.
 *
 *  عکس پروفایل از DuelManager می‌آید (یک منبع حقیقت برای آواتار دستگاه).
 */
object SocialManager {

    private const val TAG = "Social"
    private const val BASE_URL = ServerConfig.HTTP

    const val BIO_MAX = 140
    const val COMMENT_MAX = 200

    // ── پروفایل خودی ──
    var myBio by mutableStateOf("")
        private set
    var myLikes by mutableStateOf(0)
        private set
    var myDislikes by mutableStateOf(0)
        private set
    var isMySocialLoading by mutableStateOf(false)
        private set

    // ── رکورد ۱۱۴ — مدال‌های خودم در «پروفایل من» ──
    var myRankName by mutableStateOf<String?>(null)
        private set
    var myMedalsMask by mutableIntStateOf(0)
        private set
    var myCustomMedals by mutableStateOf<List<CustomMedal>>(emptyList())
        private set

    // ── پروفایل عمومی (کاربر دیگر) ──
    var publicProfile by mutableStateOf<PublicProfileData?>(null)
        private set
    var publicComments by mutableStateOf<List<CommentItem>>(emptyList())
        private set
    var isPublicLoading by mutableStateOf(false)
        private set
    var isActionBusy by mutableStateOf(false)
        private set

    /** تیک برای رفرش اجباری آواتارهای کش‌شده */
    var avatarTick by mutableIntStateOf(0)
        private set

    // ─── رکورد ۹۱ — پیام خصوصی به صاحب پروفایل (گیت ۳۰۰۰ امتیاز سمت سرور — رکورد ۱۰۱) ───
    private var dmBusy = false

    /** ارسال پیام خصوصی — onResult(ok, پیام برای کاربر). رد گیت امتیاز:
     *  سرور «score_low:N» می‌فرستد → پیام دقیق «شما هنوز ۳۰۰۰ امتیاز ندارید» (رکورد ۱۰۱ — قبلاً ۵۰۰۰ بود). */
    fun sendMessage(toDevice: String, text: String, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (dmBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        dmBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/social/dm", JSONObject()
                .put("from", deviceId())
                .put("to", toDevice)
                .put("text", text.take(500)))
            dmBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                onResult(true, "پیام فرستاده شد ✓")
            } else {
                val d = res.second
                if (d != null && d.startsWith("score_low:")) {
                    onResult(false, "شما هنوز ۳۰۰۰ امتیاز ندارید")
                } else {
                    onResult(false, humanError(d, "ارسال پیام ناموفق بود"))
                }
            }
        }
    }

    // ── اعلان نظر/لایک جدید (v2.12.0) — نشان قرمز روی «پروفایل من» ──
    var newAlerts by mutableIntStateOf(0)
        private set
    var newCommentAlerts by mutableIntStateOf(0)
        private set
    var newVoteAlerts by mutableIntStateOf(0)
        private set
    /** v2.20 — پاسخ‌های جدید به نظرهای من (دیوار دیگران + دیوار جدول‌ها) */
    var newReplyAlerts by mutableIntStateOf(0)
        private set
    private var alertsPollingStarted = false

    /**
     * v2.28 — نشان قرمز «رویدادها» — مستقل از newAlerts:
     * ورود به پروفایل این نشان را صفر نمی‌کند (فقط اسنپ‌شات می‌گیرد)؛
     * صفرشدنش فقط با باز شدن صفحهٔ «رویدادها» است.
     * (نیازمند کاربر: «روی رویدادها باید همچنان آلارم قرمز بمونه تا وقتی که رویداد رو باز کنم»)
     * در SharedPreferences هم ذخیره می‌شود تا با بسته‌شدن اپ از بین نرود.
     */
    var eventsBadge by mutableIntStateOf(0)
        private set
    private var badgePrefs: android.content.SharedPreferences? = null

    /**
     * v2.29 — همان شمارش روی دکمهٔ «پروفایل من» هم می‌آید (نیازمند کاربر:
     * «شمارش آلارمی که قرمز روی رویداد اومده روی باتن پروفایل هم بیاد»)
     * با ورود به پروفایل صفر می‌شود (markSeen) و با رویدادِ تازه دوباره ظاهر می‌شود؛
     * اما نشانِ «رویدادها» مستقل می‌ماند و فقط با باز شدن صفحهٔ رویدادها پاک می‌شود (v2.28).
     */
    var profileBadgeClearedAt by mutableIntStateOf(0)
        private set
    val profileBadge: Int
        get() = if (eventsBadge > profileBadgeClearedAt) eventsBadge else 0

    /**
     * v2.31 — پایهٔ سرور: مقدار eventsBadge در لحظهٔ آخرین markSeen سمت سرور.
     * سرور بعد از هر markSeen شمارندهٔ دیده‌نشده را از صفر می‌شمارد؛ جمعِ درستِ
     * دیده‌نشده = serverBase + total. با باگ قبلی، eventsBadge مستقیم برابر total
     * می‌شد: بعد از اولین ورود به پروفایل، رویداد تازه یا عدد را پایین می‌کشید یا
     * چون total با eventsBadge برابر بود کلاً نادیده گرفته می‌شد → بَج دکمهٔ
     * «پروفایل من» دیگر برنمی‌گشت و عدد انباشتهٔ رویدادها هم غلط بود.
     */
    private var badgeServerBase by mutableIntStateOf(0)

    // ── v2.27 — رویدادهای اجتماعی (لایک/نظر/پاسخ) + پاپ‌آپ یک‌به‌یک ──

    /** یک رویداد اجتماعی — kind: wall_comment | wall_reply | puzzle_reply | vote */
    data class SocialEvent(
        val id: Int,
        val kind: String,
        val actorId: String,
        val actorName: String,
        val body: String,
        val createdAt: String,
        val unseen: Boolean,
        val wallOwner: String? = null,   // دیوار پروفایل (wall_comment/wall_reply)
        val app: String? = null,         // puzzle_reply
        val puzzle: String? = null,      // puzzle_reply — شناسهٔ جدول برای لینک عمقی
        val vote: Int = 0,               // kind=vote — 1 لایک، -1 دیسلایک
    )

    /** فهرست رویدادها (تا ۲۰۰ آخر) — برای صفحهٔ «رویدادها» و صف پاپ‌آپ */
    var events by mutableStateOf<List<SocialEvent>>(emptyList())
        private set
    var isEventsLoading by mutableStateOf(false)
        private set

    /** صف پاپ‌آپ: رویداد جاری + بقیه (پس از بستن هر پنجره، بعدی نمایش داده می‌شود) */
    var currentAlert by mutableStateOf<SocialEvent?>(null)
        private set
    var alertRemaining by mutableIntStateOf(0)
        private set

    /** آیا زنجیرهٔ پاپ‌آپ برای این ورود به پروفایل شروع شده/در جریان است */
    var alertChainActive by mutableStateOf(false)
        private set

    data class PublicProfileData(
        val uid: String,
        val nickname: String,
        val bio: String,
        val totalPoints: Int,
        val rank: Int,
        val totalUsers: Int,
        val likes: Int,
        val dislikes: Int,
        val myVote: Int,          // 1 / -1 / 0
        val isMe: Boolean,
        val hasAvatar: Boolean,
        // v2.12.2 — درجه/مرحله/رقابت برای پروفایل بازیکنان دیگر
        val duelWins: Int = 0,
        val duelTotal: Int = 0,
        val stEasy: Int = 0,
        val stMedium: Int = 0,
        val stHard: Int = 0,
        val stVeryHard: Int = 0,
        val stWords: Int = 0,
        // v2.13.0 — درجهٔ ذخیره‌شده + ماسک مدال‌ها (null/0 = بازیکن نسخهٔ قدیمی)
        val rankName: String? = null,
        val medalsMask: Int = 0,
        // رکورد ۱۲۹ — آنلاین بودن (دکمهٔ «رقابت» پروفایل فقط وقتی فعال است)
        val online: Boolean = false,
        // رکورد ۹۲ — مدال‌های سرورداری (عکس/گیف از سرور، برای ویترین افتخارات)
        val customMedals: List<CustomMedal> = emptyList(),
    )

    /** رکورد ۹۲ — مدال تعیین‌شدهٔ سرور (تصویر/گیف از /social/custom_medal/{id}/media) */
    data class CustomMedal(
        val id: Int,
        val title: String,
        val mime: String,
        val grantedAt: String = "",
    )

    data class CommentItem(
        val id: Int,
        val authorId: String,
        val authorName: String,
        val body: String,
        val createdAt: String,
        val flagged: Boolean,
        val isReply: Boolean,
        val canDelete: Boolean,
        val replies: List<CommentItem>,
        /** v2.29 — ریپلایِ ریپلای: نامِ پاسخِ هدف («پاسخ به فلانی») — فقط برای ریپلای */
        val replyToName: String? = null,
    )

    // ── داخلی ──
    private var scope: CoroutineScope? = null
    private val avatarCache = HashMap<String, Bitmap>()
    // کشِ منفی آواتار — دستگاه‌های بدون عکس تا ۱۰ دقیقه دوباره پرس نشوند (رکورد ۱۱۸)
    private val avatarMissAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    // ── عکس کامل (v2.00) — برای نمایش تمام‌صفحه؛ کش کوچک چون بایت‌ها بزرگ‌اند ──
    private val fullAvatarCache = LinkedHashMap<String, Bitmap>()

    /** خواندن هم‌گام از کش عکس کامل — null اگر هنوز لود نشده */
    @Synchronized
    fun cachedAvatarFull(device: String): Bitmap? = fullAvatarCache[device]

    /**
     * عکس «کامل» پروفایل (v2.00 — سرور نسخهٔ بدون برش تا ۱۴۴۰px را می‌دهد).
     * اگر نسخهٔ کامل نبود/نبود، سرور همان نسخهٔ ۵۱۲px را برمی‌گرداند.
     */
    fun loadAvatarFull(device: String, onReady: (Bitmap?) -> Unit) {
        if (device.isBlank()) { onReady(null); return }
        synchronized(fullAvatarCache) { fullAvatarCache[device] }?.let { onReady(it); return }
        val s = scope ?: run { onReady(null); return }
        s.launch {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    var connection: HttpURLConnection? = null
                    try {
                        connection = URL("$BASE_URL/api/v1/avatar/$device/full").openConnection()
                            as HttpURLConnection
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 20_000
                        if (connection.responseCode == 200) {
                            val bytes = connection.inputStream.use { it.readBytes() }
                            // سقف حافظه: بیشترین ضلع رمزگشایی ≤ ۱۶۰۰px (inSampleSize)
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            var sample = 1
                            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
                            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        } else null
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "avatar full fetch failed: ${e.message}")
                    null
                }
            }
            if (bmp != null) {
                synchronized(fullAvatarCache) {
                    fullAvatarCache[device] = bmp
                    while (fullAvatarCache.size > 4) {
                        fullAvatarCache.remove(fullAvatarCache.keys.first())
                    }
                }
            }
            onReady(bmp)
        }
    }

    fun ensureInit(context: Context, coroutineScope: CoroutineScope) {
        scope = coroutineScope
        if (badgePrefs == null) {
            badgePrefs = context.getSharedPreferences("social_badges", Context.MODE_PRIVATE)
            eventsBadge = badgePrefs?.getInt("events_badge", 0) ?: 0
            profileBadgeClearedAt = badgePrefs?.getInt("profile_badge_cleared_at", 0) ?: 0
            badgeServerBase = badgePrefs?.getInt("badge_server_base", 0) ?: 0
        }
        startAlertsPolling()
    }

    private fun deviceId(): String = AccountingManager.getDeviceId()

    /**
     * v2.13.1 — رشتهٔ خالی یا «null» (رفتار optString اندروید برای JSON null صریح)
     * → null؛ وگرنه خود رشته. بدون این گارد عنوان درجه/آواتارِ بازیکنان قدیمی «null»
     * نمایش داده می‌شد.
     */
    private fun String.cleanOrNull(): String? =
        takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    // ─────────────────────── پروفایل خودی ───────────────────────

    /** بیو + لایک/دیسلایک خودم را از سرور می‌گیرد */
    fun refreshMySocial() {
        val s = scope ?: return
        val me = deviceId()
        if (me.isBlank()) return
        if (isMySocialLoading) return
        isMySocialLoading = true
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/social/profile/$me?viewer=$me")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val p = obj.optJSONObject("profile") ?: JSONObject()
                        myBio = p.optString("bio", "")
                        myLikes = p.optInt("likes", 0)
                        myDislikes = p.optInt("dislikes", 0)
                        // رکورد ۱۱۴ — مدال‌های خودم (درجه/ویژهٔ هفته‌ماه + مدال‌های سرورداری)
                        myRankName = p.optString("rank_name", "").cleanOrNull()
                        myMedalsMask = p.optInt("medals_mask", 0)
                        myCustomMedals = run {
                            val arr = p.optJSONArray("custom_medals") ?: return@run emptyList()
                            (0 until arr.length()).mapNotNull { j ->
                                val m = arr.optJSONObject(j) ?: return@mapNotNull null
                                CustomMedal(
                                    id = m.optInt("id", 0),
                                    title = m.optString("title", ""),
                                    mime = m.optString("mime", "image/png"),
                                    grantedAt = m.optString("granted_at", ""),
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "refreshMySocial failed: ${e.message}")
            } finally {
                isMySocialLoading = false
            }
        }
    }

    /** شمارش نظر/لایک جدید پروفایل خودم — نشان قرمز روی دکمهٔ «پروفایل من» (v2.12.0) */
    fun refreshAlerts() {
        val s = scope ?: return
        val me = deviceId()
        if (me.isBlank()) return
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/social/alerts?device=$me")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        newCommentAlerts = obj.optInt("new_comments", 0)
                        newVoteAlerts = obj.optInt("new_votes", 0)
                        newReplyAlerts = obj.optInt("new_replies", 0)   // v2.20
                        newAlerts = obj.optInt("total",
                            newCommentAlerts + newVoteAlerts + newReplyAlerts)
                        // v2.31 — جمع انباشتهٔ دیده‌نشده = پایهٔ آخرین markSeen + شمارندهٔ
                        //   فعلی سرور. فقط بالا می‌رود (max): عدد کهنه پایین کشیده نمی‌شود و
                        //   شرطِ تساویِ قبلی که رویداد تازه را کلاً رد می‌کرد حذف شد.
                        //   چون eventsBadge از profileBadgeClearedAt جلو می‌زند، بَج دکمهٔ
                        //   «پروفایل من» هم خودکار دوباره ظاهر می‌شود (بدون دست‌کاری clearedAt).
                        //   نشان رویدادها همچنان فقط با باز کردن صفحهٔ رویدادها صفر می‌شود (v2.28).
                        val cumulative = badgeServerBase + newAlerts
                        if (cumulative > eventsBadge) {
                            eventsBadge = cumulative
                            saveEventsBadge()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "refreshAlerts failed: ${e.message}")
            }
        }
    }

    // ─────────────────────── رویدادها (v2.27) ───────────────────────

    /**
     * گرفتن فهرست رویدادها از سرور (تا ۲۰۰ آخر) — onDone(ok) بعد از پایان.
     * شمارش «دیده‌نشده» سمت سرور همان مبنای نشان قرمز است (social_alerts).
     */
    fun fetchEvents(limit: Int = 200, onDone: (Boolean) -> Unit = {}) {
        val s = scope ?: run { onDone(false); return }
        val me = deviceId()
        if (me.isBlank()) { onDone(false); return }
        if (isEventsLoading) { onDone(false); return }
        isEventsLoading = true
        s.launch {
            var ok = false
            try {
                val resp = httpGet("$BASE_URL/api/v1/social/events?device=$me&limit=$limit")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("events") ?: JSONArray()
                        val list = mutableListOf<SocialEvent>()
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            list.add(
                                SocialEvent(
                                    id = o.optInt("id", 0),
                                    kind = o.optString("kind", "wall_comment"),
                                    actorId = o.optString("actor_id", ""),
                                    actorName = o.optString("actor_name", "").cleanOrNull() ?: "جدول‌باز",
                                    body = o.optString("body", ""),
                                    createdAt = o.optString("created_at", ""),
                                    unseen = o.optBoolean("unseen", false),
                                    wallOwner = o.optString("wall_owner", "").cleanOrNull(),
                                    app = o.optString("app", "").cleanOrNull(),
                                    puzzle = o.optString("puzzle", "").cleanOrNull(),
                                    vote = o.optInt("vote", 0),
                                )
                            )
                        }
                        events = list
                        ok = true
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "fetchEvents failed: ${e.message}")
            } finally {
                isEventsLoading = false
                onDone(ok)
            }
        }
    }

    /**
     * ورود به پروفایل خودم:
     * ۱) رویدادها گرفته می‌شوند (اسنپ‌شات با پرچم دیده‌نشده)،
     * ۲) نشان قرمز دکمهٔ «پروفایل» فوراً صفر می‌شود (markSeen سمت سرور) — نیازمند کاربر:
     *    «وقتی وارد صفحه پروفایل شد، دفعه بعد روی دکمه پروفایل نباید تعداد آلارم باشد»،
     * ۳) پاپ‌آپ رویدادهای دیده‌نشده یکی‌یکی نمایش داده می‌شود.
     * ۴) v2.28 — نشان قرمز «رویدادها» صفر نمی‌شود؛ همان اسنپ‌شات دیده‌نشده‌ها می‌ماند
     *    تا کاربر صفحهٔ «رویدادها» را باز کند.
     */
    fun onProfileOpened() {
        fetchEvents { ok ->
            if (ok) {
                // v2.28 — اسنپ‌شات دیده‌نشده‌ها → نشان «رویدادها» (پاک‌شدن فقط با باز کردن صفحه)
                // v2.31 — جمع انباشته: پایهٔ سرور + دیده‌نشده‌های همین اسنپ‌شات
                val cumulative = badgeServerBase + events.count { it.unseen }
                if (cumulative > eventsBadge) eventsBadge = cumulative
                saveEventsBadge()
            }
            markSeen()
            if (ok) startAlertChain()
        }
    }

    /** v2.28 — باز شدن صفحهٔ «رویدادها»: نشان قرمز این دکمه از همین لحظه صفر می‌شود */
    fun onEventsOpened() {
        if (eventsBadge != 0) {
            eventsBadge = 0
            saveEventsBadge()
        }
        // v2.31 — شمارندهٔ سرور بعد از markSeen صفحهٔ رویدادها از صفر می‌شمارد
        if (badgeServerBase != 0) {
            badgeServerBase = 0
            saveBadgeServerBase()
        }
    }

    private fun saveEventsBadge() {
        badgePrefs?.edit()?.putInt("events_badge", eventsBadge)?.apply()
    }

    private fun saveProfileBadgeClearedAt() {
        badgePrefs?.edit()?.putInt("profile_badge_cleared_at", profileBadgeClearedAt)?.apply()
    }

    private fun saveBadgeServerBase() {
        badgePrefs?.edit()?.putInt("badge_server_base", badgeServerBase)?.apply()
    }

    /** خروج از پروفایل — صف پاپ‌آپ بسته می‌شود (رویدادهای بعدی در ورود بعدی) */
    fun onProfileClosed() {
        currentAlert = null
        alertRemaining = 0
        alertChainActive = false
    }

    /** شروع زنجیرهٔ پاپ‌آپ از روی رویدادهای دیده‌نشدهٔ فهرست فعلی */
    private fun startAlertChain() {
        val queue = events.filter { it.unseen }
        if (queue.isEmpty()) return
        alertChainActive = true
        currentAlert = queue.first()
        alertRemaining = queue.size - 1
    }

    /**
     * بستن پنجرهٔ رویداد جاری.
     * markAll=false → رویداد بعدی نمایش داده می‌شود (نیازمند کاربر)؛
     * markAll=true  → تیک «همه را دیده‌بگیر» — بقیهٔ پنجره‌ها باز نمی‌شوند.
     */
    fun dismissAlert(markAll: Boolean) {
        if (markAll) {
            currentAlert = null
            alertRemaining = 0
            alertChainActive = false
            return
        }
        currentAlert = if (alertRemaining > 0) {
            val queue = events.filter { it.unseen }
            // از فهرست، بعدیِ بعد از رویداد جاری را نشان بده (مقاوم در برابر رفرش بین‌راهی)
            val idx = currentAlert?.let { cur -> queue.indexOfFirst { it == cur } } ?: -1
            val next = queue.getOrNull(idx + 1)
            next
        } else null
        alertRemaining = maxOf(0, alertRemaining - 1)
        if (currentAlert == null) alertChainActive = false
    }

    /** ارقام فارسی (کپی محلی — toPersianDigits در پکیج ui تعریف شده و اینجا در دسترس نیست) */
    private fun String.pd(): String {
        val d = listOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return map { ch -> if (ch.isDigit()) d[ch.toString().toInt()] else ch }.joinToString("")
    }

    /** برچسب زمان نسبی فارسی برای رویداد (چند دقیقه/ساعت/روز پیش) */
    fun relativeTime(iso: String): String {
        if (iso.isBlank()) return ""
        return try {
            val fmt = java.time.OffsetDateTime.parse(iso)
            val secs = java.time.Duration.between(fmt.toInstant(), java.time.Instant.now()).seconds
            when {
                secs < 60 -> "همین حالا"
                secs < 3600 -> (secs / 60).toString().pd() + " دقیقه پیش"
                secs < 86400 -> (secs / 3600).toString().pd() + " ساعت پیش"
                secs < 30L * 86400 -> (secs / 86400).toString().pd() + " روز پیش"
                else -> iso.take(10)
            }
        } catch (_: Exception) {
            iso.take(10)
        }
    }

    /** باز کردن پروفایل خودم → اعلان‌ها فوراً پاک و سمت سرور هم «دیده‌شده» ثبت می‌شود */
    fun markSeen() {
        val s = scope ?: return
        val me = deviceId()
        if (me.isBlank()) return
        newAlerts = 0
        newCommentAlerts = 0
        newVoteAlerts = 0
        newReplyAlerts = 0
        // v2.29 — نشان دکمهٔ «پروفایل من» هم از همین لحظه صفر می‌شود (تا رویداد تازهٔ بعدی)
        profileBadgeClearedAt = eventsBadge
        saveProfileBadgeClearedAt()
        // v2.31 — سرور از این لحظه از صفر می‌شمارد؛ پایهٔ جمع انباشته = وضعیت فعلی نشان
        badgeServerBase = eventsBadge
        saveBadgeServerBase()
        // v2.28 — eventsBadge عمداً صفر نمی‌شود؛ فقط باز کردن صفحهٔ «رویدادها» آن را پاک می‌کند
        s.launch {
            try {
                postJson("$BASE_URL/api/v1/social/seen", JSONObject().put("device_id", me))
            } catch (e: Exception) {
                Log.d(TAG, "markSeen failed: ${e.message}")
            }
        }
    }

    /** حلقهٔ رفرش اعلان‌ها — هر ۶۰ ثانیه یک‌بار (فقط یک‌بار شروع می‌شود) */
    private fun startAlertsPolling() {
        val s = scope ?: return
        if (alertsPollingStarted) return
        alertsPollingStarted = true
        s.launch {
            while (isActive) {
                refreshAlerts()
                loadDmInbox(silent = true)   // رکورد ۱۱۴ — نشان قرمز و پنجرهٔ «پیام جدید»
                delay(60_000L)
            }
        }
    }

    /** ذخیرهٔ بیو — onResult(ok, پیام برای کاربر) */
    fun setBio(bio: String, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (isActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        isActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/social/bio", JSONObject()
                .put("device_id", deviceId())
                .put("bio", bio.take(BIO_MAX)))
            isActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                myBio = res.first!!.optString("bio", bio.take(BIO_MAX))
                onResult(true, "بیو ذخیره شد ✓")
            } else {
                onResult(false, humanError(res.second, "ذخیرهٔ بیو ناموفق بود"))
            }
        }
    }

    // ─────────────────────── پروفایل عمومی ───────────────────────

    /** پروفایل عمومی یک بازیکن + نظراتش */
    fun loadPublicProfile(device: String) {
        val s = scope ?: return
        if (isPublicLoading) return
        isPublicLoading = true
        publicProfile = null
        publicComments = emptyList()
        s.launch {
            try {
                val me = deviceId()
                val q = if (me.isNotBlank()) "?viewer=$me" else ""
                // v3.3.2 — فال‌بک گروه: بازیکن شاید از اپ هم‌گروه (بزرگسال) باشد که از
                // لابی مشترک آرنا به لیست‌های شرح می‌آید و در دیتابیس شرح نیست (404).
                var resp = httpGet("$BASE_URL/api/v1/social/profile/$device$q")
                if (resp == null) {
                    resp = httpGet("${ServerConfig.GROUP_HTTP}/api/v1/social/profile/$device$q")
                }
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val p = obj.optJSONObject("profile") ?: JSONObject()
                        val st = p.optJSONObject("stats") ?: JSONObject()
                        val du = p.optJSONObject("duel") ?: JSONObject()   // سرور ≥ v1.5.1
                        publicProfile = PublicProfileData(
                            uid = p.optString("uid", device),
                            nickname = p.optString("nickname", "جدول‌باز"),
                            bio = p.optString("bio", ""),
                            totalPoints = p.optInt("total_points", 0),
                            rank = p.optInt("rank", 0),
                            totalUsers = p.optInt("total_users", 0),
                            likes = p.optInt("likes", 0),
                            dislikes = p.optInt("dislikes", 0),
                            myVote = p.optInt("my_vote", 0),
                            isMe = me.isNotBlank() && p.optString("uid", device) == me,
                            hasAvatar = p.optString("avatar_v", "").cleanOrNull() != null,
                            duelWins = du.optInt("wins", 0),
                            duelTotal = du.optInt("total", 0),
                            stEasy = st.optInt("puzzles_easy", 0),
                            stMedium = st.optInt("puzzles_medium", 0),
                            stHard = st.optInt("puzzles_hard", 0),
                            stVeryHard = st.optInt("puzzles_veryhard", 0),
                            stWords = st.optInt("correct_words", 0),
                            rankName = p.optString("rank_name", "").cleanOrNull(),
                            medalsMask = p.optInt("medals_mask", 0),
                            online = p.optBoolean("online", false),
                            customMedals = run {
                                val arr = p.optJSONArray("custom_medals")
                                if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { j ->
                                    val m = arr.optJSONObject(j) ?: return@mapNotNull null
                                    CustomMedal(
                                        id = m.optInt("id", 0),
                                        title = m.optString("title", ""),
                                        mime = m.optString("mime", "image/png"),
                                        grantedAt = m.optString("granted_at", ""),
                                    )
                                }
                            },
                        )
                        publicComments = parseComments(obj.optJSONArray("comments"))
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadPublicProfile failed: ${e.message}")
            } finally {
                isPublicLoading = false
            }
        }
    }

    private fun parseComments(arr: JSONArray?): List<CommentItem> {
        val out = mutableListOf<CommentItem>()
        val a = arr ?: return out
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val repliesJson = o.optJSONArray("replies") ?: JSONArray()
            val replies = mutableListOf<CommentItem>()
            for (j in 0 until repliesJson.length()) {
                val r = repliesJson.optJSONObject(j) ?: continue
                replies.add(
                    CommentItem(
                        id = r.optInt("id", 0),
                        authorId = r.optString("author_id", ""),
                        authorName = r.optString("author_name", ""),
                        body = r.optString("body", ""),
                        createdAt = r.optString("created_at", ""),
                        flagged = r.optBoolean("flagged", false),
                        isReply = true,
                        canDelete = r.optBoolean("can_delete", false),
                        replies = emptyList(),
                        // v2.29 — ریپلایِ ریپلای
                        replyToName = r.optString("reply_to_name", "").cleanOrNull(),
                    )
                )
            }
            out.add(
                CommentItem(
                    id = o.optInt("id", 0),
                    authorId = o.optString("author_id", ""),
                    authorName = o.optString("author_name", ""),
                    body = o.optString("body", ""),
                    createdAt = o.optString("created_at", ""),
                    flagged = o.optBoolean("flagged", false),
                    isReply = false,
                    canDelete = o.optBoolean("can_delete", false),
                    replies = replies,
                )
            )
        }
        return out
    }

    // ─────────────────────── اقدامات ───────────────────────

    /** رأی به پروفایل: 1=لایک، 1- =دیسلایک، 0=پس‌گرفتن — onResult(ok, msg) */
    fun vote(target: String, vote: Int, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (isActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        isActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/social/vote", JSONObject()
                .put("voter", deviceId())
                .put("target", target)
                .put("vote", vote))
            isActionBusy = false
            val body = res.first
            if (body != null && body.optBoolean("ok")) {
                val pf = publicProfile
                if (pf != null && pf.uid == target) {
                    publicProfile = pf.copy(
                        likes = body.optInt("likes", pf.likes),
                        dislikes = body.optInt("dislikes", pf.dislikes),
                        myVote = body.optInt("my_vote", vote),
                    )
                }
                if (target == deviceId()) {
                    myLikes = body.optInt("likes", myLikes)
                    myDislikes = body.optInt("dislikes", myDislikes)
                }
                onResult(true, if (vote == 1) "لایک ثبت شد 👍" else if (vote == -1) "دیسلایک ثبت شد" else "رأی پس گرفته شد")
            } else {
                onResult(false, humanError(res.second, "ثبت رأی ناموفق بود"))
            }
        }
    }

    /** نظر جدید (یا ریپلای با parentId) — onResult(ok, msg) */
    fun addComment(owner: String, body: String, parentId: Int?, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (isActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        isActionBusy = true
        s.launch {
            val json = JSONObject()
                .put("owner", owner)
                .put("author", deviceId())
                .put("author_name", AccountingManager.nickname)
                .put("body", body.take(COMMENT_MAX))
            if (parentId != null) json.put("parent_id", parentId)
            val res = postJson("$BASE_URL/api/v1/social/comment", json)
            isActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                onResult(true, if (parentId != null) "پاسخ ثبت شد ✓" else "نظر ثبت شد ✓")
                loadPublicProfile(owner)   // تازه‌سازی لیست
            } else {
                onResult(false, humanError(res.second, "ثبت نظر ناموفق بود"))
            }
        }
    }

    /** حذف نظر (فقط صاحب پروفایل یا نویسنده — تصمیم با سرور) */
    fun deleteComment(commentId: Int, owner: String, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (isActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        isActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/social/comment/$commentId/delete", JSONObject()
                .put("device", deviceId()))
            isActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                onResult(true, "نظر حذف شد")
                loadPublicProfile(owner)
            } else {
                onResult(false, humanError(res.second, "حذف ناموفق بود"))
            }
        }
    }

    /** گزارش تخلف نظر روی دیوار جدول (v2.27 — از صفحهٔ رویدادها) */
    fun reportPuzzleComment(commentId: Int, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (isActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        isActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/social/puzzle-comment/$commentId/report", JSONObject()
                .put("reporter", deviceId()))
            isActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                onResult(true, "گزارش ثبت شد — مدیر بررسی می‌کند 🛡️")
            } else {
                onResult(false, humanError(res.second, "گزارش ثبت نشد"))
            }
        }
    }

    /** گزارش تخلف نظر */
    fun reportComment(commentId: Int, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (isActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        isActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/social/comment/$commentId/report", JSONObject()
                .put("reporter", deviceId()))
            isActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                onResult(true, "گزارش ثبت شد — مدیر بررسی می‌کند 🛡️")
            } else {
                onResult(false, humanError(res.second, "گزارش ثبت نشد"))
            }
        }
    }

    // ─────────────────────── آواتار دیگران (کش‌دار) ───────────────────────

    /**
     * آواتار یک دستگاه را برمی‌گرداند (از کش یا سرور).
     * نتیجه از طریق onReady می‌آید — نتیجهٔ null یعنی عکس ندارد.
     */
    fun loadAvatar(device: String, onReady: (Bitmap?) -> Unit) {
        if (device.isBlank()) { onReady(null); return }
        avatarCache[device]?.let { onReady(it); return }
        // کشِ منفی کوتاه‌مدت: کاربرِ بدون عکس تا ۱۰ دقیقه دوباره پرس نشود
        // (لیدربرد رقابت‌ها برای همهٔ بازیکنان عکس را می‌خواهد — رکورد ۱۱۸)
        avatarMissAt[device]?.let { at ->
            if (System.currentTimeMillis() - at < 600_000L) { onReady(null); return }
        }
        val s = scope ?: run { onReady(null); return }
        s.launch {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    var connection: HttpURLConnection? = null
                    try {
                        connection = URL("$BASE_URL/api/v1/avatar/$device").openConnection()
                            as HttpURLConnection
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 12_000
                        if (connection.responseCode == 200) {
                            val bytes = connection.inputStream.use { it.readBytes() }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        } else null
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "avatar fetch failed: ${e.message}")
                    null
                }
            }
            if (bmp != null) {
                avatarCache[device] = bmp
                avatarTick++
            } else {
                avatarMissAt[device] = System.currentTimeMillis()
            }
            onReady(bmp)
        }
    }

    /** خواندن هم‌گام از کش (برای Compose) — null اگر هنوز لود نشده */
    fun cachedAvatar(device: String): Bitmap? = avatarCache[device]

    // ─── رکورد ۹۲ — کش مدال‌های سرورداری (تصویر/گیف) ───
    private val medalMediaCache =
        java.util.concurrent.ConcurrentHashMap<Int, android.graphics.drawable.Drawable>()

    /** کش هم‌گام مدال سرور — null یعنی هنوز لود نشده */
    fun cachedMedalMedia(id: Int): android.graphics.drawable.Drawable? = medalMediaCache[id]

    /** دریافت تصویر/گیف مدال سرورداری — گیف متحرک با ImageDecoder (اندروید ۹+) */
    fun loadMedalMedia(id: Int, onReady: (android.graphics.drawable.Drawable?) -> Unit) {
        medalMediaCache[id]?.let { onReady(it); return }
        val s = scope ?: run { onReady(null); return }
        s.launch {
            val dr = withContext(Dispatchers.IO) {
                try {
                    var connection: HttpURLConnection? = null
                    try {
                        connection = URL("$BASE_URL/api/v1/social/custom_medal/$id/media")
                            .openConnection() as HttpURLConnection
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 12_000
                        if (connection.responseCode == 200) {
                            val bytes = connection.inputStream.use { it.readBytes() }
                            decodeMedalDrawable(bytes)
                        } else null
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "medal media fetch failed: ${e.message}")
                    null
                }
            }
            if (dr != null) {
                medalMediaCache[id] = dr
                avatarTick++
            }
            onReady(dr)
        }
    }

    private fun decodeMedalDrawable(bytes: ByteArray): android.graphics.drawable.Drawable? {
        return if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                val src = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                android.graphics.ImageDecoder.decodeDrawable(src)
            } catch (e: Exception) {
                Log.d(TAG, "ImageDecoder medal failed: ${e.message}")
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?.let { android.graphics.drawable.BitmapDrawable(null, it) }
            }
        } else {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?.let { android.graphics.drawable.BitmapDrawable(null, it) }
        }
    }

    /** خواندن هم‌گام آواتار خودم از DuelManager (بعد از fetchMyAvatar) */
    fun myAvatarBitmap(): Bitmap? = DuelManager.decodeAvatarB64(DuelManager.myAvatarB64)

    // ─────────────────────── شبکه ───────────────────────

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

    /** POST JSON → (بدنه یا null، متن خطای سرور در حالت خطا) */
    private suspend fun postJson(url: String, body: JSONObject): Pair<JSONObject?, String?> =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { os ->
                    os.write(body.toString().toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                val code = connection.responseCode
                if (code in 200..299) {
                    Pair(JSONObject(connection.inputStream.bufferedReader().use { it.readText() }), null)
                } else {
                    val err = try {
                        connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    } catch (_: Exception) { "" }
                    Log.d(TAG, "http $code from $url — $err")
                    Pair(null, extractDetail(err) ?: "خطای سرور ($code)")
                }
            } catch (e: Exception) {
                Log.d(TAG, "post failed: ${e.message}")
                Pair(null, "اتصال برقرار نشد — اینترنت را بررسی کنید")
            } finally {
                try { connection?.disconnect() } catch (_: Exception) { }
            }
        }

    /** پیام خطای FastAPI ({"detail":"..."}) را به متن فارسی قابل نمایش تبدیل می‌کند */
    private fun extractDetail(errBody: String?): String? {
        if (errBody.isNullOrBlank()) return null
        return try {
            val d = JSONObject(errBody).optString("detail", "")
            if (d.isBlank()) null else d
        } catch (_: Exception) {
            null
        }
    }

    private fun humanError(serverDetail: String?, fallback: String): String {
        if (serverDetail != null) {
            // سرور پیام فارسی صریح می‌فرستد (کول‌داون/سقف/واژهٔ نامناسب) — همان را نشان بده
            return serverDetail
        }
        return fallback
    }

    // ─────────────── رکورد ۹۹ — افراد آنلاین + دوستان ───────────────

    /** یک نفر آنلاین (فیلدهای عمومی پروفایل) */
    data class OnlinePerson(
        val device: String,
        val nickname: String,
        val rankName: String?,
        val points: Int,
        val avatarV: String?
    )

    /** یک دوست در لیست دوستان */
    data class FriendEntry(
        val device: String,
        val nickname: String,
        val rankName: String?,
        val points: Int,
        val avatarV: String?,
        val online: Boolean
    )

    /** درخواست دوستیِ بازِ دریافتی */
    data class FriendRequestItem(
        val device: String,
        val nickname: String,
        val avatarV: String?,
        val requestedAt: String
    )

    var onlinePeople by mutableStateOf<List<OnlinePerson>>(emptyList())
        private set
    var isOnlineLoading by mutableStateOf(false)
        private set
    var friendsList by mutableStateOf<List<FriendEntry>>(emptyList())
        private set
    var friendRequestsIn by mutableStateOf<List<FriendRequestItem>>(emptyList())
        private set
    var isFriendsLoading by mutableStateOf(false)
        private set

    /** تعداد درخواست دوستیِ بازِ دریافتی — برای نشان روی دکمهٔ دوستان */
    var friendsBadge by mutableIntStateOf(0)
        private set

    /** وضعیت دوستی با بازیکنِ پروفایل عمومیِ باز: self|none|friends|out_pending|in_pending */
    var profileFriendStatus by mutableStateOf<String?>(null)
        private set

    private var friendsBusy = false
    private var friendActionBusy = false

    /** افراد آنلاین — فعالیت (سینک/پینگ/لابی) در ۱۲۰ ثانیهٔ اخیر؛ سرور ≥ v1.17.0 */
    // ── رکورد ۱۰۴ — جستجوی کلی بازیکنان با نام (همهٔ کاربران، نه فقط آنلاین‌ها) ──
    var searchResults by mutableStateOf<List<OnlinePerson>?>(null)
        private set
    var isSearchLoading by mutableStateOf(false)
        private set

    /** جستجوی نام بازیکن بین همهٔ کاربران — endpoint سرور: GET /api/v1/social/search */
    fun searchPeople(query: String) {
        val q = query.trim()
        if (q.length < 2) { searchResults = null; return }
        val s = scope ?: return
        if (isSearchLoading) return
        isSearchLoading = true
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/social/search?q=" +
                        java.net.URLEncoder.encode(q, "UTF-8") + "&app=${ServerConfig.APP_ID}")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        val out = ArrayList<OnlinePerson>(arr.length())
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            out.add(OnlinePerson(
                                device = o.optString("device_id"),
                                nickname = o.optString("nickname", "جدول‌باز"),
                                rankName = o.optString("rank_name", "").cleanOrNull(),
                                points = o.optInt("total_points", 0),
                                avatarV = o.optString("avatar_v", "").cleanOrNull()
                            ))
                        }
                        searchResults = out
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "searchPeople failed: ${e.message}")
            } finally {
                isSearchLoading = false
            }
        }
    }

    /** پاک‌کردن نتایج جستجو (با خالی‌شدن کادر یا بستن دستی) */
    fun clearSearch() {
        searchResults = null
    }

    fun loadOnlinePeople() {
        val s = scope ?: return
        if (isOnlineLoading) return
        isOnlineLoading = true
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/online?app=${ServerConfig.APP_ID}&limit=200")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        val out = ArrayList<OnlinePerson>(arr.length())
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            out.add(OnlinePerson(
                                device = o.optString("device_id"),
                                nickname = o.optString("nickname", "جدول‌باز"),
                                rankName = o.optString("rank_name", "").cleanOrNull(),
                                points = o.optInt("total_points", 0),
                                avatarV = o.optString("avatar_v", "").cleanOrNull()
                            ))
                        }
                        onlinePeople = out
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadOnlinePeople failed: ${e.message}")
            } finally {
                isOnlineLoading = false
            }
        }
    }

    /** دوستان + درخواست‌های دوستیِ بازِ دریافتی */
    fun loadFriends() {
        val s = scope ?: return
        if (friendsBusy) return
        friendsBusy = true
        s.launch {
            try {
                val me = deviceId()
                if (me.isBlank()) {
                    friendsBusy = false
                    return@launch
                }
                val resp = httpGet("$BASE_URL/api/v1/friends?device=$me&app=${ServerConfig.APP_ID}")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val fArr = obj.optJSONArray("friends") ?: JSONArray()
                        val fOut = ArrayList<FriendEntry>(fArr.length())
                        for (i in 0 until fArr.length()) {
                            val o = fArr.optJSONObject(i) ?: continue
                            fOut.add(FriendEntry(
                                device = o.optString("device_id"),
                                nickname = o.optString("nickname", "جدول‌باز"),
                                rankName = o.optString("rank_name", "").cleanOrNull(),
                                points = o.optInt("total_points", 0),
                                avatarV = o.optString("avatar_v", "").cleanOrNull(),
                                online = o.optBoolean("online", false)
                            ))
                        }
                        friendsList = fOut
                        val rArr = obj.optJSONArray("requests_in") ?: JSONArray()
                        val rOut = ArrayList<FriendRequestItem>(rArr.length())
                        for (i in 0 until rArr.length()) {
                            val o = rArr.optJSONObject(i) ?: continue
                            rOut.add(FriendRequestItem(
                                device = o.optString("device_id"),
                                nickname = o.optString("nickname", "جدول‌باز"),
                                avatarV = o.optString("avatar_v", "").cleanOrNull(),
                                requestedAt = o.optString("requested_at", "")
                            ))
                        }
                        friendRequestsIn = rOut
                        friendsBadge = obj.optInt("requests_in_count", rOut.size)
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadFriends failed: ${e.message}")
            } finally {
                friendsBusy = false
            }
        }
    }

    /** وضعیت دوستی با یک بازیکن — برای دکمهٔ صفحهٔ پروفایل عمومی */
    fun loadFriendStatus(target: String) {
        val s = scope ?: return
        profileFriendStatus = null
        s.launch {
            try {
                val me = deviceId()
                if (me.isBlank() || target.isBlank()) return@launch
                if (me == target) {
                    profileFriendStatus = "self"
                    return@launch
                }
                val resp = httpGet("$BASE_URL/api/v1/friends/status?device=$me&target=$target")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        profileFriendStatus = obj.optString("status", "none")
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadFriendStatus failed: ${e.message}")
            }
        }
    }

    /** ارسال درخواست دوستی — onResult(ok, پیام برای کاربر) */
    fun sendFriendRequest(to: String, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (friendActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        friendActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/friends/request", JSONObject()
                .put("from", deviceId())
                .put("to", to)
                .put("app", ServerConfig.APP_ID))
            friendActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                if (res.first!!.optBoolean("accepted")) {
                    // پذیرش خودکار — طرف مقابل قبلاً به من درخواست داده بود
                    if (profileFriendStatus != null) profileFriendStatus = "friends"
                    onResult(true, "حالا دوست هستید ✓")
                } else {
                    if (profileFriendStatus != null) profileFriendStatus = "out_pending"
                    onResult(true, "درخواست دوستی فرستاده شد ✓")
                }
            } else {
                val d = res.second
                if (d != null && d.startsWith("score_low_friend:")) {
                    // رکورد ۱۰۱ — گیت ۱۰۰۰ امتیازی درخواست دوستی (سرور v1.18.0 هم چک می‌کند)
                    onResult(false, "برای ارسال درخواست دوستی حداقل ۱۰۰۰ امتیاز لازم است")
                } else {
                    onResult(false, humanError(d, "ارسال درخواست ناموفق بود"))
                }
            }
        }
    }

    /** پذیرش/رد درخواست دوستیِ دریافتی — onResult(ok, پیام برای کاربر) */
    fun respondFriendRequest(from: String, accept: Boolean, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (friendActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        friendActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/friends/respond", JSONObject()
                .put("device", deviceId())
                .put("from", from)
                .put("action", if (accept) "accept" else "reject"))
            friendActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                if (accept) {
                    if (profileFriendStatus == "in_pending") profileFriendStatus = "friends"
                    onResult(true, "دوست جدید اضافه شد ✓")
                } else {
                    onResult(true, "درخواست رد شد")
                }
                loadFriends()
            } else {
                onResult(false, humanError(res.second, "پاسخ به درخواست ناموفق بود"))
            }
        }
    }

    /** حذف دوستی — onResult(ok, پیام برای کاربر) */
    fun removeFriend(friend: String, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        if (friendActionBusy) { onResult(false, "لطفاً صبر کنید…"); return }
        friendActionBusy = true
        s.launch {
            val res = postJson("$BASE_URL/api/v1/friends/remove", JSONObject()
                .put("device", deviceId())
                .put("friend", friend))
            friendActionBusy = false
            if (res.first != null && res.first!!.optBoolean("ok")) {
                if (profileFriendStatus == "friends") profileFriendStatus = "none"
                onResult(true, "از فهرست دوستان حذف شد")
                loadFriends()
            } else {
                onResult(false, humanError(res.second, "حذف ناموفق بود"))
            }
        }
    }

    // ─────────────── رکورد ۱۰۵ — نشان قرمز دوستان + پیغام یک‌بار درخواست‌ها ───────────────

    /** فرستندهٔ درخواست دوستی (نسخهٔ سبک صندوق از سینک/پینگ) */
    data class InboxSender(val device: String, val nickname: String)

    /** فرستنده‌های درخواست دوستی از پاسخ سینک/پینگ سرور */
    var inboxSenders by mutableStateOf<List<InboxSender>>(emptyList())
        private set

    /** تعداد درخواست‌های دیده‌نشده — نشان قرمز دکمهٔ «دوستان» (تا باز شدن صفحهٔ دوستان) */
    var friendsUnseen by mutableIntStateOf(0)
        private set

    /** پیغام یک‌بار صفحهٔ اول: «فلانی/فلانی‌ها درخواست دوستی فرستاده‌اند» */
    var showFriendReqDialog by mutableStateOf(false)
        private set

    var friendReqDialogSenders by mutableStateOf<List<InboxSender>>(emptyList())
        private set

    private fun friendReqSeenIds(): MutableSet<String> =
        HashSet(badgePrefs?.getStringSet("fr_seen_ids", emptySet()) ?: emptySet())

    private fun saveSeenIds(ids: Set<String>) {
        badgePrefs?.edit()?.putStringSet("fr_seen_ids", ids)?.apply()
    }

    /** به‌روزرسانی صندوق از پاسخ سینک/پینگ — بج فقط برای فرستندهٔ تازه روشن می‌شود و
     *  پیغام صفحهٔ اول برای هر دستهٔ جدیدِ فرستنده‌ها فقط یک‌بار نشان داده می‌شود. */
    fun onInboxFromServer(count: Int, senders: List<InboxSender>) {
        inboxSenders = senders
        val seen = friendReqSeenIds()
        val unseen = senders.filter { it.device !in seen }
        friendsUnseen = unseen.size
        if (unseen.isEmpty()) return
        val batchKey = unseen.map { it.device }.sorted().joinToString(",")
        if (badgePrefs?.getString("fr_dialog_last", "") != batchKey) {
            friendReqDialogSenders = unseen
            showFriendReqDialog = true
            badgePrefs?.edit()?.putString("fr_dialog_last", batchKey)?.apply()
        }
    }

    /** پارس فیلدهای اجتماعی پاسخ سینک/پینگ (صندوق درخواست‌ها + پیام share) */
    fun parseSocialExtras(resp: JSONObject) {
        try {
            val fr = resp.optJSONObject("friend_requests_in")
            if (fr != null) {
                val arr = fr.optJSONArray("senders") ?: JSONArray()
                val list = ArrayList<InboxSender>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(InboxSender(o.optString("device_id"), o.optString("nickname", "جدول‌باز")))
                }
                onInboxFromServer(fr.optInt("count", list.size), list)
            }
        } catch (_: Exception) { }
        try {
            val sp = resp.optJSONObject("share_prompt")
            if (sp != null) DuelManager.onSharePrompt(sp.optLong("id", 0L), sp.optString("text", ""))
        } catch (_: Exception) { }
    }

    /** باز شدن صفحهٔ دوستان — نشان قرمز از همین لحظه صفر می‌شود (فرستنده‌های فعلی «دیده‌شده») */
    fun onFriendsScreenOpened() {
        if (inboxSenders.isNotEmpty()) {
            val seen = friendReqSeenIds()
            seen.addAll(inboxSenders.map { it.device })
            saveSeenIds(seen)
        }
        friendsUnseen = 0
        showFriendReqDialog = false
    }

    /** بستن دستی پیغام یک‌بار صفحهٔ اول (دکمهٔ «بعداً») */
    fun dismissFriendReqDialog() { showFriendReqDialog = false }

    // ─────────────── رکورد ۱۰۵ — دوستانِ یک بازیکن دیگر (پروفایل عمومی) ───────────────

    /** تعداد دوستانِ بازیکنِ پروفایل باز — عدد روی دکمهٔ «دوستان» */
    var friendsOfCount by mutableIntStateOf(0)
        private set
    var friendsOfList by mutableStateOf<List<FriendEntry>>(emptyList())
        private set
    var isFriendsOfLoading by mutableStateOf(false)
        private set

    /** دوستانِ بازیکن دیگر — endpoint سرور: GET /api/v1/friends/of (فقط فیلدهای عمومی) */
    fun loadFriendsOf(device: String) {
        val s = scope ?: return
        if (device.isBlank()) return
        if (isFriendsOfLoading) return
        isFriendsOfLoading = true
        friendsOfCount = 0
        friendsOfList = emptyList()
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/friends/of?device=$device&app=${ServerConfig.APP_ID}")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        friendsOfCount = obj.optInt("count", 0)
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        val out = ArrayList<FriendEntry>(arr.length())
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            out.add(FriendEntry(
                                device = o.optString("device_id"),
                                nickname = o.optString("nickname", "جدول‌باز"),
                                rankName = o.optString("rank_name", "").cleanOrNull(),
                                points = o.optInt("total_points", 0),
                                avatarV = o.optString("avatar_v", "").cleanOrNull(),
                                online = o.optBoolean("online", false)
                            ))
                        }
                        friendsOfList = out
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadFriendsOf failed: ${e.message}")
            } finally {
                isFriendsOfLoading = false
            }
        }
    }

    // ─────────────── رکورد ۱۱۴ — صندوق پیام‌های خصوصی («پیام‌های من») ───────────────

    /** یک پیام خصوصی — دریافتی/ارسالی، خوانده/نخوانده */
    data class DmItem(
        val id: Int,
        val text: String,
        val createdAt: String,
        val mine: Boolean,
        val read: Boolean,
        val peerDevice: String,
        val peerName: String,
        val peerAvatarV: String?,
    )

    var dmInbox by mutableStateOf<List<DmItem>>(emptyList())
        private set

    /** شمار پیام‌های خوانده‌نشده — نشان قرمز «پیام‌های من» و دکمهٔ «پروفایل من» */
    var dmUnread by mutableIntStateOf(0)
        private set
    var isDmLoading by mutableStateOf(false)
        private set

    /** پنجرهٔ یک‌بار صفحهٔ اول: «شما پیام دارید، می‌خوانید؟» */
    var showDmPrompt by mutableStateOf(false)
        private set
    var dmPromptSenders by mutableStateOf<List<InboxSender>>(emptyList())
        private set

    private var dmInboxBusy = false

    /** گرفتن فهرست پیام‌های من — silent = بی‌نمایش اسپینر (پولینگ ۶۰ثانیه‌ای) */
    fun loadDmInbox(silent: Boolean = false) {
        val s = scope ?: return
        val me = deviceId()
        if (me.isBlank()) return
        if (dmInboxBusy) return
        dmInboxBusy = true
        if (!silent) isDmLoading = true
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/dm/inbox?device=$me&limit=100")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        val out = ArrayList<DmItem>(arr.length())
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            out.add(DmItem(
                                id = o.optInt("id", 0),
                                text = o.optString("text", ""),
                                createdAt = o.optString("created_at", ""),
                                mine = o.optBoolean("mine", false),
                                read = o.optBoolean("read", true),
                                peerDevice = o.optString("peer_device", ""),
                                peerName = o.optString("peer_name", "").cleanOrNull() ?: "جدول‌باز",
                                peerAvatarV = o.optString("peer_avatar_v", "").cleanOrNull(),
                            ))
                        }
                        dmInbox = out
                        dmUnread = obj.optInt("unread", 0)
                        // پنجرهٔ صفحهٔ اول فقط یک‌بار برای هر دستهٔ تازهٔ فرستنده‌ها
                        val sendersArr = obj.optJSONArray("senders") ?: JSONArray()
                        val senders = ArrayList<InboxSender>(sendersArr.length())
                        for (i in 0 until sendersArr.length()) {
                            val o = sendersArr.optJSONObject(i) ?: continue
                            senders.add(InboxSender(
                                o.optString("device_id"),
                                o.optString("nickname", "").cleanOrNull() ?: "جدول‌باز"
                            ))
                        }
                        dmPromptSenders = senders
                        if (senders.isNotEmpty()) {
                            // کلید پنجره = تازه‌ترین پیام خوانده‌نشده؛ پس هر پیام تازه (حتی از
                            // همان فرستنده) یک‌بار پنجرهٔ «شما پیام دارید» را باز می‌کند
                            val newestUnread = out.firstOrNull { !it.read && !it.mine }?.id ?: 0
                            val batchKey = "u$newestUnread"
                            if (badgePrefs?.getString("dm_dialog_last", "") != batchKey) {
                                showDmPrompt = true
                                badgePrefs?.edit()?.putString("dm_dialog_last", batchKey)?.apply()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadDmInbox failed: ${e.message}")
            } finally {
                dmInboxBusy = false
                isDmLoading = false
            }
        }
    }

    /**
     * رکورد ۱۱۸ — ورود به «پیام‌های من»: همهٔ دریافتی‌ها خوانده می‌شوند (سرور بدون
     * ids همه را می‌خواند) و بعد فهرست تازه می‌آید — نشان قرمز دکمهٔ خانه همان لحظه پاک می‌شود.
     */
    fun openDmInbox() {
        dmUnread = 0
        val s = scope ?: return
        s.launch {
            try {
                postJson("$BASE_URL/api/v1/dm/read", JSONObject().put("device", deviceId()))
            } catch (e: Exception) {
                Log.d(TAG, "openDmInbox mark-read failed: ${e.message}")
            }
            loadDmInbox()
        }
    }

    /** خوانده‌شده کردن یک پیام (باز کردنش در فهرست) */
    fun markDmRead(id: Int) {
        if (id <= 0) return
        val s = scope ?: return
        val item = dmInbox.firstOrNull { it.id == id }
        if (item != null && (item.read || item.mine)) return
        dmInbox = dmInbox.map { if (it.id == id) it.copy(read = true) else it }
        dmUnread = maxOf(0, dmUnread - 1)
        s.launch {
            try {
                postJson("$BASE_URL/api/v1/dm/read", JSONObject()
                    .put("device", deviceId())
                    .put("ids", JSONArray().put(id)))
            } catch (e: Exception) {
                Log.d(TAG, "markDmRead failed: ${e.message}")
            }
        }
    }

    /** حذف پیام از فهرست خودم */
    fun deleteDm(id: Int, onResult: (Boolean, String) -> Unit) {
        val s = scope ?: run { onResult(false, "آماده نیست"); return }
        val wasUnread = dmInbox.firstOrNull { it.id == id && !it.read && !it.mine } != null
        s.launch {
            val res = postJson("$BASE_URL/api/v1/dm/delete", JSONObject()
                .put("device", deviceId())
                .put("id", id))
            if (res.first != null && res.first!!.optBoolean("ok")) {
                dmInbox = dmInbox.filterNot { it.id == id }
                if (wasUnread) dmUnread = maxOf(0, dmUnread - 1)
                onResult(true, "پیام حذف شد")
            } else {
                onResult(false, humanError(res.second, "حذف پیام ناموفق بود"))
            }
        }
    }

    fun dismissDmPrompt() { showDmPrompt = false }
}
