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
 * معماری: کاتالوگ روی سرور خودمان (jadval-mirror) منبعِ حقیقت است و اپ فقط از آن می‌خواند:
 *  • پنلِ مدیریت (server/panel/index.html) با GitHub API جدول/عکس/قیمت/SKU را در آن ذخیره می‌کند
 *  • اپ هنگام ورود به صفحهٔ جدول‌ها کاتالوگ را می‌گیرد (raw.githubusercontent.com و اگر نشد
 *    cdn.jsdelivr.net) و جدول‌های جدید/به‌روزشده را در Room ذخیره می‌کند
 *  • قیمت فقط در کاتالوگ است → تغییرِ قیمت در پنل، بی‌درنگ برای همهٔ کاربران (بدون آپدیت اپ)
 *  • خریدِ جدول‌های پولی با سرویس خرید درون‌برنامه‌ای مایکت (IAB نسخهٔ ۳) انجام می‌شود؛ sku هر جدول در کاتالوگ است
 */

/** نتیجهٔ یک سینکِ موفق کاتالوگ */
data class CatalogSyncResult(
    val entries: List<RemotePuzzleEntry>,
    val rsaPublicKey: String,     // کلید عمومی RSA کافه‌بازار (اختیاری — برای راستی‌آزمایی امضا)
    val updatedAt: String,
    val source: String,           // raw یا jsdelivr
    val skipped: Int,             // تعداد ردیف‌های ناقص که رد شدند
    val layout: CatalogLayout? = null,  // چیدمان سروری لیست‌ها/قیمت‌ها/تخفیف‌ها (از پنل)
    val videos: Map<String, String>? = null
    // ویدیوی جدول‌های داخلی از پنل (v3.5): null = کلید «videos» در کاتالوگ نیست (دست نخورَد)؛
    // "" = پنل صریحاً ویدیو را حذف کرده (و جدول را هم از لیست‌ها برداشته)؛ دیگری = آدرس ویدیو
)

/** یک دستهٔ پولی در چیدمان سروری — قیمت و تخفیف نمایشی + شناسهٔ خرید کافه‌بازار */
data class CatalogBatchConfig(
    val number: Int,
    val title: String,
    val productId: String,
    val price: Int,
    val originalPrice: Int = 0,
    val discountPercent: Int = 0,
    val puzzleIds: List<String> = emptyList()
)

/** چیدمان سروری جدول‌های داخلی: لیست رایگان‌های بالا + دسته‌های پولی + باز کردن همه */
data class CatalogLayout(
    val freeIds: List<String>,
    val batches: List<CatalogBatchConfig>,
    val unlockAll: CatalogBatchConfig
)

/** یک جدولِ کاتالوگ — قبل از ذخیره در Room */
data class RemotePuzzleEntry(
    val id: String,
    val title: String,
    val price: Int,          // تومان — قیمت فروش نهایی؛ صفر یعنی رایگان
    val originalPrice: Int,  // قیمت اصلی قبل از تخفیف (۰ = بدون تخفیف)
    val discountPercent: Int,// درصد تخفیف (۰ = بدون تخفیف)
    val sku: String,         // شناسهٔ محصول پرداخت درون‌برنامه‌ای کافه‌بازار (برای جدول پولی)
    val imageUrl: String,    // عکسِ موضوعی داخل جدول (اختیاری)
    val thumbUrl: String,    // بندانگشتیِ کارت در لیست (اختیاری — fallback به imageUrl)
    val videoUrl: String,    // ویدیوی اختیاری جدول
    val sortOrder: Int,
    val puzzleJson: String   // JSON خودِ جدول (همان شکلِ SharhPuzzle) — برای بازپارس
)

object RemoteCatalog {

    // اپ اصلی — کاتالوگ در ریپوی عمومیِ نسخهٔ مایکت منتشر می‌شود (ریپوی این اپ خصوصی است و
    // raw/jsDelivr از مخزن خصوصی سرو نمی‌شود). پنل مدیریت همان کاتالوگ را برای هر دو اپ تازه می‌کند.
    const val REPO_OWNER = "jaberkh123"
    const val REPO_NAME = "jadval-sharh-dar-matn-myket"
    const val BRANCH = "main"
    const val CATALOG_PATH = "server/catalog.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /** آدرس میرور داخلی (سرور ایران) — برای روزِ اینترنت ملی: کاتالوگ و عکس‌ها از سرور خودمان */
    const val MIRROR_CATALOG_URL = "https://vps.golestanjaber.ir:8091/catalog.json"

