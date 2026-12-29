package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  اکانتینگ شهر جدول — امتیاز، پروفایل، رتبه و لیدربرد (اتصال به سرور اصلی)
 * ────────────────────────────────────────────────────────────────────────────
 *  قواعد امتیاز (منبع واحد حقیقت — هم‌زمان در سرور: services/shahr-jadval/app/db.py):
 *   • جدول کامل آسان = ۲۰ | متوسط = ۵۰ | سخت = ۸۰ | خیلی سخت = ۱۲۰ امتیاز
 *   • هر کلمهٔ درست (ثبت‌شده هنگام تکمیل اول جدول) = ۲ امتیاز
 *
 *  امنیت: کلاینت هرگز «امتیاز» نمی‌فرستد؛ فقط شمارندهٔ جدول‌ها/کلمات → امتیاز سمت
 *  سرور محاسبه می‌شود (ضدتقلب). شمارنده‌ها فقط افزایشی‌اند (monotonic).
 *
 *  شناسهٔ کاربر: Settings.Secure.ANDROID_ID (یونیک برای هر دستگاه+امضای اپ)
 *  با fallback به UUID ذخیره‌شده — هرگز پس از اولین ساخت عوض نمی‌شود.
 *
 *  بک‌فیل: اولین اجرای بعد از این آپدیت، جدول‌های قبلاً حل‌شده هم امتیازشان
 *  حساب می‌شود (با شناسهٔ counted_puzzles تا دوباره حساب نشوند).
 *
 *  سینک: بعد از هر تکمیل جدول + تلاش مجدد خودکار هر ۹۰ ثانیه تا موقعی که
 *  اینترنت بیاید (needs_sync در SharedPreferences ماندگار است).
 */
object AccountingManager {

    const val ACCOUNTING_ENABLED = true

    private const val TAG = "Accounting"
    private const val PREFS_NAME = "accounting_prefs"
    private const val BASE_URL = ServerConfig.HTTP

    // ── قواعد امتیاز — باید با سرور هماهنگ بماند ──
    const val POINTS_EASY = 20
    const val POINTS_MEDIUM = 50
    const val POINTS_HARD = 80
    const val POINTS_VERYHARD = 120
    const val POINTS_PER_WORD = 2

    // ── حالت UI (Compose reactive) ──
    /**
     * امتیازِ نمایش‌داده‌شده **و پایهٔ گیت‌ها** (پیام ۳۰۰۰ / درخواست دوستی ۱۰۰۰).
     *
     * رکورد ۱۱۸ — باگ «امتیاز صفر در پروفایل من + ردِ پیام با اینکه ۴۰۰۰ امتیاز دارم»:
     * قبلاً فقط از فرمولِ محلی پر می‌شد و در هر اجرا/هر تکمیل جدول بازمحاسبه می‌شد؛
     * اگر شمارنده‌های محلی صفر بودند (پاک‌کردن داده، نصب مجدد، از دست رفتن prefs)
     * «۰» نمایش داده می‌شد و گیت‌ها **قبل از هر تماسی با سرور** رد می‌کردند، در حالی
     * که حساب سرور ۴۰۰۰+ بود (شناسهٔ دستگاه = SHA256(ANDROID_ID|bozorgsal) با پاک
     * کردن داده عوض نمی‌شود → ردیف سرور دست‌نخورده می‌ماند).
     * حالا = max(محلی, سرور) و در SharedPreferences هم ذخیره می‌شود.
     */
    var totalPoints by mutableStateOf(0)
        private set

    /** امتیازِ سرورِ اتخاذ‌شده از آخرین سینکِ موفق — ماندگار در saveState */
    private var serverTotalPoints = 0

    /**
     * بازمحاسبهٔ امنِ امتیاز: هرگز امتیازِ سرورِ اتخاذ‌شده را با مقدارِ محلیِ
     * کمتر جایگزین نکن (حلِ یک جدول یا باز شدن اپ نباید امتیازِ درست را پاک کند).
     */
    private fun refreshTotalPoints() {
        totalPoints = maxOf(computeLocalPoints(), serverTotalPoints)
    }

    /** رتبهٔ کاربر در شهر (از سرور) — null = هنوز سینک نشده */
    var serverRank by mutableStateOf<Int?>(null)
        private set

    var serverTotalUsers by mutableStateOf<Int?>(null)
        private set

    /** زمان آخرین سینک موفق (ms) — 0 = هرگز */
    var lastSyncTime by mutableStateOf(0L)
        private set

    var isSyncing by mutableStateOf(false)
        private set

    /** true = تغییراتی داریم که هنوز به سرور نرفته (حالت آفلاین) */
    var hasUnsyncedChanges by mutableStateOf(false)
        private set

    /** لیدربرد (تا ۵۰ نفر) — هنگام باز شدن صفحهٔ پروفایل تازه می‌شود */
    var leaderboard by mutableStateOf<List<LbEntry>>(emptyList())
        private set

    var isLeaderboardLoading by mutableStateOf(false)
        private set

    /** رکورد ۸۷ — برترین‌های دیروز (۱۰ نفر با بیشترین امتیاز کسب‌شدهٔ دیروز) */
    var topsYesterday by mutableStateOf<List<TopsEntry>>(emptyList())
        private set

    var isTopsYesterdayLoading by mutableStateOf(false)
        private set

    /** تاریخ «دیروز» به وقت تهران که سرور برای لیست برمی‌گرداند */
    var topsYesterdayDate by mutableStateOf<String?>(null)
        private set

    /** رکورد ۸۷ — برترین‌های رقابت (تا ۵۰ نفر: امتیاز رقابت + تعداد برد) */
    var topsDuel by mutableStateOf<List<TopsEntry>>(emptyList())
        private set

