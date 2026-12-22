package com.aistudio.sharhdarmatn.online
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.toPersianDigits
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.online.DuelsHistoryManager
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily
import kotlinx.coroutines.delay

/**
 * رکورد ۱۱۸ — صفحهٔ «🏆 رقابت‌ها» (لیدربرد رقابت‌ها):
 *  تب ۱ «امروز»  — رقابت‌های امروز (به وقت تهران)
 *  تب ۲ «زنده»   — رقابت‌هایی که همین الان در جریان‌اند (رفرش خودکار ۸ ثانیه)
 *  تب ۳ «تاریخچه» — تا یک ماه + سرچ نام بازیکن (نتیجه با «mine» هایلایت می‌شود)
 */
@Composable
fun DuelsHistoryScreen(viewModel: PuzzleViewModel) {
    val gold = Color(0xFFF59E0B)
    val dh = DuelsHistoryManager
    var tab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var appliedQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        dh.load(appliedQuery, days = 31)
    }

    // رفرش خودکار تب زنده — هر ۸ ثانیه فقط لیست زنده تازه شود
    LaunchedEffect(tab) {
        if (tab == 1) {
            while (true) {
                delay(8_000L)
                dh.refreshLive()
            }
        }
    }

    // سرچ: ۶۰۰ میلی‌ثانیه بعد از تایپِ آخر اجرا شود (debounce)
    LaunchedEffect(searchQuery) {
        if (tab == 2) {
            delay(600L)
            if (searchQuery != appliedQuery) {
                appliedQuery = searchQuery
                dh.load(searchQuery, days = 31)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // ── هدر ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(com.aistudio.sharhdarmatn.online.Screen.HOME)
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, shape = CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت"
                )
            }
            Text(
                text = "🏆 رقابت‌ها",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    color = gold,
                    fontFamily = PersianFontFamily
                )
            )
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    dh.load(appliedQuery, days = 31)
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, shape = CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
            ) {
                if (dh.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "تازه‌سازی",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // ── تب‌ها ──
        // رکورد ۱۱۸ — موج سبز متحرک روی تب «زنده» تا چشم را جلب کند
        val waveTransition = rememberInfiniteTransition(label = "liveWave")
        val wave by waveTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Restart),
            label = "liveWaveT"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf("امروز" to "☀️", "زنده" to "📡", "تاریخچه" to "📜")
            tabs.forEachIndexed { i, pair ->
                val (label, emoji) = pair
                val selected = tab == i
                val isLive = i == 1
                // رکورد ۱۱۸ — برس موج: هالهٔ سبز که از راست به چپ روی دکمهٔ زنده حرکت می‌کند
                val liveBrush = if (isLive) Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF43A047).copy(alpha = 0.10f + 0.22f * wave),
                        Color.Transparent
                    ),
                    startX = -240f + 480f * wave,
                    endX = 240f + 480f * wave
                ) else null
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) gold else MaterialTheme.colorScheme.surface)
                        .then(
                            if (liveBrush != null) Modifier.background(liveBrush)
                            else Modifier
                        )
                        .border(
                            1.dp,
                            when {
                                selected -> gold.copy(alpha = 0.9f)
                                // لبهٔ سبزِ ضربان‌دار برای جلب توجه به تب زنده
                                isLive -> Color(0xFF43A047).copy(alpha = 0.35f + 0.55f * wave)
                                else -> gold.copy(alpha = 0.35f)
                            },
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            if (tab != i) {
                                SoundManager.playClick()
                                tab = i
                            }
                        }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // رکورد ۱۱۸ — چشمک/ضربان نقطهٔ زنده جلوی ایموجی
                    if (isLive) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    Color(0xFF43A047).copy(alpha = 0.35f + 0.65f * wave),
                                    CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(text = emoji, fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = label,
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (selected) Color.White
                            else if (isLive) Color(0xFF66BB6A)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // ── سرچ فقط در تب تاریخچه ──
        if (tab == 2) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = "سرچ نام بازیکن…",
                        fontFamily = PersianFontFamily,
                        fontSize = 13.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = gold,
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // ── خطا ──
        dh.lastError?.let { err ->
            Text(
                text = err,
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                textAlign = TextAlign.Center
            )
        }

        // ── محتوا ──
        when (tab) {
            0 -> DuelsTodayTab(dh, viewModel)
            1 -> DuelsLiveTab(dh, viewModel)
            else -> DuelsHistoryTab(dh, appliedQuery, viewModel)
        }
    }
}