    /** کاتالوگ فقط از سرور خودمان (مستقل از گیت‌هاب) خوانده می‌شود. */
    private fun catalogUrls(): List<String> = listOf(
        MIRROR_CATALOG_URL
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
                val price = obj.optInt("price", 0).coerceAtLeast(0)
                var originalPrice = obj.optInt("originalPrice", 0).coerceAtLeast(0)
                var discountPercent = obj.optInt("discountPercent", 0).coerceIn(0, 99)
                // اگر فقط قیمت اصلی آمده بود، درصد تخفیف را خودمان حساب می‌کنیم
                if (price > 0 && originalPrice > price) {
                    if (discountPercent <= 0) {
                        discountPercent = Math.round((originalPrice - price) * 100f / originalPrice)
                            .coerceIn(1, 99)
                    }
                } else {
                    discountPercent = 0
                    originalPrice = 0
                }
                entries.add(
                    RemotePuzzleEntry(
                        id = id,
                        title = obj.optString("title", "جدول").trim(),
                        price = price,
                        originalPrice = originalPrice,
                        discountPercent = discountPercent,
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
        val layout = root.optJSONObject("layout")?.let { parseLayoutObject(it) }
        val videos = root.optJSONObject("videos")?.let { obj ->
            val m = mutableMapOf<String, String>()
            for (key in obj.keys()) m[key] = obj.optString(key, "")
            m
        }
        return CatalogSyncResult(
            entries = entries,
            rsaPublicKey = root.optString("bazaarRsaPublicKey", "").trim(),
            updatedAt = root.optString("updatedAt", ""),
            source = "catalog",
            skipped = skipped,
            layout = layout,
            videos = videos
        )
    }

    /** ذخیرهٔ نقشهٔ ویدیوهای جدول‌های داخلی (کنترل از پنل) به‌صورت JSON */
    fun videosToJson(videos: Map<String, String>?): String {
        if (videos == null) return ""
        val o = JSONObject()
        videos.forEach { (id, url) -> o.put(id, url) }
        return o.toString()
    }

    /** خواندن نقشهٔ ویدیوهای ذخیره‌شده — مقدار "" یعنی پنل ویدیو را حذف کرده است */
    fun parseStoredVideos(text: String): Map<String, String> {
        if (text.isBlank()) return emptyMap()
        return try {
            val o = JSONObject(text)
            val m = mutableMapOf<String, String>()
            for (key in o.keys()) m[key] = o.optString(key, "")
            m
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** پارس چیدمان سروری (لیست رایگان‌ها، دسته‌ها، قیمت‌ها و تخفیف‌ها) */
    fun parseLayoutObject(obj: JSONObject): CatalogLayout? {
        val batchesArr = obj.optJSONArray("batches") ?: return null
        val freeArr = obj.optJSONArray("freeIds") ?: JSONArray()
        val freeIds = mutableListOf<String>()
        for (i in 0 until freeArr.length()) {
            val id = freeArr.optString(i, "").trim()
            if (id.isNotEmpty()) freeIds.add(id)
        }
        val batches = mutableListOf<CatalogBatchConfig>()
        for (i in 0 until batchesArr.length()) {
            val b = batchesArr.optJSONObject(i) ?: continue
            val ids = mutableListOf<String>()
            b.optJSONArray("puzzleIds")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val id = arr.optString(j, "").trim()
                    if (id.isNotEmpty()) ids.add(id)
                }
            }
            batches.add(
                CatalogBatchConfig(
                    number = b.optInt("number", i + 1),
                    title = b.optString("title", "دستهٔ ${i + 1}").trim(),
                    productId = b.optString("productId", "").trim(),
                    price = b.optInt("price", 0).coerceAtLeast(0),
                    originalPrice = b.optInt("originalPrice", 0).coerceAtLeast(0),
                    discountPercent = b.optInt("discountPercent", 0).coerceIn(0, 99),
                    puzzleIds = ids
                )
            )
        }
        if (batches.isEmpty()) return null
        val allObj = obj.optJSONObject("unlockAll") ?: JSONObject()
        val unlockAll = CatalogBatchConfig(
            number = 0,
            title = "همهٔ دسته‌ها",
            productId = allObj.optString("productId", "haftad").trim().ifEmpty { "haftad" },
            price = allObj.optInt("price", 80000).coerceAtLeast(0),
            originalPrice = allObj.optInt("originalPrice", 0).coerceAtLeast(0),
            discountPercent = allObj.optInt("discountPercent", 0).coerceIn(0, 99)
        )
        return CatalogLayout(freeIds = freeIds, batches = batches, unlockAll = unlockAll)
    }

    /** ذخیرهٔ چیدمان در حافظهٔ محلی به‌صورت JSON */
    fun layoutToJson(layout: CatalogLayout?): String {
        if (layout == null) return ""
        val root = JSONObject()
        root.put("freeIds", JSONArray(layout.freeIds))
        val batches = JSONArray()
        layout.batches.forEach { b ->
            val o = JSONObject()
            o.put("number", b.number)
            o.put("title", b.title)
            o.put("productId", b.productId)
            o.put("price", b.price)
            o.put("originalPrice", b.originalPrice)
            o.put("discountPercent", b.discountPercent)
            o.put("puzzleIds", JSONArray(b.puzzleIds))
            batches.put(o)
        }
        root.put("batches", batches)
        val a = JSONObject()
        a.put("number", layout.unlockAll.number)
        a.put("title", layout.unlockAll.title)
        a.put("productId", layout.unlockAll.productId)
        a.put("price", layout.unlockAll.price)
        a.put("originalPrice", layout.unlockAll.originalPrice)
        a.put("discountPercent", layout.unlockAll.discountPercent)
        a.put("puzzleIds", JSONArray(layout.unlockAll.puzzleIds))
        root.put("unlockAll", a)
        return root.toString()
    }

    /** خواندن چیدمان ذخیره‌شده در حافظهٔ محلی */
    fun parseStoredLayout(text: String): CatalogLayout? {
        if (text.isBlank()) return null
        return try { parseLayoutObject(JSONObject(text)) } catch (e: Exception) { null }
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
