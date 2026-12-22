package com.aistudio.sharhdarmatn.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "puzzle_progress")
data class PuzzleProgressEntity(
    @PrimaryKey val id: String,
    val userInput: String, // 100 characters representing the 10x10 grid (space for empty)
    val isCompleted: Boolean,
    val timeSpentSeconds: Long,
    val score: Int,
    val hintsUsed: Int,
    val lastPlayedTime: Long = System.currentTimeMillis()
)

/**
 * v2.7 — جدول‌های سروری («شرح در متن» بدون آپدیت اپ):
 * محتوای هر جدول به‌صورت JSON خام نگه داشته می‌شود و هنگام بازی به SharhPuzzle پارس می‌شود.
 * قیمت/SKU هم فقط این‌جاست؛ هر سینک از کاتالوگِ پنل، قیمت‌ها را تازه می‌کند ولی
 * وضعیتِ «owned» (خریدِ انجام‌شده) کاربر همیشه محفوظ می‌ماند.
 */
@Entity(tableName = "remote_puzzles")
data class RemotePuzzleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val price: Int,          // تومان — قیمت فروش نهایی؛ صفر یعنی رایگان
    val originalPrice: Int = 0,   // قیمت اصلی قبل از تخفیف (۰ = بدون تخفیف)
    val discountPercent: Int = 0, // درصد تخفیف نمایشی (۰ = بدون تخفیف)
    val sku: String,         // شناسهٔ محصول پرداخت درون‌برنامه‌ای کافه‌بازار (برای جدول پولی)
    val imageUrl: String,    // عکسِ موضوعی داخل جدول (اختیاری)
    val thumbUrl: String,    // بندانگشتی کارت در لیست (اختیاری — fallback به imageUrl)
    val videoUrl: String,    // ویدیوی اختیاری جدول
    val puzzleJson: String,  // JSON خودِ جدول (همان شکل SharhPuzzle)
    val sortOrder: Int,
    val owned: Boolean = false,
    val purchaseToken: String = "",
    val purchasedAt: Long = 0L
)