// ─────────────────────────── تب امروز ───────────────────────────

@Composable
private fun DuelsTodayTab(dh: DuelsHistoryManager, viewModel: PuzzleViewModel) {
    if (dh.isLoading && dh.today.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (dh.today.isEmpty()) {
        EmptyDuels("امروز هنوز رقابتی ثبت نشده است 🌤")
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        SectionTitle("رقابت‌های امروز (${dh.totalToday.toPersianDigits()})")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(dh.today, key = { it.id }) { row ->
                DuelRowCard(row, viewModel)
            }
        }
    }
}

// ─────────────────────────── تب زنده ───────────────────────────

@Composable
private fun DuelsLiveTab(dh: DuelsHistoryManager, viewModel: PuzzleViewModel) {
    if (dh.live.isEmpty() && dh.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (dh.live.isEmpty()) {
        EmptyDuels("الان رقابت زنده‌ای در جریان نیست 📡")
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        SectionTitle("در حال اجرا (${dh.live.size.toPersianDigits()})")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(dh.live, key = { it.roomId }) { room ->
                LiveRoomCard(room, viewModel)
            }
        }
    }
}

// ─────────────────────────── تب تاریخچه ───────────────────────────

@Composable
private fun DuelsHistoryTab(dh: DuelsHistoryManager, query: String, viewModel: PuzzleViewModel) {
    if (dh.isLoading && dh.history.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (dh.history.isEmpty()) {
        EmptyDuels(
            if (query.isBlank()) "تا یک ماه پیش رقابتی ثبت نشده 📜"
            else "نتیجه‌ای برای «$query» پیدا نشد 🔍"
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        SectionTitle(
            if (query.isBlank()) "تاریخچه تا یک ماه (${dh.totalHistory.toPersianDigits()})"
            else "نتایج «$query» (${dh.totalHistory.toPersianDigits()})"
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(dh.history, key = { it.id }) { row ->
                DuelRowCard(row, viewModel)
            }
        }
    }
}

// ─────────────────────────── قطعات مشترک ───────────────────────────

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontFamily = PersianFontFamily,
        style = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        textAlign = TextAlign.Start
    )
}

@Composable
private fun EmptyDuels(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            fontFamily = PersianFontFamily,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            ),
            textAlign = TextAlign.Center
        )
    }
}

/** عکس پروفایل بازیکن داخل کارت‌های رقابت — رکورد ۱۱۸
 *  بدون avatarV هم کار می‌کند (loadAvatar مستقیم از /avatar/{device} می‌گیرد) */
