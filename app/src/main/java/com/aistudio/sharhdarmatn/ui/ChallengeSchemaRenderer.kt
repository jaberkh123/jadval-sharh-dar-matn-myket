package com.aistudio.sharhdarmatn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aistudio.sharhdarmatn.online.ChallengeManager as CM
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * چالش ماهانه — Renderer عمومی Schema (مرحلهٔ ۹ نقشهٔ راه).
 *
 * اپ فقط «نوع‌های شناخته‌شده» را رندر می‌کند؛ هر کلید/رنگ/چیدمان از سرور می‌آید،
 * پس تغییر قالب از پنل بدون آپدیت اپ اعمال می‌شود. هیچ JS یا کد اجرایی از
 * سرور اجرا نمی‌شود — فقط JSON با لیست سفید زیر.
 *
 * ⚠ لیست سفید باید عیناً با `CHALLENGE_SCHEMA_COMPONENTS` سرور یکی باشد؛
 *    سرور هنگام ذخیره نامعتبر را 400 می‌کند و اینجا هم ناشناس رندر نمی‌شود.
 *
 * کلیدهای پشتیبانی‌شدهٔ هر کامپوننت:
 *  text      : value|text, size(s|m|l), color, bold, align(start|center|end), role
 *  question  : value (متن سؤال با رنگ تم)
 *  image     : url|value, height
 *  video     : url|value  → همان پخش درون‌برنامه‌ای ChallengeStageContent
 *  button    : value|label, action(next|back|submit)
 *  timer     : seconds (شمارش معکوس نمایشی)
 *  progress  : percent یا value/max
 *  options   : items[] (رشته) → هر گزینه پاسخ فرستاده می‌شود
 *  input     : placeholder|label (فیلد پاسخ مشترک)
 *  card      : title, children[], color
 *  grid      : cols, children[]
 *  spacer    : height
 *  container : children[], padding, background|color, radius
 *  grid_select: rec155 — موتور شبکهٔ حروف/واژه‌یاب (rows/cols/words/letters/time_limit_s)
 *  web        : rec155 — بازی وب در WebView ایزوله (url فقط https دامنهٔ خودی)
 */
private val SCHEMA_WHITELIST = setOf(
    "text", "image", "video", "button", "timer", "progress",
    "question", "options", "input", "card", "grid", "spacer", "container",
    "grid_select", "web",
)

/** وضعیت مشترک صفحه: متن پاسخ بین `input` و `button`/`options` مشترک است. */
private class SchemaCtx(
    val accent: Color,
    val answer: String,
    val setAnswer: (String) -> Unit,
    val onSubmit: (Any?) -> Unit,
    val onNext: () -> Unit,
    val onBack: () -> Unit,
    val busy: Boolean,
)

