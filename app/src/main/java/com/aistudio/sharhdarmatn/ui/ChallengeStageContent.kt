package com.aistudio.sharhdarmatn.ui

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.aistudio.sharhdarmatn.online.ChallengeManager as CM
import org.json.JSONArray
import org.json.JSONObject

/**
 * چالش ماهانهٔ نردبان کلمات — رندر اختصاصی چهار نوع فعالیت (مرحلهٔ ۸ نقشهٔ راه).
 *
 * جدول / شرح در متن / تصویری / ویدیویی — همه از payload همان پله خوانده می‌شوند،
 * پس مدیر می‌تواند محتوا را از پنل عوض کند بدون اینکه اپ آپدیت شود.
 * کلیدها با نام‌های جایگزین پشتیبانی می‌شوند تا JSON ساده‌نویسی ادمین هم کار کند.
 */

// ─────────────────────────── کمکی‌های payload ───────────────────────────

/** اولین کلید موجود با مقدار غیرخالی را برمی‌گرداند. */
private fun firstString(p: JSONObject, vararg keys: String): String {
    for (k in keys) {
        val v = p.optString(k, "")
        if (v.isNotBlank() && v != "null") return v.trim()
    }
    return ""
}

/** پیوند رسانه (مطلق یا نسبی به پایهٔ سرور). */
private fun media(p: JSONObject, vararg keys: String): String = CM.mediaUrl(firstString(p, *keys))

// ─────────────────────────── ۱) جدول کلمات متقاطع ───────────────────────────

private data class GCell(val letter: String, val block: Boolean)

private const val CELL_EMPTY = "._-"

/**
 * پارس جدول از payload:
 *  - `grid`: آرایهٔ رشته‌ها (هر رشته یک سطر) یا آرایهٔ آرایه‌ها
 *  - کاراکترهای `# ■ █ ▓` = خانهٔ سیاه · `. _ -` و فاصله = خانهٔ خالی · بقیه = حرفِ داده‌شده
 *  - `cols` اختیاری؛ سطرهای کوتاه با خانهٔ سیاه پر می‌شوند
 */
private fun parseGrid(p: JSONObject): List<List<GCell>>? {
    val arr = p.optJSONArray("grid") ?: return null
    if (arr.length() == 0) return null
    val rows = ArrayList<List<GCell>>(arr.length())
    for (i in 0 until arr.length()) {
        val row = arr.opt(i)
        val cells = when (row) {
            is String -> row.map { ch ->
                when {
                    ch in "#■█▓" -> GCell("", true)
                    ch in CELL_EMPTY || ch.isWhitespace() -> GCell("", false)
                    else -> GCell(ch.toString(), false)
                }
            }
            is JSONArray -> (0 until row.length()).map { j ->
                val one = row.optString(j, "").trim()
                when {
                    one.isEmpty() -> GCell("", false)
                    one.first() in "#■█▓" -> GCell("", true)
                    one.first() in CELL_EMPTY -> GCell("", false)
                    else -> GCell(one, false)
                }
            }
            else -> null
        } ?: continue
        if (cells.isNotEmpty()) rows.add(cells)
    }
    if (rows.isEmpty()) return null
    val cols = p.optInt("cols", 0).takeIf { it > 0 } ?: rows.maxOf { it.size }
    return rows.map { r -> if (r.size >= cols) r.take(cols) else r + List(cols - r.size) { GCell("", true) } }
}

private fun dirLabel(dir: String): String = when (dir.lowercase()) {
    "across", "h", "horiz", "horizontal", "افقی", "row" -> "افقی"
    "down", "v", "vert", "vertical", "عمودی", "col" -> "عمودی"
    else -> ""
}

/** سرنخ‌ها: `clues` (رشته یا {no,dir,text}) یا دو آرایهٔ `across`/`down`. */
private fun parseClues(p: JSONObject): List<String> {
    val out = ArrayList<String>()

    fun push(item: Any?, defDir: String) {
        when (item) {
            is String -> if (item.isNotBlank()) out.add(item)
            is JSONObject -> {
                val text = firstString(item, "text", "clue", "body", "q")
                if (text.isBlank()) return
                val no = item.optInt("no", item.optInt("number", 0))
                val dir = dirLabel(firstString(item, "dir", "direction", "type")) .ifBlank { dirLabel(defDir) }
                out.add(if (no > 0) "$no. ${if (dir.isNotEmpty()) "$dir — " else ""}$text" else text)
            }
        }
    }

    p.optJSONArray("clues")?.let { arr ->
        for (i in 0 until arr.length()) push(arr.opt(i), "")
    }
    p.optJSONArray("across")?.let { arr ->
        for (i in 0 until arr.length()) push(arr.opt(i), "across")
    }
    p.optJSONArray("down")?.let { arr ->
        for (i in 0 until arr.length()) push(arr.opt(i), "down")
    }
    return out
}