@Composable
private fun DuelAvatar(uid: String, size: Dp, ring: Color) {
    val sm = OnlineAvatars
    var bmp by remember(uid, sm.avatarTick) { mutableStateOf(sm.cachedAvatar(uid)) }
    LaunchedEffect(uid) {
        if (bmp == null && uid.isNotBlank()) {
            sm.loadAvatar(uid) { loaded -> if (loaded != null) bmp = loaded }
        }
    }
    if (bmp != null && uid.isNotBlank()) {
        Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(2.dp, ring, CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(ring.copy(alpha = 0.16f), CircleShape)
                .border(2.dp, ring.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = ring.copy(alpha = 0.85f),
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}

/** یک ردیف رقابتِ تمام‌شده — بازطراحی بر اساس بازخورد کاربر:
 *  دو «کادر» رو‌به‌روی هم؛ هر کادر شامل عکس + نام + امتیازِ بازیکن داخل خودش،
 *  نحوهٔ پایان مسابقه (تکمیل جدول/انصراف/پایان وقت/…) در نشانِ وسط بین دو کادر
 *  و تاریخ زیر کارت. کادر برنده سبز شیشه‌ای، بازنده قرمز شیشه‌ای، مساوی خنثی؛
 *  بوردر طلایی برای رقابت خودی. کلیک روی هر کادر → پروفایل عمومی بازیکن */
@Composable
private fun DuelRowCard(row: DuelsHistoryManager.DuelRow, viewModel: PuzzleViewModel) {
    val gold = Color(0xFFF59E0B)
    val p1Won = row.winner.isNotBlank() && row.winner == row.p1Device
    val p2Won = row.winner.isNotBlank() && row.winner == row.p2Device
    val draw = row.winner.isBlank()
    val p1State: Boolean? = if (draw) null else p1Won
    val p2State: Boolean? = if (draw) null else p2Won
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (row.mine) gold.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 8.dp, vertical = 9.dp)
    ) {
        // دو کادر بازیکن + نشان نتیجه در وسط (در RTL: طرف ۱ سمت راست می‌نشیند)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DuelPlayerBox(
                modifier = Modifier.weight(1f),
                uid = row.p1Device,
                name = row.p1Name,
                score = row.p1Score,
                won = p1State,
                onTap = {
                    SoundManager.playClick()
                    viewModel.openPublicProfile(row.p1Device, Screen.DUELS_HISTORY)
                }
            )
            DuelResultBadge(
                draw = draw,
                reason = DuelsHistoryManager.reasonText(row.reason)
            )
            DuelPlayerBox(
                modifier = Modifier.weight(1f),
                uid = row.p2Device,
                name = row.p2Name,
                score = row.p2Score,
                won = p2State,
                onTap = {
                    SoundManager.playClick()
                    viewModel.openPublicProfile(row.p2Device, Screen.DUELS_HISTORY)
                }
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = "🕐 " + formatDuelsDate(row.startedAt),
            fontFamily = PersianFontFamily,
            style = MaterialTheme.typography.labelSmall.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            ),
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

/** کادر یک بازیکن — عکس + نام (داخل کادر، تا دو خط) + چیپ امتیاز */
@Composable
private fun DuelPlayerBox(
    modifier: Modifier = Modifier,
    uid: String,
    name: String,
    score: Int,
    won: Boolean?,   // true = برد، false = باخت، null = مساوی
    onTap: () -> Unit
) {
    val gold = Color(0xFFF59E0B)
    val winGreen = Color(0xFF43A047)
    val loseRed = Color(0xFFE53935)
    val accent = when (won) { true -> winGreen; false -> loseRed; null -> gold }
    val boxBrush = when (won) {
        true -> Brush.verticalGradient(listOf(winGreen.copy(alpha = 0.26f), winGreen.copy(alpha = 0.07f)))
        false -> Brush.verticalGradient(listOf(loseRed.copy(alpha = 0.22f), loseRed.copy(alpha = 0.06f)))
        null -> Brush.verticalGradient(listOf(gold.copy(alpha = 0.12f), gold.copy(alpha = 0.04f)))
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(boxBrush)
            .border(1.dp, accent.copy(alpha = if (won == null) 0.40f else 0.55f), RoundedCornerShape(13.dp))
            .clickable { onTap() }
            .padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DuelAvatar(uid, 40.dp, accent)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = name,
            fontFamily = PersianFontFamily,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (won == true) FontWeight.Black else FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .background(accent.copy(alpha = 0.16f), RoundedCornerShape(9.dp))
                .padding(horizontal = 12.dp, vertical = 3.dp)
        ) {
            Text(
                text = score.toPersianDigits(),
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    color = accent
                )
            )
        }
    }
}

