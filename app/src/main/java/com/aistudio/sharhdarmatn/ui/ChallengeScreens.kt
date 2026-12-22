package com.aistudio.sharhdarmatn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.online.ChallengeManager as CM
import kotlin.math.roundToInt

/**
 * چالش ماهانهٔ نردبان کلمات (v2.66).
 * همهٔ محتوا از سرور می‌آید؛ این فایل فقط بنر خانه، صفحهٔ معرفی و نردبان را می‌سازد.
 */

private fun stageTypeLabel(type: String): String = when (type) {
    "word_ladder" -> "نردبان کلمات"
    "trivia" -> "تراویا"
    "crossword" -> "جدول"
    "sharh" -> "شرح در متن"
    "image" -> "چالش تصویری"
    "video" -> "چالش ویدیویی"
    "fun" -> "تفننی"
    "grid_select" -> "شبکهٔ واژه‌ها"      // rec155
    "web" -> "بازی وب"                    // rec155
    else -> type
}

private fun stageTypeEmoji(type: String): String = when (type) {
    "word_ladder" -> "🪜"
    "trivia" -> "❓"
    "crossword" -> "🧩"
    "sharh" -> "📖"
    "image" -> "🖼"
    "video" -> "🎬"
    "fun" -> "🎉"
    "grid_select" -> "🔍"                 // rec155
    "web" -> "🌐"                         // rec155
    else -> "•"
}

/** رنگ تم چالش از سرور (`theme.bg` / `theme.accent`)؛ خالی یا نامعتبر → رنگ پیش‌فرض. */
private fun chColor(raw: String?, fallback: Color): Color =
    if (raw.isNullOrBlank()) fallback
    else runCatching { Color(android.graphics.Color.parseColor(raw.trim())) }.getOrDefault(fallback)

/** تیره‌کردن نسبی رنگ — برای خوانایی متن سفید روی گرادیانهای رنگ تم. */
private fun Color.darkened(f: Float = 0.7f): Color =
    Color(red = red * f, green = green * f, blue = blue * f, alpha = alpha)

/**
 * کامپوننت‌های `home_schema` که خودِ اپ با طراحی بهتر (هیرو/نوار/دکمهٔ گرادیانی)
 * نشان می‌دهد تا تکراری دیده نشوند حذف می‌شوند — نسخه‌های قدیمی اپ همچنان
 * همان کامپوننت‌ها را از سرور رندر می‌کنند (پس محتوا نباید از schema حذف شود).
 */
private fun homeSchemaExtras(schema: String?): org.json.JSONObject? {
    val raw = schema?.takeIf { it.isNotBlank() }
        ?.let { runCatching { org.json.JSONObject(it) }.getOrNull() } ?: return null
    val arr = raw.optJSONArray("components") ?: return null
    val kept = org.json.JSONArray()
    for (i in 0 until arr.length()) {
        val n = arr.optJSONObject(i) ?: continue
        val type = n.optString("type")
        val role = n.optString("role")
        val action = n.optString("action")
        val drop = when {
            type == "text" && role == "title" -> true        // عنوان در هیروی صفحه هست
            type == "progress" -> true                       // نوار پیشرفت اختصاصی خود اپ
            type == "button" && (role in listOf("continue", "start") || action in listOf("", "next")) -> true
            else -> false
        }
        if (!drop) kept.put(n)
    }
    if (kept.length() == 0) return null
    return runCatching {
        org.json.JSONObject().put("version", raw.optInt("version", 1)).put("components", kept)
    }.getOrNull()
}

/** بنر چالش در صفحهٔ خانه — فقط وقتی چالش منتشرشده (یا کش آفلاین) هست. */
@Composable
fun ChallengeHomeBanner(viewModel: PuzzleViewModel) {
    val ch = CM.challenge ?: return
    val prog = CM.progress
    val accent = chColor(ch.accentColor, MaterialTheme.colorScheme.primary)
    val bg = chColor(ch.bgColor, accent)
    val done = prog?.doneCount ?: 0
    val current = prog?.currentStage ?: 1
    val ratio = if (ch.totalStages > 0) (done.toFloat() / ch.totalStages).coerceIn(0f, 1f) else 0f

    Surface(
        onClick = {
            SoundManager.playClick()
            viewModel.navigateTo(Screen.CHALLENGE_INTRO)
        },
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        shadowElevation = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(0.965f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(bg.darkened(0.75f), accent.darkened(0.85f))))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🪜", fontSize = 22.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ch.title.ifBlank { "چالش ماهانهٔ نردبان کلمات" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                        color = Color.White
                    )
                    Text(
                        text = if (done > 0) "پلهٔ ${current.toFaDigits()} از ${ch.totalStages.toFaDigits()} · ${done.toFaDigits()} تمام‌شده"
                        else "چالش تازه — از پلهٔ ۱ شروع کن",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    if (done > 0) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.28f),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (done > 0) "ادامه ›" else "شروع ›",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                        color = Color.White
                    )
                }
            }
        }
    }
}