    var isTopsDuelLoading by mutableStateOf(false)
        private set

    /** نام نمایشی کاربر در لیدربرد */
    var nickname by mutableStateOf("")
        private set

    /**
     * مطلع‌ساز مدال ویژه (v2.13.0) — وقتی سینک فهمید کاربر بهترین بازیکن
     * هفته/ماه است («week» / «month») — ViewModel دیالوگ پاداش را نشان می‌دهد.
     */
    var specialMedalListener: ((String) -> Unit)? = null

    data class LbEntry(
        val rank: Int,
        val uid: String,
        val nickname: String,
        val points: Int,
        val puzzlesTotal: Int,
        val words: Int,
        val isMe: Boolean,
        val avatarV: String?,
        /** درجهٔ ذخیره‌شدهٔ سرور (v2.13.0) — null = بازیکن نسخهٔ قدیمی */
        val rankName: String? = null,
    )

    /** رکورد ۸۷ — ردیف برترین‌ها (تب دیروز/رقابت)؛ gained فقط دیروز، duelPoints/wins فقط رقابت */
    data class TopsEntry(
        val rank: Int,
        val uid: String,
        val nickname: String,
        val gained: Int = 0,
        val totalPoints: Int = 0,
        val duelPoints: Int = 0,
        val wins: Int = 0,
        val isMe: Boolean = false,
        val avatarV: String? = null,
        val rankName: String? = null,
    )

    // ── داخلی ──
    private var appContext: Context? = null

