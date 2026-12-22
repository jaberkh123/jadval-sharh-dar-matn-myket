package com.aistudio.sharhdarmatn.ui

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * موتورهای جدید چالش (rec155) — هر دو «داده‌محور» هستند: محتوا و رفتار از payload سرور می‌آید.
 *
 *  ① grid_select — شبکهٔ حروف/واژه‌یاب: سطرها، ستون‌ها، حروف و واژه‌ها همه از سرور؛
 *     اگر `letters` نیامد خودِ اپ شبکه را می‌سازد (پس پنل فقط «واژه‌ها» را می‌نویسد).
 *     پاسخ = لیست واژه‌های پیدا‌شده → سرور عیناً با words مقایسه می‌کند (ضدتقلب).
 *
 *  ② web — میزبان WebView ایزوله برای بازی‌هایی که کدشان فقط روی سرور است:
 *     فقط https و دامنهٔ خودی لود می‌شود؛ دسترسی فایل خاموش؛ پل فقط دو تابع
 *     `Bridge.submit(pasokh)` و `Bridge.close()`؛ payload پله بعد از لود به صفحه
 *     داده می‌شود: `window.__stage__(obj)`.

 * قرارداد صفحهٔ بازی وب (نمونه):
 *   <script>
 *     window.__stage__ = function(data){ ... };          // payload پله
 *     function send(ans){ Bridge.submit(typeof ans==="string" ? ans : JSON.stringify(ans)); }
 *   </script>
 */

// ─────────────────────────────── ۱) grid_select ───────────────────────────────

private val PERSIAN_LETTERS = "ابپتثجچحخدذرزژسشصضطظعغفقکگلمنوهی"

/** نرمال‌سازی واژه برای مقایسه (نیم‌فاصله/فاصله/بزرگی). همین منطق در سرور هست. */
private fun normWord(s: String): String =
    s.replace('\u200c', ' ').trim().lowercase().replace(Regex("\\s+"), " ")

private fun cleanWord(s: String): String = s.replace(Regex("\\s+"), "").trim()

/** جای‌گذاری یک واژه در خط مستقیم (۸ جهت) بدون تداخل با حروف متفاوت. */
private fun placeWord(g: Array<Array<String?>>, word: String): Boolean {
    val rows = g.size
    val cols = g[0].size
    if (word.isEmpty()) return true
    repeat(80) {
        val dr = Random.nextInt(-1, 2)
        val dc = Random.nextInt(-1, 2)
        if (dr == 0 && dc == 0) return@repeat
        val r0 = Random.nextInt(rows)
        val c0 = Random.nextInt(cols)
        val r1 = r0 + dr * (word.length - 1)
        val c1 = c0 + dc * (word.length - 1)
        if (r1 !in 0 until rows || c1 !in 0 until cols) return@repeat
        var free = true
        for (i in word.indices) {
            val cur = g[r0 + dr * i][c0 + dc * i]
            if (cur != null && cur != word[i].toString()) { free = false; break }
        }
        if (!free) return@repeat
        for (i in word.indices) g[r0 + dr * i][c0 + dc * i] = word[i].toString()
        return true
    }
    return false
}

/** تلاش نهایی: واژه را در اولین جای خالیِ افقی می‌گذارد (حتی روی حرف دیگر). */
private fun forcePlace(g: Array<Array<String?>>, word: String): Boolean {
    val rows = g.size
    val cols = g[0].size
    if (word.isEmpty()) return true
    for (r in 0 until rows) {
        for (c in 0..cols - word.length) {
            val run = (c until c + word.length).all { g[r][it] == null }
            if (run) {
                for (i in word.indices) g[r][c + i] = word[i].toString()
                return true
            }
        }
    }
    // هیچ جای خالی نبود → روی سطر اول می‌نویسیم (تقریباً هیچ‌وقت پیش نمی‌آید)
    if (cols >= word.length) {
        for (i in word.indices) g[0][i] = word[i].toString()
        return true
    }
    return false
}

/**
 * ساخت شبکه وقتی سرور `letters` نفرستاده: واژه‌ها را در خط‌های مستقیم جا می‌دهد
 * و بقیهٔ خانه‌ها را با حروف تصادفی پر می‌کند. (۶۰ تلاش برای کل واژه‌ها)
 */
