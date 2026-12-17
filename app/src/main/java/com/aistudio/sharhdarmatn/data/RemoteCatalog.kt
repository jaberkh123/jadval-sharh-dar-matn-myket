package com.aistudio.sharhdarmatn.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * v2.7 — قابلیت «جدول‌های سروری»: افزودن جدول جدید بدون آپدیتِ اپ.
 *
 * معماری: فایل `server/catalog.json` در همین ریپوی گیت‌هاب، منبعِ حقیقت است:
 *  • پنلِ مدیریت (روی سرور: http://193.242.208.65:8090) با GitHub API جدول/عکس/قیمت/SKU را در آن ذخیره می‌کند
 *  • اپ هنگام ورود به صفحهٔ جدول‌ها کاتالوگ را می‌گیرد (raw.githubusercontent.com و اگر نشد
 *    cdn.jsdelivr.net و اگر نشد میرور داخلیِ سرور ایران: vps.golestanjaber.ir:8091) و جدول‌های
 *    جدید/به‌روزشده را در Room ذخیره می‌کند
 *  • قیمت فقط در کاتالوگ است → تغییرِ قیمت در پنل، بی‌درنگ برای همهٔ کاربران (بدون آپدیت اپ)
 *  • خریدِ جدول‌های پولی با SDK رسمیِ کافه‌بازار (Poolakey) انجام می‌شود؛ sku هر جدول در کاتالوگ است
 */

/** نتیجهٔ یک سینکِ موفق کاتالوگ */
data class CatalogSyncResult(
    val entries: List<RemotePuzzleEntry>,
    val rsaPublicKey: String,     // کلید عمومی RSA کافه‌بازار (اختیاری — برای راستی‌آزمایی امضا)
    val updatedAt: String,
    val source: String,           // raw یا jsdelivr
    val skipped: Int              // تعداد ردیف‌های ناقص که رد شدند
)

/** یک جدولِ کاتالوگ — قبل از ذخیره در Room */
data class RemotePuzzleEntry(
    val id: String,
    val title: String,
    val price: Int,          // تومان — صفر یعنی رایگان
    val sku: String,         // شناسهٔ محصول پرداخت درون‌برنامه‌ای کافه‌بازار (برای جدول پولی)
    val imageUrl: String,    // عکسِ موضوعی داخل جدول (اختیاری)
    val thumbUrl: String,    // بندانگشتیِ کارت در لیست (اختیاری — fallback به imageUrl)
    val videoUrl: String,    // ویدیوی اختیاری جدول
    val sortOrder: Int,
    val puzzleJson: String   // JSON خودِ جدول (همان شکلِ SharhPuzzle) — برای بازپارس
)

object RemoteCatalog {

    // v2.7 — منبعِ محتوای پویا: فایل‌های server/ در همین ریپو؛ مسیرها ثابت‌اند
    const val REPO_OWNER = "jaberkh123"
    const val REPO_NAME = "jadval-sharh-dar-matn-myket"
    const val BRANCH = "main"
    const val CATALOG_PATH = "server/catalog.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /**
     * آدرس‌های کاندید کاتالوگ به ترتیب اولویت — اولی که 200 برگرداند برنده است.
     * سومی «میرور داخلی» است (سرویس jadval-mirror روی سرور ایران — پنل هم می‌تواند مستقیم در آن
     * منتشر کند): اگر گیت‌هاب برای کاربر باز نباشد (مثلاً اینترنت ملی)، کاتالوگ از همین‌جا می‌آید و
     * عکس‌های داخل آن کاتالوگ هم به همین سرور بازنویسی شده‌اند (پس عکس/بندانگشتی هم داخلی است).
     */
    private fun catalogUrls(): List<String> = listOf(
        "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/$BRANCH/$CATALOG_PATH",
        "https://cdn.jsdelivr.net/gh/$REPO_OWNER/$REPO_NAME@$BRANCH/$CATALOG_PATH",
        "https://vps.golestanjaber.ir:8091/catalog.json"
    )

    /**
     * واکشی + پارس کاتالوگ — فقط از ترد پس‌زمینه صدا زده شود.
     * @throws IOException اگر همهٔ منابع شکست خوردند
     */
    fun fetchCatalog(): CatalogSyncResult {
        val errors = mutableListOf<String>()
        for (url in catalogUrls()) {
            try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        errors.add("$url → HTTP ${response.code}")
                        return@use
                    }
                    val body = response.body?.string() ?: throw IOException("$url → بدنهٔ خالی")
                    return parseCatalog(body)
                }
            } catch (e: Exception) {
                errors.add("$url → ${e.message ?: e.javaClass.simpleName}")
            }
        }
        throw IOException("دریافت کاتالوگ ناموفق بود:\n" + errors.joinToString("\n"))
    }

    /** پارس متنِ کاتالوگ → فهرست جدول‌ها + کلید RSA بازار */
    fun parseCatalog(text: String): CatalogSyncResult {
        val root = JSONObject(text)
        val arr = root.optJSONArray("puzzles") ?: JSONArray()
        val entries = mutableListOf<RemotePuzzleEntry>()
        var skipped = 0
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "").trim()
                val puzzleObj = obj.optJSONObject("puzzle")
                if (id.isEmpty() || puzzleObj == null) { skipped++; continue }
                entries.add(
                    RemotePuzzleEntry(
                        id = id,
                        title = obj.optString("title", "جدول").trim(),
                        price = obj.optInt("price", 0).coerceAtLeast(0),
                        sku = obj.optString("sku", "").trim(),
                        imageUrl = obj.optString("imageUrl", "").trim(),
                        thumbUrl = obj.optString("thumbUrl", "").trim(),
                        videoUrl = obj.optString("videoUrl", "").trim(),
                        sortOrder = obj.optInt("order", i + 1),
                        puzzleJson = puzzleObj.toString()
                    )
                )
            } catch (e: Exception) {
                skipped++
            }
        }
        return CatalogSyncResult(
            entries = entries,
            rsaPublicKey = root.optString("bazaarRsaPublicKey", "").trim(),
            updatedAt = root.optString("updatedAt", ""),
            source = "catalog",
            skipped = skipped
        )
    }

    /** بازپارسِ جدول از JSON ذخیره‌شده در دیتابیس */
    fun sharhPuzzleFromJsonText(jsonText: String): SharhPuzzle =
        parsePuzzleObject(JSONObject(jsonText))

    /** پارسر JSON جدول — همان شکلِ فیلدهای SharhPuzzle با مقادیر پیش‌فرضِ امن */
    private fun parsePuzzleObject(obj: JSONObject): SharhPuzzle {
        val rows = obj.getInt("rows")
        val cols = obj.getInt("cols")
        require(rows > 0 && cols > 0) { "ابعاد نامعتبر" }

        val gridArr = obj.getJSONArray("grid")
        require(gridArr.length() == rows) { "تعداد ردیف‌های grid با rows نمی‌خواند" }
        val grid = mutableListOf<List<SharhCell>>()
        for (r in 0 until gridArr.length()) {
            val rowArr = gridArr.getJSONArray(r)
            val row = mutableListOf<SharhCell>()
            for (c in 0 until rowArr.length()) {
                row.add(parseCell(rowArr.getJSONObject(c)))
            }
            grid.add(row)
        }

        val wordsArr = obj.getJSONArray("words")
        val words = mutableListOf<SharhWord>()
        for (i in 0 until wordsArr.length()) {
            val w = wordsArr.getJSONObject(i)
            val cellsArr = w.getJSONArray("cells")
            val cells = mutableListOf<Pair<Int, Int>>()
            for (j in 0 until cellsArr.length()) {
                val pair = cellsArr.getJSONArray(j)
                cells.add(pair.getInt(0) to pair.getInt(1))
            }
            words.add(
                SharhWord(
                    id = w.getInt("id"),
                    direction = w.optString("direction", "LEFT"),
                    clueRow = w.getInt("clueRow"),
                    clueCol = w.getInt("clueCol"),
                    cells = cells,
                    word = w.getString("word"),
                    clue = w.optString("clue", ""),
                    isPhoto = w.optBoolean("isPhoto", false)
                )
            )
        }

        val rectArr = obj.optJSONArray("photoRect")
        val rect: IntArray =
            if (rectArr != null && rectArr.length() == 4)
                intArrayOf(rectArr.getInt(0), rectArr.getInt(1), rectArr.getInt(2), rectArr.getInt(3))
            else intArrayOf()

        return SharhPuzzle(
            id = obj.getString("id"),
            title = obj.optString("title", ""),
            rows = rows,
            cols = cols,
            grid = grid,
            words = words,
            photoResName = obj.optString("photoResName", ""),
            photoRect = rect,
            photoUrl = obj.optString("photoUrl", ""),
            videoUrl = obj.optString("videoUrl", "")
        )
    }

    private fun parseCell(c: JSONObject): SharhCell {
        // نوع ناشناخته → BLOCK (امن‌ترین حالت برای نمایش)؛ پنل هنگام ذخیره اعتبارسنجی می‌کند
        val type = try {
            SharhCellType.valueOf(c.optString("type", "BLOCK").uppercase())
        } catch (e: Exception) {
            SharhCellType.BLOCK
        }
        val letter = c.optString("letter", " ").take(1).firstOrNull() ?: ' '
        return SharhCell(
            type = type,
            letter = letter,
            clueH = c.optString("clueH", ""),
            clueV = c.optString("clueV", ""),
            hasArrowH = c.optBoolean("hasArrowH", false),
            hasArrowV = c.optBoolean("hasArrowV", false)
        )
    }
}