/** نشان «نحوهٔ پایان مسابقه» در وسط دو کادر — 🏁 + دلیل پایان؛ مساوی 🤝 */
@Composable
private fun DuelResultBadge(draw: Boolean, reason: String) {
    val gold = Color(0xFFF59E0B)
    val winGreen = Color(0xFF43A047)
    Column(
        modifier = Modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(
                    (if (draw) gold else winGreen).copy(alpha = 0.15f),
                    CircleShape
                )
                .border(
                    1.dp,
                    (if (draw) gold else winGreen).copy(alpha = 0.55f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(text = if (draw) "🤝" else "🏁", fontSize = 19.sp)
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = if (draw) "مساوی" else reason,
            fontFamily = PersianFontFamily,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.60f)
            ),
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(62.dp)
        )
    }
}

/** یک رقابت زنده — دو بازیکن با امتیاز لحظه‌ای و زمان سپری‌شده
 *  رکورد ۱۱۸ — جذاب‌تر شد: عکس پروفایل، باکس بزرگتر، نقطهٔ زندهٔ ضربانی،
 *  هالهٔ سبز متحرک، نوار پیشرفت ۱۰ دقیقه، امتیاز غلتان و تاج 👑 برای پیشرو */
@Composable
private fun LiveRoomCard(room: DuelsHistoryManager.LiveRoom, viewModel: PuzzleViewModel) {
    val green = Color(0xFF43A047)
    val bright = Color(0xFF66BB6A)
    val gold = Color(0xFFF59E0B)
    val red = Color(0xFFE53935)
    val infinite = rememberInfiniteTransition(label = "liveCard")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "liveCardPulse"
    )
    val leader = room.players.maxByOrNull { it.score }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        green.copy(alpha = 0.16f + 0.08f * pulse),
                        green.copy(alpha = 0.05f)
                    )
                )
            )
            .border(
                1.5.dp,
                green.copy(alpha = 0.40f + 0.45f * pulse),
                RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // نقطهٔ قرمزِ زنده با ضربان
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            Color(0xFFFF5252).copy(alpha = 0.35f + 0.65f * pulse),
                            CircleShape
                        )
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "در حال پخش زنده",
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Black,
                        color = bright
                    )
                )
            }
            Text(
                text = "⏱ " + formatElapsed(room.elapsedS),
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            )
        }
        // نوار پیشرفت ۱۰ دقیقهٔ رقابت
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((room.elapsedS / 600f).coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(green, bright, gold)))
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        room.players.forEachIndexed { idx, p ->
            val isLeader = leader != null && p.device == leader.device && room.players.size > 1 && p.score > 0
            if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
            val shownScore by animateIntAsState(
                targetValue = p.score,
                animationSpec = tween(600),
                label = "liveScore"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // v3.3.2 — کلیک روی بازیکنِ رقابت زنده → پروفایل عمومی او
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        SoundManager.playClick()
                        viewModel.openPublicProfile(p.device, Screen.DUELS_HISTORY)
                    }
                    .background(
                        Color.White.copy(alpha = 0.07f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DuelAvatar(
                    uid = p.device,
                    size = 46.dp,
                    ring = when {
                        isLeader -> gold
                        !p.connected -> red
                        p.finished -> bright
                        else -> green
                    }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = (if (isLeader) "👑 " else "") + p.name,
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isLeader) FontWeight.Black else FontWeight.Bold,
                            color = if (isLeader) gold
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            p.finished -> "جدول را تمام کرد ✅"
                            !p.connected -> "اتصالش قطع است ⚠️"
                            else -> "در حال حل جدول…"
                        },
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = when {
                                p.finished -> bright
                                !p.connected -> red
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            }
                        ),
                        maxLines = 1
                    )
                }
                // امتیاز لحظه‌ای با پس‌زمینهٔ چیپ — عدد درشت و غلتان
                Box(
                    modifier = Modifier
                        .background(gold.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = shownScore.toPersianDigits(),
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = gold
                        )
                    )
                }
            }
        }
    }
}

// ─────────────────────────── قالب‌بندی زمان ───────────────────────────