/** صفحهٔ معرفی چالش — عنوان، توضیح، پیشرفت و دکمهٔ ورود به نردبان. */
@Composable
fun ChallengeIntroScreen(viewModel: PuzzleViewModel) {
    val ch = CM.challenge
    val prog = CM.progress
    val loading = CM.loading
    val offline = CM.offline
    val accent = chColor(ch?.accentColor, MaterialTheme.colorScheme.primary)
    val bg = chColor(ch?.bgColor, accent)
    val current = prog?.currentStage ?: 1
    val done = prog?.doneCount ?: 0
    val score = prog?.score ?: 0
    val total = ch?.totalStages ?: 0
    val ratio = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    val percent = (ratio * 100).roundToInt()

    LaunchedEffect(Unit) { CM.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (ch == null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo(Screen.HOME) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "چالش ماهانه",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (loading) "در حال خواندن چالش…"
                    else if (offline) "اتصال به سرور نیست"
                    else "هنوز چالشی منتشر نشده",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { CM.refresh() }) { Text("تلاش دوباره") }
            }
            return@Column
        }

        // ── هیرو: گرادیان رنگ تم چالش (bg→accent) با آمار شیشه‌ای ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(accent.darkened(0.85f), bg.darkened(0.7f))),
                    RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, bottom = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.navigateTo(Screen.HOME) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "بازگشت",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = "چالش ماهانه",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "پلهٔ ${current.toFaDigits()}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }

                Text(
                    text = "🪜 ${ch.title}",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp)
                )
                if (ch.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = ch.subtitle,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.95f)
                        )
                    }
                }
                if (ch.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = ch.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroStat("پلهٔ فعلی", current.toFaDigits(), Modifier.weight(1f))
                    HeroStat("امتیاز", score.toFaDigits(), Modifier.weight(1f))
                    HeroStat("پیشرفت", "${percent.toFaDigits()}٪", Modifier.weight(1f))
                }
            }
        }

        // ── بدنهٔ اسکرول‌پذیر: پیشرفت، دکمهٔ ادامه و محتوای اضافی سرور ──
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "پیشرفت در نردبان",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${done.toFaDigits()} پله از ${total.toFaDigits()} تمام شده",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Text(
                            text = "${percent.toFaDigits()}٪",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.18f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // دکمهٔ «شروع/ادامه» — گرادیانی هم‌رنگ با تم چالش
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.darkened(0.9f), accent.darkened(0.68f))
                        )
                    )
                    .clickable { viewModel.navigateTo(Screen.CHALLENGE_LADDER) },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (done > 0) "ادامهٔ چالش" else "شروع چالش",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (offline) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "آفلاین — این اطلاعات از آخرین اتصال ذخیره شده است",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB45309)
                )
            }

            CM.feedback?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB91C1C),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ── مرحلهٔ ۹ — محتوای اضافی home_schema از سرور (بدون تکرارِ هیرو/پیشرفت/دکمه) ──
            val extras = remember(ch.id, ch.revision) { homeSchemaExtras(ch.homeSchema) }
            if (extras != null) {
                Spacer(Modifier.height(16.dp))
                ChallengeSchemaRenderer(
                    schema = extras,
                    accent = accent,
                    busy = false,
                    onSubmit = {},
                    onNext = { viewModel.navigateTo(Screen.CHALLENGE_LADDER) },
                    onBack = { viewModel.navigateTo(Screen.HOME) },
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

/** کارت آمار شیشه‌ای داخل هیروی صفحهٔ چالش. */
@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}

/** نردبان چالش — هزاران پله، پنجره‌ای از سرور، بدون سنگین‌کردن حافظه. */
@Composable
fun ChallengeLadderScreen(viewModel: PuzzleViewModel) {
    val ch = CM.challenge
    val prog = CM.progress
    val stages = CM.stages
    val accent = chColor(ch?.accentColor, MaterialTheme.colorScheme.primary)
    val bg = chColor(ch?.bgColor, accent)
    val listState = rememberLazyListState()
    val current = prog?.currentStage ?: 1

    val byNo = remember(stages) { stages.associateBy { it.no } }

    // پنجرهٔ پله‌ها فقط دور پلهٔ فعلی گرفته می‌شود (هیچ‌وقت ۲۰۰۰ پله یک‌جا)
    LaunchedEffect(current) {
        val from = (current - 20).coerceAtLeast(1)
        val to = (current + 20).coerceAtMost(ch?.totalStages ?: 20)
        CM.loadStages(from, to)
        listState.scrollToItem((current - from).coerceAtLeast(0))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // ── سربرگ گرادیانی رنگ تم + نوار پیشرفت ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(accent.darkened(0.85f), bg.darkened(0.72f))),
                    RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.navigateTo(Screen.CHALLENGE_INTRO) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت",
                            tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = ch?.title ?: "نردبان کلمات",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White)
                        Text(
                            text = "پلهٔ ${current.toFaDigits()} از ${(ch?.totalStages ?: 0).toFaDigits()} · ${(prog?.score ?: 0).toFaDigits()} امتیاز",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.height(6.dp))
                val totalS = ch?.totalStages ?: 0
                LinearProgressIndicator(
                    progress = { if (totalS > 0) (current.toFloat() / totalS).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(7.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
            }
        }

        if (ch == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("چالش خوانده نشد", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            return@Column
        }

        // فقط پله‌های همین پنجره رندر می‌شوند؛ اسکرول به بالا/پایین پنجرهٔ بعد را می‌گیرد
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(stages, key = { it.no }) { st ->
                val isLocked = st.no > current
                val isDone = st.no < current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            when {
                                st.no == current -> Brush.horizontalGradient(
                                    listOf(accent.copy(alpha = 0.32f), accent.copy(alpha = 0.10f))
                                )
                                isLocked -> Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                                    )
                                )
                                else -> Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surface,
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            },
                            RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = !isLocked) { viewModel.openChallengeStage(st.no) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = st.no.toFaDigits(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isLocked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            st.no == current -> accent
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    Text(text = stageTypeEmoji(st.type), fontSize = 18.sp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = st.title.ifBlank { stageTypeLabel(st.type) },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isDone) "✓ تمام شد" else stageTypeLabel(st.type),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDone) Color(0xFF16A34A)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                    Icon(
                        imageVector = when {
                            isLocked -> Icons.Filled.Lock
                            isDone -> Icons.Filled.Check
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = if (isLocked) "قفل" else if (isDone) "تمام شد" else "بازی",
                        tint = when {
                            isLocked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            isDone -> Color(0xFF16A34A)
                            else -> accent
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            item {
                // دکمهٔ «نمایش پله‌های بیشتر» نردبان را سنگین نمی‌کند
                Button(
                    onClick = {
                        val from = (stages.firstOrNull()?.no ?: 1) - 40
                        val to = (stages.lastOrNull()?.no ?: 20) + 40
                        CM.loadStages(from.coerceAtLeast(1), to.coerceAtMost(ch.totalStages))
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("نمایش پله‌های بیشتر")
                }
            }
        }
    }
}

/** بازی یک پله — پاسخ فقط در سرور بررسی می‌شود و سرور پلهٔ بعد را باز می‌کند. */
@Composable
fun ChallengeStageScreen(viewModel: PuzzleViewModel) {
    val no = viewModel.challengeStageNo
    val prog = CM.progress
    val st = CM.stages.firstOrNull { it.no == no }
    val accent = CM.challenge?.accentColor?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: MaterialTheme.colorScheme.primary

    var busy by remember(no) { mutableStateOf(false) }
    var text by remember(no) { mutableStateOf("") }
    var result by remember(no) { mutableStateOf<CM.AnswerResult?>(null) }
    var message by remember(no) { mutableStateOf<String?>(null) }

    val payload = st?.payload
    // مرحلهٔ ۹ — اگر پله قالب عمومی Schema دارد، همان رندر می‌شود (فرمان پنل، بدون آپدیت اپ)
    val schema = remember(st?.no) { payload?.optJSONObject("schema") }
    val answerFromSchema = remember(schema) {
        schema != null && (
            schemaHasType(schema, "input") || schemaHasType(schema, "options") ||
                schemaHasType(schema, "button")
            )
    }
    val options: List<String> = remember(st?.no) {
        val arr = payload?.optJSONArray("options") ?: org.json.JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optString(i).ifBlank { null } }
    }
    val prompt = remember(st?.no) {
        val p = payload ?: return@remember ""
        listOf("prompt", "question", "q", "text", "hint")
            .map { p.optString(it) }
            .firstOrNull { it.isNotBlank() } ?: ""
    }
    val mediaPath = remember(st?.no) {
        val p = payload ?: return@remember ""
        p.optString("image_url").ifBlank { p.optString("media_path") }
    }

    fun submit(answer: Any?) {
        if (busy) return
        busy = true
        message = null
        CM.submitAnswer(no, answer) { r ->
            busy = false
            if (r == null) {
                message = CM.feedback ?: "پاسخ بررسی نشد"
            } else if (r.correct) {
                result = r
            } else {
                message = r.reason.ifBlank { "پاسخ درست نیست" }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        // ── سربرگ پله با تینت گرادیانی رنگ تم ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0f))
                    ),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo(Screen.CHALLENGE_LADDER) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت",
                        tint = accent)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پلهٔ ${no.toFaDigits()}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                    Text(
                        text = st?.let { stageTypeLabel(it.type) } ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Box(
                    modifier = Modifier
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${(prog?.score ?: 0).toFaDigits()} امتیاز",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (st == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("این پله در پنجرهٔ فعلی نیست", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            return@Column
        }

        // محتوای پله اسکرول‌پذیر است تا جدول/سرنخ/تصویر بزرگ از صفحه بیرون نزند
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = st.title.ifBlank { stageTypeLabel(st.type) },
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (prompt.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(text = prompt, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
            }

            Spacer(Modifier.height(12.dp))

            // ── قالب عمومی Schema از سرور (مرحلهٔ ۹) — اولویت بر رندر نوع فعالیت ──
            if (schema != null) {
                ChallengeSchemaRenderer(
                    schema = schema,
                    accent = accent,
                    busy = busy,
                    onSubmit = { a -> submit(a ?: text) },
                    onNext = {
                        result?.let { r -> if (!r.completed) viewModel.openChallengeStage(r.nextStage) }
                    },
                    onBack = { viewModel.navigateTo(Screen.CHALLENGE_LADDER) },
                )
            } else when (st.type) {
                "crossword" -> ChallengeCrosswordContent(
                    payload = payload ?: org.json.JSONObject(), accent = accent
                )
                "sharh" -> ChallengeSharhContent(
                    payload = payload ?: org.json.JSONObject(), accent = accent
                )
                "image" -> ChallengeImageContent(
                    payload = payload ?: org.json.JSONObject()
                )
                "video" -> ChallengeVideoContent(
                    payload = payload ?: org.json.JSONObject(), accent = accent
                )
                // ── rec155 — موتورهای جدید: محتوا و رفتار کامل از payload سرور ──
                "grid_select" -> ChallengeGridSelectContent(
                    payload = payload ?: org.json.JSONObject(),
                    accent = accent, busy = busy,
                    onSubmit = { a -> submit(a) },
                )
                "web" -> ChallengeWebContent(
                    payload = payload ?: org.json.JSONObject(),
                    accent = accent,
                    onSubmit = { a -> submit(a) },
                )
                else -> {
                    // بقیهٔ انواع (نردبان/تراویا/تفننی): تصویر اختیاری مثل قبل
                    if (mediaPath.isNotBlank()) {
                        coil.compose.AsyncImage(
                            model = CM.mediaUrl(mediaPath),
                            contentDescription = "تصویر چالش",
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val r = result
            if (r != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFD8F5C8)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = if (r.completed) "🏆 چالش کامل شد!" else "✅ درست بود",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF1B4332))
                        Spacer(Modifier.height(4.dp))
                        Text(text = "امتیاز: ${r.score.toFaDigits()}",
                            style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1B4332))
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!r.completed) {
                                Button(
                                    onClick = { viewModel.openChallengeStage(r.nextStage) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                                ) { Text("پلهٔ بعد") }
                            }
                            Button(
                                onClick = { viewModel.navigateTo(Screen.CHALLENGE_LADDER) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent)
                            ) { Text("بازگشت به نردبان") }
                        }
                    }
                }
            } else if (!answerFromSchema && options.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { opt ->
                        Button(
                            onClick = { submit(opt) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.9f))
                        ) {
                            Text(text = opt, fontSize = 15.sp)
                        }
                    }
                }
            } else if (!answerFromSchema) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("پاسخ شما") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Text)
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { submit(text) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) { Text(if (busy) "در حال بررسی…" else "فرستادن پاسخ", fontSize = 16.sp) }
            }

            message?.let {
                Spacer(Modifier.height(10.dp))
                Text(text = it, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(20.dp))
        }

        Text(
            text = "پاسخ در سرور بررسی می‌شود؛ پلهٔ بعد فقط با پاسخ درست باز می‌شود.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