private fun buildGrid(rows: Int, cols: Int, words: List<String>): List<List<String>> {
    val clean = words.map { cleanWord(it) }.filter { it.isNotEmpty() }
    var best: Array<Array<String?>>? = null
    for (attempt in 0 until 60) {
        val g = Array(rows) { arrayOfNulls<String>(cols) }
        if (clean.all { placeWord(g, it) }) { best = g; break }
    }
    val g = best ?: Array(rows) { arrayOfNulls<String>(cols) }
    if (best == null) clean.forEach { forcePlace(g, it) }   // پشتیبان
    for (r in 0 until rows) for (c in 0 until cols) {
        if (g[r][c] == null) g[r][c] = PERSIAN_LETTERS[Random.nextInt(PERSIAN_LETTERS.length)].toString()
    }
    return g.map { it.map { ch -> ch ?: "·" } }
}

/** سلولِ زیر انگشت. */
private fun cellOf(p: Offset, size: IntSize, rows: Int, cols: Int): Pair<Int, Int>? {
    if (size.width <= 0 || size.height <= 0 || rows <= 0 || cols <= 0) return null
    val c = (p.x / size.width * cols).toInt().coerceIn(0, cols - 1)
    val r = (p.y / size.height * rows).toInt().coerceIn(0, rows - 1)
    return r to c
}

/** خط مستقیم بین دو سلول (افقی/عمودی/مورب)؛ ناهم‌راستا = محور بزرگ‌تر از نقطهٔ شروع. */
private fun lineOf(a: Pair<Int, Int>, b: Pair<Int, Int>): List<Pair<Int, Int>> {
    val (r0, c0) = a
    val (r1, c1) = b
    val dr = r1 - r0
    val dc = c1 - c0
    val steps = when {
        dr == 0 -> abs(dc)
        dc == 0 -> abs(dr)
        abs(dr) == abs(dc) -> abs(dr)
        else -> 0                       // ناهم‌راستا → فقط سلول شروع
    }
    if (steps == 0) return listOf(a)
    val sr = when {
        dr == 0 -> 0
        dc == 0 -> dr / abs(dr)
        abs(dr) == abs(dc) -> dr / abs(dr)
        else -> 0
    }
    val sc = when {
        dr == 0 -> dc / abs(dc)
        dc == 0 -> 0
        abs(dr) == abs(dc) -> dc / abs(dc)
        else -> if (abs(dc) > abs(dr)) dc / abs(dc) else 0
    }
    return (0..steps).map { i -> (r0 + sr * i) to (c0 + sc * i) }
}

/** مسیر خانه‌های یک واژه در شبکه (۸ جهت) — برای سبز کردن خانه‌های پیدا‌شده. */
private fun findPath(grid: List<List<String>>, word: String): List<Pair<Int, Int>>? {
    val rows = grid.size
    val cols = grid[0].size
    val w = cleanWord(word)
    if (w.isEmpty()) return null
    for (r in 0 until rows) for (c in 0 until cols) {
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val r1 = r + dr * (w.length - 1)
            val c1 = c + dc * (w.length - 1)
            if (r1 !in 0 until rows || c1 !in 0 until cols) continue
            var ok = true
            for (i in w.indices) {
                if (grid[r + dr * i][c + dc * i] != w[i].toString()) { ok = false; break }
            }
            if (ok) return (0 until w.length).map { i -> (r + dr * i) to (c + dc * i) }
        }
    }
    return null
}

/**
 * موتور شبکهٔ حروف (واژه‌یاب) — payload سرور:
 *   rows, cols, words[], letters?(آرایهٔ سطرها یا تک‌آرایهٔ حروف)، time_limit_s, show_list, prompt
 */