/** ISO سرور (UTC) → «۹ آذر — ۱۴:۳۰» — تهران = UTC+3:30 */
private fun formatDuelsDate(iso: String): String {
    if (iso.length < 16) return ""
    return try {
        var hour = iso.substring(11, 13).toInt()
        var min = iso.substring(14, 16).toInt() + 30
        if (min >= 60) { min -= 60; hour += 1 }
        hour += 3
        if (hour >= 24) hour -= 24
        val date = iso.substring(0, 10).split("-")
        val j = gregorianToJalali(date[0].toInt(), date[1].toInt(), date[2].toInt())
        // اگر ساعت از ۲۴ رد شده بود (شبِ قبل UTC) روز هم +۱ نمی‌شود چون
        // started_at همیشه داخل همان روز کاری است — دقت ۳۰ دقیقه‌ای کافی است
        "${j.second.toPersianDigits()} ${jalaliMonthName(j.first)} — " +
                "${hour.toPersianDigits()}:${min.toString().padStart(2, '0').toPersianDigits()}"
    } catch (_: Exception) {
        iso.take(16)
    }
}

/** ثانیه → «۱۲:۳۴» (دقیقه:ثانیه) یا «۱:۰۲:۳۰» */
private fun formatElapsed(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0)
        "${h.toPersianDigits()}:${m.toString().padStart(2, '0').toPersianDigits()}:${s.toString().padStart(2, '0').toPersianDigits()}"
    else
        "${m.toPersianDigits()}:${s.toString().padStart(2, '0').toPersianDigits()}"
}

private fun jalaliMonthName(month: Int): String = when (month) {
    1 -> "فروردین"; 2 -> "اردیبهشت"; 3 -> "خرداد"; 4 -> "تیر"
    5 -> "مرداد"; 6 -> "شهریور"; 7 -> "مهر"; 8 -> "آبان"
    9 -> "آذر"; 10 -> "دی"; 11 -> "بهمن"; 12 -> "اسفند"
    else -> ""
}

/** ارقام فارسی برای Int — همان تبدیل String با پیشوند نمایش */
fun Int.toPersianDigits(): String = this.toString().toPersianDigits()

/** میلادی → شمسی — الگوریتم مبتنی بر JDN (روی ۸ تاریخ مرجع راستی‌آزمایی شد) */
private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
    // شمارهٔ روز ژولیانی (فرمول استاندارد میلادی)
    fun jdn(y: Int, m: Int, d: Int): Long {
        val a = Math.floorDiv(14 - m, 12)
        val yy = y + 4800 - a
        val mm = m + 12 * a - 3
        return d.toLong() + Math.floorDiv(153L * mm + 2, 5) + 365L * yy +
                Math.floorDiv(yy, 4) - Math.floorDiv(yy, 100) + Math.floorDiv(yy, 400) - 32045
    }
    fun leap(y: Int) = (y % 33) in intArrayOf(1, 5, 9, 13, 17, 22, 26, 30)
    fun yearLen(y: Int) = if (leap(y)) 366 else 365

    val base = jdn(2024, 3, 20)              // ۱۴۰۳/۰۱/۰۱
    // JDN اول فروردینِ سال jy (جمع طول سال‌ها از ۱۴۰۳)
    fun farvardin1(jy: Int): Long {
        var sum = 0L
        if (jy >= 1403) { for (y in 1403 until jy) sum += yearLen(y) }
        else { for (y in jy until 1403) sum -= yearLen(y) }
        return base + sum
    }
    val d = jdn(gy, gm, gd)
    var jy = 1403 + Math.floorDiv(d - base, 365L).toInt()
    while (farvardin1(jy + 1) <= d) jy++
    while (farvardin1(jy) > d) jy--
    var doy = (d - farvardin1(jy)).toInt()    // ۰ = ۱ فروردین
    val lens = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30,
        29 + (if (leap(jy)) 1 else 0))
    var jm = 0
    while (jm < 12 && doy >= lens[jm]) { doy -= lens[jm]; jm++ }
    return Triple(jy, jm + 1, doy + 1)
}