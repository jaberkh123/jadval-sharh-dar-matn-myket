package com.aistudio.sharhdarmatn.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PuzzleRepository(private val context: Context, private val puzzleDao: PuzzleDao) {

    val allProgress: Flow<List<PuzzleProgressEntity>> = puzzleDao.getAllPuzzleProgress()

    fun getPuzzleProgress(puzzleId: String): Flow<PuzzleProgressEntity?> {
        return puzzleDao.getPuzzleProgress(puzzleId)
    }

    suspend fun saveProgress(
        puzzleId: String,
        userInput: String,
        isCompleted: Boolean,
        timeSpentSeconds: Long,
        score: Int,
        hintsUsed: Int
    ) {
        val entity = PuzzleProgressEntity(
            id = puzzleId,
            userInput = userInput,
            isCompleted = isCompleted,
            timeSpentSeconds = timeSpentSeconds,
            score = score,
            hintsUsed = hintsUsed,
            lastPlayedTime = System.currentTimeMillis()
        )
        puzzleDao.insertOrUpdate(entity)
    }

    suspend fun clearAllProgress() {
        puzzleDao.clearAllProgress()
    }

    // Shared preferences for setting state
    private val prefs = context.getSharedPreferences("sharh_dm_prefs", Context.MODE_PRIVATE)

    fun isInstantCheckEnabled(): Boolean = prefs.getBoolean("instant_check", true)
    fun setInstantCheckEnabled(enabled: Boolean) = prefs.edit().putBoolean("instant_check", enabled).apply()

    fun isSoundEnabled(): Boolean = prefs.getBoolean("sound_enabled", true)
    fun setSoundEnabled(enabled: Boolean) = prefs.edit().putBoolean("sound_enabled", enabled).apply()

    fun isDarkModeEnabled(): Boolean = prefs.getBoolean("dark_mode", false)
    fun setDarkModeEnabled(enabled: Boolean) = prefs.edit().putBoolean("dark_mode", enabled).apply()

    fun getClueFontSize(): Float = prefs.getFloat("clue_font_size", 16f)
    fun setClueFontSize(size: Float) = prefs.edit().putFloat("clue_font_size", size).apply()

    fun hasShownOnboarding(): Boolean = prefs.getBoolean("shown_onboarding", false)
    fun setShownOnboarding(shown: Boolean) = prefs.edit().putBoolean("shown_onboarding", shown).apply()

    // ─────────────── v2.7 — جدول‌های سروری ───────────────

    val remotePuzzles: Flow<List<RemotePuzzleEntity>> = puzzleDao.getAllRemotePuzzles()

    suspend fun getRemotePuzzleOnce(id: String): RemotePuzzleEntity? = puzzleDao.getRemotePuzzle(id)

    /** جایگزینی کامل کاتالوگ در دیتابیس (قیمت‌ها تازه می‌شوند، owned محفوظ می‌ماند
     *  چون REPLACE فقط کلیدهای مشترک را بازنویسی می‌کند و owned از ردیفِ قبلی...)
     *  ⚠️ دقت: REPLACE کل ردیف را با ردیفِ جدید عوض می‌کند؛ پس owned را پیش از درج
     *  از ردیف قبلی می‌خوانیم — در PuzzleViewModel.syncCatalog انجام می‌شود. */
    suspend fun replaceRemoteCatalog(entries: List<RemotePuzzleEntity>) {
        puzzleDao.insertRemotePuzzles(entries)
        puzzleDao.deleteRemotePuzzlesNotIn(entries.map { it.id })
    }

    suspend fun markRemoteOwned(id: String, token: String) =
        puzzleDao.markRemoteOwned(id, token, System.currentTimeMillis())

    suspend fun markRemoteOwnedBySku(sku: String, token: String) =
        puzzleDao.markRemoteOwnedBySku(sku, token, System.currentTimeMillis())

    fun lastSyncTime(): Long = prefs.getLong("catalog_last_sync", 0L)
    fun setLastSyncTime(t: Long) = prefs.edit().putLong("catalog_last_sync", t).apply()

    // ─────────────── v3.3.4 — چیدمان سروری لیست‌ها/قیمت‌ها/تخفیف‌ها ───────────────

    fun catalogLayoutJson(): String = prefs.getString("catalog_layout", "") ?: ""
    fun setCatalogLayoutJson(json: String) = prefs.edit().putString("catalog_layout", json).apply()

    // ─────────────── v3.5 — ویدیوهای جدول‌های داخلی (کنترل از پنل) ───────────────

    fun videosJson(): String = prefs.getString("catalog_videos", "") ?: ""
    fun setVideosJson(json: String) = prefs.edit().putString("catalog_videos", json).apply()

    /** کلید عمومی RSA استور (بازار/مایکت) — از کاتالوگ می‌آید؛ دیگر استفاده نمی‌شود (کلید مایکت ثابت است) */
    fun bazaarRsaKey(): String = prefs.getString("bazaar_rsa_key", "") ?: ""
    fun setBazaarRsaKey(key: String) = prefs.edit().putString("bazaar_rsa_key", key).apply()
}
