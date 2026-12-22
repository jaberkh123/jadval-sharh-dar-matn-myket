package com.aistudio.sharhdarmatn.online

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aistudio.sharhdarmatn.R
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.toPersianDigits

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  قفسهٔ مدال‌ها (پورت کامل از جدول بزرگسال v2.22) — موتور کانفیگ‌پذیر
 * ────────────────────────────────────────────────────────────────────────────
 *  • فقط مدال‌های کسب‌شده نمایش داده می‌شوند (بدون قفل)
 *  • ۴ مدال در هر ردیف؛ تپ روی مدال → دیالوگ بزرگ + راهنمای کسب
 *  • تصاویر ۳۷۳×۶۶۹ کشیده‌اند — همیشه با aspectRatio نمایش داده می‌شوند
 */
object MedalShelfUi {
    /** نسبت تصویر مدال (عرض÷ارتفاع) */
    const val MEDAL_ASPECT = 373f / 669f

    /** ترتیب مدال → تصویر (۱..۱۰) — همان هنر جدول بزرگسال */
    fun medalResOf(order: Int): Int = when (order) {
        1 -> R.drawable.medal_rank_1
        2 -> R.drawable.medal_rank_2
        3 -> R.drawable.medal_rank_3
        4 -> R.drawable.medal_rank_4
        5 -> R.drawable.medal_rank_5
        6 -> R.drawable.medal_rank_6
        7 -> R.drawable.medal_rank_7
        8 -> R.drawable.medal_rank_8
        9 -> R.drawable.medal_rank_9
        10 -> R.drawable.medal_rank_10
        else -> R.drawable.medal_rank_1
    }
}

/**
 * تصویر یک مدال — اگر مدیر از پنل (تب «🏆 قوانین مدال‌ها») تصویر یا گیف
 * گذاشته باشد از سرور و با پشتیبانی گیف متحرک نمایش داده می‌شود؛ وگرنه
 * تصویر پیش‌فرض خود اپ. هر تغییر تصویر در پنل نسخهٔ media_v را بالا می‌برد
 * و همین‌جا کش باطل می‌شود.
 */
@Composable
fun MedalImage(order: Int, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val cfg = MedalManager.config          // تغییر نردبان/تصویر سرور → بارگذاری دوباره
    val v = remember(order, cfg) { cfg.ladder.getOrNull(order - 1)?.mediaV ?: 0 }
    var drawable by remember(order, v) {
        mutableStateOf(if (v > 0) MedalMediaManager.cached(order, v) else null)
    }
    var loaded by remember(order, v) { mutableStateOf(v <= 0 || drawable != null) }
    LaunchedEffect(order, v) {
        if (v > 0 && drawable == null) {
            MedalMediaManager.load(order, v) { d ->
                drawable = d
                loaded = true
            }
        }
    }
    val d = drawable
    when {
        v > 0 && d != null -> AndroidView(
            factory = { ctx ->
                android.widget.ImageView(ctx).apply {
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(d)
                }
            },
            update = { it.setImageDrawable(d) },
            modifier = modifier
        )
        v > 0 && !loaded -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color(0xFFF59E0B)
            )
        }
        else -> Image(
            painter = painterResource(MedalShelfUi.medalResOf(order)),
            contentDescription = contentDescription,
            modifier = modifier
        )
    }
}

private data class ShelfMedal(val order: Int, val name: String, val guide: String, val isCurrent: Boolean)

/**
 * کارت قفسهٔ مدال‌ها در پروفایل — هدر: درجهٔ فعلی + شمار مدال؛
 * فوتر: پیشرفت تا مدال بعدی (کلمه/جدول/شرط‌های خداجدول — بسته به مد سرور).
 *
 * @param progress پیشرفت در مد فعلی (کلمات درست یا تعداد جدول‌های حل‌شده)
 * @param englishSolved تعداد جدول‌های انگلیسی کامل‌شده (شرط اختیاری خداجدول)
 * @param puzzlesSolved کل جدول‌های کامل‌شده — شرط ۵۰۰ جدولیِ خداجدول در مد words
 */