private fun colorOf(n: JSONObject, key: String, fallback: Color): Color {
    val s = n.optString(key, "").trim()
    if (s.isEmpty()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrDefault(fallback)
}

private fun intOf(n: JSONObject, key: String, def: Int): Int = when (val v = n.opt(key)) {
    is Number -> v.toInt()
    is String -> v.trim().toIntOrNull() ?: def
    else -> def
}

private fun strOf(n: JSONObject, vararg keys: String): String {
    for (k in keys) {
        val v = n.optString(k, "")
        if (v.isNotBlank() && v != "null") return v
    }
    return ""
}

private fun floatOf(n: JSONObject, key: String, def: Float): Float = when (val v = n.opt(key)) {
    is Number -> v.toFloat()
    is String -> v.trim().toFloatOrNull() ?: def
    else -> def
}

/** نقطه‌های خروجی — فراخوانی‌کننده (صفحهٔ پله/خانه) این‌ها را به اکشن وصل می‌کند. */
@Composable
fun ChallengeSchemaRenderer(
    schema: JSONObject,
    accent: Color,
    busy: Boolean = false,
    onSubmit: (Any?) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var answer by remember(schema) { mutableStateOf("") }
    val nodes = remember(schema) { schema.optJSONArray("components") ?: JSONArray() }
    val ctx = SchemaCtx(
        accent = accent,
        answer = answer,
        setAnswer = { answer = it },
        onSubmit = onSubmit,
        onNext = onNext,
        onBack = onBack,
        busy = busy,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (i in 0 until nodes.length()) {
            val node = nodes.optJSONObject(i) ?: continue
            SchemaNode(node, ctx)
        }
    }
}

/** آیا schema چنین نوعی دارد؟ (برای پنهان‌کردن دکمه/نوار تکراری در صفحهٔ خانه) */
fun schemaHasType(schema: JSONObject?, type: String): Boolean {
    val nodes = schema?.optJSONArray("components") ?: return false
    for (i in 0 until nodes.length()) {
        val n = nodes.optJSONObject(i) ?: continue
        if (n.optString("type") == type) return true
        val kids = n.optJSONArray("children") ?: continue
        for (j in 0 until kids.length()) {
            if (kids.optJSONObject(j)?.optString("type") == type) return true
        }
    }
    return false
}

@Composable
private fun SchemaNode(n: JSONObject, ctx: SchemaCtx) {
    val type = n.optString("type")
    if (type !in SCHEMA_WHITELIST) return          // ناشناس = رندر نمی‌شود (رد دوطرفه)

    when (type) {
        "text" -> {
            val roleTitle = n.optString("role") == "title"
            val sizeSp = when (n.optString("size")) {
                "s" -> 12; "m" -> 15; "l" -> 20; else -> if (roleTitle) 20 else 15
            }
            Text(
                text = strOf(n, "value", "text"),
                fontSize = sizeSp.sp,
                fontWeight = if (roleTitle || n.optBoolean("bold")) FontWeight.Bold else FontWeight.Normal,
                color = colorOf(n, "color", MaterialTheme.colorScheme.onSurface),
                textAlign = when (n.optString("align")) {
                    "center" -> TextAlign.Center
                    "end" -> TextAlign.End
                    else -> TextAlign.Start
                },
                lineHeight = (sizeSp + 9).sp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        "question" -> Text(
            text = strOf(n, "value", "text"),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorOf(n, "color", ctx.accent),
            lineHeight = 26.sp
        )

        "image" -> {
            val url = CM.mediaUrl(strOf(n, "url", "value", "image_url", "media_path"))
            if (url.isNotBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = strOf(n, "alt", "title").ifBlank { "تصویر چالش" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(intOf(n, "height", 180).dp)
                )
            }
        }

        "video" -> {
            val url = strOf(n, "url", "value")
            if (url.isNotBlank()) {
                ChallengeVideoContent(
                    payload = JSONObject().put("video_url", url),
                    accent = ctx.accent
                )
            }
        }

        "spacer" -> Spacer(Modifier.height(intOf(n, "height", 8).dp))

        "progress" -> {
            val ratio = if (n.has("percent")) {
                floatOf(n, "percent", 0f).coerceIn(0f, 100f) / 100f
            } else {
                val max = intOf(n, "max", 100).coerceAtLeast(1)
                (intOf(n, "value", 0).toFloat() / max).coerceIn(0f, 1f)
            }
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(intOf(n, "height", 8).dp),
                color = colorOf(n, "color", ctx.accent),
                trackColor = ctx.accent.copy(alpha = 0.18f)
            )
        }

        "timer" -> SchemaTimer(n, ctx)

        "options" -> {
            val items = n.optJSONArray("items")
            if (items != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until items.length()) {
                        val label = items.optString(i)
                        if (label.isBlank()) continue
                        Button(
                            onClick = { ctx.onSubmit(label) },
                            enabled = !ctx.busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ctx.accent.copy(alpha = 0.9f))
                        ) { Text(text = label, fontSize = 15.sp) }
                    }
                }
            }
        }

        "input" -> OutlinedTextField(
            value = ctx.answer,
            onValueChange = ctx.setAnswer,
            label = {
                Text(strOf(n, "placeholder", "label", "value").ifBlank { "پاسخ شما" })
            },
            enabled = !ctx.busy,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        "button" -> {
            val action = n.optString("action").ifBlank { "submit" }
            val label = strOf(n, "value", "label").ifBlank {
                when (action) { "next" -> "پلهٔ بعد"; "back" -> "بازگشت"; else -> "فرستادن پاسخ" }
            }
            Button(
                onClick = {
                    when (action) {
                        "next" -> ctx.onNext()
                        "back" -> ctx.onBack()
                        else -> ctx.onSubmit(ctx.answer)
                    }
                },
                enabled = !ctx.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(intOf(n, "height", 50).dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorOf(n, "color", ctx.accent)
                )
            ) {
                Text(text = if (ctx.busy && action !in listOf("next", "back")) "در حال بررسی…" else label,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        "card" -> Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(intOf(n, "radius", 16).dp),
            colors = CardDefaults.cardColors(
                containerColor = colorOf(n, "color", MaterialTheme.colorScheme.surface)
            )
        ) {
            Column(
                modifier = Modifier.padding(intOf(n, "padding", 14).dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val title = strOf(n, "title")
                if (title.isNotBlank()) {
                    Text(text = title, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorOf(n, "title_color", MaterialTheme.colorScheme.onSurface))
                }
                SchemaChildren(n, ctx)
            }
        }

        "grid" -> {
            val kids = childList(n)
            val cols = intOf(n, "cols", 2).coerceIn(1, 6)
            if (kids.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    kids.chunked(cols).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            row.forEach { k ->
                                Box(modifier = Modifier.weight(1f)) { SchemaNode(k, ctx) }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        "container" -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    colorOf(n, "background", colorOf(n, "color", Color.Transparent)),
                    RoundedCornerShape(intOf(n, "radius", 12).dp)
                )
                .padding(intOf(n, "padding", 10).dp),
            verticalArrangement = Arrangement.spacedBy(intOf(n, "gap", 8).dp)
        ) {
            SchemaChildren(n, ctx)
        }

        // ── rec155 — موتورهای جدید: محتوا و رفتار کامل از payload سرور می‌آید ──
        "grid_select" -> ChallengeGridSelectContent(
            payload = n, accent = ctx.accent, busy = ctx.busy, onSubmit = ctx.onSubmit
        )

        "web" -> ChallengeWebContent(
            payload = n, accent = ctx.accent, onSubmit = ctx.onSubmit
        )
    }
}

private fun childList(n: JSONObject): List<JSONObject> {
    val arr = n.optJSONArray("children") ?: return emptyList()
    val out = ArrayList<JSONObject>(arr.length())
    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
    return out
}

@Composable
private fun SchemaChildren(n: JSONObject, ctx: SchemaCtx) {
    for (k in childList(n)) SchemaNode(k, ctx)
}

/** تایمر شمارش معکوس نمایشی — سقف زمان واقعی را سرور اعمال می‌کند. */
@Composable
private fun SchemaTimer(n: JSONObject, ctx: SchemaCtx) {
    val total = intOf(n, "seconds", 60).coerceAtLeast(0)
    var left by remember(n, total) { mutableIntStateOf(total) }

    LaunchedEffect(n, total) {
        while (left > 0) {
            delay(1000)
            left -= 1
        }
    }

    val m = left / 60
    val s = left % 60
    val done = left == 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (done) Color(0xFFFEE2E2) else ctx.accent.copy(alpha = 0.12f),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = if (done) "⏱ زمان تمام شد" else "⏱",
            style = MaterialTheme.typography.labelLarge,
            color = if (done) Color(0xFFB91C1C) else ctx.accent
        )
        Text(
            text = "${m.toFaDigits()}:${s.toString().padStart(2, '0').toFaString()}",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            ),
            color = if (done) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurface
        )
    }
}
