package com.aistudio.sharhdarmatn.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.sharhdarmatn.data.AppDatabase
import com.aistudio.sharhdarmatn.data.PuzzleRepository
import com.aistudio.sharhdarmatn.data.PuzzleProgressEntity
import com.aistudio.sharhdarmatn.data.SharhCellType
import com.aistudio.sharhdarmatn.data.SharhPuzzle
import com.aistudio.sharhdarmatn.data.SharhWord
import com.aistudio.sharhdarmatn.data.SharhPuzzleData
import com.aistudio.sharhdarmatn.data.MyketBilling
import com.aistudio.sharhdarmatn.billing.CatalogBilling
import com.aistudio.sharhdarmatn.billing.MyketIab
import com.aistudio.sharhdarmatn.data.RemoteCatalog
import com.aistudio.sharhdarmatn.data.VideoCache
import com.aistudio.sharhdarmatn.data.CatalogBatchConfig
import com.aistudio.sharhdarmatn.data.RemotePuzzleEntity
import com.aistudio.sharhdarmatn.data.normalizePersianChar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** صفحات بازی — از v2.2 صفحهٔ اول (Landing) جدا از صفحهٔ انتخاب جدول است */
enum class Screen {
    ONLINE,  // بخش رقابت آنلاین (کانتینر شرح)

    HOME,      // صفحهٔ اول (مثل شهر جدول: برند + ادامهٔ جدول + تبلیغ + ورود به بازی)
    PUZZLES,   // صفحهٔ انتخاب جدول (لیست جدول‌ها)
    GAME,
    SETTINGS,
    HELP,
    UNLOCK,   // v2.8.1: باز کردن بستهٔ جدول‌ها (پرداخت درون‌برنامه‌ای بازار)

    // ── پنل‌محور — پورت شرح v3.2.4 (رکورد ۱۲۹ اطلاعیه‌ها + v2.66 چالش ماهانه) ──
    NEWS,             // لیست اطلاعیه‌های سرور (پنل ادمین)
    NEWS_DETAIL,      // متن کامل اطلاعیه + لایک/نظر
    CHALLENGE_INTRO,  // چالش ماهانه — معرفی
    CHALLENGE_LADDER, // چالش ماهانه — نردبان پله‌ها
    CHALLENGE_STAGE,  // چالش ماهانه — یک پله

    // ── چالش روزانه تراویا (پورت جدول بزرگسال) ──
    DAILY_INTRO,      // تراویا — صفحهٔ توضیح و قوانین
    DAILY_QUIZ,       // تراویا — صفحهٔ آزمون
    DAILY_RESULT,     // تراویا — نتیجهٔ امروز / نظرات
    TRIVIA_TOPS       // تراویا — برترین‌های امروز / کلی
}

/**
 * ViewModel اصلی بازی «جدول شرح در متن».
 *
 * منطق کی‌بورد: کی‌بورد فقط وقتی روی یک خانهٔ حرف‌دار (لاین) کلیک شود ظاهر می‌شود،
 * در پایین صفحه به‌صورت overlay قرار می‌گیرد، و با اسکرول/جابه‌جایی جدول توسط کاربر محو می‌شود.
 */
class PuzzleViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = PuzzleRepository(application, db.puzzleDao())

    // ───────────────────────── Navigation ─────────────────────────
    var currentScreen by mutableStateOf(Screen.HOME)
        private set
    private var previousScreen: Screen = Screen.HOME

    // ───────────────────────── Settings / Prefs ─────────────────────────
    var isSoundEnabled by mutableStateOf(repository.isSoundEnabled())

    private val sharedPrefs = application.getSharedPreferences("sharh_dm_prefs", android.content.Context.MODE_PRIVATE)

    var globalBonusCoins by mutableStateOf(0)
        private set

    var launchCount by mutableStateOf(0)
        private set

    // ───────────────────────── پرداخت درون‌برنامه‌ای (فروشگاه سکه — بازار) ─────────────────────────
    /** بازار نصب نیست → فروشگاه حالت «نصب بازار» را نشان می‌دهد */
    var isMyketAvailable by mutableStateOf(true)
        private set
    var isBillingConnecting by mutableStateOf(false)
        private set
    var isBillingConnected by mutableStateOf(false)
        private set
    var purchaseInFlight by mutableStateOf(false)
        private set
    /** قیمت‌های نمایشی از خود بازار: productId → متن قیمت */
    var skuPrices by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    /** شناسه‌های محصولِ خریداری‌شده (دسته‌ها + باز کردن همه) — غیرمصرف‌شدنی، با queryPurchases بازیابی می‌شود */
    var ownedProducts by mutableStateOf<Set<String>>(emptySet())
        private set

    /** v3.3.4 — چیدمان سروری (لیست رایگان‌ها، دسته‌ها، قیمت‌ها و تخفیف‌ها) از پنل کاتالوگ */
    var catalogLayout by mutableStateOf(RemoteCatalog.parseStoredLayout(repository.catalogLayoutJson()))
        private set

    /** v3.5 — ویدیوی جدول‌های داخلی از پنل: شناسه → آدرس؛ "" یعنی حذف‌شده (جدول هم از لیست‌ها می‌رود) */
    var videoOverrides by mutableStateOf(RemoteCatalog.parseStoredVideos(repository.videosJson()))
        private set

    var shopDialogTitle by mutableStateOf("")
    var shopDialogContent by mutableStateOf("")
    var showShopResultDialog by mutableStateOf(false)
        private set

    // ───────────────────────── DB Progress ─────────────────────────
    private val _allProgress = MutableStateFlow<Map<String, PuzzleProgressEntity>>(emptyMap())
    val allProgress: StateFlow<Map<String, PuzzleProgressEntity>> = _allProgress.asStateFlow()

    // ───────────────────────── Active Game State ─────────────────────────
    // ───────────────────────── v3.2 — جدول‌های سروری (بدون آپدیت اپ) ─────────────────────────
    private val _remotePuzzles = MutableStateFlow<List<RemotePuzzleEntity>>(emptyList())
    val remotePuzzles: StateFlow<List<RemotePuzzleEntity>> = _remotePuzzles.asStateFlow()

    /** idle | loading | ok | error — چیپ وضعیت سینکِ کاتالوگ در صفحهٔ جدول‌ها */
    var catalogSyncState by mutableStateOf("idle")
        private set
    var catalogSyncMessage by mutableStateOf("")
        private set
    var lastCatalogSyncTime by mutableStateOf(0L)
        private set

    /** اگر غیر null باشد، دیالوگِ خریدِ آن جدول پولی باز است */
    var showBuyDialogFor by mutableStateOf<RemotePuzzleEntity?>(null)
        private set

    /** کشِ پارسِ جدول‌های سروری — با هر سینکِ کاتالوگ خالی می‌شود */
    private val remotePuzzleCache = mutableMapOf<String, SharhPuzzle>()

    var activePuzzle by mutableStateOf<SharhPuzzle?>(null)
        private set

    /** ورودی کاربر برای هر خانه (فقط خانه‌های ANSWER معنا دارند؛ بقیه فاصله) */
    var userGridInputs by mutableStateOf<List<Char>>(emptyList())
        private set

    var activeRow by mutableStateOf(-1)
        private set
    var activeCol by mutableStateOf(-1)
        private set

    /** لاین (واژه) فعال — روی آن highlights اعمال می‌شود و حروفش روی کیبورد است */
    var activeWord by mutableStateOf<SharhWord?>(null)
        private set

    private var lastDirection: String = "LEFT"

    /** کی‌بورد فقط پس از کلیک روی یک لاین (خانهٔ حرف‌دار) ظاهر می‌شود */
    var isKeyboardVisible by mutableStateOf(false)
        private set

    /**
     * v2.4 — نوارِ سؤال مستقل از کی‌بورد است:
     *  • کلیک روی خانهٔ سؤال (سرنخ) → فقط نوارِ سؤال بالا می‌آید (بدون کیبورد)
     *  • کلیک روی خانهٔ حرف‌دار (لاین) → فقط کیبورد بالا می‌آید
     *  • دکمهٔ «کیبورد» روی نوارِ سؤال → کیبورد هم بالای همان لاین باز می‌شود
     *  • جابه‌جا کردن جدول → هر دو محو می‌شوند (حالت عادی: فقط تبلیغ همسان)
     */
    var isQuestionBarVisible by mutableStateOf(false)
        private set

    var timerSeconds by mutableStateOf(0L)
        private set
    var hintDeductions by mutableStateOf(0)

    var showCompletedDialog by mutableStateOf(false)
        private set
    var showIncorrectCompletionDialog by mutableStateOf(false)

    var hintDialogTitle by mutableStateOf("")
    var hintDialogContent by mutableStateOf("")
    var showHintResultDialog by mutableStateOf(false)

    fun dismissHintResultDialog() {
        showHintResultDialog = false
    }

    var showOnboarding by mutableStateOf(false)

    var showRatingDialog by mutableStateOf(false)
        private set

    fun dismissRatingDialog() {
        showRatingDialog = false
        SoundManager.playClick()
    }

    fun rateApp(context: android.content.Context) {
        showRatingDialog = false
        SoundManager.playClick()
        val packageName = context.packageName
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            data = android.net.Uri.parse("myket://comment?id=$packageName")
            setPackage("ir.mservices.market")
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                val webIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    data = android.net.Uri.parse("https://myket.ir/app/$packageName")
                }
                context.startActivity(webIntent)
            } catch (ex: Exception) {
                android.widget.Toast.makeText(context, "یافتن مایکت مقدور نبود", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ───────── تبلیغ میان‌صفحه‌ای ورودی (ادیوری — هر ۱۰ ورود به صفحهٔ حل جدول) ─────────
    var shouldShowEntryInterstitial by mutableStateOf(false)
        private set

    fun consumeEntryInterstitialFlag() {
        shouldShowEntryInterstitial = false
    }

    fun showEntryInterstitialAd(context: android.content.Context) {
        val placementId = com.aistudio.sharhdarmatn.MainActivity.ADIVERY_INTERSTITIAL_PLACEMENT
        if (com.adivery.sdk.Adivery.isLoaded(placementId)) {
            com.aistudio.sharhdarmatn.MainActivity.isShowingFullscreenAd = true
            com.adivery.sdk.Adivery.showAd(placementId)
        } else {
            // اگر آماده نبود، برای دفعهٔ بعد آماده می‌شود
            com.adivery.sdk.Adivery.prepareInterstitialAd(context, placementId)
        }
    }

    // Score feedback
    var lastScoreForFeedback by mutableStateOf(-1)
    var scoreChangeAmount by mutableStateOf(0)
    var scoreChangeTriggerId by mutableStateOf(0)

    private fun updateScoreFeedback() {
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
            if (diff > 0) SoundManager.playScoreGain() else SoundManager.playScoreLoss()
        }
    }

    private var timerJob: Job? = null

    /** باز کردن «برترین‌ها» (کلی/دیروز/رقابت) از صفحهٔ اول — OnlineRoot مستقیم لیدربرد را باز می‌کند */
    var openLeaderboardOnEnter by mutableStateOf(false)
        private set

    fun openLeaderboards() {
        openLeaderboardOnEnter = true
        navigateTo(Screen.ONLINE)
    }

    fun consumeOpenLeaderboardOnEnter(): Boolean {
        val v = openLeaderboardOnEnter
        openLeaderboardOnEnter = false
        return v
    }

    init {
        SoundManager.setSoundEnabled(isSoundEnabled)

        // اتصال به سرور از همان شروع اپ — قبلاً فقط با ورود به رقابت آنلاین init می‌شد و
        // deviceId خالی می‌ماند؛ در نتیجه چالش تراویا «invalid device» می‌گرفت و وصل نمی‌شد.
        com.aistudio.sharhdarmatn.online.AccountingManager.ensureInit(getApplication(), viewModelScope)
        com.aistudio.sharhdarmatn.online.NewsManager.ensureInit(getApplication(), viewModelScope)
        com.aistudio.sharhdarmatn.online.NewsManager.loadBadge()
        com.aistudio.sharhdarmatn.online.ChallengeManager.ensureInit(getApplication(), viewModelScope)

        val count = sharedPrefs.getInt("launch_count", 0) + 1
        sharedPrefs.edit().putInt("launch_count", count).apply()
        launchCount = count

        if (!sharedPrefs.contains("global_bonus_coins")) {
            sharedPrefs.edit().putInt("global_bonus_coins", 200).apply()
            globalBonusCoins = 200
        } else {
            globalBonusCoins = sharedPrefs.getInt("global_bonus_coins", 0)
        }

        // v2.9: محصولات خریداری‌شده از حافظهٔ محلی + مهاجرت از کلید قدیمی v2.8.1
        // (بازیابی اصلی از خریدهای باز بازار در connectBilling انجام می‌شود)
        val savedOwned = sharedPrefs.getStringSet("owned_products", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (sharedPrefs.getBoolean("pack_10_aval_unlocked", false)) {
            savedOwned += "10_aval" // دستهٔ اول در نسخهٔ قبلی با همین کلید ذخیره می‌شد
        }
        ownedProducts = savedOwned
        sharedPrefs.edit().putStringSet("owned_products", savedOwned).apply()
        // rec223 — خریدهای ذخیره‌شدهٔ قبلی با شناسهٔ مشترک دستگاه روی سرور ثبت می‌شود
        // (اشتراک با «چالش شرح در متن» اپ جدول بزرگسال)
        if (savedOwned.isNotEmpty()) {
            runCatching {
                com.aistudio.sharhdarmatn.online.SharhUnlockSync.push(application, savedOwned)
            }
        }

        // v2.8→3.5.2: اتصال بی‌صدا به پرداخت مایکت + بازیابی خریدهای consume‌نشدهٔ قبلی
        if (MyketBilling.isMyketInstalled(application)) {
            connectBilling()
        } else {
            isMyketAvailable = false
        }

        viewModelScope.launch {
            repository.allProgress.collectLatest { progressList ->
                val progressMap = progressList.associateBy { it.id }
                _allProgress.value = progressMap
                // از v2.2: ورود خودکار به جدولِ نیمه‌کارهٔ آخر حذف شد — صفحهٔ اول با
                // دکمهٔ «ادامهٔ جدول» این کار را می‌کند (مثل شهر جدول)
            }
        }

        // v3.2 — جدول‌های سروری: کشِ دیتابیس → state + آماده‌سازی پرداختِ مایکت
        viewModelScope.launch {
            repository.remotePuzzles.collectLatest { list ->
                _remotePuzzles.value = list
            }
        }
        lastCatalogSyncTime = repository.lastSyncTime()
        CatalogBilling.ensureConfigured(application)
    }

    // ───────────────────────── Navigation ─────────────────────────
    fun navigateToHome() {
        navigateTo(Screen.HOME)
    }

    fun navigateTo(screen: Screen) {
        if (screen != Screen.HELP) previousScreen = currentScreen
        currentScreen = screen
        // v3.2: با ورود به صفحهٔ جدول‌ها، کاتالوگِ سرور چک می‌شود (حداکثر هر ۱۰ دقیقه)
        if (screen == Screen.PUZZLES) syncCatalog(manual = false)
        if (screen != Screen.GAME) {
            stopTimer()
            hideKeyboard()
        }
    }

    fun navigateBack() {
        currentScreen = previousScreen
        if (currentScreen == Screen.GAME && !isCompleted()) startTimer()
    }

    // ── رکورد ۱۲۹ — اطلاعیه‌ها (پورت شرح v3.2.4؛ الگوی بزرگسال) ──
    fun openNewsDetail(id: Int) {
        com.aistudio.sharhdarmatn.online.NewsManager.loadDetail(id)
        navigateTo(Screen.NEWS_DETAIL)
    }

    fun closeNewsDetail() {
        navigateBack()
    }

    /** پروفایل عمومی بازیکن — بخش سوشال کامل در شرح پورت نشده؛ فعلاً بی‌عمل (کلیک نام/آواتار) */
    fun openPublicProfile(deviceId: String, from: Screen) { }

    // ── v2.66 — چالش ماهانهٔ نردبان کلمات (پورت شرح v3.2.4) ──
    var challengeStageNo by mutableIntStateOf(1)
        private set

    /** باز کردن یک پله از نردبان؛ سرور فقط پلهٔ باز را می‌پذیرد. */
    fun openChallengeStage(no: Int) {
        challengeStageNo = no
        // اگر پلهٔ مقصد در پنجرهٔ فعلی نیست، پنجرهٔ تازه دور همان پله گرفته می‌شود
        val cm = com.aistudio.sharhdarmatn.online.ChallengeManager
        if (cm.stages.none { it.no == no }) {
            cm.loadStages((no - 15).coerceAtLeast(1), no + 15)
        }
        navigateTo(Screen.CHALLENGE_STAGE)
    }

    fun handleBackPress(): Boolean {
        SoundManager.playClick()
        return when (currentScreen) {
            Screen.ONLINE -> {
                navigateToHome()
                true
            }
            Screen.NEWS_DETAIL -> {          // رکورد ۱۲۹ — برگشت از متن کامل به لیست اطلاعیه‌ها
                navigateTo(Screen.NEWS)
                true
            }
            Screen.NEWS -> {                 // رکورد ۱۲۹ — برگشت به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.CHALLENGE_INTRO -> {      // v2.66 — برگشت به خانه
                navigateTo(Screen.HOME)
                true
            }
            Screen.CHALLENGE_LADDER -> {     // v2.66 — برگشت به معرفی چالش
                navigateTo(Screen.CHALLENGE_INTRO)
                true
            }
            Screen.CHALLENGE_STAGE -> {      // v2.66 — برگشت به نردبان
                navigateTo(Screen.CHALLENGE_LADDER)
                true
            }
            Screen.DAILY_INTRO -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.DAILY_QUIZ -> {
                // بازگشت وسط چالش = مصرف یکی از ۳ توقف (بار چهارم = «از بازی خارج شدید»)
                val forced = com.aistudio.sharhdarmatn.data.DailyChallengeManager.onQuizBack()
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
            Screen.HOME -> false // خروج پیش‌فرض سیستم
            Screen.PUZZLES -> {
                navigateTo(Screen.HOME)
                true
            }
            Screen.GAME -> {
                if (isKeyboardVisible || isQuestionBarVisible) {
                    // مثل کیبورد واقعی: اول کیبورد بسته می‌شود، بعد از جدول خارج می‌شویم
                    hideKeyboard()
                } else {
                    navigateTo(Screen.PUZZLES)
                }
                true
            }
            Screen.SETTINGS -> {
                navigateTo(Screen.PUZZLES)
                true
            }
            Screen.HELP -> {
                navigateBack()
                true
            }
            Screen.UNLOCK -> {
                navigateBack()
                true
            }
        }
    }

    // ───────────────────────── شروع جدول ─────────────────────────
    fun startPuzzle(puzzle: SharhPuzzle) {
        // v2.9: قفل دسته‌ها — ۸ جدول اول رایگان؛ بقیه با خرید دسته یا «باز کردن همهٔ دسته‌ها»
        val puzzleIndex = com.aistudio.sharhdarmatn.data.SharhPuzzleData.puzzles.indexOf(puzzle)
        if (isPuzzleLocked(puzzleIndex)) {
            navigateTo(Screen.PUZZLES)
            return
        }
        activePuzzle = puzzle
        sharedPrefs.edit().putString("last_active_puzzle_id", puzzle.id).apply()
        // rec223 — ثبت «بازکردن جدول» برای گزارش روزانهٔ پنل (پورت ۸۰۹۰، تب گزارش)
        runCatching {
            com.aistudio.sharhdarmatn.online.SharhUnlockSync.reportOpen(getApplication(), puzzle.id)
        }
        showCompletedDialog = false
        showIncorrectCompletionDialog = false
        SoundManager.setSoundEnabled(isSoundEnabled)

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
            hintDeductions = 0
            if (progress.isCompleted) {
                showCompletedDialog = true
            }
        } else {
            userGridInputs = List(gridSize) { ' ' }
            timerSeconds = 0
            hintDeductions = 0
        }

        // انتخاب اولین واژه (بدون نمایش کی‌بورد — کی‌بورد فقط با کلیک کاربر می‌آید)
        selectFirstAvailableWord(puzzle)
        isKeyboardVisible = false
        isQuestionBarVisible = false

        if (!repository.hasShownOnboarding()) {
            showOnboarding = true
        }

        // درخواست امتیاز هر ۵ ورود (به‌جز مضرب‌های ۱۰ — تا با تبلیغ میان‌صفحه‌ای تداخل نکند)
        val entries = sharedPrefs.getInt("game_screen_entry_count", 0) + 1
        sharedPrefs.edit().putInt("game_screen_entry_count", entries).apply()
        // تبلیغ میان‌صفحه‌ای ورودی (ادیوری): هر ۱۰ ورود به صفحهٔ حل جدول یک بار
        shouldShowEntryInterstitial = entries % 10 == 0
        if (entries % 5 == 0 && entries % 10 != 0) showRatingDialog = true

        navigateTo(Screen.GAME)

        lastScoreForFeedback = calculateScore()
        scoreChangeAmount = 0
        scoreChangeTriggerId = 0

        if (!isCompleted()) startTimer()
    }

    private fun selectFirstAvailableWord(puzzle: SharhPuzzle) {
        val word = puzzle.words.minByOrNull { it.id }
        if (word != null) {
            activeWord = word
            activeRow = word.cells[0].first
            activeCol = word.cells[0].second
            lastDirection = word.direction
        } else {
            activeWord = null
            activeRow = -1
            activeCol = -1
        }
    }

    // ───────────────────────── کلیک خانه‌ها ─────────────────────────
    /**
     * کلیک روی خانهٔ حرف‌دار (ANSWER): لاین مربوطه انتخاب و کی‌بورد در پایین صفحه ظاهر می‌شود.
     * اگر خانه به دو واژه (افقی+عمودی) تعلق داشته باشد، کلیک دوباره جهت را عوض می‌کند.
     */
    fun onAnswerCellClicked(row: Int, col: Int) {
        val puzzle = activePuzzle ?: return
        val cell = puzzle.cellAt(row, col)
        if (cell.type != SharhCellType.ANSWER) return

        SoundManager.playCellSelect()

        val wordsHere = puzzle.wordsAt(row, col)
        if (wordsHere.isEmpty()) return

        val sameCell = activeRow == row && activeCol == col
        val currentWord = activeWord

        val newWord: SharhWord = when {
            // همان خانهٔ فعلی → اگر واژهٔ دیگری هم از آن می‌گذرد، بین دو واژه سوییچ کن
            sameCell && currentWord != null && wordsHere.size > 1 -> {
                wordsHere.firstOrNull { it.id != currentWord.id } ?: currentWord
            }
            // خانه در واژهٔ فعال است → همان واژه، فقط سلول انتخابی عوض می‌شود
            currentWord != null && currentWord.cells.contains(row to col) -> currentWord
            // ترجیح: واژه‌ای با جهت قبلی
            else -> wordsHere.firstOrNull { it.direction == lastDirection } ?: wordsHere.first()
        }

        activeWord = newWord
        activeRow = row
        activeCol = col
        lastDirection = newWord.direction

        // ✨ v2.5: کلیک روی لاین → کیبوردِ دوطبقه جای تبلیغِ همسان در اسلات می‌نشیند
        isKeyboardVisible = true
        isQuestionBarVisible = false
    }

    /**
     * کلیک روی خانهٔ سرنخ (CLUE یا SPLIT_CLUE) — قاعدهٔ v1.9 کاربر:
     * پنجرهٔ سؤالِ وسطِ صفحه حذف شد؛ به‌جای آن «نوارِ سؤال» همیشه در پایینِ صفحه
     * (بالای کیبورد) سؤالِ لاینِ فعال را نشان می‌دهد. کلیک روی سرنخ یعنی انتخابِ لاین:
     *  - تک‌سؤالی: همان لاین انتخاب و کیبورد باز می‌شود.
     *  - دوسؤالی: کلیکِ اول سؤالِ «افقی» و کلیکِ بعدی سؤالِ «عمودی» را نشان می‌دهد (تناوب).
     */
    fun onClueCellClicked(row: Int, col: Int) {
        val puzzle = activePuzzle ?: return
        val cell = puzzle.cellAt(row, col)
        if (!cell.isClueCell) return
        SoundManager.playCellSelect()

        // واژه‌هایی که این خانه، سرنخِ آن‌هاست (دادهٔ وریفای‌شده: ۱ یا ۲ تا)
        val candidates = puzzle.words.filter { it.clueRow == row && it.clueCol == col }
        if (candidates.isEmpty()) return

        val chosen: SharhWord = if (candidates.size == 1) {
            candidates.first()
        } else {
            // دوسؤالی: اولین کلیک → افقی؛ اگر همین حالا افقیِ این خانه فعال است → عمودی (و بالعکس)
            val h = candidates.firstOrNull { it.isHorizontal }
            val v = candidates.firstOrNull { !it.isHorizontal }
            val currentId = activeWord?.id
            when {
                h != null && currentId == h.id -> v ?: h
                v != null && currentId == v.id -> h ?: v
                else -> h ?: candidates.first()
            }
        }

        activeWord = chosen
        activeRow = chosen.cells.first().first      // ابتدای لاین (خانهٔ مجاور سرنخ)
        activeCol = chosen.cells.first().second
        lastDirection = chosen.direction

        // ✨ v2.5: کلیک روی سؤال → نوارِ سؤال جای تبلیغِ همسان در اسلات می‌نشیند
        // (با دکمهٔ «کیبورد» روی نوار یا کلیک روی لاین، کیبورد جای آن می‌نشیند)
        isKeyboardVisible = false
        isQuestionBarVisible = true
    }

    /**
     * v2.5 — دکمهٔ «کیبورد» روی نوارِ سؤال: کیبوردِ دوطبقه «جای» نوارِ سؤال در
     * اسلاتِ ثابتِ پایین می‌نشیند (هر سه پنل هم‌اندازه‌اند و جابه‌جا می‌شوند؛
     * جدول بالای اسلات همیشه هم‌اندازه می‌ماند).
     * بازگشت به سؤال: کلیک دوباره روی خانهٔ سؤال (onClueCellClicked).
     */
    fun showKeyboardFromQuestionBar() {
        if (activeWord != null) {
            isQuestionBarVisible = false
            isKeyboardVisible = true
        }
    }

    /** شمارهٔ جدولِ فعال در فهرست (۱-بنیاد) — برای نمایشِ «جدول ۳» بدونِ لو رفتنِ نام */
    fun currentPuzzleNumber(): Int =
        activePuzzle?.let { p -> SharhPuzzleData.puzzles.indexOfFirst { it.id == p.id } + 1 } ?: 0

    /**
     * وقتی کاربر جدول را اسکرول/جابه‌جا می‌کند، نوارِ سؤال و کیبورد هر دو محو و
     * اسلاتِ پایین به حالتِ عادی (تبلیغِ همسان) برمی‌گردد. از GameScreen/جدول صدا زده می‌شود.
     */
    fun hideKeyboard() {
        if (isKeyboardVisible) isKeyboardVisible = false
        if (isQuestionBarVisible) isQuestionBarVisible = false
    }


    // ───────────────────────── v3.2 — منطق جدول‌های سروری و خرید ─────────────────────────

    /**
     * سینک کاتالوگ از سرور (raw گیت‌هاب → jsDelivr → میرور سرور ایران).
     *  • خودکار: در ورود به صفحهٔ جدول‌ها، حداکثر هر ۱۰ دقیقه یک بار
     *  • دستی: دکمهٔ تازه‌سازی در سربرگِ «جدول‌های جدید»
     * قیمت/SKU/عکس/ویدیو تازه می‌شود؛ وضعیتِ خریدِ کاربر (owned) محفوظ می‌ماند.
     */
    fun syncCatalog(manual: Boolean = false) {
        if (catalogSyncState == "loading") return
        if (!manual && System.currentTimeMillis() - repository.lastSyncTime() < 10 * 60 * 1000L) return
        catalogSyncState = "loading"
        catalogSyncMessage = ""
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = RemoteCatalog.fetchCatalog()
                // وضعیتِ خرید قبلی باید حفظ شود — REPLACE کل ردیف را بازنویسی می‌کند
                val prevById = _remotePuzzles.value.associateBy { it.id }
                val entries = result.entries.map { e ->
                    com.aistudio.sharhdarmatn.data.RemotePuzzleEntity(
                        id = e.id,
                        title = e.title,
                        price = e.price,
                        originalPrice = e.originalPrice,
                        discountPercent = e.discountPercent,
                        sku = e.sku,
                        imageUrl = e.imageUrl,
                        thumbUrl = e.thumbUrl,
                        videoUrl = e.videoUrl,
                        puzzleJson = e.puzzleJson,
                        sortOrder = e.sortOrder,
                        owned = prevById[e.id]?.owned ?: false,
                        purchaseToken = prevById[e.id]?.purchaseToken ?: "",
                        purchasedAt = prevById[e.id]?.purchasedAt ?: 0L
                    )
                }
                repository.replaceRemoteCatalog(entries)
                repository.setBazaarRsaKey(result.rsaPublicKey)
                val layoutJson = RemoteCatalog.layoutToJson(result.layout)
                if (layoutJson.isNotEmpty()) repository.setCatalogLayoutJson(layoutJson)
                // v3.5 — ویدیوهای پنل: فقط وقتی کلید «videos» در کاتالوگ هست جایگزین می‌شود
                // (کاتالوگ قدیمی‌تر که این کلید را ندارد، دست‌نخورده می‌ماند) + دانلود بی‌صدا/حذف کش
                if (result.videos != null) {
                    repository.setVideosJson(RemoteCatalog.videosToJson(result.videos))
                    val appCtx = getApplication<Application>()
                    result.videos.forEach { (pid, vurl) ->
                        if (vurl.isNotBlank()) VideoCache.ensure(appCtx, pid, vurl)
                        else VideoCache.clear(appCtx, pid)
                    }
                }
                repository.setLastSyncTime(System.currentTimeMillis())
                withContext(Dispatchers.Main) {
                    if (result.layout != null) catalogLayout = result.layout
                    if (result.videos != null) videoOverrides = result.videos
                    remotePuzzleCache.clear()
                    lastCatalogSyncTime = repository.lastSyncTime()
                    catalogSyncState = "ok"
                    catalogSyncMessage = "همگام‌سازی شد — ${entries.size} جدول از سرور"
                    // کلید RSA (اگر در پنل تنظیم شده) ممکن است عوض شده باشد
                    CatalogBilling.ensureConfigured(getApplication())
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // اگر از قبل جدولِ ذخیره‌شده داریم، حالت «ok» با پیامِ خطا می‌ماند تا لیست خالی نشود
                    catalogSyncState = if (_remotePuzzles.value.isEmpty()) "error" else "ok"
                    catalogSyncMessage = "سینک ناموفق: ${e.message ?: "خطای شبکه"}"
                }
            }
        }
    }

    /** باز بودن قفل جدول سروری: خریده باشد یا رایگان باشد */
    fun isRemoteUnlocked(entity: RemotePuzzleEntity): Boolean =
        entity.owned || entity.price == 0

    fun requestPurchase(entity: RemotePuzzleEntity) {
        if (!isRemoteUnlocked(entity)) showBuyDialogFor = entity
    }

    fun dismissBuyDialog() {
        showBuyDialogFor = null
    }

    /** شروع خرید از مایکت — از دیالوگ خرید (اکتیویتی برای activityResultRegistry) */
    fun confirmPurchase(entity: RemotePuzzleEntity, activity: androidx.activity.ComponentActivity) {
        if (entity.sku.isBlank()) {
            catalogSyncState = "error"
            catalogSyncMessage = "این جدول هنوز شناسهٔ خرید (SKU) ندارد — در پنل مقدار sku را تنظیم کنید"
            return
        }
        showBuyDialogFor = null
        catalogSyncState = "loading"
        catalogSyncMessage = ""
        CatalogBilling.purchase(
            activity = activity,
            productId = entity.sku,
            payload = entity.id
        ) { result ->
            when (result) {
                is CatalogBilling.BillingResult.Success -> {
                    viewModelScope.launch {
                        repository.markRemoteOwned(entity.id, result.purchaseToken)
                    }
                    catalogSyncState = "ok"
                    catalogSyncMessage = "خرید انجام شد — جدول باز شد؛ خوش بگذره!"
                }
                is CatalogBilling.BillingResult.Canceled -> {
                    catalogSyncState = "ok"
                    catalogSyncMessage = "خرید لغو شد"
                }
                is CatalogBilling.BillingResult.Failed -> {
                    catalogSyncState = "error"
                    catalogSyncMessage = result.message
                }
            }
        }
    }

    /** بازیابی خریدها بعد از نصبِ دوبارهٔ اپ یا تعویض گوشی */
    fun restorePurchases() {
        catalogSyncState = "loading"
        CatalogBilling.restore(
            onOwned = { pairs ->
                viewModelScope.launch {
                    pairs.forEach { (sku, token) ->
                        repository.markRemoteOwnedBySku(sku, token)
                    }
                    catalogSyncState = "ok"
                    catalogSyncMessage = if (pairs.isEmpty()) "خریدِ قبلی‌ای پیدا نشد" else "خریدها بازیابی شد"
                }
            },
            onFailed = { msg ->
                catalogSyncState = "error"
                catalogSyncMessage = msg
            }
        )
    }

    /** پارس JSON جدولِ سروری به SharhPuzzle — با کش تا سینک بعدی */
    private fun parseRemote(entity: RemotePuzzleEntity): SharhPuzzle? {
        remotePuzzleCache[entity.id]?.let { return it }
        return try {
            val parsed = RemoteCatalog.sharhPuzzleFromJsonText(entity.puzzleJson)
            val withPhoto = if (entity.imageUrl.isNotBlank()) parsed.copy(photoUrl = entity.imageUrl) else parsed
            val finalPuzzle = if (entity.videoUrl.isNotBlank()) withPhoto.copy(videoUrl = entity.videoUrl) else withPhoto
            remotePuzzleCache[entity.id] = finalPuzzle
            finalPuzzle
        } catch (e: Exception) {
            null
        }
    }

    /** شروع یک جدول سروری — اگر قفل باشد دیالوگِ خرید باز می‌شود */
    fun startRemotePuzzle(entity: RemotePuzzleEntity) {
        if (!isRemoteUnlocked(entity)) {
            showBuyDialogFor = entity
            return
        }
        val puzzle = parseRemote(entity)
        if (puzzle == null) {
            catalogSyncState = "error"
            catalogSyncMessage = "دادهٔ جدول «${entity.title}» معتبر نیست — در پنل بررسی شود (id: ${entity.id})"
            return
        }
        startPuzzle(puzzle)
    }

    /** یافتن جدول با id — داخلی یا سروری (برای «ادامهٔ جدول» صفحهٔ اول) */
    fun getPuzzleByIdAny(id: String): SharhPuzzle? {
        SharhPuzzleData.puzzles.firstOrNull { it.id == id }?.let { return it }
        val entity = _remotePuzzles.value.firstOrNull { it.id == id } ?: return null
        return parseRemote(entity)
    }

    /** برچسب جدول فعال: «جدول ۳» برای داخلی، عنوانِ خودش برای سروری */
    fun activePuzzleLabel(): String {
        val p = activePuzzle ?: return "جدول"
        val idx = SharhPuzzleData.puzzles.indexOfFirst { it.id == p.id }
        return if (idx >= 0) "جدول ${(idx + 1).toString().toPersianDigits()}" else p.title
    }

    // ───────────────────────── ورودی کی‌بورد ─────────────────────────
    fun normalizeCharForComparison(char: Char): Char = normalizePersianChar(char)

    fun onKeyPressed(char: Char) {
        val puzzle = activePuzzle ?: return
        val word = activeWord ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        SoundManager.playType()

        // v2.6 — خانهٔ درستِ حل‌شده (تقاطع / راهنما / تایپ درست قبلی) دیگر تغییر نمی‌کند؛
        // تایپ روی آن حرف را خراب نمی‌کند و مکان‌نما از رویش می‌پرد
        if (isCellCorrect(activeRow, activeCol)) {
            moveToNextCellInWord(word)
            return
        }

        val normalized = normalizeCharForComparison(char)
        val idx = puzzle.flatIndex(activeRow, activeCol)
        val newList = userGridInputs.toMutableList()
        newList[idx] = normalized
        userGridInputs = newList
        saveCurrentProgress()

        if (checkAndHandleCompletion()) return

        // رفتن به خانهٔ بعدیِ همان لاین
        moveToNextCellInWord(word)
    }

    fun onBackspacePressed() {
        val puzzle = activePuzzle ?: return
        val word = activeWord ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        SoundManager.playDelete()

        val idx = puzzle.flatIndex(activeRow, activeCol)
        val newList = userGridInputs.toMutableList()

        // v2.6 — خانهٔ درستِ حل‌شده با بک‌اسپیس هم پاک نمی‌شود؛ فقط مکان‌نما به عقب می‌رود
        if (isCellCorrect(activeRow, activeCol)) {
            val posInWord = word.cells.indexOf(activeRow to activeCol)
            if (posInWord > 0) {
                val (pr, pc) = word.cells[posInWord - 1]
                activeRow = pr
                activeCol = pc
            }
            return
        }

        if (userGridInputs[idx] != ' ') {
            newList[idx] = ' '
            userGridInputs = newList
        } else {
            // برگرد به خانهٔ قبلی لاین و آن را پاک کن — مگر اینکه درستِ حل‌شده باشد
            val posInWord = word.cells.indexOf(activeRow to activeCol)
            if (posInWord > 0) {
                val (pr, pc) = word.cells[posInWord - 1]
                activeRow = pr
                activeCol = pc
                val pidx = puzzle.flatIndex(pr, pc)
                if (!isCellCorrect(pr, pc)) {
                    newList[pidx] = ' '
                    userGridInputs = newList
                }
            }
        }
        saveCurrentProgress()
    }

    private fun moveToNextCellInWord(word: SharhWord) {
        // v2.6 — از خانه‌های درستِ حل‌شدهٔ لاین رد شو و در اولین خانهٔ خالی/غلط توقف کن
        // (خانهٔ آخرِ لاین هم دیگر از آن جلوتر نمی‌رود)
        val posInWord = word.cells.indexOf(activeRow to activeCol)
        var pos = posInWord
        while (pos >= 0 && pos < word.cells.size - 1) {
            pos++
            val (nr, nc) = word.cells[pos]
            activeRow = nr
            activeCol = nc
            if (!isCellCorrect(nr, nc)) return
        }
    }

    // ───────────────────────── وضعیت واژه‌ها ─────────────────────────
    fun isCellCorrect(row: Int, col: Int): Boolean {
        val puzzle = activePuzzle ?: return false
        val cell = puzzle.cellAt(row, col)
        if (cell.type != SharhCellType.ANSWER) return false
        val idx = puzzle.flatIndex(row, col)
        val user = userGridInputs.getOrNull(idx) ?: ' '
        return user != ' ' && normalizeCharForComparison(user) == normalizeCharForComparison(cell.letter)
    }

    fun isWordSolved(word: SharhWord): Boolean {
        val puzzle = activePuzzle ?: return false
        return word.cells.all { (r, c) -> isCellCorrect(r, c) }
    }

    fun countSolvedWords(): Int {
        val puzzle = activePuzzle ?: return 0
        return puzzle.words.count { isWordSolved(it) }
    }

    private fun isGridFullyFilled(): Boolean {
        val puzzle = activePuzzle ?: return false
        for (r in 0 until puzzle.rows) {
            for (c in 0 until puzzle.cols) {
                if (puzzle.cellAt(r, c).type == SharhCellType.ANSWER && userGridInputs[puzzle.flatIndex(r, c)] == ' ') {
                    return false
                }
            }
        }
        return true
    }

    private fun isCompleted(): Boolean {
        val puzzle = activePuzzle ?: return false
        for (r in 0 until puzzle.rows) {
            for (c in 0 until puzzle.cols) {
                val cell = puzzle.cellAt(r, c)
                if (cell.type == SharhCellType.ANSWER) {
                    val u = userGridInputs[puzzle.flatIndex(r, c)]
                    if (u == ' ' || normalizeCharForComparison(u) != normalizeCharForComparison(cell.letter)) {
                        return false
                    }
                }
            }
        }
        return true
    }

    private fun checkAndHandleCompletion(): Boolean {
        if (isCompleted()) {
            stopTimer()
            SoundManager.playSuccess()

            val puzzle = activePuzzle
            if (puzzle != null) {
                val wasCompletedBefore = _allProgress.value[puzzle.id]?.isCompleted == true
                if (!wasCompletedBefore) awardGlobalBonusCoins()
            }

            showCompletedDialog = true
            isKeyboardVisible = false
            isQuestionBarVisible = false
            saveCurrentProgress(completed = true)
            return true
        } else if (isGridFullyFilled()) {
            showIncorrectCompletionDialog = true
        }
        return false
    }

    fun dismissOnboarding() {
        showOnboarding = false
        repository.setShownOnboarding(true)
        SoundManager.playClick()
    }

    fun closeCompletedDialog() {
        showCompletedDialog = false
        SoundManager.playClick()
    }

    fun closeIncorrectCompletionDialog() {
        showIncorrectCompletionDialog = false
        SoundManager.playClick()
    }

    // ───────────────────────── راهنماها (سکه‌ای) ─────────────────────────
    fun useHintRevealLetter() {
        val puzzle = activePuzzle ?: return
        if (activeRow == -1 || activeCol == -1 || isCompleted()) return

        val idx = puzzle.flatIndex(activeRow, activeCol)
        val cell = puzzle.cellAt(activeRow, activeCol)
        if (cell.type != SharhCellType.ANSWER) return

        val isAlreadyCorrect = normalizeCharForComparison(userGridInputs[idx]) == normalizeCharForComparison(cell.letter)
        if (isAlreadyCorrect) {
            hintDialogTitle = "حرف خانهٔ انتخاب‌شده"
            hintDialogContent = "حرف این خانه «${cell.letter}» است (این خانه قبلاً درست پر شده است)."
            showHintResultDialog = true
            return
        }

        val currentCoins = getTotalCoins()
        if (currentCoins < 30) {
            hintDialogTitle = "سکه ناکافی"
            hintDialogContent = "برای آشکار شدن این حرف به ۳۰ سکه نیاز دارید.\nسکه‌های فعلی شما: $currentCoins\n\nبا تکمیل جدول‌ها سکه دریافت کنید."
            showHintResultDialog = true
            return
        }

        val newList = userGridInputs.toMutableList()
        newList[idx] = cell.letter
        userGridInputs = newList
        hintDeductions += 30
        saveCurrentProgress()
        checkAndHandleCompletion()

        hintDialogTitle = "حرف خانه آشکار شد"
        hintDialogContent = "حرف این خانه «${cell.letter}» است."
        showHintResultDialog = true
    }

    fun useHintRevealWord() {
        val puzzle = activePuzzle ?: return
        val word = activeWord ?: return
        if (isCompleted()) return

        val anyNeedsReveal = word.cells.any { (r, c) -> !isCellCorrect(r, c) }
        if (!anyNeedsReveal) {
            hintDialogTitle = "کلمهٔ انتخاب‌شده"
            hintDialogContent = "کلمهٔ این لاین «${word.word}» است (این کلمه قبلاً درست حل شده است)."
            showHintResultDialog = true
            return
        }

        val currentCoins = getTotalCoins()
        if (currentCoins < 100) {
            hintDialogTitle = "سکه ناکافی"
            hintDialogContent = "برای آشکار شدن این کلمه به ۱۰۰ سکه نیاز دارید.\nسکه‌های فعلی شما: $currentCoins\n\nبا تکمیل جدول‌ها سکه دریافت کنید."
            showHintResultDialog = true
            return
        }

        val newList = userGridInputs.toMutableList()
        word.cells.forEach { (r, c) ->
            newList[puzzle.flatIndex(r, c)] = puzzle.cellAt(r, c).letter
        }
        userGridInputs = newList
        hintDeductions += 100
        saveCurrentProgress()
        checkAndHandleCompletion()

        hintDialogTitle = "کلمه آشکار شد"
        hintDialogContent = "کلمهٔ کامل این لاین:\n«${word.word}»"
        showHintResultDialog = true
    }

    fun useHintClearWrong() {
        val puzzle = activePuzzle ?: return
        if (isCompleted()) return

        val currentCoins = getTotalCoins()
        if (currentCoins < 30) {
            hintDialogTitle = "سکه ناکافی"
            hintDialogContent = "برای پاک کردن حروف اشتباه به ۳۰ سکه نیاز دارید.\nسکه‌های فعلی شما: $currentCoins\n\nبا تکمیل جدول‌ها سکه دریافت کنید."
            showHintResultDialog = true
            return
        }

        var clearedAny = false
        val newList = userGridInputs.toMutableList()
        for (r in 0 until puzzle.rows) {
            for (c in 0 until puzzle.cols) {
                val idx = puzzle.flatIndex(r, c)
                val cell = puzzle.cellAt(r, c)
                if (cell.type == SharhCellType.ANSWER && userGridInputs[idx] != ' ' && !isCellCorrect(r, c)) {
                    newList[idx] = ' '
                    clearedAny = true
                }
            }
        }
        if (clearedAny) {
            userGridInputs = newList
            hintDeductions += 30
            saveCurrentProgress()
            hintDialogTitle = "پاک‌سازی انجام شد"
            hintDialogContent = "تمام حروف اشتباه شما از جدول پاک شدند."
            showHintResultDialog = true
        } else {
            hintDialogTitle = "پاک‌سازی جدول"
            hintDialogContent = "هیچ حرف اشتباهی در جدول وجود ندارد."
            showHintResultDialog = true
        }
    }

    // ───────────────────────── امتیاز و ذخیره ─────────────────────────
    fun calculateScore(): Int {
        val solvedWords = countSolvedWords() * 5
        val completionScore = if (isCompleted()) 200 else 0
        return solvedWords + completionScore - hintDeductions
    }

    fun saveCurrentProgress(completed: Boolean = false) {
        val puzzle = activePuzzle ?: return
        val isComp = completed || isCompleted()
        if (isComp) {
            sharedPrefs.edit().remove("last_active_puzzle_id").apply()
        }
        updateScoreFeedback()
        val gridStr = userGridInputs.joinToString("")
        viewModelScope.launch {
            repository.saveProgress(
                puzzleId = puzzle.id,
                userInput = gridStr,
                isCompleted = isComp,
                timeSpentSeconds = timerSeconds,
                score = calculateScore(),
                hintsUsed = hintDeductions
            )
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                timerSeconds++
                if (timerSeconds % 15 == 0L) saveCurrentProgress()
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    // ───────────────────────── تنظیمات ─────────────────────────
    fun toggleSound() {
        isSoundEnabled = !isSoundEnabled
        repository.setSoundEnabled(isSoundEnabled)
        SoundManager.setSoundEnabled(isSoundEnabled)
        if (isSoundEnabled) SoundManager.playClick()
    }

    fun resetAllProgress() {
        viewModelScope.launch {
            repository.clearAllProgress()
            val editor = sharedPrefs.edit()
            editor.remove("last_active_puzzle_id")
            editor.putInt("global_bonus_coins", 200)
            editor.apply()
            globalBonusCoins = 200
            activePuzzle = null
            userGridInputs = emptyList()
            timerSeconds = 0
            hintDeductions = 0
            showCompletedDialog = false
            isKeyboardVisible = false
            isQuestionBarVisible = false
            navigateTo(Screen.PUZZLES)
        }
    }

    // ───────────────────────── سکه‌ها ─────────────────────────

    // ── فروشگاه سکه (پرداخت درون‌برنامه‌ای مایکت — v3.5.2) ──

    fun dismissShopResultDialog() {
        showShopResultDialog = false
    }

    /** اتصال به سرویس پرداخت مایکت (در init و دکمهٔ «تلاش مجدد» فروشگاه) */
    fun connectBilling() {
        if (isBillingConnected || isBillingConnecting) return
        val app = getApplication<Application>()
        if (!MyketBilling.isMyketInstalled(app)) {
            isMyketAvailable = false
            return
        }
        isMyketAvailable = true
        isBillingConnecting = true
        MyketBilling.connect(app) { state ->
            isBillingConnecting = false
            isBillingConnected = state == MyketBilling.ConnectionState.Connected
            if (isBillingConnected) {
                loadSkuPrices()
                restorePurchases(showDialog = false)
            }
        }
    }

    private fun loadSkuPrices() {
        MyketBilling.querySkuPrices(
            productIds = activeProductIds(),
            // v3.2.5 — قیمتِ استور ریالی است؛ همه‌جا به تومان یکدست می‌شود
            // (SKUِ ناتجزیه‌پذیر حذف می‌شود تا UI به پیش‌فرضِ تومانی خودش برگردد)
            onResult = { map ->
                skuPrices = map.mapNotNull { (sku, raw) ->
                    storePriceToToman(raw)?.let { sku to it }
                }.toMap()
            },
            onFailed = { it.printStackTrace() }
        )
    }

    /**
     * خرید یک محصول غیرمصرف‌شدنی (دستهٔ ۱۰تایی یا «باز کردن همهٔ دسته‌ها»)؛
     * consume نمی‌شود تا در نصب دوبارهٔ برنامه با queryPurchases بازیابی شود.
     */
    fun buyProduct(activity: ComponentActivity, productId: String) {
        if (purchaseInFlight) return
        SoundManager.playClick()
        if (!isBillingConnected) {
            // v2.9.1: اتصال برقرار نیست — تلاش برای اتصال + پیام واضح (دکمهٔ خرید نباید بی‌اثر باشد)
            connectBilling()
            shopDialogTitle = "اتصال به مایکت"
            shopDialogContent = "اتصال به پرداخت مایکت برقرار نشد. اینترنت را بررسی کنید و چند لحظه بعد دوباره دکمهٔ خرید را بزنید؛ اگر برنامهٔ مایکت نصب نیست، ابتدا آن را نصب و وارد حساب شوید."
            showShopResultDialog = true
            return
        }
        purchaseInFlight = true
        MyketBilling.purchase(
            activity = activity,
            productId = productId,
            onFlowBegan = { /* صفحهٔ پرداخت مایکت باز شد */ },
            onFlowFailed = { throwable ->
                purchaseInFlight = false
                throwable.printStackTrace()
                shopDialogTitle = "باز کردن مایکت ناموفق بود"
                shopDialogContent = "برنامهٔ مایکت باز نشد؛ مطمئن شوید مایکت نصب و به‌روز است."
                showShopResultDialog = true
            },
            onSuccess = { purchaseInfo ->
                purchaseInFlight = false
                processUnlockPurchase(purchaseInfo, showResult = true)
            },
            onCanceled = {
                purchaseInFlight = false
                shopDialogTitle = "خرید لغو شد"
                shopDialogContent = "پرداخت انجام نشد؛ جدول‌ها باز نشدند."
                showShopResultDialog = true
            },
            onFailed = { throwable ->
                purchaseInFlight = false
                throwable.printStackTrace()
                shopDialogTitle = "خطا در پرداخت"
                shopDialogContent = "مشکلی در فرایند پرداخت پیش آمد. لطفاً دوباره تلاش کنید."
                showShopResultDialog = true
            }
        )
    }

    /** بازیابی همهٔ خریدهای غیرمصرف‌شدنی — مثلاً بعد از نصب دوبارهٔ برنامه */
    fun restorePurchases(showDialog: Boolean = true) {
        if (!isBillingConnected) {
            if (showDialog) connectBilling()
            return
        }
        purchaseInFlight = true
        MyketBilling.queryPurchases(
            onResult = { purchases ->
                purchaseInFlight = false
                val ownedNow = purchases.filter {
                    it.purchaseState == MyketIab.PurchaseState.PURCHASED &&
                        it.productId in activeProductIds()
                }.map { it.productId }.toSet()
                val newOnes = ownedNow - ownedProducts
                if (newOnes.isNotEmpty()) persistOwnedProducts(ownedProducts + newOnes)
                if (showDialog) {
                    if (newOnes.isNotEmpty()) {
                        shopDialogTitle = "بازیابی انجام شد"
                        shopDialogContent = "خریدهای شما بازیابی و فعال شد."
                    } else if (ownedProducts.isNotEmpty()) {
                        shopDialogTitle = "بازیابی خریدها"
                        shopDialogContent = "خریدهای قبلی شما فعال است."
                    } else {
                        shopDialogTitle = "بازیابی خریدها"
                        shopDialogContent = "خرید بازیابی‌نشده‌ای برای این حساب وجود ندارد."
                    }
                    showShopResultDialog = true
                }
            },
            onFailed = { throwable ->
                purchaseInFlight = false
                throwable.printStackTrace()
                if (showDialog) {
                    shopDialogTitle = "بازیابی ناموفق"
                    shopDialogContent = "اتصال به پرداخت مایکت برقرار نشد؛ بعداً دوباره تلاش کنید."
                    showShopResultDialog = true
                }
            }
        )
    }

    /**
     * پردازش رسید خرید: اگر مطابق یکی از محصولات فعال و خرید موفق باشد، به
     * ownedProducts اضافه می‌شود. محصول غیرمصرف‌شدنی است و consume نمی‌شود تا
     * در خریدهای باز باقی بماند و بعداً با queryPurchases بازیابی شود.
     */
    private fun processUnlockPurchase(info: MyketIab.MyketPurchase, showResult: Boolean) {
        if (info.purchaseState == MyketIab.PurchaseState.PURCHASED &&
            info.productId in activeProductIds()
        ) {
            val isNew = info.productId !in ownedProducts
            if (isNew) persistOwnedProducts(ownedProducts + info.productId)
            if (showResult && isNew) {
                val unlockedName = if (info.productId == unlockAllConfig().productId) {
                    "همهٔ دسته‌ها"
                } else {
                    activeBatches().firstOrNull { it.productId == info.productId }?.title ?: "دستهٔ موردنظر"
                }
                shopDialogTitle = "خرید موفق"
                shopDialogContent = "$unlockedName برای شما باز شد. از بازی لذت ببرید!"
                showShopResultDialog = true
            }
        }
    }

    /** ثبت محصولات خریداری‌شده در حافظهٔ محلی */
    private fun persistOwnedProducts(value: Set<String>) {
        ownedProducts = value
        sharedPrefs.edit().putStringSet("owned_products", value).apply()
        // rec223 — هر خرید/بازیابی، فوراً با شناسهٔ مشترک دستگاه روی سرور ثبت می‌شود
        // تا در «چالش شرح در متن» اپ جدول بزرگسال هم باز شود
        runCatching {
            com.aistudio.sharhdarmatn.online.SharhUnlockSync.push(getApplication(), value)
        }
    }

    // ───────────────────────── v3.3.4 — چیدمان سروری لیست‌ها/قیمت‌ها/تخفیف‌ها ─────────────────────────

    private val builtinIds: Set<String> by lazy { SharhPuzzleData.puzzles.map { it.id }.toSet() }

    /** v3.5 — نظر پنل دربارهٔ ویدیوی جدول داخلی: null = پنل نظری ندارد (asset داخلی)؛
     *  "" = صریحاً بدون ویدیو؛ دیگری = آدرس ویدیوی سروری */
    fun serverVideoFor(id: String): String? = videoOverrides[id]

    /** v3.5 — آدرس ویدیوی مؤثرِ جدولِ در حال بازی (پنل، بعد ویدیوی جدولِ سروری) */
    fun activeVideoUrl(): String {
        val p = activePuzzle ?: return ""
        videoOverrides[p.id]?.let { return it }
        return p.videoUrl
    }

    /** دسته‌های فعال: اگر پنل کاتالوگ چیدمان داده باشد از آن، وگرنه چیدمان پیش‌فرض اپ */
    fun activeBatches(): List<MyketBilling.PuzzleBatch> {
        val L = catalogLayout ?: return MyketBilling.puzzleBatches
        val list = L.batches.mapIndexed { i, b ->
            MyketBilling.PuzzleBatch(
                number = if (b.number > 0) b.number else i + 1,
                title = b.title.ifBlank { "دستهٔ ${i + 1}" },
                puzzleIds = b.puzzleIds.filter { it in builtinIds },
                productId = b.productId
            )
        }.filter { it.puzzleIds.isNotEmpty() }
        return if (list.isEmpty()) MyketBilling.puzzleBatches else list
    }

    /** شناسهٔ جدول‌های رایگانِ بالای لیست (از چیدمان سروری، وگرنه پیش‌فرض) */
    fun topFreeIds(): Set<String> {
        val fromLayout = catalogLayout?.freeIds?.filter { it in builtinIds }.orEmpty()
        return if (fromLayout.isNotEmpty()) fromLayout.toSet() else MyketBilling.TOP_FREE_PUZZLE_IDS
    }

    /** قیمت/تخفیف/شناسهٔ خرید دسته از چیدمان سروری (اگر باشد) */
    fun batchConfig(productId: String?): CatalogBatchConfig? =
        catalogLayout?.batches?.firstOrNull { it.productId == productId }

    /** قیمت/تخفیف/شناسهٔ خرید «باز کردن همهٔ دسته‌ها» */
    fun unlockAllConfig(): CatalogBatchConfig =
        catalogLayout?.unlockAll
            ?: CatalogBatchConfig(0, "همهٔ دسته‌ها", MyketBilling.UNLOCK_ALL_PRODUCT_ID, 80000)

    /** همهٔ شناسه‌های محصول فعال (دسته‌ها + باز کردن همه) برای قیمت و بازیابی خرید */
    fun activeProductIds(): List<String> =
        (activeBatches().mapNotNull { it.productId } + unlockAllConfig().productId).distinct()

    /** آیا این دسته باز است؟ (خرید همان دسته یا «باز کردن همهٔ دسته‌ها») */
    fun isBatchUnlocked(batch: MyketBilling.PuzzleBatch): Boolean {
        if (unlockAllConfig().productId in ownedProducts) return true
        return batch.productId != null && batch.productId in ownedProducts
    }

    /** آیا همهٔ دسته‌های دارای محصول باز شده‌اند؟ */
    fun allBatchesOwned(): Boolean {
        if (unlockAllConfig().productId in ownedProducts) return true
        return activeBatches().all { it.productId == null || it.productId in ownedProducts }
    }

    /** تعداد جدول‌های پولی — شاملِ «باز کردن همهٔ دسته‌ها» */
    fun paidPuzzleCount(): Int = activeBatches().sumOf { it.size }

    /** وضعیت قفل جدول شمارهٔ index (۰-مبنا) — جدول‌هایِ رایگان + خریدِ دسته یا «همه» */
    fun isPuzzleLocked(index: Int): Boolean {
        val id = SharhPuzzleData.puzzles.getOrNull(index)?.id ?: return true
        if (id in topFreeIds() || id in MyketBilling.FREE_PUZZLE_IDS) return false
        val batch = activeBatches().firstOrNull { id in it.puzzleIds } ?: return true
        return !isBatchUnlocked(batch)
    }

    /** جایزهٔ تکمیل جدول (+۱۰۰) */
    fun awardGlobalBonusCoins() {
        globalBonusCoins += 100
        sharedPrefs.edit().putInt("global_bonus_coins", globalBonusCoins).apply()
    }

    /** چالش تراویا: درست ۲+، هر دو غلط ۱−، جوایز ۳ نفر اول (همان الگوی جدول بزرگسال) */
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
        val activeSum = if (activePuzzle != null) calculateScore() + hintDeductions else 0
        return savedSum + activeSum + globalBonusCoins
    }

    // ───────────────────────── ادامهٔ بازی نیمه‌تمام ─────────────────────────
    override fun onCleared() {
        super.onCleared()
        stopTimer()
    }
}