    /**
     * v2.13.1 — رشتهٔ خالی یا «null» (رفتار optString اندروید برای JSON null صریح)
     * → null؛ وگرنه خود رشته. بدون این گارد اپ عنوان درجهٔ «null» نشان می‌داد.
     */
    private fun String.cleanOrNull(): String? =
        takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }
    private var scope: CoroutineScope? = null
    private var prefs: SharedPreferences? = null
    private var initialized = false

    private var deviceId: String = ""
    private var cEasy = 0
    private var cMedium = 0
    private var cHard = 0
    private var cVeryHard = 0
    private var cWords = 0
    /** v2.22 — جدول‌های انگلیسی متمایز کامل‌شده — شرط مدال «خداجدول» */
    private var cEnglish = 0
    /** v2.15.0 — جمع جایزه‌های برد رقابت (هر برد +۲۰۰) — جزو امتیاز رتبه‌بندی */
    private var duelPoints = 0

    // ─────────────────────────── راه‌اندازی ───────────────────────────

    /**
     * از MainActivity (با lifecycleScope) صدا زده می‌شود؛ از ViewModel هم
     * می‌تواند با viewModelScope بیاید — idempotent است.
     */
    fun ensureInit(context: Context, coroutineScope: CoroutineScope? = null) {
        if (!ACCOUNTING_ENABLED) return
        appContext = context.applicationContext
        if (coroutineScope != null) scope = coroutineScope
        if (initialized) return
        initialized = true
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadState()
        // (v1.97 جدول بزرگسال — سیستم مدال/درجهٔ شهر جدول اینجا وجود ندارد؛
        //  رتبهٔ بازیکنان فقط از امتیاز سرور می‌آید)
        // اسم پیش‌فرض رندوم (v2.11.2) — دیگر هیچ‌کس «جدول‌باز» نیست
        ensureDefaultNickname()

        val s = scope ?: return
        s.launch {
            // رکورد ۱۱۸ — سینکِ فوری در **هر** اجرا (قبلاً فقط بدهکار/سینک‌نشده):
            // امتیازِ سرور حداکثر ~۱ ثانیه بعد از باز شدن اپ می‌نشیند و گیت‌ها (پیام
            // ۳۰۰۰ / دوستی ۱۰۰۰) تا قبل از آن با مقدارِ محلیِ نامعتبر تصمیم نمی‌گیرند.
            performSync(force = true)
            var lastForced = System.currentTimeMillis()
            while (isActive) {
                delay(90_000L)
                if (hasUnsyncedChanges) {
                    performSync()
                    lastForced = System.currentTimeMillis()
                } else if (System.currentTimeMillis() - lastForced > 10 * 60_000L) {
                    // سینک دوره‌ای سبک — تا رتبهٔ بازیکن حتی بدون تغییر محلی هم تازه بماند
                    performSync(force = true)
                    lastForced = System.currentTimeMillis()
                }
            }
        }
        Log.d(TAG, "initialized — device=$deviceId points=$totalPoints unsynced=$hasUnsyncedChanges")
    }

    // ─────────────────────────── تپ قلب آنلاین (v1.99) ───────────────────────────

    private var heartbeatJob: kotlinx.coroutines.Job? = null

    /**
     * v1.7.0 سرور — پینگ دوره‌ای در پیش‌زمینه (هر ۶۰ ثانیه) تا شمارش
     * «کاربران آنلاین» پنل ادمین دقیق بماند؛ در پس‌زمینه متوقف می‌شود.
     */
    fun onAppForeground() {
        if (!ACCOUNTING_ENABLED) return
        val s = scope ?: return
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = s.launch {
            while (isActive) {
                try {
                    val resp = postJson(
                        "$BASE_URL/api/v1/ping",
                        org.json.JSONObject()
                            .put("device_id", deviceId)
                            .put("app", ServerConfig.APP_ID)
                    )
                    // رکورد ۱۰۵ — پاسخ پینگ، صندوق درخواست دوستی + نوش پیام share را می‌آورد
                    // استاب شرح — صندوق اجتماعی پورت نشده است
                } catch (_: Exception) { }
                delay(60_000L)
            }
        }
    }

    fun onAppBackground() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    // ─────────────────────────── قواعد سطوح ───────────────────────────

    /**
     * سطح امتیازدهی پازل: "easy" | "medium" | "hard" | "veryhard"
     * v1.97 جدول بزرگسال — دسته‌بندی خود این اپ مبنای برچسب difficulty است
     * (کوچک = «بسیار آسان/آسان»، متوسط = «متوسط..متوسط۵»، سخت = «سخت..سخت ۳»،
     * سوپر سخت = «سوپر سخت» → tier veryhard)،
     * پس برچسب معتبر است؛ فال‌بک اندازهٔ گرید برای داده‌های ناشناخته.
     */
    fun tierKeyOf(difficulty: String, rows: Int): String = when {
        difficulty == "English" -> "easy" // جدول انگلیسی ۱۲×۱۲ در سطح «کوچک» امتیاز می‌گیرد
        difficulty.startsWith("بسیار آسان") || difficulty == "آسان" -> "easy"
        difficulty.startsWith("متوسط") -> "medium"
        difficulty.startsWith("سوپر سخت") -> "veryhard"
        difficulty.startsWith("سخت") -> "hard"
        rows <= 13 -> "easy"
        rows <= 17 -> "medium"
        else -> "hard"
    }

    /** نام فارسی سطح — برای نمایش در پروفایل و دیالوگ پایان */
    fun tierNameOf(difficulty: String, rows: Int): String = when (tierKeyOf(difficulty, rows)) {
        "easy" -> "کوچک"
        "veryhard" -> "سوپر سخت"
        "hard" -> "سخت"
        else -> "متوسط"
    }

    /** امتیاز تکمیل این پازل (بونوس سطح + کلمات) — برای نمایش در دیالوگ پایان */
    fun completionPointsOf(difficulty: String, rows: Int, wordCount: Int): Int {
        val bonus = when (tierKeyOf(difficulty, rows)) {
            "easy" -> POINTS_EASY
            "medium" -> POINTS_MEDIUM
            "veryhard" -> POINTS_VERYHARD
            else -> POINTS_HARD
        }
        return bonus + POINTS_PER_WORD * wordCount
    }

    /** امتیاز بونوس تکمیل بدون کلمات (نمایش راهنما در پروفایل) */
    fun tierBonusPoints(tierKey: String): Int = when (tierKey) {
        "easy" -> POINTS_EASY
        "medium" -> POINTS_MEDIUM
        "veryhard" -> POINTS_VERYHARD
        else -> POINTS_HARD
    }

    /** عکس فوری شمارنده‌ها برای نمایش در پروفایل */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "easy" to cEasy,
        "medium" to cMedium,
        "hard" to cHard,
        "veryhard" to cVeryHard,
        "words" to cWords,
        "english" to cEnglish,
        "points" to totalPoints,
    )

    /** تعداد کلمات درست جدول‌های متمایز کامل‌شده — مبنای مدال‌ها در مد «words» (v2.22) */
    fun correctWords(): Int = cWords

    /** تعداد جدول‌های انگلیسی متمایز کامل‌شده — شرط مدال «خداجدول» (v2.22) */
    fun englishSolved(): Int = cEnglish

    /** کل جدول‌های متمایز کامل‌شده — شرط ۵۰۰ جدولیِ «خداجدول» در مد words (v2.23) */
    fun puzzlesSolved(): Int = cEasy + cMedium + cHard + cVeryHard

    /** پیشرفت مدال بر اساس مد فعلی: words ← کلمات درست، puzzles ← جمع جدول‌های حل‌شده */
    fun progressForMedals(): Int =
        if (OnlineMedals.isWordsMode) cWords
        else puzzlesSolved()

    /**
     * v2.23 — درجهٔ فعلی بر اساس مد فعال (words/puzzles از سرور) + شرط‌های خداجدول
     * (۵۰۰ جدول کامل و در صورت فعال‌بودن از سرور، جدول انگلیسی).
     * برای فیلد rank_name در سینک — سرور فقط نام‌های فهرست VALID_RANK_NAMES را می‌پذیرد.
     */
    fun rankNameForProgress(): String =
        OnlineMedals.nameOf(
            OnlineMedals.topOrderFor(progressForMedals(), cEnglish, puzzlesSolved()))

    /**
     * برچسب مرحلهٔ بازی از روی شمارنده‌های سرور (پروفایل بازیکنان دیگر — v1.97):
     * بالاترین سطحی که بازیکن در آن جدول حل کرده.
     */
    fun stageLabelOf(easy: Int, medium: Int, hard: Int, veryhard: Int): String = when {
        hard > 0 -> "جدول‌های سخت"
        medium > 0 -> "جدول‌های متوسط"
        easy > 0 -> "جدول‌های کوچک"
        else -> "تازه‌وارد — هنوز جدولی کامل نکرده"
    }

    // ─────────────────────── ثبت تکمیل جدول ───────────────────────────

    /**
     * پایان موفق یک جدول — فقط بار اول (از ViewModel با گارد wasCompletedBefore
     * صدا زده می‌شود). شمارنده‌ها را بالا می‌برد، امتیاز می‌دهد و سینک می‌کند.
     */
    fun registerCompletion(puzzle: Puzzle) {
        if (!ACCOUNTING_ENABLED) return
        val p = prefs ?: return
        applyCompletion(puzzle)
        hasUnsyncedChanges = true
        saveState()
        triggerSync()
        Log.d(TAG, "registerCompletion ${puzzle.id} → points=$totalPoints")
    }

    /**
     * v2.15.0 — جایزهٔ برد رقابت آنلاین (سرور پیام end با award=200 می‌دهد).
     * به «امتیاز رتبه‌بندی» اضافه می‌شود (نه امتیاز راهنما) — هم‌شمارهٔ سرور:
     * سرور هم duel_points را +۲۰۰ می‌کند و compute_points هر دو طرف را هم‌گرا نگه می‌دارد.
     */
    fun addDuelWinPoints(pts: Int) {
        if (!ACCOUNTING_ENABLED || pts <= 0) return
        val p = prefs ?: return
        duelPoints += pts
        refreshTotalPoints()   // رکورد ۱۱۸ — هرگز امتیاز سرورِ اتخاذ‌شده را پایین نکش
        hasUnsyncedChanges = true
        saveState()
        triggerSync()
        Log.d(TAG, "addDuelWinPoints +$pts → duel_points=$duelPoints total=$totalPoints")
    }

    /** اعمال تکمیل روی شمارنده‌ها (بدون سینک) — توسط registerCompletion و بک‌فیل */
    private fun applyCompletion(puzzle: Puzzle) {
        val p = prefs ?: return
        val counted = p.getStringSet("counted_puzzles", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (counted.contains(puzzle.id)) return
        counted.add(puzzle.id)
        p.edit().putStringSet("counted_puzzles", counted).apply()

        when (tierKeyOf(puzzle.difficulty, puzzle.rows)) {
            "easy" -> cEasy++
            "medium" -> cMedium++
            "veryhard" -> cVeryHard++
            else -> cHard++
        }
        cWords += puzzle.acrossClues.size + puzzle.downClues.size
        // v2.22 — شمارش جداگانهٔ جدول‌های انگلیسی (شرط «خداجدول»)
        if (puzzle.difficulty == "English") cEnglish++
        refreshTotalPoints()   // رکورد ۱۱۸ — حلِ جدول نباید امتیازِ درستِ سرور را پاک کند
    }

    /**
     * بک‌فیل: جدول‌های حل‌شدهٔ قبل از این آپدیت — یک‌بار برای همیشه در اولین اجرا.
     * resolver باید پازل را از هر سه منبع (PuzzleData/Hard/BigGrid) پیدا کند.
     */
    fun backfillIfNeeded(resolver: (String) -> Puzzle?) {
        if (!ACCOUNTING_ENABLED) return
        val p = prefs ?: return
        if (p.getBoolean("backfill_done", false)) return

        // جدول‌های کامل‌شدهٔ موجود در Room که هنوز حساب نشده‌اند — از resolver می‌آید
        val solvedIds = p.getStringSet("backfill_solved_ids", null) ?: return
        p.edit().putBoolean("backfill_done", true).apply()
        var added = 0
        for (id in solvedIds) {
            val puzzle = resolver(id) ?: continue
            applyCompletion(puzzle)
            added++
        }
        if (added > 0) {
            hasUnsyncedChanges = true
            saveState()
            triggerSync()
        }
        Log.d(TAG, "backfill: $added puzzles credited")
    }

    /** ViewModel بعد از لود پیشرفت، شناسهٔ جدول‌های کامل را اینجا می‌دهد */
    fun noteSolvedIdsForBackfill(ids: List<String>) {
        val p = prefs ?: return
        if (p.getBoolean("backfill_done", false)) return
        p.edit().putStringSet("backfill_solved_ids", ids.toSet()).apply()
    }

    /**
     * v2.22 — بک‌فیل شمارندهٔ جدول‌های انگلیسی برای کاربران قدیمی: جدول‌هایی که
     * قبل از این نسخه حل شده‌اند در counted_puzzles هستند ولی cEnglish ندارند؛
     * یک‌بار برای همیشه از روی resolver شمرده می‌شوند (idempotent با فلگ جدا).
     */
    fun englishBackfillIfNeeded(resolver: (String) -> Puzzle?) {
        if (!ACCOUNTING_ENABLED) return
        val p = prefs ?: return
        if (p.getBoolean("english_backfill_done", false)) return
        p.edit().putBoolean("english_backfill_done", true).apply()
        val counted = p.getStringSet("counted_puzzles", emptySet()) ?: return
        var added = 0
        for (id in counted) {
            val pz = resolver(id) ?: continue
            if (pz.difficulty == "English") { cEnglish++; added++ }
        }
        if (added > 0) {
            hasUnsyncedChanges = true
            saveState()
            triggerSync()
        }
        Log.d(TAG, "english backfill: $added puzzles credited")
    }

    // ─────────────────────────── ریست ───────────────────────────

    /** «پاک‌کردن پیشرفت» در تنظیمات — همهٔ شمارنده‌ها صفر + اعلام ریست به سرور */
    fun resetAll() {
        if (!ACCOUNTING_ENABLED) return
        val p = prefs ?: return
        cEasy = 0; cMedium = 0; cHard = 0; cVeryHard = 0; cWords = 0; cEnglish = 0
        duelPoints = 0
        totalPoints = 0
        serverTotalPoints = 0   // رکورد ۱۱۸ — ریستِ عمدی: سرور هم با reset_pending صفر می‌کند
        serverRank = null
        p.edit()
            .putStringSet("counted_puzzles", emptySet())
            .putStringSet("backfill_solved_ids", emptySet())
            .putBoolean("reset_pending", true)
            .apply()
        hasUnsyncedChanges = true
        saveState()
        triggerSync()
    }

    // ─────────────────────────── نیک‌نیم ───────────────────────────

    fun updateNickname(name: String) {
        nickname = name.trim().take(24)
        val p = prefs ?: return
        p.edit().putString("nickname", nickname).apply()
        if (nickname.isNotBlank()) {
            hasUnsyncedChanges = true
            triggerSync()
        }
    }

    /** شناسهٔ یونیک دستگاه — برای رقابت آنلاین و آمار آن */
    fun getDeviceId(): String = deviceId

    // ─────────────────────── اسم پیش‌فرض ترتیبی ───────────────────────

    /** پیش‌فرض‌های قدیمی که نباید دیگر دیده شوند — همه یکسان بودند */
    private val LEGACY_DEFAULT_NICKS = setOf("جدول‌باز", "جدول باز", "جدولباز")

    /** آیا این نام، پیش‌فرض قدیمی/خالی است؟ */
    private fun isLegacyDefault(name: String): Boolean {
        val t = name.trim()
        if (t.isEmpty()) return true
        return t.replace("\u200c", "").replace(" ", "") in LEGACY_DEFAULT_NICKS
    }

    /**
     * اگر نام خالی یا پیش‌فرض قدیمی («جدول‌باز») باشد، نام محلی پاک می‌شود تا
     * پروفایل موقتاً «بدون نام» نشان دهد و سرور در اولین سینک نام ترتیبی یکتا
     * («جدول باز ۱۲» — هر کاربر جدید عدد بعدی، نه رندوم و نه تکراری؛ v2.11.3)
     * می‌سازد و در پاسخ سینک برمی‌گرداند که همان adopt می‌شود — idempotent.
     */
    fun ensureDefaultNickname() {
        if (!isLegacyDefault(nickname)) return
        if (nickname.isNotEmpty()) {
            nickname = ""
            prefs?.edit()?.putString("nickname", "")?.apply()
        }
        hasUnsyncedChanges = true
        Log.d(TAG, "no nickname — server assigns sequential «جدول باز N» on sync")
        triggerSync()
    }

    // ─────────────────────────── سینک ───────────────────────────

    fun triggerSync() {
        val s = scope ?: return
        s.launch { performSync() }
    }

    /**
     * v2.07 — اگر حین سینکِ در جریان، تغییر تازه‌ای (مثلاً تغییر نام) درخواست سینک داد،
     * درخواست گم نشود؛ بعد از پایان سینک جاری یک سینک force اجرا می‌شود.
     * (قبلاً performSync در حال isSyncing ساده return می‌کرد و باگ «نام عوض نمی‌شود»
     * همین‌جا ریشه داشت: سینکِ در جریان با نامِ قدیمی تمام می‌شد، فلگ unsynced را هم
     * پاک می‌کرد و نام تازه تا ۱۰ دقیقه بعد به سرور نمی‌رسید — یا بدتر، پاسخِ همان
     * سینکِ قدیمی نامِ قبلی را روی نام تازه adopt می‌کرد و تغییر کاربر کامل پاک می‌شد.)
     */
    @Volatile
    private var pendingResync = false

    private suspend fun performSync(force: Boolean = false) {
        if (isSyncing) {
            pendingResync = true
            return
        }
        if (!hasUnsyncedChanges && !force) return
        val ctx = appContext ?: return
        isSyncing = true
        val nickAtSend = nickname   // v2.07 — نامِ لحظهٔ ارسال برای تشخیص تغییر حین سینک
        try {
            // rec223 — یکی‌سازی حساب با اپ «جدول بزرگسال»: ادغام حساب قدیمی در شناسهٔ مشترک دستگاه
            val legacyId = prefs?.getString("legacy_device_id", "") ?: ""
            if (legacyId.isNotBlank() && legacyId != deviceId) {
                try {
                    val linkResp = postJson(
                        "$BASE_URL/api/v1/account/link",
                        JSONObject()
                            .put("old_device_id", legacyId)
                            .put("new_device_id", deviceId)
                            .put("app", ServerConfig.APP_ID)
                    )
                    if (linkResp != null && linkResp.optBoolean("ok", false)) {
                        prefs?.edit()?.remove("legacy_device_id")?.putBoolean("legacy_linked", true)?.apply()
                    } else {
                        // تا ادغام حساب قدیمی، سینک انجام نشود تا امتیاز دوباره‌شماری نشود
                        Log.d(TAG, "legacy link pending — sync deferred")
                        return
                    }
                } catch (_: Exception) {
                    return
                }
            }
            val body = JSONObject().apply {
                put("device_id", deviceId)
                put("nickname", nickAtSend)
                // v2.22 — درجه بر اساس مد فعال مدال‌ها (words/puzzles) + شرط جدول انگلیسی
                put("rank_name", rankNameForProgress())
                // v2.21 — ماسک مدال‌های کسب‌شده (بیت ۰..۹ = مدال ۱..۱۰) — سرور در medals_mask نگه می‌دارد
                put("medals_mask",
                    OnlineMedals.earnedRankOrders.fold(0) { acc, o -> acc or (1 shl (o - 1)) })
                put("device_model", Build.MODEL ?: "")
                put("app_version", appVersion(ctx))
                put("app", ServerConfig.APP_ID)   // v1.6.0 سرور — شناسهٔ اپ
                if (prefs?.getBoolean("reset_pending", false) == true) put("reset", true)
                put("stats", JSONObject().apply {
                    put("puzzles_easy", cEasy)
                    put("puzzles_medium", cMedium)
                    put("puzzles_hard", cHard)
                    put("puzzles_veryhard", cVeryHard)
                    put("correct_words", cWords)
                    put("english_solved", cEnglish)   // v2.22 — فعلاً فقط آینده‌نگری؛ سرور ناشناخته‌ها را نادیده می‌گیرد
                    put("puzzles_solved", puzzlesSolved()) // v2.23 — شرط ۵۰۰ جدولی خداجدول (سرور ناشناخته‌ها را نادیده می‌گیرد)
                    put("duel_points", duelPoints) // v2.15.0 — جایزهٔ برد رقابت
                })
            }
            val resp = postJson("$BASE_URL/api/v1/sync", body)
            if (resp != null && !resp.has("error")) {
                serverRank = resp.optIntOrNull("rank")
                serverTotalUsers = resp.optIntOrNull("total_users")
                // رکورد ۱۱۸ — امتیاز سرور اتخاذ + اعمال قانون max(محلی، سرور)؛
                // دیگر پاسخ سینک نمی‌تواند امتیازِ درست را با مقدار کمتر بپوشاند
                resp.optIntOrNull("total_points")?.let { serverTotalPoints = it }
                // rec223 — یکی‌سازی امتیاز/مدال دو اپ: شمارنده‌های ترکیبی سرور پذیرفته می‌شود
                // (پاسخ سینک اپ شرح «سمت شرح» است — سرور بازنویسی می‌کند؛ سرریز/پوشش ندارد)
                try {
                    val st = resp.optJSONObject("stats")
                    if (st != null) {
                        cEasy = maxOf(cEasy, st.optInt("puzzles_easy", 0))
                        cMedium = maxOf(cMedium, st.optInt("puzzles_medium", 0))
                        cHard = maxOf(cHard, st.optInt("puzzles_hard", 0))
                        cVeryHard = maxOf(cVeryHard, st.optInt("puzzles_veryhard", 0))
                        cWords = maxOf(cWords, st.optInt("correct_words", 0))
                    }
                    appContext?.let { ctx ->
                        MedalManager.adoptServerMask(ctx, resp.optInt("medals_mask", 0))
                    }
                } catch (_: Exception) { }
                refreshTotalPoints()
                // رکورد ۸۵ — پیام‌های ادمین (فردی/همگانی): تحویل از مسیر سینک حتی برای
                // کاربر آفلاین؛ نمایش با دیالوگ سراسری «پیام مدیر» (RemoteDialogHost)
                try {
                    val msgsArr = resp.optJSONArray("admin_messages")
                    if (msgsArr != null && msgsArr.length() > 0) {
                        val list = ArrayList<DuelManager.AdminMsg>(msgsArr.length())
                        for (i in 0 until msgsArr.length()) {
                            val o = msgsArr.optJSONObject(i) ?: continue
                            list.add(DuelManager.AdminMsg(o.optLong("id", 0L), o.optString("text", ""),
                                o.optBoolean("allow_reply", false)))
                        }
                        if (list.isNotEmpty()) DuelManager.onAdminMessages(list)
                    }
                } catch (_: Exception) { }
                // رکورد ۱۰۵ — صندوق درخواست دوستی + پیام share از پاسخ سینک هم تحویل می‌شود
                // استاب شرح — صندوق اجتماعی پورت نشده است
                lastSyncTime = System.currentTimeMillis()
                // v2.07 — اگر حین سینک نام (یا هر چیز دیگری) عوض شد، بدهکار سینک بمانیم؛
                // قبلاً بی‌قید false می‌شد و تغییرِ رسیده حین سینک تا ۱۰ دقیقه بعد نمی‌رفت
                hasUnsyncedChanges = (nickname != nickAtSend)
                saveState()
                // نام ترتیبی اختصاصی سرور (v2.11.3) — سرور برای بی‌نام/پیش‌فرض قدیمی
                // «جدول باز N» می‌سازد و در پاسخ سینک برمی‌گرداند؛ همین‌جا adopt می‌شود.
                // v2.07 — فقط وقتی adopt کن که کاربر حین سینک نام تازه‌ای نگذاشته باشد
                // (nickname == nickAtSend)؛ وگرنه پاسخِ قدیمی نامِ تازه را می‌پوشاند
                val srvNick = resp.optString("nickname").trim()
                if (srvNick.isNotBlank() && srvNick != nickname && nickname == nickAtSend) {
                    nickname = srvNick
                    prefs?.edit()?.putString("nickname", srvNick)?.apply()
                    Log.d(TAG, "nickname adopted from server: $srvNick")
                }
                // v1.97 — بهترین بازیکن هفته/ماه در جدول بزرگسال دیالوگ مدال ندارد؛ نادیده
                // ⚠️ زنجیرهٔ صریح Editor — پترن edit()?.apply { … } در Kotlin
                // استاندارد apply است نه Editor.apply و ادیت‌ها commit نمی‌شدند
                // → reset_pending هرگز پاک نمی‌شد و هر سینک بعدی پیشرفت را صفر می‌کرد!
                prefs?.edit()
                    ?.putBoolean("reset_pending", false)
                    ?.putLong("last_sync_time", lastSyncTime)
                    ?.putInt("srv_rank", serverRank ?: -1)
                    ?.putInt("srv_users", serverTotalUsers ?: -1)
                    // رکورد ۱۱۸ — امتیازِ اتخاذ‌شده از سرور بلافاصله ماندگار شود
                    // (وگرنه بعد از کش‌شدن/بستن اپ دوباره به فرمول محلیِ صفر برمی‌گشت)
                    ?.putInt("total_points", totalPoints)
                    ?.putInt("server_total_points", serverTotalPoints)
                    ?.apply()
                Log.d(TAG, "sync OK — rank=$serverRank/$serverTotalUsers nickAtSend=${nickAtSend != nickname}")
            }
        } catch (e: Exception) {
            Log.d(TAG, "sync failed: ${e.message}")
        } finally {
            isSyncing = false
        }
        // v2.07 — درخواست سینکِ رسیده حین سینک جاری را با force اجرا کن
        // (force تا اگر فلگ unsynced در بالا پاک شده بود هم تغییرات ارسال شود)
        if (pendingResync) {
            pendingResync = false
            performSync(force = true)
        }
    }

    /** لیدربرد را از سرور می‌گیرد (باز شدن صفحهٔ پروفایل یا دکمهٔ تازه‌سازی) */
    fun refreshLeaderboard() {
        if (!ACCOUNTING_ENABLED) return
        val s = scope ?: return
        if (isLeaderboardLoading) return
        isLeaderboardLoading = true
        s.launch {
            try {
                val resp = withContext(Dispatchers.IO) {
                    var connection: HttpURLConnection? = null
                    try {
                        // v2.27 — تا ۲۰۰ نفر (سرور خودش سقف ۲۰۰ دارد؛ قبلاً ۵۰ بود)
                        val url = "$BASE_URL/api/v1/leaderboard?limit=200&app=${ServerConfig.APP_ID}"
                        connection = URL(url).openConnection() as HttpURLConnection
                        connection.requestMethod = "GET"
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 15_000
                        connection.setRequestProperty("Accept", "application/json")
                        if (deviceId.isNotBlank()) {
                            connection.setRequestProperty("X-Device-Id", deviceId)
                        }
                        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                        connection.inputStream.bufferedReader().use { it.readText() }
                    } catch (e: Exception) {
                        Log.d(TAG, "leaderboard fetch failed: ${e.message}")
                        null
                    } finally {
                        try { connection?.disconnect() } catch (_: Exception) { }
                    }
                }
                if (resp != null) {
                    val obj = JSONObject(resp)
                    val arr = obj.optJSONArray("entries") ?: JSONArray()
                    val list = mutableListOf<LbEntry>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(
                            LbEntry(
                                rank = o.optInt("rank", i + 1),
                                uid = o.optString("uid", ""),
                                nickname = o.optString("nickname", "جدول‌باز"),
                                points = o.optInt("total_points", 0),
                                puzzlesTotal = o.optInt("puzzles_total", 0),
                                words = o.optInt("correct_words", 0),
                                isMe = o.optBoolean("me", false),
                                // v2.13.1 — گارد رشتهٔ «null»: سرور v1.5.3 کلید خالی را نمی‌فرستد
                                // ولی برای نسخه‌های قبلی سرور/پاسخ‌های کش‌شده هم امن باشیم
                                avatarV = o.optString("avatar_v", "").cleanOrNull(),
                                rankName = o.optString("rank_name", "").cleanOrNull(),
                            )
                        )
                    }
                    if (obj.optIntOrNull("total_users") != null) {
                        serverTotalUsers = obj.getInt("total_users")
                    }
                    leaderboard = list
                }
            } finally {
                isLeaderboardLoading = false
            }
        }
    }

    /** رکورد ۸۷ — GET JSON سبک برای برترین‌ها (همان الگوی refreshLeaderboard) */
    private suspend fun topsGet(url: String): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            if (deviceId.isNotBlank()) connection.setRequestProperty("X-Device-Id", deviceId)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Log.d(TAG, "tops fetch failed: ${e.message}")
            null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) { }
        }
    }

    /** رکورد ۸۷ — برترین‌های دیروز: بیشترین امتیاز کسب‌شدهٔ دیروز (۱۰ نفر) */
    fun refreshTopsYesterday() {
        if (!ACCOUNTING_ENABLED) return
        val s = scope ?: return
        if (isTopsYesterdayLoading) return
        isTopsYesterdayLoading = true
        s.launch {
            try {
                // rec88 — device حتماً در query: سرور پرچم me را فقط از این پارامتر
                // می‌گیرد (هدر X-Device-Id برای tops خوانده نمی‌شود)؛ هایلایت طلایی
                // و «(شما)» در تب‌های دیروز/رقابت وابسته به همین پرچم است
                val dev = if (deviceId.isNotBlank()) "&device=$deviceId" else ""
                val resp = topsGet("$BASE_URL/api/v1/tops/yesterday?app=${ServerConfig.APP_ID}&limit=10$dev")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    topsYesterday = parseTopsEntries(obj.optJSONArray("entries"))
                    topsYesterdayDate = obj.optString("date", "").cleanOrNull()
                }
            } finally {
                isTopsYesterdayLoading = false
            }
        }
    }

    /** رکورد ۸۷ — برترین‌های رقابت: بیشترین امتیاز رقابت + برد (تا ۵۰ نفر) */
    fun refreshTopsDuel() {
        if (!ACCOUNTING_ENABLED) return
        val s = scope ?: return
        if (isTopsDuelLoading) return
        isTopsDuelLoading = true
        s.launch {
            try {
                val dev = if (deviceId.isNotBlank()) "&device=$deviceId" else ""
                val resp = topsGet("$BASE_URL/api/v1/tops/duel?app=${ServerConfig.APP_ID}&limit=50$dev")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    topsDuel = parseTopsEntries(obj.optJSONArray("entries"))
                }
            } finally {
                isTopsDuelLoading = false
            }
        }
    }

    private fun parseTopsEntries(arr: JSONArray?): List<TopsEntry> {
        val list = mutableListOf<TopsEntry>()
        for (i in 0 until (arr?.length() ?: 0)) {
            val o = arr!!.optJSONObject(i) ?: continue
            list.add(
                TopsEntry(
                    rank = o.optInt("rank", i + 1),
                    uid = o.optString("uid", ""),
                    nickname = o.optString("nickname", "جدول‌باز"),
                    gained = o.optInt("gained", 0),
                    totalPoints = o.optInt("total_points", 0),
                    duelPoints = o.optInt("duel_points", 0),
                    wins = o.optInt("wins", 0),
                    isMe = o.optBoolean("me", false),
                    avatarV = o.optString("avatar_v", "").cleanOrNull(),
                    rankName = o.optString("rank_name", "").cleanOrNull(),
                )
            )
        }
        return list
    }

    // ─────────────────────────── ذخیرهٔ محلی ───────────────────────────

    private fun computeLocalPoints(): Int =
        POINTS_EASY * cEasy + POINTS_MEDIUM * cMedium + POINTS_HARD * cHard +
                POINTS_VERYHARD * cVeryHard + POINTS_PER_WORD * cWords + duelPoints

    private fun loadState() {
        val p = prefs ?: return
        cEasy = p.getInt("c_easy", 0)
        cMedium = p.getInt("c_medium", 0)
        cHard = p.getInt("c_hard", 0)
        cVeryHard = p.getInt("c_veryhard", 0)
        cWords = p.getInt("c_words", 0)
        cEnglish = p.getInt("c_english", 0)
        duelPoints = p.getInt("duel_points", 0)
        // رکورد ۱۱۸ — امتیازِ ذخیره‌شده (سرور/محلی) ابتدا برمی‌گردد؛ نه اینکه همیشه
        // صفر شروع شود و تا ۱۰ دقیقه بعد (یا تا پاک شدن داده) «۰» نشان داده شود
        serverTotalPoints = p.getInt("server_total_points", 0)
        totalPoints = maxOf(p.getInt("total_points", 0), serverTotalPoints, computeLocalPoints())
        nickname = p.getString("nickname", "") ?: ""
        lastSyncTime = p.getLong("last_sync_time", 0L)
        hasUnsyncedChanges = p.getBoolean("needs_sync", false)
        val savedRank = p.getInt("srv_rank", -1)
        if (savedRank >= 0) serverRank = savedRank
        val savedUsers = p.getInt("srv_users", -1)
        if (savedUsers >= 0) serverTotalUsers = savedUsers
        deviceId = getOrCreateDeviceId(p)
    }

    private fun saveState() {
        val p = prefs ?: return
        p.edit()
            // رکورد ۱۱۸ — امتیازِ نمایش‌داده‌شده ماندگار می‌شود (قبلاً فقط شمارنده‌ها
            // ذخیره می‌شدند و totalPoints هر بار از فرمولِ محلیِ صفر بازسازی می‌شد)
            .putInt("total_points", totalPoints)
            .putInt("server_total_points", serverTotalPoints)
            .putInt("c_easy", cEasy)
            .putInt("c_medium", cMedium)
            .putInt("c_hard", cHard)
            .putInt("c_veryhard", cVeryHard)
            .putInt("c_words", cWords)
            .putInt("c_english", cEnglish)
            .putInt("duel_points", duelPoints)
            .putBoolean("needs_sync", hasUnsyncedChanges)
            .apply()
    }

    /**
     * شناسهٔ یونیک دستگاه (rec223 — یکی‌سازی حساب با اپ «جدول بزرگسال»):
     * شناسهٔ حساب = «شناسهٔ مشترک دستگاه» (Widevine MediaDrm؛ مستقل از امضای اپ)
     * تا حساب/پروفایل/امتیاز/مدال/دوستان در اپ «جدول بزرگسال» و «شرح در متن» یکی باشد.
     * شناسهٔ قدیمی در legacy_device_id نگه داشته می‌شود و در اولین سینک با
     * /api/v1/account/link در حساب مشترک ادغام می‌شود (rec212).
     */
    private fun getOrCreateDeviceId(p: SharedPreferences): String {
        val ctx = appContext
        val shared = if (ctx != null) {
            try { SharhUnlockSync.sharedDeviceId(ctx) } catch (_: Exception) { "" }
        } else ""
        val raw = rawAndroidId()
        var stored = p.getString("device_id", null)
        // مهاجرت قدیمی: شناسهٔ خام با «شهر جدول» برخورد می‌کند → مشتق
        if (stored != null && raw != null && stored.equals(raw, ignoreCase = true)) {
            stored = deriveAppDeviceId(raw)
            p.edit().putString("device_id", stored).apply()
        }
        val target = shared.ifBlank {
            stored ?: deriveAppDeviceId((raw ?: UUID.randomUUID().toString().replace("-", "")).lowercase(Locale.US))
        }
        if (!stored.isNullOrBlank() && stored != target) {
            // شناسهٔ قدیمی برای ادغام حساب در سرور نگه داشته می‌شود (تا اولین سینک موفق)
            if (p.getString("legacy_device_id", "").isNullOrBlank() && !p.getBoolean("legacy_linked", false)) {
                p.edit().putString("legacy_device_id", stored).apply()
            }
        }
        if (stored != target) p.edit().putString("device_id", target).apply()
        return target
    }

    private fun rawAndroidId(): String? = try {
        appContext?.let { Settings.Secure.getString(it.contentResolver, Settings.Secure.ANDROID_ID) }
    } catch (_: Exception) { null }

    /** SHA-256(base + "|bozorgsal") → ۳۲ کاراکتر hex؛ فال‌بک hex-امن (تکرار پایه). */
    private fun deriveAppDeviceId(base: String): String = try {
        val d = java.security.MessageDigest.getInstance("SHA-256")
            .digest((base + "|bozorgsal").toByteArray(Charsets.UTF_8))
        d.joinToString("") { "%02x".format(it) }.substring(0, 32)
    } catch (_: Exception) {
        (base + base).take(32)
    }

    private fun appVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    // ─────────────────────────── شبکه ───────────────────────────

    private suspend fun postJson(url: String, body: JSONObject): JSONObject? =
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
                if (connection.responseCode !in 200..299) {
                    Log.d(TAG, "http ${connection.responseCode} from $url")
                    return@withContext null
                }
                JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            } catch (e: Exception) {
                Log.d(TAG, "post failed: ${e.message}")
                null
            } finally {
                try { connection?.disconnect() } catch (_: Exception) { }
            }
        }

    /** زمان آخرین سینک به شکل خوانا (برای صفحهٔ پروفایل) */
    fun lastSyncLabel(): String {
        if (lastSyncTime == 0L) return "هنوز همگام‌سازی نشده"
        val f = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        return f.format(Date(lastSyncTime))
    }

    // ── ابزار ──

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return try { getInt(key) } catch (e: Exception) { null }
    }
}
