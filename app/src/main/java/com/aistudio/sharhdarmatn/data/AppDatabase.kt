package com.aistudio.sharhdarmatn.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PuzzleProgressEntity::class, RemotePuzzleEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun puzzleDao(): PuzzleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v2.7 — مایگریشن 1→2: فقط «افزودنِ جدولِ جدید» remote_puzzles است.
         * جدولِ پیشرفتِ کاربر (puzzle_progress) دست‌نخورده می‌ماند — هیچ داده‌ای پاک نمی‌شود.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `remote_puzzles` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `price` INTEGER NOT NULL,
                        `sku` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `thumbUrl` TEXT NOT NULL,
                        `videoUrl` TEXT NOT NULL,
                        `puzzleJson` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `owned` INTEGER NOT NULL,
                        `purchaseToken` TEXT NOT NULL,
                        `purchasedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * v3.3.4 — مایگریشن 2→3: افزودن ستون‌های تخفیف (قیمت اصلی و درصد تخفیف)
         * به remote_puzzles؛ دادهٔ خرید و پیشرفت دست‌نخورده می‌ماند.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `remote_puzzles` ADD COLUMN `originalPrice` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `remote_puzzles` ADD COLUMN `discountPercent` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sharh_dm_database_v1"
                )
                // ⚠️ NO fallbackToDestructiveMigration() — it would silently WIPE all user
                // progress on any future schema version bump. If the schema ever changes,
                // write a proper Migration() instead. Keep the DB name stable across updates.
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