@Composable
fun ChallengeGridSelectContent(
    payload: JSONObject,
    accent: Color,
    busy: Boolean,
    onSubmit: (Any?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = payload.optInt("rows", 8).coerceIn(2, 20)
    val cols = payload.optInt("cols", 8).coerceIn(2, 20)
    val words: List<String> = remember(payload) {
        val arr = payload.optJSONArray("words") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotEmpty() } }
    }
    val prompt = payload.optString("prompt").trim()
    val timeLimit = payload.optInt("time_limit_s", 0).coerceAtLeast(0)
    val showList = payload.optBoolean("show_list", true)

    val grid: List<List<String>> = remember(payload) {
        val raw = payload.optJSONArray("letters")
        val provided = raw?.let { arr ->
            val rowsLetters = ArrayList<List<String>>()
            for (i in 0 until arr.length()) {
                when (val row = arr.opt(i)) {
                    is String -> rowsLetters.add(row.map { it.toString() })
                    is JSONArray -> rowsLetters.add((0 until row.length()).map { row.optString(it) })
                }
            }
            rowsLetters.takeIf { it.size == rows && it.all { r -> r.size == cols } }
        }
        provided ?: buildGrid(rows, cols, words)
    }

    var found by remember(payload) { mutableStateOf<Set<String>>(emptySet()) }
    var foundCells by remember(payload) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var selection by remember(payload) { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var left by remember(payload) { mutableIntStateOf(timeLimit) }
    var expired by remember(payload) { mutableStateOf(false) }
    var boxSize by remember(payload) { mutableStateOf(IntSize.Zero) }

    // شمارش معکوس (سرور هم همین سقف را اعمال می‌کند)
    LaunchedEffect(payload, timeLimit) {
        if (timeLimit <= 0) return@LaunchedEffect
        while (left > 0) {
            delay(1000)
            left--
        }
        expired = true
    }

    val allFound = words.isNotEmpty() && found.size >= words.size
    val screenW = LocalConfiguration.current.screenWidthDp
    val cell = ((screenW - 56) / cols).coerceIn(26, 54)

    fun evaluate(sel: List<Pair<Int, Int>>) {
        if (expired || sel.isEmpty()) return
        val s = sel.joinToString("") { (r, c) -> grid.getOrNull(r)?.getOrNull(c) ?: "" }
        val target = normWord(s)
        if (target.isEmpty()) return
        val hit = words.firstOrNull { normWord(it) == target && it !in found }
        if (hit != null) {
            found = found + hit
            findPath(grid, hit)?.let { foundCells = foundCells + it.toSet() }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (prompt.isNotBlank()) {
            Text(text = prompt, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = accent)
        }

        if (timeLimit > 0) {
            val m = left / 60
            val sec = left % 60
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(if (expired) Color(0xFFFEE2E2) else accent.copy(alpha = 0.12f),
                        RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = if (expired) "⏱ زمان تمام شد" else "⏱ زمان باقی‌مانده",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (expired) Color(0xFFB91C1C) else accent)
                Text(text = "$m:${sec.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = if (expired) Color(0xFFB91C1C)
                    else MaterialTheme.colorScheme.onSurface)
            }
        }

        // ── شبکه ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { boxSize = it }
                .pointerInput(grid, expired, found) {
                    if (expired) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = cellOf(down.position, boxSize, rows, cols)
                            ?: return@awaitEachGesture
                        selection = listOf(start)
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull() ?: break
                            cellOf(ch.position, boxSize, rows, cols)?.let { cur ->
                                selection = lineOf(start, cur)
                            }
                            if (!ch.pressed) break
                        }
                        evaluate(selection)
                        selection = emptyList()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                grid.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        row.forEachIndexed { c, ch ->
                            val inSel = selection.any { it.first == r && it.second == c }
                            val isFoundCell = (r to c) in foundCells
                            Box(
                                modifier = Modifier
                                    .size(cell.dp)
                                    .background(
                                        when {
                                            inSel -> accent
                                            isFoundCell -> Color(0xFF16A34A).copy(alpha = 0.85f)
                                            expired -> MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                                            else -> accent.copy(alpha = 0.14f)
                                        },
                                        RoundedCornerShape(6.dp)
                                    )
                                    .border(
                                        width = 0.7.dp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = ch,
                                    fontSize = (cell * 0.48f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (inSel || isFoundCell) Color.White
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── لیست واژه‌ها ──
        if (showList && words.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                words.forEach { w ->
                    val done = w in found
                    Text(
                        text = (if (done) "✅ " else "▫️ ") + w,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (done) FontWeight.Bold else FontWeight.Normal,
                        color = if (done) Color(0xFF16A34A)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                }
            }
        }

        // ── فرستادن ──
        if (words.isNotEmpty()) {
            Button(
                onClick = { onSubmit(found.toList()) },
                enabled = allFound && !busy && !expired,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Text(
                    text = when {
                        busy -> "در حال بررسی…"
                        expired -> "زمان تمام شد"
                        allFound -> "✅ فرستادن پاسخ"
                        else -> "${found.size.toFaDigits()} از ${words.size.toFaDigits()} واژه پیدا شد"
                    },
                    fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ─────────────────────────────── ۲) web (WebView) ────────────────────────────

/** دامنه‌های مجاز بازی وب — باید با `CHALLENGE_WEB_ORIGINS` سرور یکی باشد. */
private val WEB_ALLOWED_HOSTS = setOf("vps.golestanjaber.ir")

private fun isAllowedGameUrl(url: String): Boolean = try {
    val u = java.net.URI(url)
    val host = u.host?.lowercase() ?: ""
    u.scheme == "https" && (host in WEB_ALLOWED_HOSTS ||
        WEB_ALLOWED_HOSTS.any { host.endsWith(".$it") })
} catch (e: Exception) {
    false
}

/** پل ارتباطی صفحهٔ بازی → اپ — عمداً فقط دو تابع. */
private class GameBridge {
    @Volatile var onSubmit: ((Any?) -> Unit)? = null
    @Volatile var onBack: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun submit(answer: String?) {
        main.post { onSubmit?.invoke(answer ?: "") }
    }

    @JavascriptInterface
    fun close() {
        main.post { onBack?.invoke() }
    }
}

/**
 * میزبان بازی وب ایزوله — payload: `url` (فقط https دامنهٔ خودی)، `height`، `prompt`.
 *
 * امنیت: دسترسی فایل خاموش · فقط دامنهٔ سفید · ناوبری بیرون از سفید رد می‌شود ·
 * پل حداقلی (submit/close) · payload پله بعد از لود با `window.__stage__(obj)` داده می‌شود.
 */
@Composable
fun ChallengeWebContent(
    payload: JSONObject,
    accent: Color,
    onSubmit: (Any?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val url = payload.optString("url").trim()
    val height = payload.optInt("height", 420).coerceIn(120, 3000)
    val prompt = payload.optString("prompt").trim()
    val payloadJson = remember(payload) { payload.toString() }

    var failed by remember(payload) { mutableStateOf(false) }
    var loadTick by remember(payload) { mutableIntStateOf(0) }
    val bridge = remember(payload) { GameBridge() }
    bridge.onSubmit = onSubmit

    if (url.isBlank() || !isAllowedGameUrl(url)) {
        Text(
            text = if (url.isBlank()) "آدرس بازی وب در سرور تعریف نشده است."
            else "آدرس بازی وب مجاز نیست (فقط https دامنهٔ خودی).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (prompt.isNotBlank()) {
            Text(text = prompt, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = accent)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height.dp)
                .background(Color(0xFF0F172A), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اتصال به بازی برقرار نشد", color = Color.White,
                        style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = { failed = false; loadTick++ },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("تلاش مجدد") }
                }
            } else key(loadTick) {   // key → با «تلاش مجدد» WebView تازه ساخته می‌شود
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true          // بازی به JS نیاز دارد
                            settings.domStorageEnabled = false         // انبارهٔ محلی بسته
                            settings.allowFileAccess = false           // هیچ دسترسی به فایل
                            settings.allowContentAccess = false
                            settings.allowFileAccessFromFileURLs = false
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.mediaPlaybackRequiresUserGesture = true
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            addJavascriptInterface(bridge, "Bridge")
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?, request: WebResourceRequest?
                                ): Boolean {
                                    val u = request?.url?.toString() ?: return true
                                    return !isAllowedGameUrl(u)   // بیرون از سفید = رد
                                }

                                @Deprecated("Deprecated in Java")
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?, u: String?
                                ): Boolean = u == null || !isAllowedGameUrl(u)

                                override fun onPageFinished(view: WebView?, u: String?) {
                                    // payload پله → صفحهٔ بازی (رشتهٔ نقل‌قول‌شده = امن در برابر شکستن JS)
                                    val q = JSONObject.quote(payloadJson)
                                    view?.evaluateJavascript(
                                        "try{window.__stage__&&window.__stage__(JSON.parse($q));}catch(e){}", null)
                                }

                                override fun onReceivedError(
                                    view: WebView?, request: WebResourceRequest?,
                                    error: android.webkit.WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) failed = true
                                }
                            }
                        }
                    },
                    update = { wv ->
                        if (wv.tag != url) {
                            wv.tag = url
                            failed = false
                            wv.loadUrl(url)
                        }
                    },
                    onRelease = { wv ->
                        runCatching {
                            wv.stopLoading()
                            wv.destroy()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(height.dp),
                )
            }
        }
    }
}