@Composable
fun MedalShelfCard(progress: Int, englishSolved: Int, puzzlesSolved: Int = 0) {
    val gold = Color(0xFFF59E0B)
    val earned = MedalManager.earnedRankOrders
    val currentOrder = MedalManager.currentRankOrder
    val cfgTick = MedalManager.config   // تغییر کانفیگ سرور → متن‌ها تازه شود
    val items = remember(earned, currentOrder, cfgTick) {
        buildList {
            for (o in 1..MedalManager.TOP_ORDER) {
                if (o in earned) {
                    add(ShelfMedal(o, MedalManager.nameOf(o), MedalManager.earnGuideOf(o), o == currentOrder))
                }
            }
        }
    }
    var selected by remember { mutableStateOf<ShelfMedal?>(null) }
    val toNext = remember(progress, englishSolved, puzzlesSolved, cfgTick) {
        MedalManager.nextGoal(progress, englishSolved, puzzlesSolved)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, gold.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "جایگاه مدال‌ها",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Text(
                    text = "${items.size}".toPersianDigits() + " مدال • درجه: " + MedalManager.currentRankName,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = gold,
                        fontSize = 11.sp
                    )
                )
            }

            if (items.isEmpty()) {
                Text(
                    text = if (MedalManager.isWordsMode)
                        "با رسیدن به ${MedalManager.faGrouped(MedalManager.thresholds()[0])} کلمهٔ درست، اولین مدال شما (سرباز حرفه‌ای) داده می‌شود 🏅"
                    else
                        "با حل کردن ${MedalManager.faGrouped(MedalManager.thresholds()[0])} جدول، اولین مدال شما (سرباز حرفه‌ای) داده می‌شود 🏅",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                )
            } else {
                items.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { m ->
                            ShelfMedalItem(
                                m = m,
                                gold = gold,
                                modifier = Modifier.weight(1f),
                                onTap = { selected = m }
                            )
                        }
                        repeat(4 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }

            Text(
                text = when {
                    toNext == null ->
                        "همهٔ مدال‌ها را گرفتید — شما خداجدول هستید! 🏆"
                    toNext.kind == "top-puzzles" ->
                        "برای مدال «خداجدول» فقط ${toNext.remaining.toString().toPersianDigits()} جدول دیگر مانده 🧩"
                    toNext.kind == "english" ->
                        "برای مدال «خداجدول» فقط ${toNext.remaining.toString().toPersianDigits()} جدول انگلیسی دیگر مانده 🇬🇧"
                    MedalManager.isWordsMode ->
                        "شما ${progress.toString().toPersianDigits()} کلمهٔ درست حل کرده‌اید — ${toNext.remaining.toString().toPersianDigits()} کلمهٔ دیگر تا مدال بعدی"
                    else ->
                        "شما ${progress.toString().toPersianDigits()} جدول حل کرده‌اید — ${toNext.remaining.toString().toPersianDigits()} جدول دیگر تا مدال بعدی"
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    fontSize = 10.sp
                )
            )
        }
    }

    selected?.let { m ->
        MedalDetailDialog(medal = m, onDismiss = { selected = null })
    }
}

/** یک خانهٔ مدال در قفسه — تپ‌پذیر */
@Composable
private fun ShelfMedalItem(
    m: ShelfMedal,
    gold: Color,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                SoundManager.playClick()
                onTap()
            }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MedalImage(
                order = m.order,
                contentDescription = m.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(MedalShelfUi.MEDAL_ASPECT)
            )
            if (m.isCurrent) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .border(2.dp, gold, CircleShape)
                )
            }
        }
        Text(
            text = m.name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** دیالوگ جزئیات مدال — تصویر بزرگ + راهنمای کسب */
@Composable
private fun MedalDetailDialog(medal: ShelfMedal, onDismiss: () -> Unit) {
    val gold = Color(0xFFF59E0B)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = medal.name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MedalImage(
                    order = medal.order,
                    contentDescription = medal.name,
                    modifier = Modifier
                        .height(230.dp)
                        .aspectRatio(MedalShelfUi.MEDAL_ASPECT)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = gold.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = "کسب شده ✓",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = gold,
                            fontSize = 11.sp
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = medal.guide,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    ),
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "فهمیدم", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/** پنجرهٔ پاداش مدال — بلافاصله بعد از تکمیل جدولی که مدال تازه می‌دهد */
@Composable
fun MedalAwardDialog(
    title: String,
    message: String,
    medalOrder: Int,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = Color(0xFFFFD700),
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MedalImage(
                    order = medalOrder,
                    contentDescription = "مدال جدید",
                    modifier = Modifier
                        .height(120.dp)
                        .aspectRatio(MedalShelfUi.MEDAL_ASPECT)
                )
                Box(
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = "مدال در جایگاه مدال‌های پروفایل شما ثبت شد. پیروز باشید! 🎖️",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "بسیار عالی",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}
