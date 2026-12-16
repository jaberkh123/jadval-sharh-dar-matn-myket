package com.aistudio.sharhdarmatn.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PuzzleDao {
    @Query("SELECT * FROM puzzle_progress WHERE id = :id")
    fun getPuzzleProgress(id: String): Flow<PuzzleProgressEntity?>

    @Query("SELECT * FROM puzzle_progress")
    fun getAllPuzzleProgress(): Flow<List<PuzzleProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(progress: PuzzleProgressEntity)

    @Query("DELETE FROM puzzle_progress")
    suspend fun clearAllProgress()

    // ─────────────── v2.7 — جدول‌های سروری ───────────────

    @Query("SELECT * FROM remote_puzzles ORDER BY sortOrder ASC, id ASC")
    fun getAllRemotePuzzles(): Flow<List<RemotePuzzleEntity>>

    @Query("SELECT * FROM remote_puzzles WHERE id = :id")
    suspend fun getRemotePuzzle(id: String): RemotePuzzleEntity?

    @Query("SELECT COUNT(*) FROM remote_puzzles")
    suspend fun remotePuzzleCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRemotePuzzles(puzzles: List<RemotePuzzleEntity>)

    /** جدول‌هایی که از کاتالوگ حذف شده‌اند را از دیتابیس هم پاک کن */
    @Query("DELETE FROM remote_puzzles WHERE id NOT IN (:keepIds)")
    suspend fun deleteRemotePuzzlesNotIn(keepIds: List<String>)

    /** خرید موفق — توجه: owned را هیچ‌وقت به false برنمی‌گردانیم (خرید ماندگار است) */
    @Query("UPDATE remote_puzzles SET owned = 1, purchaseToken = :token, purchasedAt = :time WHERE id = :id")
    suspend fun markRemoteOwned(id: String, token: String, time: Long)

    /** بازیابی خریدها: هر SKU از کافه‌بازار، همهٔ جدول‌های همان SKU را باز می‌کند */
    @Query("UPDATE remote_puzzles SET owned = 1, purchaseToken = :token, purchasedAt = :time WHERE sku = :sku AND owned = 0")
    suspend fun markRemoteOwnedBySku(sku: String, token: String, time: Long)
}