/** جدولِ پله — خانه‌ها از سرور می‌آیند؛ پاسخ را کاربر می‌نویسد و سرور بررسی می‌کند. */
@Composable
fun ChallengeCrosswordContent(payload: JSONObject, accent: Color, modifier: Modifier = Modifier) {
    val grid = remember(payload) { parseGrid(payload) }
    val clues = remember(payload) { parseClues(payload) }

    if (grid == null) {
        Text(
            text = "محتوای جدول در سرور برای این پله تعریف نشده است.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = modifier
        )
        return
    }

    val cols = grid.first().size
    val screenW = LocalConfiguration.current.screenWidthDp
    // اندازهٔ خانه: کوچک‌ترین مقدارِ بین سهم صفحه و سقف ۳۶dp؛ جدولهای عریض افقی اسکرول می‌شوند
    val cell = ((screenW - 50) / cols).coerceIn(14, 36)
    val letterSp = (cell * 0.52f).sp

    Column(modifier = modifier) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Column {
                grid.forEach { row ->
                    Row {
                        row.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(cell.dp)
                                    .background(
                                        when {
                                            c.block -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                            c.letter.isNotBlank() -> accent.copy(alpha = 0.16f)
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                        RoundedCornerShape(3.dp)
                                    )
                                    .border(
                                        width = 0.6.dp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(3.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (c.letter.isNotBlank()) {
                                    Text(
                                        text = c.letter,
                                        fontSize = letterSp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (clues.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "سرنخ‌ها",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Spacer(Modifier.height(6.dp))
            clues.forEach { clue ->
                Text(
                    text = "• $clue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.padding(vertical = 3.dp)
                )
            }
        }
    }
}

// ─────────────────────────── ۲) شرح در متن ───────────────────────────

private data class SharhTab(val title: String, val body: String)

/** تب‌های اختیاری (`tabs`: [{title, body}] یا رشته) + متن اصلی (`body`/`text`/`description`). */
private fun parseSharh(p: JSONObject): Pair<List<SharhTab>, String> {
    val tabs = ArrayList<SharhTab>()
    p.optJSONArray("tabs")?.let { arr ->
        for (i in 0 until arr.length()) {
            when (val t = arr.opt(i)) {
                is String -> if (t.isNotBlank()) tabs.add(SharhTab("بخش ${i + 1}", t))
                is JSONObject -> {
                    val body = firstString(t, "body", "text", "content")
                    if (body.isNotBlank()) {
                        tabs.add(SharhTab(firstString(t, "title", "name").ifBlank { "بخش ${i + 1}" }, body))
                    }
                }
            }
        }
    }
    val body = firstString(p, "body", "text", "description", "content")
    return tabs to body
}

/** شرح در متن — متن/تب‌های سرور + تصویر اختیاری؛ پاسخ با همان فیلد پایین صفحه فرستاده می‌شود. */
@Composable
fun ChallengeSharhContent(payload: JSONObject, accent: Color, modifier: Modifier = Modifier) {
    val (tabs, body) = remember(payload) { parseSharh(payload) }
    var selected by remember(payload) { mutableIntStateOf(0) }
    val image = remember(payload) { media(payload, "image_url", "media_path", "image") }

    Column(modifier = modifier) {
        if (image.isNotBlank()) {
            AsyncImage(
                model = image,
                contentDescription = "تصویر شرح",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(bottom = 10.dp)
            )
        }

        if (tabs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { i, tab ->
                    val on = i == selected
                    Box(
                        modifier = Modifier
                            .background(
                                if (on) accent.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(50)
                            )
                            .clickable { selected = i }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tab.title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (on) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = tabs.getOrElse(selected) { tabs.first() }.body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                lineHeight = 26.sp
            )
        } else if (body.isNotBlank()) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                lineHeight = 26.sp
            )
        } else {
            Text(
                text = "متنی برای این پله در سرور تعریف نشده است.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

// ─────────────────────────── ۳) چالش تصویری ───────────────────────────

/** `images` (آرایه) یا تک‌تصویر (`image_url`/`media_path`/`image`). */
private fun parseImages(p: JSONObject): List<String> {
    val out = ArrayList<String>()
    p.optJSONArray("images")?.let { arr ->
        for (i in 0 until arr.length()) {
            when (val im = arr.opt(i)) {
                is String -> if (im.isNotBlank()) out.add(im)
                is JSONObject -> {
                    val u = firstString(im, "url", "path", "image_url", "media_path")
                    if (u.isNotBlank()) out.add(u)
                }
            }
        }
    }
    if (out.isEmpty()) {
        val single = firstString(p, "image_url", "media_path", "image")
        if (single.isNotBlank()) out.add(single)
    }
    return out
}

/** چالش تصویری — یک یا چند تصویر از سرور (تا ۴ تا پشت سر هم). */
@Composable
fun ChallengeImageContent(payload: JSONObject, modifier: Modifier = Modifier) {
    val images = remember(payload) { parseImages(payload).take(4) }

    if (images.isEmpty()) {
        Text(
            text = "تصویری برای این پله در سرور تعریف نشده است.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        images.forEachIndexed { i, im ->
            AsyncImage(
                model = CM.mediaUrl(im),
                contentDescription = "تصویر چالش ${i + 1}",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )
        }
    }
}

// ─────────────────────────── ۴) چالش ویدیویی ───────────────────────────

/**
 * چالش ویدیویی — پخش درون‌برنامه‌ای با `VideoView` (بدون هیچ وابستگی جدید)
 * + دکمهٔ پشتیبان «پخش در مرورگر» وقتی پخش نشد.
 * کلیدها: `video_url` / `media_path` / `video` / `url` و پستر: `poster` / `image_url` / `thumb`.
 */
@Composable
fun ChallengeVideoContent(payload: JSONObject, accent: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val url = remember(payload) { media(payload, "video_url", "media_path", "video", "url") }
    val poster = remember(payload) { media(payload, "poster", "image_url", "thumb") }

    var player by remember(payload) { mutableStateOf<VideoView?>(null) }
    var failed by remember(payload) { mutableStateOf(false) }
    var started by remember(payload) { mutableStateOf(false) }
    var playing by remember(payload) { mutableStateOf(false) }

    DisposableEffect(payload) {
        onDispose {
            runCatching { player?.stopPlayback() }
            player = null
        }
    }

    if (url.isBlank()) {
        Text(
            text = "ویدیویی برای این پله در سرور تعریف نشده است.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier) {
        if (poster.isNotBlank() && !started) {
            AsyncImage(
                model = poster,
                contentDescription = "پستر ویدیو",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            )
            Spacer(Modifier.height(8.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(Color.Black, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { c ->
                    VideoView(c).apply {
                        val mc = MediaController(c)
                        mc.setAnchorView(this)
                        setMediaController(mc)
                        setOnPreparedListener { started = true; playing = true }
                        setOnCompletionListener { playing = false }
                        setOnErrorListener { _, _, _ ->
                            failed = true
                            playing = false
                            true
                        }
                    }
                },
                update = { vv ->
                    player = vv
                    if (vv.tag != url) {
                        vv.tag = url
                        failed = false
                        started = false
                        playing = false
                        vv.setVideoURI(Uri.parse(url))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (failed) {
                Text(
                    text = "پخش ویدیو در دستگاه شما ممکن نشد",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val vv = player ?: return@Button
                    if (failed) return@Button
                    if (playing) { vv.pause(); playing = false }
                    else { vv.start(); playing = true; started = true }
                },
                enabled = !failed,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (playing) "⏸ توقف" else "▶ پخش")
            }
            Button(
                onClick = {
                    val vv = player ?: return@Button
                    runCatching { vv.seekTo(0); vv.start(); playing = true }
                },
                enabled = !failed,
                colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.85f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("⟲ از ابتدا")
            }
            Button(
                onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        failed = true
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("↗ مرورگر", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
