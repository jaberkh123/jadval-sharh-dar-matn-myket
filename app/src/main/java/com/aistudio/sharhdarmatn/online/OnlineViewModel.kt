package com.aistudio.sharhdarmatn.online
import com.aistudio.sharhdarmatn.data.AdManager
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.toPersianDigits

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class Screen {
    HOME,
    DIFFICULTY_SELECT,
    PUZZLE_LIST,
    GAME,
    SETTINGS,
    HELP,
    PROFILE,
    LEADERBOARD,
    PUBLIC_PROFILE,
    DUEL_ENTRY,
    DUEL_MATCH,
    DUEL_GAME,
    DUEL_PICKER,
    DAILY_INTRO,
    DAILY_QUIZ,
    DAILY_RESULT,
    TRIVIA_TOPS,       // v2.20 — برترین‌های تراویا (امروز/کلی)
    PUZZLE_COMMENTS,   // v2.20 — دیوار نظر زیر هر جدول
    EVENTS,             // v2.27 — رویدادهای اجتماعی (لایک/نظر/پاسخ)
    POLL,               // رکورد ۹۳ — نظرسنجی تیم توسعه (سؤال/نتیجه)
    ONLINE_PEOPLE,      // رکورد ۹۹ — افراد آنلاین (لیست + رفتن به پروفایل)
    FRIENDS,            // رکورد ۹۹ — دوستان (لیست + آنلاین بودن + حذف + درخواست‌ها)
    MESSAGES,           // رکورد ۱۱۴ — پیام‌های من (دریافتی/ارسالی + پاسخ + حذف)
    DUELS_HISTORY,      // رکورد ۱۱۸ — لیدربرد رقابت‌ها (امروز/زنده/تاریخچه+سرچ)
    NEWS_LIST,          // رکورد ۱۲۹ — اطلاعیه‌ها (لیست باکس‌ها)
    NEWS_DETAIL,        // رکورد ۱۲۹ — متن کامل اطلاعیه + لایک/نظر
    SHARH               // چالش «شرح در متن» — هر دو روز یک جدول تازه
}

class PuzzleViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = PuzzleRepository(application, db.puzzleDao())

    // Navigation State
    var currentScreen by mutableStateOf(Screen.HOME)
        private set

    private var previousScreen: Screen = Screen.HOME

    // ── اکانت + رقابت آنلاین (v1.97 — همان بک‌اند شهر جدول، اپ=bozorgsal) ──
    /** صفحهٔ مبدا برای بازگشت از پروفایل عمومی */
    private var publicProfileFrom: Screen = Screen.HOME
    /** حالت حل جدول رقابت — ذخیره/امتیازدهی معمول در آن انجام نمی‌شود */
    var duelMode by mutableStateOf(false)
        private set
    /** تأیید خروج وسط رقابت (خروج = باخت) */
    var showDuelExitConfirm by mutableStateOf(false)

    // ── مدال‌ها (v2.22 — موتور کانفیگ‌پذیر: کلمه‌محور پیش‌فرض، جدول‌محور از سرور) ──
    data class MedalAwardEvent(val title: String, val message: String, val medalOrder: Int)
    var showMedalAward by mutableStateOf<MedalAwardEvent?>(null)
        private set

    fun dismissMedalAward() {
        showMedalAward = null
    }

    /**
     * ارزیابی مدال‌ها — idempotent. پیشرفت بر اساس مد فعال:
     *  • words (پیش‌فرض): تعداد کلمات درستِ جدول‌های متمایز (AccountingManager.cWords)
     *  • puzzles (از سرور): تعداد جدول‌های متمایز حل‌شده (Room)
     * announce=false → فقط به‌روزرسانی بی‌صدا (اجرای اول / پس از بک‌فیل / کانفیگ جدید).
     * alsoCompletedId → جدولی که همین حالا کامل شد ولی هنوز در Room ثبت نشده
     * (در مد words شمارندهٔ cWords همین حالا آپدیت شده و نیازی به آن نیست).
     */
    private fun evaluateMedals(announce: Boolean, alsoCompletedId: String? = null) {
        val mm = OnlineMedals
        val english = com.aistudio.sharhdarmatn.online.AccountingManager.englishSolved()
        // v2.23 — شرط ۵۰۰ جدولیِ خداجدول در مد words هم به تعداد جدول‌های کامل نیاز دارد
        val puzzlesDone = _allProgress.value.values.count { it.isCompleted } +
                (if (alsoCompletedId != null && _allProgress.value[alsoCompletedId]?.isCompleted != true) 1 else 0)
        val progress = if (mm.isWordsMode) {
            com.aistudio.sharhdarmatn.online.AccountingManager.correctWords()
        } else {
            puzzlesDone
        }
        val newly = mm.evaluate(progress, english, puzzlesDone)
        if (newly.isEmpty() || !announce) return
        val top = newly.last()
        showMedalAward = MedalAwardEvent(
            title = "ارتقاء درجه! 🎖️",
            message = "با رسیدن به ${progress.toString().toPersianDigits()} ${mm.progressUnit}، درجهٔ «${mm.nameOf(top)}» و مدال آن را کسب کردید!",
            medalOrder = top,
        )
        SoundManager.playSuccess()
    }

    var selectedDifficulty by mutableStateOf("آسان")
        private set

    // دسته‌بندی دو سطحی: ابتدا دسته اصلی (ساده/متوسط/سخت) و سپس
    // زیرگروه بر اساس اندازه جدول (مثلاً ۱۷ در ۱۷) انتخاب می‌شود.
    var selectedMainCategory by mutableStateOf<String?>(null)
        private set

    // رکورد ۱۰۸ — سطح انتخاب‌شده داخل سری (ساده/متوسط/سخت)؛ برای دسته‌های قدیمی null است
    var selectedSeriesLevel by mutableStateOf<String?>(null)
        private set

    var selectedPuzzleSize by mutableStateOf<Int?>(null)
        private set

    // Game Preferences / Settings
    var isInstantCheckEnabled by mutableStateOf(false) // Hardcoded false (disabled instantly as per user request)
        private set
    var isSoundEnabled by mutableStateOf(repository.isSoundEnabled())
        private set
    var isDarkModeEnabled by mutableStateOf(repository.isDarkModeEnabled())
        private set
    var clueFontSize by mutableStateOf(repository.getClueFontSize())
        private set

    // تبلیغ میان‌صفحه‌ای مبتنی بر ورود: در startPuzzle وقتی ورود دهم به صفحه حل جدول
    // رخ دهد true میشود؛ GameScreen آن را مصرف کرده و تبلیغ را نمایش میدهد.
    var shouldShowEntryInterstitial by mutableStateOf(false)
        private set

    private val sharedPrefs = application.getSharedPreferences("crossword_prefs", android.content.Context.MODE_PRIVATE)

    // ==== TEMP TEST FLAG – remove before release ====
    // وقتی true باشد، با شروع هر جدول دکالوگ درخواست نظر نمایش داده میشود تا بدون نیاز
    // به حل ۱۰ جدول بتوانی آن را تست کنی. بعد از تست آن را false کن.
    private val FORCE_TEST_REVIEW = false
    // ==================================================

    // تعداد جدول تازهای که باید بعد از انتشار این نسخه حل شوند تا پیام ارسال نظر نشان داده شود.
    // این شمارنده از صفر شروع میشود و جدولهای کاملشدهی قدیمیِ ذخیرهشده در دستگاه را حساب نمیکند،
    // تا در همان دستگاه هم پیام «از همان اول» ظاهر نشود.
    private val REVIEW_SOLVE_THRESHOLD = 10

    // هر چند بار ورود به صفحه حل جدول، یک تبلیغ میان‌صفحه‌ای نمایش داده شود.
    private val GAME_SCREEN_ENTRY_AD_THRESHOLD = 10

    /** حلِ کاملشدهی تازهای که بعد از این نسخه رخ داده را (فقط یکبار) به شمارنده اضافه میکند. */
    private fun incrementReviewSolveCounter() {
        if (sharedPrefs.getBoolean("review_done", false)) return
        val count = sharedPrefs.getInt("review_solve_count", 0) + 1
        sharedPrefs.edit().putInt("review_solve_count", count).apply()
    }

    var globalBonusCoins by mutableStateOf(0)
        private set

    var adBonusCoins by mutableStateOf(0)
        private set

    var adCooldownSecondsLeft by mutableStateOf(0L)
        private set

    var launchCount by mutableStateOf(0)
        private set

    // DB Progress State
    private val _allProgress = MutableStateFlow<Map<String, PuzzleProgressEntity>>(emptyMap())
    val allProgress: StateFlow<Map<String, PuzzleProgressEntity>> = _allProgress.asStateFlow()

    // Active Game State
    var activePuzzle by mutableStateOf<Puzzle?>(null)
        private set
    var userGridInputs by mutableStateOf<List<Char>>(emptyList())
        private set
    var activeRow by mutableStateOf(-1)
        private set
    var activeCol by mutableStateOf(-1)
        private set
    var activeDirection by mutableStateOf("across") // "across" or "down"
        private set
    var timerSeconds by mutableStateOf(0L)
        private set
    var hintsUsed by mutableStateOf(0)
        private set
    var hintDeductions by mutableStateOf(0)
        private set
    var showCompletedDialog by mutableStateOf(false)
    var showRateUsDialog by mutableStateOf(false)
    var showReviewRequestDialog by mutableStateOf(false)
    var showIncorrectCompletionDialog by mutableStateOf(false)
        private set
    var manualCheckMode by mutableStateOf(false) // Triggered by clicking "Check Answer"

    var hintDialogTitle by mutableStateOf("")
    var hintDialogContent by mutableStateOf("")
    var showHintResultDialog by mutableStateOf(false)

    fun dismissHintResultDialog() {
        showHintResultDialog = false
    }

    var showOnboarding by mutableStateOf(false)
    var showZoomGuidanceDialog by mutableStateOf(false)
    var showDirectionPicker by mutableStateOf(false)

    fun dismissZoomGuidance() {
        showZoomGuidanceDialog = false
    }

    fun dismissReviewRequest() {
        showReviewRequestDialog = false
        // ثبت نهایی: از این پس دیگر این پیام به کاربر نمایش داده نمی‌شود.
        sharedPrefs.edit().putBoolean("review_done", true).apply()
        SoundManager.playClick()
    }

    // Score and Hint Audio/Visual feedback states
    var lastScoreForFeedback by mutableStateOf(-1)
    var scoreChangeAmount by mutableStateOf(0)
    var scoreChangeTriggerId by mutableStateOf(0)

    fun updateScoreFeedback() {
        val current = calculateScore()
        if (lastScoreForFeedback == -1) {
            lastScoreForFeedback = current
            return
        }
        val diff = current - lastScoreForFeedback
        if (diff != 0) {
            scoreChangeAmount = diff
            scoreChangeTriggerId++
            lastScoreForFeedback = current
            
            if (diff > 0) {
                SoundManager.playScoreGain()
            } else {
                SoundManager.playScoreLoss()
            }
        }
    }

    private var timerJob: Job? = null

    // تبلیغات بنری به AdManager نسخهٔ v2 (شبکهٔ تبلیغ) منتقل شد — بنر مشترک AdIconsBanner
    // مستقیماً از AdManager.state استفاده می‌کند؛ دیگر نیاز به فیلد در ViewModel نیست.

    init {
        // استاب شرح — AdManager خود اپ در MainActivity.init زده می‌شود؛ دوباره‌کاری لازم نیست
        // Initialize sound manager status
        // استاب شرح — SoundManager خود اپ init جدا ندارد؛ setSoundEnabled کافی است
        SoundManager.setSoundEnabled(isSoundEnabled)

        // ── اکانتینگ + سوشال + رقابت آنلاین (v1.97) + مدال‌ها (v2.02) ──
        com.aistudio.sharhdarmatn.online.AccountingManager.ensureInit(getApplication(), viewModelScope)
        // v3.3.1 فیکس حیاتی — SocialManager.ensureInit هرگز صدا زده نمی‌شد و scope آن
        // null می‌ماند؛ همهٔ فراخوانی‌های سوشال (پروفایل عمومی، دوستان، پیام، لایک،
        // نظر، آواتار پروفایل) بی‌صدا شکست می‌خوردند («این کاربر هنوز همگام‌سازی نکرده»).
        SocialManager.ensureInit(getApplication(), viewModelScope)
        // استاب شرح — نظرات پورت نشده است   // v2.20 — نظرات هر جدول
        // استاب شرح — لایک‌ها پورت نشده است
        // استاب شرح — آمار لایک پورت نشده است
        // استاب شرح   // رکورد ۱۲۹ — نشان خوانده‌نشدهٔ دکمهٔ خانه
        com.aistudio.sharhdarmatn.online.NewsManager.ensureInit(getApplication(), viewModelScope)  // رکورد ۱۲۹ — اطلاعیه‌ها (پورت شرح v3.2.4)
        com.aistudio.sharhdarmatn.online.NewsManager.loadBadge()   // رکورد ۱۲۹ — نشان خوانده‌نشدهٔ دکمهٔ خانه
        com.aistudio.sharhdarmatn.online.ChallengeManager.ensureInit(getApplication(), viewModelScope)  // v2.66 — چالش ماهانه (پورت شرح v3.2.4)
        com.aistudio.sharhdarmatn.online.DuelManager.init(getApplication(), viewModelScope)
        // v3.3.0 — مدال‌ها: موتور محلی کسب مدال (پورت کامل بزرگسال) + کانفیگ نردبان از سرور
        MedalManager.ensureInit(getApplication())
        MedalConfigManager.ensureStarted(getApplication(), viewModelScope)
        // v2.22 — کانفیگ تازه ← ارزیابی بی‌صدای دوباره (مثلاً تعویض mode از words به puzzles)
        MedalConfigManager.onConfigApplied = { evaluateMedals(announce = false) }
        // v2.23 — هارت‌بیت نسخه برای پنل ادمین (چند کاربر ۲.۲۰+ / چند نفر آنلاین) + حد نسخهٔ رقابت
        com.aistudio.sharhdarmatn.online.OpsHeartbeat.ensureStarted(getApplication(), viewModelScope)   // پورت شرح v3.2.3
        // v2.00 — جدول رقابت همیشه از سرور می‌آید (مخزن جدول‌ها/استخر)؛ اپ ارائه‌دهنده نیست
        // Handle launch count tracking
        val count = sharedPrefs.getInt("launch_count", 0) + 1
        sharedPrefs.edit().putInt("launch_count", count).apply()
        launchCount = count
        
        if (!sharedPrefs.contains("global_bonus_coins")) {
            sharedPrefs.edit().putInt("global_bonus_coins", 200).apply()
            globalBonusCoins = 200
        } else {
            globalBonusCoins = sharedPrefs.getInt("global_bonus_coins", 0)
        }

        // Collect DB updates
        viewModelScope.launch {
            repository.allProgress.collectLatest { progressList ->
                _allProgress.value = progressList.associateBy { it.id }
                // ── بک‌فیل اکانتینگ (v1.97): جدول‌های کامل قبلی یک‌بار امتیاز می‌گیرند ──
                val solvedIds = progressList.filter { it.isCompleted }.map { it.id }
                if (solvedIds.isNotEmpty()) {
                    com.aistudio.sharhdarmatn.online.AccountingManager.noteSolvedIdsForBackfill(solvedIds)
                }
                com.aistudio.sharhdarmatn.online.AccountingManager.backfillIfNeeded { id ->
                    com.aistudio.sharhdarmatn.online.PuzzleData.getPuzzleById(id)
                }
                // v2.22 — بک‌فیل شمارندهٔ جدول‌های انگلیسی برای کاربران قدیمی (شرط «خداجدول»)
                com.aistudio.sharhdarmatn.online.AccountingManager.englishBackfillIfNeeded { id ->
                    com.aistudio.sharhdarmatn.online.PuzzleData.getPuzzleById(id)
                }
                // ── مدال‌ها: به‌روزرسانی بی‌صدا با هر تغییر پیشرفت (v2.02) —
                //    بازیکنان قدیمی که قبل از این نسخه جدول حل کرده‌اند هم
                //    مدال‌هایشان را می‌گیرند؛ فقط دیالوگ پاداش نشان داده نمی‌شود ──
                evaluateMedals(announce = false)
            }
        }
        // Start background ad cooldown ticker
        viewModelScope.launch {
            while (true) {
                updateAdCooldownTimeLeft()
                delay(1000)
            }
        }
    }

    // Navigation triggers
    /** رکورد ۱۱۵ — تب شروع صفحهٔ برترین‌ها: ۰ کلی (جدول) • ۲ رقابت — از دو دکمهٔ صفحهٔ اول */
    var leaderboardStartTab by mutableStateOf(0)
        private set

    /** true = لیدربرد از دکمهٔ «برترین‌ها»ی صفحهٔ اول باز شده؛ برگشت باید به خانهٔ اپ برود */
    var leaderboardFromAppHome by mutableStateOf(false)
        private set

    /** رفتن به برترین‌ها با تب مشخص (۰ کلی، ۱ دیروز، ۲ رقابت) */
    fun openLeaderboard(tab: Int = 0, fromAppHome: Boolean = false) {
        leaderboardStartTab = tab
        leaderboardFromAppHome = fromAppHome
        navigateTo(Screen.LEADERBOARD)
    }

    /** خروج از لیدربرد به خانهٔ بخش آنلاین + پاک‌کردن فلگ مبدا */
    fun leaveLeaderboard() {
        leaderboardFromAppHome = false
        navigateTo(Screen.HOME)
    }

    fun navigateTo(screen: Screen) {
        if (screen == Screen.DIFFICULTY_SELECT && currentScreen == Screen.HOME) {
            // ورود تازه از خانه: انتخاب‌های قبلی دسته/زیرگروه پاک می‌شود؛
            // اما برگشت از لیست جدول‌ها انتخاب دسته را حفظ می‌کند.
            selectedMainCategory = null
            selectedPuzzleSize = null
        }
        if (screen != Screen.HELP) {
            previousScreen = currentScreen
        }
        currentScreen = screen
        if (screen != Screen.GAME) {
            stopTimer()
        }
    }

    fun navigateBack() {
        currentScreen = previousScreen
        if (currentScreen == Screen.GAME && !isCompleted()) {
            startTimer()
        }
    }

    fun selectDifficulty(difficulty: String) {
        selectedDifficulty = difficulty
        navigateTo(Screen.PUZZLE_LIST)
    }

    /** انتخاب دسته اصلی (ساده/متوسط/سخت) — فهرست زیرگروه‌های اندازه نمایش داده می‌شود. */
    fun selectMainCategory(category: String) {
        selectedMainCategory = category
        selectedSeriesLevel = null
        selectedPuzzleSize = null
    }

    /** رکورد ۱۰۸/۱۱۲ — انتخاب یک سطح از یک سری (سری قدیمی/جدید × ساده/متوسط/سخت).
     *  سطح تک‌اندازه (ساده و متوسطِ سری جدید) مستقیم به فهرست می‌رود؛ سطح‌های
     *  چنداندازه در صفحهٔ انتخاب دسته می‌مانند تا زیرگروه‌های اندازه نشان داده شود. */
    fun selectSeriesLevel(series: String, level: String) {
        selectedMainCategory = series
        selectedSeriesLevel = level
        selectedPuzzleSize = null
        val sizes = com.aistudio.sharhdarmatn.online.PuzzleCategories
            .getSubGroups(series, level).map { it.size }
        if (sizes.size == 1) {
            selectedPuzzleSize = sizes[0]
            navigateTo(Screen.PUZZLE_LIST)
        }
        // اندازه‌های چندگانه: در صفحهٔ انتخاب دسته می‌مانیم تا زیرگروه‌های
        // همان سطح نشان داده شود.
    }

    /** برگشت از فهرست زیرگروه‌ها به کارت‌های دسته اصلی. */
    fun backToMainCategories() {
        selectedMainCategory = null
        selectedSeriesLevel = null
        selectedPuzzleSize = null
    }

    /** انتخاب زیرگروه اندازه (مثلاً ۱۷ در ۱۹) و رفتن به لیست جدول‌ها. */
    fun selectPuzzleSize(size: Int) {
        selectedPuzzleSize = size
        navigateTo(Screen.PUZZLE_LIST)
    }

    fun startPuzzle(puzzle: Puzzle) {
        activePuzzle = puzzle
        manualCheckMode = false
        showCompletedDialog = false
        SoundManager.setSoundEnabled(isSoundEnabled)

        // شمارش ورود به صفحه حل جدول: هر ورود دهم یک تبلیغ میان‌صفحه‌ای نمایش
        // داده می‌شود و شمارنده (داخل SharedPreferences) رفرش می‌شود.
        val entryCount = sharedPrefs.getInt("game_screen_entry_count", 0) + 1
        if (entryCount >= GAME_SCREEN_ENTRY_AD_THRESHOLD) {
            sharedPrefs.edit().putInt("game_screen_entry_count", 0).apply()
            shouldShowEntryInterstitial = true
        } else {
            sharedPrefs.edit().putInt("game_screen_entry_count", entryCount).apply()
        }

        // Load progress from database if exists
        adBonusCoins = sharedPrefs.getInt("ad_bonus_coins_${puzzle.id}", 0)
        val progress = _allProgress.value[puzzle.id]
        val gridSize = puzzle.rows * puzzle.cols
        if (progress != null) {
            val loadedInputs = progress.userInput.map { it }
            userGridInputs = if (loadedInputs.size == gridSize) {
                loadedInputs
            } else {
                loadedInputs.take(gridSize) + List(maxOf(0, gridSize - loadedInputs.size)) { ' ' }
            }
            timerSeconds = progress.timeSpentSeconds
            hintsUsed = progress.hintsUsed
            hintDeductions = progress.hintsUsed
            if (progress.isCompleted) {
                showCompletedDialog = true
            }
        } else {
            // New game
            userGridInputs = List(gridSize) { ' ' }
            timerSeconds = 0
            hintsUsed = 0
            hintDeductions = 0
        }

        // Set initial selected cell to first non-block cell
        selectFirstAvailableCell(puzzle)
        
        // First-time onboarding trigger
        if (!repository.hasShownOnboarding()) {
            showOnboarding = true
        }

        // Medium/Hard zoom guidance trigger for first time
        val isMediumOrHard = puzzle.difficulty == "متوسط" || puzzle.difficulty == "سخت" || puzzle.rows >= 11 || puzzle.cols >= 11
        if (isMediumOrHard && !sharedPrefs.getBoolean("has_shown_zoom_guidance", false)) {
            showZoomGuidanceDialog = true
            sharedPrefs.edit().putBoolean("has_shown_zoom_guidance", true).apply()
        }

        val sessionCount = sharedPrefs.getInt("puzzle_session_count", 0) + 1
        sharedPrefs.edit().putInt("puzzle_session_count", sessionCount).apply()

        // Feature: count ONLY puzzles solved after this version ships (counter starts at 0 even
        // if the device already has many completed puzzles from older versions), then after 10
        // NEW solves ask for a review exactly once.
        val reviewSolves = sharedPrefs.getInt("review_solve_count", 0)
        // فقط یکبار: وقتی کاربر روی «نظر دهید» کلیک کند فلگ «review_done» ثبت می‌شود
        // و از آن پس این پیام دیگر نمایش داده نمی‌شود.
        val reviewDone = sharedPrefs.getBoolean("review_done", false)
        if ((FORCE_TEST_REVIEW || reviewSolves >= REVIEW_SOLVE_THRESHOLD) && !reviewDone) {
            showReviewRequestDialog = true
        }

        navigateTo(Screen.GAME)
        
        // Reset feedback variables for the new session
        lastScoreForFeedback = calculateScore()
        scoreChangeAmount = 0
        scoreChangeTriggerId = 0

        if (!isCompleted()) {
            startTimer()
        }
    }

    private fun selectFirstAvailableCell(puzzle: Puzzle) {
        for (r in 0 until puzzle.rows) {
            // RTL (فارسی): از راست؛ LTR (English): از چپ
            val colOrder: IntProgression = if (puzzle.rtl) (puzzle.cols - 1) downTo 0 else 0 until puzzle.cols
            for (c in colOrder) {
                val idx = r * puzzle.cols + c
                if (puzzle.gridSolutions[idx] != "■") {
                    activeRow = r
                    activeCol = c
                    activeDirection = "across"
                    return
                }
            }
        }
    }

    // Cell Selection & Interaction
    fun hasClueInDirection(row: Int, col: Int, direction: String): Boolean {
        val puzzle = activePuzzle ?: return false
        val clues = if (direction == "across") puzzle.acrossClues else puzzle.downClues
        return clues.any { clue ->
            if (direction == "across") {
                if (puzzle.rtl) clue.startRow == row && col in (clue.startCol - clue.length + 1)..clue.startCol
                else clue.startRow == row && col in clue.startCol..(clue.startCol + clue.length - 1)
            } else {
                clue.startCol == col && row in clue.startRow..(clue.startRow + clue.length - 1)
            }
        }
    }

    /**
     * v3.5 — اولین خانهٔ لاینِ فعال که «تایپ در آن اثر دارد» (نه درست، نه قفل‌شدهٔ رقابت).
     * وقتی مکان‌نما روی خانهٔ پر بایستد و کاربر حرفی بزند، حرف نباید به هدر برود:
     * مکان‌نما به همین خانه می‌رود و حرف همان‌جا نوشته می‌شود (رکورد ۱۲۳ فقط
     * «پرش هنگام کلیک/حرکت» را حذف کرده بود؛ این پرش فقط هنگام تایپ روی خانهٔ پر است).
     */
    private fun firstTypableCellInActiveLine(): Pair<Int, Int>? {
        val puzzle = activePuzzle ?: return null
        val clue = getActiveClue() ?: return null
        for (i in 0 until clue.length) {
            val r = if (activeDirection == "across") clue.startRow else clue.startRow + i
            val c = if (activeDirection == "across") {
                if (puzzle.rtl) clue.startCol - i else clue.startCol + i
            } else clue.startCol
            val idx = r * puzzle.cols + c
            if (idx !in puzzle.gridSolutions.indices) continue
            if (puzzle.gridSolutions[idx] == "■") continue
            if (!isCellAlreadyCorrect(idx)) return r to c
        }
        return null
    }

    fun onCellClicked(row: Int, col: Int) {
        val puzzle = activePuzzle ?: return
        val idx = row * puzzle.cols + col
        if (puzzle.gridSolutions[idx] == "■") return // Block cell cannot be selected

        SoundManager.playClick()

        val prevRow = activeRow
        val prevCol = activeCol

        val hasAcross = hasClueInDirection(row, col, "across")
        val hasDown = hasClueInDirection(row, col, "down")

        if (prevRow == row && prevCol == col) {
            // Tapping same cell toggles direction if both are available
            if (hasAcross && hasDown) {
                activeDirection = if (activeDirection == "across") "down" else "across"
            } else if (hasAcross) {
                activeDirection = "across"
            } else if (hasDown) {
                activeDirection = "down"
            }
        } else {
            activeRow = row
            activeCol = col

            // Smart selection of direction:
            // Prefer keeping current direction if it exists for the clicked cell.
            // Otherwise, switch to the one that exists.
            if (activeDirection == "across") {
                if (hasAcross) {
                    activeDirection = "across"
                } else if (hasDown) {
                    activeDirection = "down"
                }
            } else { // activeDirection == "down"
                if (hasDown) {
                    activeDirection = "down"
                } else if (hasAcross) {
                    activeDirection = "across"
                }
            }
        }
        manualCheckMode = false
        // رکورد ۱۲۳ (بند ۱) — پرش هنگام کلیک (رکورد ۱۰۲) حذف شد: مکان‌نما با پرش،
        // همیشه از خانهٔ کلیک‌شده می‌رفت و «خط» سرنخِ همان خانه/کلمه نشان داده نمی‌شد
        // یا با کلیک دوباره جهت toggle نمی‌شد (مخصوصاً روی حرف اول کلمه). تایپ و
        // دیلیت همچنان از خانه‌های درست/قفل می‌پرند (رکورد ۹۴ + قفل رقابت) پس چیزی از
        // رفتار پرش از دست نمی‌رود — فقط خطِ کلمهٔ کلیک‌شده درست نمایش داده می‌شود.
        showDirectionPicker = true
    }

    fun selectDirection(direction: String) {
        activeDirection = direction
        showDirectionPicker = false
        SoundManager.playClick()
        // رکورد ۱۲۳ (بند ۱) — پرش بعد از انتخاب جهت هم حذف شد تا خطِ همان خانه دیده شود
    }

    fun closeCompletedDialog() {
        showCompletedDialog = false
        SoundManager.playClick()
    }

    fun closeIncorrectCompletionDialog() {
        showIncorrectCompletionDialog = false
        SoundManager.playClick()
    }

    fun triggerCheckFromIncorrectDialog() {
        showIncorrectCompletionDialog = false
        triggerManualCheck()
    }

    fun normalizeCharForComparison(char: Char): Char {
        // v2.01 — هم‌تراز با سرور (_NORM در duel.py): ئ/ى→ی، ة→ه، ؤ→و هم اضافه شد تا
        // حرف‌هایی که سرور می‌پذیرد، اپ هم محلی قبول کند (وگرنه جدول پر می‌شود ولی
        // پیام finish معتبر نمی‌شود و رقابت تا ۱۰ دقیقه ادامه پیدا می‌کند)
        return when (char) {
            'آ', 'أ', 'إ' -> 'ا'
            'ي', 'ى', 'ئ' -> 'ی'
            'ك' -> 'ک'
            'ة' -> 'ه'
            'ؤ' -> 'و'
            else -> char
        }
    }

    fun isGridFullyFilled(): Boolean {
        val puzzle = activePuzzle ?: return false
        for (i in userGridInputs.indices) {
            val sol = puzzle.gridSolutions[i]
            if (sol != "■" && userGridInputs[i] == ' ') {
                return false
            }
        }
        return true
    }

    fun dismissOnboarding() {
        showOnboarding = false
        repository.setShownOnboarding(true)
        SoundManager.playClick()
    }

    // Helper to get active clue
    fun getActiveClue(): Clue? {
        val puzzle = activePuzzle ?: return null
        val r = activeRow
        val c = activeCol
        if (r == -1 || c == -1) return null

        val clues = if (activeDirection == "across") puzzle.acrossClues else puzzle.downClues
        return clues.find { clue ->
            if (activeDirection == "across") {
                // v2.11 — فیکس جدول‌های انگلیسی: قبلاً همیشه بازهٔ RTL (چپ‌رو) چک می‌شد و
                // برای جدول‌های LTR (انگلیسی) لاین افقی اشتباه/هیچ انتخاب می‌شد
                if (puzzle.rtl) clue.startRow == r && c in (clue.startCol - clue.length + 1)..clue.startCol
                else clue.startRow == r && c in clue.startCol..(clue.startCol + clue.length - 1)
            } else {
                clue.startCol == c && r in clue.startRow..(clue.startRow + clue.length - 1)
            }
        }
    }

    /** Get the unique answer letters for the currently active clue (for contextual keyboard). */
    fun getActiveWordLetters(): List<Char> {
        val clue = getActiveClue() ?: return emptyList()
        val puzzle = activePuzzle ?: return emptyList()
        val cols = puzzle.cols
        val letters = mutableSetOf<Char>()
        for (i in 0 until clue.length) {
            val r = if (activeDirection == "across") clue.startRow else clue.startRow + i
            val c = if (activeDirection == "across") (if (puzzle.rtl) clue.startCol - i else clue.startCol + i) else clue.startCol
            val idx = r * cols + c
            if (idx in puzzle.gridSolutions.indices) {
                val sol = puzzle.gridSolutions[idx]
                if (sol != "■" && sol.isNotEmpty()) {
                    letters.add(sol[0])
                }
            }
        }
        return letters.toList()
    }

    // Helper to check if a cell is highlighted as part of the active word
    fun isCellHighlighted(row: Int, col: Int): Boolean {
        val puzzle = activePuzzle ?: return false
        val clue = getActiveClue() ?: return false
        return if (activeDirection == "across") {
            if (puzzle.rtl) clue.startRow == row && col in (clue.startCol - clue.length + 1)..clue.startCol
            else clue.startRow == row && col in clue.startCol..(clue.startCol + clue.length - 1)
        } else {
            clue.startCol == col && row in clue.startRow..(clue.startRow + clue.length - 1)
        }
    }

    // Keyboard Inputs
    fun onKeyPressed(char: Char) {
        val puzzle = activePuzzle ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        SoundManager.playType()
        showDirectionPicker = false // Hide direction picker on interaction

        // Normalize Persian (v2.01 — هم‌تراز با سرور: ئ/ى→ی، ة→ه، ؤ→و)
        val normalized = when (char) {
            'آ', 'أ', 'إ' -> 'ا'
            'ي', 'ى', 'ئ' -> 'ی'
            'ك' -> 'ک'
            'ة' -> 'ه'
            'ؤ' -> 'و'
            else -> char
        }

        // Place char
        var idx = activeRow * puzzle.cols + activeCol

        // ── رقابت: خانهٔ قفل‌شده (حل من/حریف) + رکورد ۱۲۳ (بند ۲): خانهٔ «درست» ──
        // v3.5 — به‌جای هدر رفتن حرفِ تایپ‌شده روی خانهٔ پر، مکان‌نما به «اولین
        // خانهٔ تایپ‌پذیر همان لاین» می‌رود و حرف همان‌جا نوشته می‌شود؛ اگر کل لاین
        // پر بود فقط جلو می‌رویم (رفتار قبلی).
        val cellSwallowsKey =
            (duelMode && com.aistudio.sharhdarmatn.online.DuelManager.duelCellOwner.containsKey(idx)) ||
                isCellAlreadyCorrect(idx)
        if (cellSwallowsKey) {
            val target = firstTypableCellInActiveLine()
            if (target != null) {
                activeRow = target.first
                activeCol = target.second
                idx = activeRow * puzzle.cols + activeCol
            } else {
                moveToNextCell()
                return
            }
        }

        val newList = userGridInputs.toMutableList()
        newList[idx] = normalized
        userGridInputs = newList

        // ── رقابت آنلاین: بدون ذخیره در Room، بدون اکانتینگ؛ فقط اعلام حرف به سرور ──
        if (duelMode) {
            val sol = puzzle.gridSolutions.getOrNull(idx) ?: "■"
            if (sol != "■" && sol.isNotEmpty() &&
                normalizeCharForComparison(sol[0]) == normalized
            ) {
                com.aistudio.sharhdarmatn.online.DuelManager.markLocalCorrect(idx)
                com.aistudio.sharhdarmatn.online.DuelManager.notifyCorrectCell(idx, normalized)
            }
            if (isCompleted() || isGridFullyFilled()) {
                // v2.01 — جدول پر شد (حتی اگر حرفی هنوز محلی تأیید نشده) → اعلام پایان؛
                // سرور خودش اعتبار را چک می‌کند و پایان واقعی را با end می‌فرستد
                com.aistudio.sharhdarmatn.online.DuelManager.notifyFinished()
            }
            moveToNextCell()
            return
        }

        manualCheckMode = false
        saveCurrentProgress()

        // Check if game is completed
        if (checkAndHandleCompletion()) {
            return
        }

        // Move to the next cell in the active word
        moveToNextCell()
    }

    fun onBackspacePressed() {
        val puzzle = activePuzzle ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        SoundManager.playDelete()
        showDirectionPicker = false // Hide direction picker on interaction

        val idx = activeRow * puzzle.cols + activeCol
        val newList = userGridInputs.toMutableList()

        // ── رقابت: خانهٔ قفل‌شده پاک نمی‌شود؛ مکان‌نما فقط به عقب می‌رود ──
        if (duelMode && com.aistudio.sharhdarmatn.online.DuelManager.duelCellOwner.containsKey(idx)) {
            moveToPreviousCell()
            manualCheckMode = false
            return
        }

        if (userGridInputs[idx] != ' ') {
            // Just clear current cell if it has input
            newList[idx] = ' '
            userGridInputs = newList
        } else {
            // Move back and clear previous cell
            moveToPreviousCell()
            val newIdx = activeRow * puzzle.cols + activeCol
            if (newIdx in newList.indices && puzzle.gridSolutions[newIdx] != "■" &&
                !(duelMode && com.aistudio.sharhdarmatn.online.DuelManager.duelCellOwner.containsKey(newIdx))
            ) {
                newList[newIdx] = ' '
                userGridInputs = newList
            }
        }

        if (duelMode) {
            manualCheckMode = false
            return
        }

        manualCheckMode = false
        saveCurrentProgress()
    }

    // ── رکورد ۹۴ — خانه‌ای که از قبل «درست» پر شده (تقاطع کلمهٔ دیگر / راهنما /
    //    رأی حریف در رقابت) در حرکت خودکار رد می‌شود تا مکان‌نما سراغ خانهٔ خالی برود.
    //    خانهٔ خالی یا غلط = توقف (کاربر باید بنویسد/اصلاح کند).
    private fun isCellAlreadyCorrect(idx: Int): Boolean {
        val puzzle = activePuzzle ?: return false
        if (duelMode && com.aistudio.sharhdarmatn.online.DuelManager.duelCellOwner.containsKey(idx)) return true
        val sol = puzzle.gridSolutions.getOrNull(idx) ?: return false
        if (sol == "■" || sol.isEmpty()) return false
        val cur = userGridInputs.getOrNull(idx) ?: return false
        if (cur == ' ') return false
        // رکورد ۱۲۳ (بند ۲) — نرمال‌سازی دوطرفه، دقیقاً همان محاسبهٔ رنگ «درست» در گرید:
        // قبلاً فقط solution نرمال می‌شد و ورودیِ خام مقایسه می‌شد؛ ورودی‌های ذخیره‌شدهٔ
        // قدیمی (کیبوردهای قدیمی «ي/ك» عربی می‌فرستادند) «سبز» نمایش داده می‌شدند ولی
        // اینجا «درست» حساب نمی‌شدند ⇒ پرش انجام نمی‌شد و حرف بعدی روی حرف درست می‌نشست
        // (در سری‌های جدید چون ورودی‌ها نرمال‌اند این باگ دیده نمی‌شد).
        return normalizeCharForComparison(cur) == normalizeCharForComparison(sol[0])
    }

    private fun moveToNextCell() {
        val puzzle = activePuzzle ?: return
        if (activeDirection == "across") {
            // across: RTL حرکت به چپ؛ English (LTR) حرکت به راست — تا انتهای کلمه؛
            // خانه‌های درستِ پرشده رد می‌شوند (رکورد ۹۴)
            val step = if (puzzle.rtl) -1 else 1
            var nextCol = activeCol + step
            while (nextCol >= 0 && nextCol < puzzle.cols) {
                val idx = activeRow * puzzle.cols + nextCol
                if (puzzle.gridSolutions[idx] == "■") break // پایان کلمه
                if (!isCellAlreadyCorrect(idx)) {
                    activeCol = nextCol
                    return
                }
                nextCol += step
            }
        } else {
            // down goes top to bottom (rows increase) — با پرش از خانه‌های درستِ پرشده
            var nextRow = activeRow + 1
            while (nextRow < puzzle.rows) {
                val idx = nextRow * puzzle.cols + activeCol
                if (puzzle.gridSolutions[idx] == "■") break // پایان کلمه
                if (!isCellAlreadyCorrect(idx)) {
                    activeRow = nextRow
                    return
                }
                nextRow++
            }
        }
    }

    private fun moveToPreviousCell() {
        val puzzle = activePuzzle ?: return
        if (activeDirection == "across") {
            // across previous: RTL به راست؛ English (LTR) به چپ
            val prevCol = if (puzzle.rtl) activeCol + 1 else activeCol - 1
            if (prevCol >= 0 && prevCol < puzzle.cols) {
                val idx = activeRow * puzzle.cols + prevCol
                if (puzzle.gridSolutions[idx] != "■") {
                    activeCol = prevCol
                }
            }
        } else {
            // down previous is bottom to top (rows decrease)
            val prevRow = activeRow - 1
            if (prevRow >= 0) {
                val idx = prevRow * puzzle.cols + activeCol
                if (puzzle.gridSolutions[idx] != "■") {
                    activeRow = prevRow
                }
            }
        }
    }

    // Actions
    fun triggerManualCheck() {
        SoundManager.playCheck()
        manualCheckMode = true
    }

    fun useHintRevealLetter() {
        val puzzle = activePuzzle ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        val idx = activeRow * puzzle.cols + activeCol
        val sol = puzzle.gridSolutions[idx]
        if (sol == "■") return

        val isAlreadyCorrect = normalizeCharForComparison(userGridInputs[idx]) == normalizeCharForComparison(sol[0])
        
        if (isAlreadyCorrect) {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Selected cell letter" else "حرف خانه انتخاب شده"
            hintDialogContent = if (en)
                "The letter of this cell is \"${sol[0]}\" (it was already entered correctly)."
            else
                "حرف این خانه «${sol[0]}» است (این خانه قبلاً به درستی وارد شده است)."
            showHintResultDialog = true
            return
        }

        // Check if score is enough
        val currentCoins = getTotalCoins()
        if (currentCoins < 30) {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Not enough coins" else "سکه ناکافی"
            hintDialogContent = if (en)
                "Revealing this letter costs 30 coins.\nYour current coins: $currentCoins\n\nYou can watch a short ad (the + button at the top) to get 100 free coins."
            else
                "برای آشکار شدن این حرف به ۳۰ سکه نیاز دارید.\nسکه‌های فعلی شما: $currentCoins\n\nمی‌توانید با تماشای تبلیغ از دکمه + بالای صفحه، ۱۰۰ سکه رایگان دریافت کنید."
            showHintResultDialog = true
            return
        }

        val newList = userGridInputs.toMutableList()
        newList[idx] = sol[0]
        userGridInputs = newList
        hintDeductions += 30
        hintsUsed = hintDeductions
        saveCurrentProgress()
        checkAndHandleCompletion()

        hintDialogTitle = "حرف خانه آشکار شد"
        hintDialogContent = "حرف این خانه «${sol[0]}» است."
        showHintResultDialog = true
    }

    fun useHintClearWrong() {
        val puzzle = activePuzzle ?: return
        if (isCompleted()) return

        val currentCoins = getTotalCoins()
        if (currentCoins < 30) {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Not enough coins" else "سکه ناکافی"
            hintDialogContent = if (en)
                "Clearing the wrong letters costs 30 coins.\nYour current coins: $currentCoins\n\nYou can watch a short ad (the + button at the top) to get 100 free coins."
            else
                "برای پاک کردن حروف اشتباه به ۳۰ سکه نیاز دارید.\nسکه‌های فعلی شما: $currentCoins\n\nمی‌توانید با تماشای تبلیغ از دکمه + بالای صفحه، ۱۰۰ سکه رایگان دریافت کنید."
            showHintResultDialog = true
            return
        }

        var clearedAny = false
        val newList = userGridInputs.toMutableList()
        for (i in userGridInputs.indices) {
            val sol = puzzle.gridSolutions[i]
            if (sol != "■" && userGridInputs[i] != ' ' && normalizeCharForComparison(userGridInputs[i]) != normalizeCharForComparison(sol[0])) {
                newList[i] = ' '
                clearedAny = true
            }
        }
        if (clearedAny) {
            userGridInputs = newList
            hintDeductions += 30
            hintsUsed = hintDeductions
            saveCurrentProgress()
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Wrong letters cleared" else "پاک‌سازی انجام شد"
            hintDialogContent = if (en) "All your wrong letters were removed from the grid."
            else "تمام حروف اشتباه شما از جدول پاک شدند."
            showHintResultDialog = true
        } else {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Nothing to clear" else "پاک‌سازی جدول"
            hintDialogContent = if (en) "There are no wrong letters in the grid."
            else "هیچ حرف اشتباهی در جدول وجود ندارد."
            showHintResultDialog = true
        }
    }

    fun useHintRevealWord() {
        val puzzle = activePuzzle ?: return
        val clue = getActiveClue() ?: return
        if (isCompleted()) return

        // Check if any character needs to be filled
        var anyNeedsReveal = false
        val wordBuilder = StringBuilder()
        for (i in 0 until clue.length) {
            val r = if (activeDirection == "across") clue.startRow else clue.startRow + i
            val c = if (activeDirection == "across") (if (puzzle.rtl) clue.startCol - i else clue.startCol + i) else clue.startCol
            val idx = r * puzzle.cols + c
            val sol = puzzle.gridSolutions[idx]
            wordBuilder.append(sol[0])
            if (normalizeCharForComparison(userGridInputs[idx]) != normalizeCharForComparison(sol[0])) {
                anyNeedsReveal = true
            }
        }
        val correctWord = wordBuilder.toString()

        if (!anyNeedsReveal) {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Selected word" else "کلمه انتخاب شده"
            hintDialogContent = if (en)
                "The answer of this clue is \"$correctWord\" (already solved correctly)."
            else
                "کلمه این سرنخ «$correctWord» است (این کلمه قبلاً به درستی حل شده است)."
            showHintResultDialog = true
            return
        }

        // Check if score is enough
        val currentCoins = getTotalCoins()
        if (currentCoins < 100) {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Not enough coins" else "سکه ناکافی"
            hintDialogContent = if (en)
                "Revealing this word costs 100 coins.\nYour current coins: $currentCoins\n\nYou can watch a short ad (the + button at the top) to get 100 free coins."
            else
                "برای آشکار شدن این کلمه به ۱۰۰ سکه نیاز دارید.\nسکه‌های فعلی شما: $currentCoins\n\nمی‌توانید با تماشای تبلیغ از دکمه + بالای صفحه، ۱۰۰ سکه رایگان دریافت کنید."
            showHintResultDialog = true
            return
        }

        val newList = userGridInputs.toMutableList()
        for (i in 0 until clue.length) {
            val r = if (activeDirection == "across") clue.startRow else clue.startRow + i
            val c = if (activeDirection == "across") (if (puzzle.rtl) clue.startCol - i else clue.startCol + i) else clue.startCol
            val idx = r * puzzle.cols + c
            val sol = puzzle.gridSolutions[idx]
            newList[idx] = sol[0]
        }
        userGridInputs = newList
        hintDeductions += 100
        hintsUsed = hintDeductions
        saveCurrentProgress()
        checkAndHandleCompletion()

        val en = puzzle.rtl == false
        hintDialogTitle = if (en) "Word revealed" else "کلمه آشکار شد"
        hintDialogContent = if (en) "The full answer of this clue:\n\"$correctWord\""
        else "کلمه کامل این سرنخ:\n«$correctWord»"
        showHintResultDialog = true
    }

    fun revealActiveCellFree() {
        val puzzle = activePuzzle ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        val idx = activeRow * puzzle.cols + activeCol
        val sol = puzzle.gridSolutions[idx]
        if (sol == "■") return

        val isAlreadyCorrect = normalizeCharForComparison(userGridInputs[idx]) == normalizeCharForComparison(sol[0])
        
        if (isAlreadyCorrect) {
            val en = puzzle.rtl == false
            hintDialogTitle = if (en) "Selected cell letter" else "حرف خانه انتخاب شده"
            hintDialogContent = if (en)
                "The letter of this cell is \"${sol[0]}\" (it was already entered correctly)."
            else
                "حرف این خانه «${sol[0]}» است (این خانه قبلاً به درستی وارد شده است)."
            showHintResultDialog = true
            return
        }

        val newList = userGridInputs.toMutableList()
        newList[idx] = sol[0]
        userGridInputs = newList
        saveCurrentProgress()
        checkAndHandleCompletion()

        val en = puzzle.rtl == false
        hintDialogTitle = if (en) "Letter revealed via ad" else "حرف آشکار شده با تبلیغ"
        hintDialogContent = if (en) "The letter of this cell is \"${sol[0]}\"."
        else "حرف این خانه «${sol[0]}» است."
        showHintResultDialog = true
    }

    fun showRewardedAd(context: android.content.Context, onAdNotLoaded: () -> Unit) {
        val placementId = OnlineHelpers.ADIVERY_REWARD_PLACEMENT
        if (com.adivery.sdk.Adivery.isLoaded(placementId)) {
            OnlineHelpers.isShowingFullscreenAd = true
            com.adivery.sdk.Adivery.showAd(placementId)
        } else {
            com.adivery.sdk.Adivery.prepareRewardedAd(context, placementId)
            onAdNotLoaded()
        }
    }

    fun showInterstitialAd(context: android.content.Context, onAdNotLoaded: () -> Unit) {
        try {
            val placementId = com.aistudio.sharhdarmatn.MainActivity.ADIVERY_INTERSTITIAL_PLACEMENT
            if (com.adivery.sdk.Adivery.isLoaded(placementId)) {
                OnlineHelpers.isShowingFullscreenAd = true
                lastInterstitialShownAt = android.os.SystemClock.elapsedRealtime()
                persistLastInterstitialWallclock()

                // Award coins immediately as requested
                val rewarded = onInterstitialAdWatched()
                if (rewarded) {
                    android.widget.Toast.makeText(context, "۱۰۰ سکه رایگان به حساب شما اضافه شد!", android.widget.Toast.LENGTH_LONG).show()
                }

                com.adivery.sdk.Adivery.showAd(placementId)
            } else {
                com.adivery.sdk.Adivery.prepareInterstitialAd(context, placementId)
                onAdNotLoaded()
            }
        } catch (t: Throwable) {
            // v2.30 — بی‌کرش‌سازی: هیچ خطای SDK نباید اپ را ببندد
            android.util.Log.e("Ads", "showInterstitialAd failed", t)
        }
    }

    /** تبلیغ میان‌صفحه‌ای ساده (بدون جایزه سکه) برای شمارش ورود به صفحه حل جدول. */
    fun showEntryInterstitialAd(context: android.content.Context) {
        // v2.30 — قانون همگانی: اگر کمتر از ۴ دقیقه از آخرین تبلیغ میان‌صفحه‌ای
        // (رقابت/تراویا/ورود قبلی) گذشته باشد، این تبلیغ هم نمایش داده نمی‌شود
        if (!interstitialCooldownPassed()) return
        showInterstitialIfReady(context, com.aistudio.sharhdarmatn.MainActivity.ADIVERY_INTERSTITIAL_PLACEMENT)
    }

    // ── قانون همگانی تبلیغ میان‌صفحه‌ای (v2.30) ──
    /** زمان آخرین نمایش «هر» تبلیغ میان‌صفحه‌ای — مبنای کول‌داون همگانی ۴ دقیقه‌ای */
    var lastInterstitialShownAt by mutableStateOf(0L)
        private set

    /** قانون همگانی: بین هر دو تبلیغ میان‌صفحه‌ای (رقابت/تراویا/ورود صفحهٔ جدول) حداقل ۴ دقیقه فاصله */
    private val INTERSTITIAL_COOLDOWN_MS = 4 * 60_000L

    /** آیا حداقل ۴ دقیقه از آخرین تبلیغ میان‌صفحه‌ای گذشته است؟ */
    fun interstitialCooldownPassed(): Boolean {
        val last = lastInterstitialShownAt
        if (last <= 0L) return true
        return (android.os.SystemClock.elapsedRealtime() - last) >= INTERSTITIAL_COOLDOWN_MS
    }

    /** ساعت دیوارِ آخرین نمایش برای بقای کول‌داون پس از ری‌استارت اپ. */
    private fun persistLastInterstitialWallclock() {
        try {
            sharedPrefs.edit()
                .putLong("last_interstitial_shown_wallclock", System.currentTimeMillis())
                .apply()
        } catch (_: Throwable) {
        }
    }

    /**
     * هستهٔ مشترک نمایش تبلیغ میان‌صفحه‌ای — کاملاً بی‌کرش:
     * اگر آماده بود نشان می‌دهد و زمان آن ثبت می‌شود؛ اگر نبود فقط آماده می‌کند
     * (تا به‌محض آماده‌شدن و کلیک بعدی نمایش داده شود). هر خطای SDK محصور می‌شود.
     */
    private fun showInterstitialIfReady(context: android.content.Context, placementId: String): Boolean {
        return try {
            if (com.adivery.sdk.Adivery.isLoaded(placementId)) {
                OnlineHelpers.isShowingFullscreenAd = true
                lastInterstitialShownAt = android.os.SystemClock.elapsedRealtime()
                persistLastInterstitialWallclock()
                com.adivery.sdk.Adivery.showAd(placementId)
                true
            } else {
                // آماده نبود — برای دفعهٔ بعد آماده می‌شود؛ الان زمانی ثبت نمی‌شود
                com.adivery.sdk.Adivery.prepareInterstitialAd(context, placementId)
                false
            }
        } catch (t: Throwable) {
            android.util.Log.e("Ads", "showInterstitialIfReady failed for $placementId", t)
            false
        }
    }

    /**
     * با کلیک روی دکمهٔ «رقابت آنلاین»: فقط اگر حداقل ۴ دقیقه از نمایش
     * «هر» تبلیغ میان‌صفحه‌ای قبلی گذشته باشد تبلیغ نشان داده می‌شود؛
     * در هر صورت مسیریابی به صفحهٔ ورود رقابت انجام می‌شود.
     */
    fun maybeShowDuelEntryInterstitial(context: android.content.Context, onNavigate: () -> Unit) {
        if (interstitialCooldownPassed()) {
            showInterstitialIfReady(context, com.aistudio.sharhdarmatn.MainActivity.ADIVERY_INTERSTITIAL_PLACEMENT)
        }
        onNavigate()
    }

    /**
     * با کلیک روی دکمهٔ «چالش روزانه تراویا» (v2.30): تبلیغ میان‌صفحه‌ای با
     * placement اختصاصی تراویا، اما با همان قانون همگانی ۴ دقیقه — اگر مثلاً کاربر
     * همین الان در رقابت آنلاین تبلیغ دیده باشد، تراویا تبلیغ نمی‌گیرد.
     * در هر صورت مسیریابی انجام می‌شود و هیچ خطایی اپ را نمی‌بندد.
     */
    fun maybeShowTriviaEntryInterstitial(context: android.content.Context, onNavigate: () -> Unit) {
        try {
            if (interstitialCooldownPassed()) {
                showInterstitialIfReady(context, OnlineHelpers.ADIVERY_TRIVIA_INTERSTITIAL_PLACEMENT)
            }
        } catch (t: Throwable) {
            android.util.Log.e("Ads", "maybeShowTriviaEntryInterstitial failed", t)
        }
        onNavigate()
    }

    // v2.30 — بلوک init جداگانه بعد از تعریف متغیرها (ترتیب مقداردهی Kotlin):
    // بقای قانون همگانی ۴ دقیقهٔ تبلیغ میان‌صفحه‌ای پس از ری‌استارت اپ — اگر کمتر از
    // ۴ دقیقه از آخرین نمایش (ساعت دیوار) گذشته باشد، تایمر از همان‌جا ادامه می‌یابد
    // تا کاربر با بستن/بازکردن اپ نتواند تبلیغ دوباره بگیرد
    init {
        try {
            val saved = sharedPrefs.getLong("last_interstitial_shown_wallclock", 0L)
            if (saved > 0L) {
                val since = System.currentTimeMillis() - saved
                if (since in 0 until INTERSTITIAL_COOLDOWN_MS) {
                    lastInterstitialShownAt =
                        android.os.SystemClock.elapsedRealtime() - since
                }
            }
        } catch (_: Throwable) {
        }
    }

    /** مصرف فلگ تبلیغ ورودی بعد از نمایش (یا تلاش برای نمایش). */
    fun consumeEntryInterstitialFlag() {
        shouldShowEntryInterstitial = false
    }

    fun countCorrectClues(): Int {
        val puzzle = activePuzzle ?: return 0
        val allClues = puzzle.acrossClues + puzzle.downClues
        var count = 0
        for (clue in allClues) {
            var isClueCorrect = true
            for (i in 0 until clue.length) {
                val r = if (clue.direction == "across") clue.startRow else clue.startRow + i
                val c = if (clue.direction == "across") (if (puzzle.rtl) clue.startCol - i else clue.startCol + i) else clue.startCol
                val idx = r * puzzle.cols + c
                val userChar = userGridInputs.getOrNull(idx) ?: ' '
                val solutionChar = puzzle.gridSolutions.getOrNull(idx) ?: "■"
                if (userChar == ' ' || normalizeCharForComparison(userChar) != normalizeCharForComparison(solutionChar[0])) {
                    isClueCorrect = false
                    break
                }
            }
            if (isClueCorrect) {
                count++
            }
        }
        return count
    }

    // Calculations & Saves
    fun calculateScore(): Int {
        val baseScore = 0
        val correctCluesCount = countCorrectClues()
        val clueScore = correctCluesCount * 5
        
        val isComp = isCompleted()
        val completionScore = if (isComp) {
            val difficulty = activePuzzle?.difficulty ?: ""
            when (difficulty) {
                "آسان" -> 50
                "متوسط" -> 100
                "متوسط۲" -> 150
                "متوسط۳" -> 125
                "متوسط۴" -> 135
                "متوسط۵" -> 150
                "سخت" -> 200
                "سخت ۲" -> 210
                "سخت ۳" -> 220
                else -> 0
            }
        } else {
            0
        }
        
        return baseScore + clueScore + completionScore + adBonusCoins - hintDeductions
    }

    private fun isCompleted(): Boolean {
        val puzzle = activePuzzle ?: return false
        for (i in userGridInputs.indices) {
            val sol = puzzle.gridSolutions[i]
            if (sol != "■" && (userGridInputs[i] == ' ' || normalizeCharForComparison(userGridInputs[i]) != normalizeCharForComparison(sol[0]))) {
                return false
            }
        }
        return true
    }

    private fun checkAndHandleCompletion(): Boolean {
        if (isCompleted()) {
            stopTimer()
            SoundManager.playSuccess()
            showCompletedDialog = true
            saveCurrentProgress(completed = true)
            // ── اکانتینگ: امتیاز اولین تکمیل این جدول + سینک (v1.97) ──
            activePuzzle?.let { com.aistudio.sharhdarmatn.online.AccountingManager.registerCompletion(it) }
            incrementReviewSolveCounter()
            // ── مدال: بررسی اعطای مدال/درجهٔ تازه با دیالوگ پاداش (v2.02) ──
            evaluateMedals(announce = true, alsoCompletedId = activePuzzle?.id)
            return true
        } else if (isGridFullyFilled()) {
            showIncorrectCompletionDialog = true
            return false
        }
        return false
    }

    fun saveCurrentProgress(completed: Boolean = false) {
        val puzzle = activePuzzle ?: return
        val isComp = completed || isCompleted()
        val currentScore = calculateScore()
        val gridStr = userGridInputs.joinToString("")

        // Check for score change and play sound/trigger visual feedback
        updateScoreFeedback()

        viewModelScope.launch {
            repository.saveProgress(
                puzzleId = puzzle.id,
                userInput = gridStr,
                isCompleted = isComp,
                timeSpentSeconds = timerSeconds,
                score = currentScore,
                hintsUsed = hintsUsed
            )
        }
    }

    // Timer management
    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                timerSeconds++
                // Update cooldown
                updateAdCooldownTimeLeft()
                // Save progress every 15 seconds as a safety
                if (timerSeconds % 15 == 0L) {
                    saveCurrentProgress()
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    // Settings
    fun toggleInstantCheck() {
        isInstantCheckEnabled = !isInstantCheckEnabled
        repository.setInstantCheckEnabled(isInstantCheckEnabled)
    }

    fun toggleSound() {
        isSoundEnabled = !isSoundEnabled
        repository.setSoundEnabled(isSoundEnabled)
        SoundManager.setSoundEnabled(isSoundEnabled)
        if (isSoundEnabled) {
            SoundManager.playClick()
        }
    }

    fun toggleDarkMode() {
        isDarkModeEnabled = !isDarkModeEnabled
        repository.setDarkModeEnabled(isDarkModeEnabled)
    }

    fun updateClueFontSize(increase: Boolean) {
        val newSize = if (increase) (clueFontSize + 2f).coerceAtMost(24f) else (clueFontSize - 2f).coerceAtLeast(12f)
        clueFontSize = newSize
        repository.setClueFontSize(newSize)
    }

    fun resetAllProgress() {
        viewModelScope.launch {
            repository.clearAllProgress()
            // مدال‌ها هم با پاک‌کردن پیشرفت صفر می‌شوند (v3.3.0 — موتور واقعی مدال)
            MedalManager.resetAll()
            val puzzle = activePuzzle
            val gridSize = if (puzzle != null) puzzle.rows * puzzle.cols else 100
            userGridInputs = List(gridSize) { ' ' }
            timerSeconds = 0
            hintsUsed = 0
            hintDeductions = 0
            showCompletedDialog = false
            navigateTo(Screen.HOME)
        }
    }

    // ═══════════ اکانت + رقابت آنلاین (v1.97) ═══════════

    fun openPublicProfile(device: String, from: Screen) {
        publicProfileFrom = from
        // v3.3.0 — پروفایل عمومی واقعی (پورت بزرگسال) — واکشی از سرور + ناوبری
        SocialManager.loadPublicProfile(device)
        navigateTo(Screen.PUBLIC_PROFILE)
    }

    fun closePublicProfile() {
        navigateTo(publicProfileFrom)
    }

    // ── اطلاعیه‌ها (رکورد ۱۲۹) ──

    /** اطلاعیهٔ باز در صفحهٔ متن کامل */
    var selectedNewsId by mutableStateOf(0)
        private set

    fun openNewsDetail(id: Int) {
        selectedNewsId = id
        // استاب شرح
        navigateTo(Screen.NEWS_DETAIL)
    }

    fun closeNewsDetail() {
        navigateTo(Screen.NEWS_LIST)
    }

    /** v2.27 — جدولِ فعال پیش از لینک عمقی به دیوار نظر جدول دیگر (برای بازگردانی) */
    private var savedActivePuzzle: Puzzle? = null

    /**
     * v2.27 — لینک عمقی از صفحهٔ «رویدادها»: باز کردن دیوار نظر یک جدول خاص
     * (جدولِ فعال فعلی موقتاً کنار می‌رود و بعد از برگشت دوباره جای خود برمی‌گردد).
     * onFail پیام مناسب برای Toast — مثلاً جدول در نسخهٔ فعلی اپ موجود نیست.
     */
    fun openPuzzleCommentsById(puzzleId: String, onFail: (String) -> Unit = {}) {
        val target = com.aistudio.sharhdarmatn.online.PuzzleData.puzzlesList.firstOrNull { it.id == puzzleId }
        if (target == null) {
            onFail("این جدول در اپ شما موجود نیست")
            return
        }
        if (activePuzzle?.id != target.id) {
            savedActivePuzzle = activePuzzle
            activePuzzle = target
        }
        // v2.28 فیکس — دیوارِ همان جدول باز و «تازه» شود؛
        //   بدون این، صفحهٔ نظرات لیست کهنهٔ جدول قبلی (یا خالی) را نشان می‌داد
        //   و ریپلای‌ها/نظرهای تازه هرگز دیده نمی‌شدند
        // استاب شرح
        navigateTo(Screen.PUZZLE_COMMENTS)
    }

    /** بازگردانی جدولِ فعال بعد از برگشت از دیوار نظرِ لینک‌شده */
    private fun restoreActivePuzzleAfterComments() {
        if (savedActivePuzzle != null) {
            activePuzzle = savedActivePuzzle
            savedActivePuzzle = null
        }
    }

    /** شناسه‌های جدول‌های مجاز رقابت — حل‌نشده‌ها ترجیح دارند (هر ۱۲۰ تا) */
    fun duelCandidateIds(): List<String> {
        val all = com.aistudio.sharhdarmatn.online.PuzzleData.puzzlesList
        val unplayed = all.filter { _allProgress.value[it.id]?.isCompleted != true }.map { it.id }
        return (unplayed.ifEmpty { all.map { it.id } }).shuffled().take(120)
    }

    /** شروع رقابت با جدولی که سرور فرستاده */
    fun startDuelGame(puzzle: Puzzle) {
        activePuzzle = puzzle
        duelMode = true
        // هوک‌های رقابت: پرکردن حرف سروری (حل حریف) + بازسازی بعد از برگشت
        com.aistudio.sharhdarmatn.online.DuelManager.onRemoteCell = { idx, ch, _ ->
            fillRemoteDuelCell(idx, ch)
        }
        com.aistudio.sharhdarmatn.online.DuelManager.onDuelResumed = { yours, opps ->
            restoreDuelCells(yours, opps)
        }
        manualCheckMode = false
        showCompletedDialog = false
        showIncorrectCompletionDialog = false
        showDuelExitConfirm = false
        showZoomGuidanceDialog = false
        showOnboarding = false
        SoundManager.setSoundEnabled(isSoundEnabled)
        adBonusCoins = 0
        userGridInputs = List(puzzle.rows * puzzle.cols) { ' ' }
        timerSeconds = 0
        hintsUsed = 0
        hintDeductions = 0
        selectFirstAvailableCell(puzzle)
        navigateTo(Screen.DUEL_GAME)
        lastScoreForFeedback = calculateScore()
        scoreChangeAmount = 0
        scoreChangeTriggerId = 0
    }

    /** خروج از رقابت (بعد از end یا انصراف) — جدول رقابت ذخیره نمی‌شود */
    fun exitDuel() {
        duelMode = false
        showDuelExitConfirm = false
        activePuzzle = null
        userGridInputs = emptyList()
        com.aistudio.sharhdarmatn.online.DuelManager.onRemoteCell = null
        com.aistudio.sharhdarmatn.online.DuelManager.onDuelResumed = null
        navigateTo(Screen.HOME)
    }

    /**
     * v2.63 — بند ۳: «ادامه به تنهایی» — بعد از پایان رقابت با لِفت/قطع/لغو، همان
     * جدول را بدون حریف به‌صورت عادی (تک‌نفره) ادامه بده.
     * اتصال رقابت قطع و وضعیت DuelManager پاک می‌شود؛ سپس ورود استاندارد به بازی
     * (startPuzzle) با همان جدول — چون جدول رقابت در دیتابیس محلی نیست، از نو شروع می‌شود.
     */
    fun continueSoloAfterDuel() {
        val puzzle = activePuzzle ?: run {
            navigateTo(Screen.HOME)
            return
        }
        com.aistudio.sharhdarmatn.online.DuelManager.resetToIdle()   // قطع WS رقابت + پاکسازی اتاق/نتیجه
        duelMode = false
        com.aistudio.sharhdarmatn.online.DuelManager.onRemoteCell = null
        com.aistudio.sharhdarmatn.online.DuelManager.onDuelResumed = null
        showDuelExitConfirm = false
        startPuzzle(puzzle)
    }

    /** حرف تأییدشدهٔ سرور (حل حریف یا تأیید حل من) در گرید می‌نشیند */
    private fun fillRemoteDuelCell(idx: Int, ch: Char) {
        val puzzle = activePuzzle ?: return
        if (idx < 0 || idx >= puzzle.rows * puzzle.cols) return
        if (puzzle.gridSolutions.getOrNull(idx) == "■") return
        val newList = userGridInputs.toMutableList()
        newList[idx] = normalizeCharForComparison(ch)
        userGridInputs = newList
    }

    /** بعد از برگشت (resumed): خانه‌های حل‌شدهٔ هر دو بازیکن بازسازی می‌شود */
    private fun restoreDuelCells(yours: List<Int>, opps: List<Int>) {
        val puzzle = activePuzzle ?: return
        if (yours.isEmpty() && opps.isEmpty()) return
        val newList = userGridInputs.toMutableList()
        for (idx in yours) {
            if (idx < 0 || idx >= newList.size) continue
            val sol = puzzle.gridSolutions.getOrNull(idx) ?: continue
            if (sol == "■" || sol.isEmpty()) continue
            if (newList[idx] == ' ') newList[idx] = normalizeCharForComparison(sol[0])
        }
        for (idx in opps) {
            if (idx < 0 || idx >= newList.size) continue
            val sol = puzzle.gridSolutions.getOrNull(idx) ?: continue
            if (sol == "■" || sol.isEmpty()) continue
            newList[idx] = normalizeCharForComparison(sol[0]) // حرف حریف همیشه جایگزین می‌شود
        }
        userGridInputs = newList
    }

    /** تعداد خانه‌های درست فعلی من — فقط خانه‌های قفل‌شده به نام من */
    fun handleBackPress(): Boolean {
        SoundManager.playClick()
        return when (currentScreen) {
            Screen.HOME -> false // System default handles exiting the app
            Screen.DIFFICULTY_SELECT -> {
                if (selectedMainCategory != null) {
                    // برگشت از فهرست زیرگروه‌ها به کارت‌های دسته اصلی
                    backToMainCategories()
                } else {
                    navigateTo(Screen.HOME)
                }
                true
            }
            Screen.PUZZLE_LIST -> {
                navigateTo(Screen.DIFFICULTY_SELECT)
                true
            }
            Screen.GAME -> {
                // v2.20 — فیکس بک «ادامهٔ بازی»: دسته و اندازه از خود جدول فعال ساخته می‌شود
                // تا لیستِ همان دسته باز شود، نه صفحهٔ «هیچ جدولی پیدا نشد».
                val p = activePuzzle
                if (p != null) {
                    // رکورد ۱۰۸/۱۱۲ — bgs به «سری جدید» و قدیمی‌ها به «سری قدیمی»
                    // می‌روند (با سطح متناظر خودشان).
                    selectedMainCategory = com.aistudio.sharhdarmatn.online.PuzzleCategories.mainCategoryForPuzzle(p)
                    selectedSeriesLevel =
                        com.aistudio.sharhdarmatn.online.PuzzleCategories.seriesLevelForPuzzle(p)
                    selectedPuzzleSize = p.rows
                }
                navigateTo(Screen.PUZZLE_LIST)
                true
            }
            Screen.SETTINGS -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.HELP -> {
                navigateBack()
                true
            }
            Screen.PROFILE -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.LEADERBOARD -> {
                val fromHome = leaderboardFromAppHome
                leaveLeaderboard()
                !fromHome   // true = در بخش آنلاین بمان (خانه = ورود رقابت)؛ false = OnlineRoot به خانهٔ اپ برمی‌گردد
            }
            Screen.PUBLIC_PROFILE -> {
                closePublicProfile()
                true
            }
            Screen.DUEL_ENTRY -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.DUEL_MATCH -> {
                com.aistudio.sharhdarmatn.online.DuelManager.cancelQueue()
                navigateTo(Screen.HOME)
                true
            }
            Screen.DUEL_GAME -> {
                if (com.aistudio.sharhdarmatn.online.DuelManager.phase == com.aistudio.sharhdarmatn.online.DuelManager.Phase.ENDED) {
                    // رقابت تمام شده — خروج مستقیم بدون دیالوگ باخت
                    com.aistudio.sharhdarmatn.online.DuelManager.resetToIdle()
                    exitDuel()
                } else {
                    // دیالوگ تأیید خروج (خروج وسط بازی = باخت)
                    showDuelExitConfirm = true
                }
                true
            }
            Screen.DUEL_PICKER -> {
                // v2.13 — برگشت از انتخاب حریف به ورود رقابت (لابی با onDispose صفحه بسته می‌شود)
                navigateTo(Screen.DUEL_ENTRY)
                true
            }
            Screen.DAILY_INTRO -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.DAILY_QUIZ -> {
                // v2.26 — بازگشت وسط چالش = مصرف یکی از ۳ توقف (بار چهارم = «از بازی خارج شدید»)
                val forced = false  // استاب شرح — چالش روزانهٔ تراویا پورت نشده است
                if (!forced) navigateTo(Screen.HOME)
                true
            }
            Screen.DAILY_RESULT -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.TRIVIA_TOPS -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.SHARH -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.PUZZLE_COMMENTS -> {
                // بازگشت به مبدا (تایمر جدولِ در حال حل دوباره راه می‌افتد) +
                // v2.27: اگر از رویدادها به دیوار جدول دیگری لینک شده بودیم،
                // جدولِ فعال قبلی دوباره جای خود برمی‌گردد
                navigateBack()
                restoreActivePuzzleAfterComments()
                true
            }
            Screen.EVENTS -> {           // v2.27 — برگشت از رویدادها به پروفایل
                navigateTo(Screen.PROFILE)
                true
            }
            Screen.POLL -> {             // رکورد ۹۳ — برگشت از نظرسنجی به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.ONLINE_PEOPLE -> {    // رکورد ۹۹ — برگشت از افراد آنلاین به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.FRIENDS -> {          // رکورد ۹۹ — برگشت از دوستان به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.MESSAGES -> {         // رکورد ۱۱۴ — برگشت از پیام‌های من به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.DUELS_HISTORY -> {    // رکورد ۱۱۸ — برگشت از رقابت‌ها به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.NEWS_DETAIL -> {      // رکورد ۱۲۹ — برگشت از متن کامل به لیست اطلاعیه‌ها
                closeNewsDetail()
                true
            }
            Screen.NEWS_LIST -> {        // رکورد ۱۲۹ — برگشت از اطلاعیه‌ها به خانه
                navigateTo(Screen.HOME)
                true
            }
        }
    }

    fun awardGlobalBonusCoins() {
        globalBonusCoins += 100
        sharedPrefs.edit().putInt("global_bonus_coins", globalBonusCoins).apply()
    }

    /** v2.19 — افزودن/کم‌کردن سکه (چالش تراویا: درست ۲+، هر دو غلط ۱−، جوایز ۳ نفر اول) */
    fun addCoins(amount: Int) {
        if (amount == 0) return
        globalBonusCoins += amount
        sharedPrefs.edit().putInt("global_bonus_coins", globalBonusCoins).apply()
    }

    fun getTotalCoins(): Int {
        val savedSum = _allProgress.value.values.filter { it.id != activePuzzle?.id }.sumOf { it.score }
        val activeScore = if (activePuzzle != null) calculateScore() else 0
        return savedSum + activeScore + globalBonusCoins
    }

    fun getTotalCoinsEarned(): Int {
        val savedSum = _allProgress.value.values.filter { it.id != activePuzzle?.id }.sumOf { it.score + it.hintsUsed }
        val activeSum = if (activePuzzle != null) {
            calculateScore() + hintDeductions
        } else {
            0
        }
        return savedSum + activeSum + globalBonusCoins
    }

    fun awardAdBonusCoins() {
        val puzzle = activePuzzle ?: return
        adBonusCoins += 100
        sharedPrefs.edit().putInt("ad_bonus_coins_${puzzle.id}", adBonusCoins).apply()
        saveCurrentProgress() // Save progress to DB with updated score
    }

    fun startAdCooldown() {
        val now = System.currentTimeMillis()
        sharedPrefs.edit().putLong("last_ad_watch_time", now).apply()
        updateAdCooldownTimeLeft()
    }

    fun updateAdCooldownTimeLeft() {
        val lastWatchTime = sharedPrefs.getLong("last_ad_watch_time", 0L)
        if (lastWatchTime == 0L) {
            adCooldownSecondsLeft = 0L
            return
        }
        val elapsedMs = System.currentTimeMillis() - lastWatchTime
        val cooldownMs = 5 * 60 * 1000L // 5 minutes
        val remainingMs = cooldownMs - elapsedMs
        adCooldownSecondsLeft = if (remainingMs > 0L) remainingMs / 1000L else 0L
    }

    fun canWatchAdForCoins(): Boolean {
        return adCooldownSecondsLeft <= 0L
    }

    fun onInterstitialAdWatched(): Boolean {
        if (canWatchAdForCoins()) {
            if (activePuzzle != null) {
                awardAdBonusCoins()
            } else {
                awardGlobalBonusCoins()
            }
            startAdCooldown()
            return true
        }
        return false
    }

    override fun onCleared() {
        super.onCleared()
        stopTimer()
    }
}