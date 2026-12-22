package com.aistudio.sharhdarmatn.online

data class Clue(
    val number: Int,
    val answer: String,
    val clueText: String,
    val category: String,
    val direction: String, // "across" or "down"
    val startRow: Int,
    val startCol: Int,
    val length: Int
)

data class Puzzle(
    val id: String,
    val title: String,
    val difficulty: String, // "آسان" | "متوسط" | "سخت" | "سوپر سخت" | "English"
    val rows: Int = 10,
    val cols: Int = 10,
    val gridSolutions: List<String>,
    val acrossClues: List<Clue>,
    val downClues: List<Clue>,
    /** جهت کلمات افقی: true = فارسی (راست‌به‌چپ)، false = انگلیسی (چپ‌به‌راست) */
    val rtl: Boolean = true
) {
    fun getCellNumbers(): List<Int> {
        val numbers = MutableList(rows * cols) { 0 }
        for (clue in acrossClues) {
            val index = clue.startRow * cols + clue.startCol
            if (index in numbers.indices) {
                numbers[index] = clue.number
            }
        }
        for (clue in downClues) {
            val index = clue.startRow * cols + clue.startCol
            if (index in numbers.indices) {
                numbers[index] = clue.number
            }
        }
        return numbers
    }
}


/**
 * استاب دادهٔ محلی — نسخهٔ شرح بانک استاندارد محلی ندارد؛ جدول‌های دوئل فقط
 * از سرور می‌آیند (pendingPuzzle در DuelManager). توابع تنهاییِ موتور
 * استاندارد با این استاب بی‌اثر ولی سالم‌اند.
 */
object PuzzleData {
    val puzzlesList: List<Puzzle> = emptyList()

    fun getPuzzleById(id: String): Puzzle? = puzzlesList.firstOrNull { it.id == id }
}

/** استاب دسته‌بندی — بانک استاندارد محلی نداریم؛ همیشه null */
object PuzzleCategories {
    fun mainCategoryForPuzzle(p: Puzzle): String? = null
    fun seriesLevelForPuzzle(p: Puzzle): String? = null

    /** استاب — بانک استاندارد محلی نداریم؛ هیچ زیرگروهی وجود ندارد */
    fun getSubGroups(series: String, level: String): List<List<String>> = emptyList()
}
