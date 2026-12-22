package com.aistudio.sharhdarmatn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.data.DailyChallengeManager as DCM
import com.aistudio.sharhdarmatn.online.TopsAvatar

// ─────────────────────────────────────────────────────────────────────────────
//  چالش روزانه تراویا — سه صفحه: توضیح، آزمون، نتیجه (نتیجه/نفرات برتر/نظرات)
//  + دکمهٔ بالای صفحهٔ خانه با حالت هشدار (v2.14)
// ─────────────────────────────────────────────────────────────────────────────

private val DailyGreen = Color(0xFF2E9E5B)
private val DailyRed = Color(0xFFD64545)
private val DailyGold = Color(0xFFF5A524)
private val DailyBlue = Color(0xFF3B82F6)
private val DailyPurple = Color(0xFF7C3AED)
private val DailyPurpleDark = Color(0xFF5B21B6)

/** زمان mm:ss با ارقام فارسی */
private fun mmss(totalS: Int): String {
    val m = totalS / 60
    val s = totalS % 60
    return "%02d:%02d".format(m, s).toPersianDigits()
}

// ──────────────────────────── دکمهٔ خانه ────────────────────────────

@Composable
fun DailyHomeButton(viewModel: PuzzleViewModel) {
    val dcm = DCM
    val alert = dcm.alertActive()

    // تازه‌سازی یک‌بار در هر روز هنگام دیده‌شدن خانه (برای حالت هشدار)
    LaunchedEffect(dcm.fetchedDate, dcm.phase) {
        if (dcm.fetchedDate != dcm.tehranToday() && dcm.phase != DCM.Phase.LOADING) {
            dcm.fetchDaily()
        }
    }

    val pulse = rememberInfiniteTransition(label = "dailyPulse")
    val glow by pulse.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "dailyGlow"
    )

    val doneToday = dcm.isDoneTodayLocal()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // ── دکمهٔ اصلی: چالش تراویا / نتیجهٔ امروز (بعد از حل) ──
        Box(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .then(
                    if (alert) Modifier.border(
                        2.dp, DailyRed.copy(alpha = glow), RoundedCornerShape(18.dp)
                    ) else Modifier
                )
                .background(
                    brush = Brush.horizontalGradient(
                        listOf(DailyPurple, DailyPurpleDark)
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
                .clickable {
                    SoundManager.playClick()
                    if (dcm.quizPhase == DCM.QuizPhase.PLAYING) {
                        // تست در جریان است: بازگشت به همان آزمونِ متوقف‌شده (بدون ری‌استارت)
                        viewModel.navigateTo(Screen.DAILY_QUIZ)
                    } else if (dcm.quizPhase == DCM.QuizPhase.FINISHED) {
                        viewModel.navigateTo(Screen.DAILY_RESULT)
                    } else if (doneToday) {
                        viewModel.navigateTo(Screen.DAILY_RESULT)
                    } else {
                        dcm.fetchDaily(onReady = {
                            when (dcm.phase) {
                                DCM.Phase.DONE_TODAY -> viewModel.navigateTo(Screen.DAILY_RESULT)
                                else -> viewModel.navigateTo(Screen.DAILY_INTRO)
                            }
                        })
                    }
                }
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = if (doneToday) "🏁" else "🌟", fontSize = 18.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (doneToday) "نتیجهٔ امروز" else "چالش روزانه تراویا",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    lineHeight = 14.sp
                )
            }
            if (alert) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(
                            3.dp, DailyRed.copy(alpha = glow * 0.55f),
                            RoundedCornerShape(18.dp)
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(14.dp)
                        .background(DailyRed.copy(alpha = glow), CircleShape)
                )
            }
        }

        // ── دکمهٔ «برترین‌ها» (کلی/دیروز/رقابت — مثل جدول بزرگسال) ──
        Box(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF0096C7), Color(0xFF0077B6))
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
                .clickable {
                    SoundManager.playClick()
                    viewModel.openLeaderboards()
                }
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "🏆", fontSize = 18.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "برترین‌ها",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

// ──────────────────────────── صفحهٔ توضیح ────────────────────────────

@Composable
fun DailyIntroScreen(viewModel: PuzzleViewModel) {
    val dcm = DCM

    // چک جایزهٔ در انتظار (۳ نفر اول روز قبل) — v2.19
    LaunchedEffect(Unit) { dcm.checkRewards() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // نوار بالا
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.HOME)
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "🌟 چالش روزانه تراویا",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (dcm.phase) {
            DCM.Phase.LOADING -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "در حال گرفتن سوالات امروز از سرور…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            DCM.Phase.ERROR -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(text = "📡", fontSize = 42.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = dcm.errorNote.ifBlank { "خطا در دریافت سوالات" },
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(onClick = {
                        SoundManager.playClick()
                        dcm.fetchDaily()
                    }) { Text("تلاش دوباره") }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // کارت قوانین
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            RuleRow("🧭", "این چالش از سوالات عمومی تراویا است.")
                            RuleRow("⏱️", "شما ۲۰ دقیقه وقت دارید که به ۳۵ سوال عمومی پاسخ دهید.")
                            RuleRow("⏸", "می‌توانید تا ۳ بار تست را متوقف کنید (تایمر هم می‌ایستد)؛ توقف چهارم یعنی پایان تست.")
                            RuleRow("🟩", "پاسخ درست سبز و پاسخ غلط قرمز می‌شود؛ پاسخِ انتخاب‌شده دیگر قابل تغییر نیست.")
                            RuleRow("💎", "هر پاسخ درست ۲ کریستال و هر دو پاسخ غلط ۱ کریستال کم می‌کند — کریستال‌ها همان لحظه به کیف شما می‌رود.")
                            RuleRow("⚡", "رتبهٔ شما همان لحظه در جدول زندهٔ امروز ثبت می‌شود؛ لیست امروز و برترین‌های کلی را هر وقت بخواهید می‌بینید.")
                            RuleRow("🎁", "نفر اول ۲۰۰ ، نفر دوم ۱۵۰ و نفر سوم ۱۰۰ کریستال جایزه می‌گیرد — فردا هنگام باز کردن چالش تحویل می‌دهید.")
                            RuleRow("🌙", "هر روز یک چالش تازه؛ فقط یک‌بار در روز می‌توانید تست بدهید.")
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // دکمهٔ شروع
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            dcm.startQuiz()
                            viewModel.navigateTo(Screen.DAILY_QUIZ)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DailyPurple),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "🚀 شروع تست",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "با زدن «شروع تست»، زمان‌بندی ۲۰ دقیقه‌ای آغاز می‌شود.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    // پنجرهٔ جایزهٔ ۳ نفر اول — v2.19
    dcm.pendingReward?.let { rw ->
        RewardDialog(dcm, rw, viewModel)
    }
}

@Composable
private fun RuleRow(icon: String, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(text = icon, fontSize = 15.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            lineHeight = 20.sp
        )
    }
}

// ──────────────────────────── صفحهٔ آزمون ────────────────────────────

@Composable
fun DailyQuizScreen(viewModel: PuzzleViewModel) {
    val dcm = DCM

    // v2.26 — بازگشتِ سیستم وسط آزمون = مصرف یکی از ۳ توقف؛ بار چهارم «از بازی خارج شدید»
    // (دیالوگ «پایان تست؟» با بک بسته می‌شود، نه مصرف توقف)
    BackHandler(enabled = dcm.quizPhase == DCM.QuizPhase.PLAYING) {
        if (dcm.showFinishConfirm) {
            dcm.showFinishConfirm = false
        } else {
            SoundManager.playClick()
            val finished = dcm.onQuizBack()
            if (!finished) viewModel.navigateTo(Screen.HOME)
        }
    }

    // تمام‌شدن آزمون (پایان وقت، پایان تست یا توقف چهارم) → صفحهٔ نتیجه
    LaunchedEffect(dcm.quizPhase) {
        if (dcm.quizPhase == DCM.QuizPhase.FINISHED) {
            // کریستال چالش: هر درست ۲+ و هر دو غلط ۱− — فقط یک‌بار در هر اجرا (v2.19)
            if (!dcm.crystalCreditedRun) {
                dcm.crystalCreditedRun = true
                viewModel.addCoins(dcm.computeCrystalDelta(dcm.correctCount(), dcm.wrongCount()))
            }
            viewModel.navigateTo(Screen.DAILY_RESULT)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        // نوار بالا: بازگشت + شمارهٔ سوال + توقف + تایمر
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    val finished = dcm.onQuizBack()
                    if (!finished) viewModel.navigateTo(Screen.HOME)
                },
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "سوال ${(dcm.quizIndex + 1).toString().toPersianDigits()} از ${dcm.questions.size.toString().toPersianDigits()}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // دکمهٔ توقف — تا ۳ بار؛ بعد از آن = پایان تست (v2.19)
                val pausesLeft = dcm.pausesLeft
                Box(
                    modifier = Modifier
                        .background(
                            if (pausesLeft > 0) DailyPurple.copy(alpha = 0.12f)
                            else DailyRed.copy(alpha = 0.12f),
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (pausesLeft > 0) DailyPurple else DailyRed,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            SoundManager.playClick()
                            if (dcm.quizPhase != DCM.QuizPhase.PLAYING || dcm.paused) return@clickable
                            if (pausesLeft > 0) dcm.pauseQuiz() else dcm.finishQuiz(auto = false)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (pausesLeft > 0) "⏸ ${pausesLeft.toString().toPersianDigits()}" else "⏹ پایان",
                        color = if (pausesLeft > 0) DailyPurple else DailyRed,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                val urgent = dcm.remainingS <= 120
                Box(
                    modifier = Modifier
                        .background(
                            if (urgent) DailyRed.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (urgent) DailyRed else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "⏱ ${mmss(dcm.remainingS)}",
                        color = if (urgent) DailyRed else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // نوار پیشرفت پاسخ‌ها
        LinearProgressIndicator(
            progress = {
                if (dcm.questions.isEmpty()) 0f
                else dcm.answeredCount().toFloat() / dcm.questions.size
            },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // بدنهٔ سوال
        val q = dcm.questions.getOrNull(dcm.quizIndex)
        if (q == null) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(text = "سوالی برای نمایش نیست", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            // ── رکورد ۹۴ — فیکس «فقط ۳ گزینه دیده می‌شود»: بدنهٔ سؤال و همهٔ گزینه‌ها
            //    یک‌جا اسکرول می‌شوند تا روی هر اندازهٔ صفحه همهٔ پاسخ‌ها در دسترس‌اند؛
            //    کارت سؤال هم ارتفاع ثابت ندارد تا گزینه‌ها را از صفحه بیرون نبرد.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = q.q,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold, lineHeight = 24.sp
                        )
                    )
                }

                // گزینه‌ها
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val myPick = dcm.picked.getOrNull(dcm.quizIndex) ?: -1
                    val revealed = myPick != -1
                    q.options.forEachIndexed { i, opt ->
                        val isCorrect = i == q.answer
                        val isMine = i == myPick
                        val bg by animateColorAsState(
                            when {
                                revealed && isCorrect -> DailyGreen.copy(alpha = 0.16f)
                                revealed && isMine -> DailyRed.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            }, label = "optBg"
                        )
                        val border by animateColorAsState(
                            when {
                                revealed && isCorrect -> DailyGreen
                                revealed && isMine -> DailyRed
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                            }, label = "optBorder"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg, RoundedCornerShape(14.dp))
                                .border(1.5.dp, border, RoundedCornerShape(14.dp))
                                .clickable(enabled = !revealed) {
                                    dcm.pickAnswer(i)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .background(
                                        if (revealed && (isCorrect || isMine))
                                            if (isCorrect) DailyGreen else DailyRed
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (revealed && (isCorrect || isMine)) {
                                    Icon(
                                        imageVector = if (isCorrect) Icons.Default.Check else Icons.Default.Close,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text(
                                        text = ('۱' + i).toString(),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (revealed && (isCorrect || isMine))
                                        FontWeight.Black else FontWeight.Medium
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // ناوبری پایین: قبلی / بعدی / پایان تست
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    SoundManager.playClick()
                    dcm.prev()
                },
                enabled = dcm.quizIndex > 0,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("‹ قبلی", fontWeight = FontWeight.Bold) }

            OutlinedButton(
                onClick = {
                    SoundManager.playClick()
                    dcm.next()
                },
                enabled = dcm.quizIndex < dcm.questions.size - 1,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("بعدی ›", fontWeight = FontWeight.Bold) }

            Button(
                onClick = {
                    SoundManager.playClick()
                    dcm.showFinishConfirm = true
                },
                modifier = Modifier.weight(1.1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DailyGreen),
                shape = RoundedCornerShape(12.dp)
            ) { Text("✅ پایان تست", fontWeight = FontWeight.Black) }
        }
    }

    // پوشش توقف — سوالات دیده نمی‌شوند و تایمر متوقف است (v2.19)
    if (dcm.paused) {
        PauseOverlay(dcm)
    }
    }

    // v2.26 — مسیر «خروج بدون ثبت نتیجه» حذف شد؛ بازگشت = توقفِ شماره‌دار

    // تأیید پایان تست
    if (dcm.showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { dcm.showFinishConfirm = false },
            title = { Text("پایان تست؟", fontWeight = FontWeight.Black) },
            text = {
                Text(
                    "شما به ${dcm.answeredCount().toString().toPersianDigits()} سوال از " +
                            "${dcm.questions.size.toString().toPersianDigits()} سوال پاسخ داده‌اید. " +
                            "بعد از پایان، پاسخ‌ها قابل تغییر نیستند."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dcm.showFinishConfirm = false
                    dcm.finishQuiz(auto = false)
                }) { Text("بله، پایان", color = DailyGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { dcm.showFinishConfirm = false }) { Text("ادامهٔ تست") }
            }
        )
    }
}

// ──────────────────────────── پوشش توقف ────────────────────────────

@Composable
private fun PauseOverlay(dcm: DCM) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.98f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* جلوگیری از عبور لمس به سوالات */ },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "⏸", fontSize = 54.sp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "تست متوقف شد",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "تایمر متوقف است • توقف‌های باقی‌مانده: ${dcm.pausesLeft.toString().toPersianDigits()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    SoundManager.playClick()
                    dcm.resumeQuiz()
                },
                colors = ButtonDefaults.buttonColors(containerColor = DailyPurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Text(
                    text = "▶ ادامهٔ تست",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "هر توقف یا بازگشت یکی از ۳ مجاز را مصرف می‌کند؛ چهارمی = پایان تست",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
        }
    }
}

// ──────────────────────────── صفحهٔ نتیجه (نتیجه/نفرات برتر/نظرات) ────────────────────────────

@Composable
fun DailyResultScreen(viewModel: PuzzleViewModel) {
    val dcm = DCM
    var tab by remember { mutableIntStateOf(0) }
    var commentText by remember { mutableStateOf("") }
    var commentMsg by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        dcm.checkRewards()   // v2.20 — جایزهٔ در انتظار حتی با ورود مستقیم به نتیجه
        dcm.fetchDailyBoard()
        dcm.fetchComments()
        // v2.21 — سلف‌هیل: اگر با ورود مستقیم نتیجهٔ من خالی ماند (ری‌استارت اپ،
        // حل در نسخهٔ قبلی، حافظهٔ محلی) یک‌بار از سرور گرفته می‌شود
        if (dcm.myResult == null && !dcm.submitting) dcm.fetchDaily()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        // نوار بالا
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.HOME)
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "🏁 نتیجهٔ امروز",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))

        // تب‌ها — v2.20: دو تب (نتیجهٔ من + نظرات)؛ برترین‌ها صفحهٔ جدا دارد
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 },
                text = { Text("نتیجهٔ من", fontWeight = FontWeight.Bold) })
            Tab(selected = tab == 1, onClick = { tab = 1 },
                text = { Text("نظرات", fontWeight = FontWeight.Bold) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (tab) {
            0 -> ResultTab(dcm)
            else -> CommentsTab(dcm, commentText, { commentText = it }, commentMsg, { commentMsg = it })
        }
    }

    // پنجرهٔ جایزهٔ ۳ نفر اول (۲۰۰/۱۵۰/۱۰۰ کریستال) — v2.19
    dcm.pendingReward?.let { rw ->
        RewardDialog(dcm, rw, viewModel)
    }
}

// ──────────────────── برترین‌های تراویا (v2.20) — امروز/کلی ────────────────────

@Composable
fun TriviaTopsScreen(viewModel: PuzzleViewModel) {
    val dcm = DCM
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        dcm.fetchDailyBoard()
        dcm.fetchOverallBoard()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        // نوار بالا
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.HOME)
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "🏆 برترین‌های تراویا",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ── تبلیغ همسان صفحهٔ «برترین‌های تراویا» (v2.30) — دقیقاً مثل ساختار تبلیغ
        //    صفحهٔ «بالاترین رتبه‌ها»ی جدول (v2.12): همان لایوت فشرده و همان جایگاه
        //    (بعد از هدر، قبل از لیست) با placement اختصاصی تراویا (c0be4965…) ──
        Spacer(modifier = Modifier.height(10.dp))

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 },
                text = { Text("برترین‌های امروز", fontWeight = FontWeight.Bold) })
            Tab(selected = tab == 1, onClick = { tab = 1 },
                text = { Text("برترین‌های کلی", fontWeight = FontWeight.Bold) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (tab) {
            0 -> BoardTab(dcm)
            else -> OverallTab(dcm, viewModel)
        }
    }
}

@Composable
private fun ResultTab(dcm: DCM) {
    val r = dcm.myResult
    if (dcm.submitting) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = dcm.submitNote.ifBlank { "در حال ثبت نتیجه…" },
                style = MaterialTheme.typography.bodyMedium
            )
        }
        return
    }
    if (r == null) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = dcm.submitNote.ifBlank { "هنوز نتیجه‌ای برای امروز ثبت نشده." },
                 style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (dcm.submitNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(dcm.submitNote, style = MaterialTheme.typography.labelMedium,
                     color = DailyRed, textAlign = TextAlign.Center)
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = dcm.submitNote.ifBlank { "نتیجهٔ شما در چالش روزانه تراویا:" },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("✅", "درست", r.correct.toString().toPersianDigits(), DailyGreen, Modifier.weight(1f))
                StatCard("❌", "غلط", r.wrong.toString().toPersianDigits(), DailyRed, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("🏆", "امتیاز", r.score.toString().toPersianDigits(), DailyGold, Modifier.weight(1f))
                StatCard("⏱️", "مدت", mmss(r.durationS), DailyBlue, Modifier.weight(1f))
            }
        }
        // رتبهٔ همان لحظه در جدول امروز (v2.19)
        item {
            val rank = dcm.myRank
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DailyGold.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "👑", fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (rank != null) {
                            Text(
                                text = "رتبهٔ شما در جدول امروز: ${rank.rank.toString().toPersianDigits()} از ${rank.total.toString().toPersianDigits()} نفر",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Black),
                                color = DailyGold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "⚡ همین لحظه در رتبه‌بندی زندهٔ امروز ثبت شد",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        } else if (dcm.rankLoading || dcm.submitting) {
                            Text(
                                text = "در حال گرفتن رتبهٔ امروز…",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        } else {
                            Text(
                                text = "رتبهٔ امروز موقتاً در دسترس نیست — بعداً در تب «امروز» ببینید",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
        // کریستال چالش: هر درست ۲+ و هر دو غلط ۱− (v2.19؛ v2.24 — کریستال به‌جای سکه)
        item {
            val cd = dcm.computeCrystalDelta(r.correct, r.wrong)
            val cdText = if (cd >= 0) "+${cd.toString().toPersianDigits()}" else "−${(-cd).toString().toPersianDigits()}"
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = (if (cd >= 0) DailyGreen else DailyRed).copy(alpha = 0.10f)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "💎", fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "کریستال این چالش: $cdText",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Black),
                            color = if (cd >= 0) DailyGreen else DailyRed
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "هر پاسخ درست ۲+ • هر دو پاسخ غلط ۱− • همین حالا به کیف شما اضافه شد",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = DailyPurple.copy(alpha = 0.08f)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "⚡ رتبه‌بندی زنده است — لیست امروز و برترین‌های کلی را هر وقت بخواهید می‌بینید. 🎁 نفرات ۱ تا ۳ هر روز ۲۰۰/۱۵۰/۱۰۰ کریستال جایزه می‌گیرند.",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun StatCard(icon: String, label: String, value: String, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = icon, fontSize = 20.sp)
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            )
        }
    }
}

@Composable
// رکورد ۹۵ — کلیک روی هر ردیف (اسم بازیکن) → پروفایل عمومی همان بازیکن
// v3.4.2 — از private خارج شد تا تب «تراویا» صفحهٔ برترین‌ها هم از آن استفاده کند؛
// پارامتر viewModel حذف شد (بدنه استفاده نمی‌کرد و لیدربرد viewModel پکیج online دارد)
fun BoardTab(dcm: DCM) {
    if (dcm.boardLoading && dcm.board.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) { CircularProgressIndicator() }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "👑 نفرات برتر امروز — ${dcm.boardCount.toString().toPersianDigits()} شرکت‌کننده (تا ۱۰۰ نفر) • بیشترین درست، کمترین زمان",
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (dcm.board.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "🦗", fontSize = 38.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text("هنوز کسی امروز تست نداده — اولین نفر باش!",
                     style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(dcm.board, key = { it.rank }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (row.isSelf) DailyPurple.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                RoundedCornerShape(14.dp)
                            )
                            .border(
                                1.dp,
                                if (row.isSelf) DailyPurple else Color.Transparent,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (row.rank) {
                                1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"
                                else -> row.rank.toString().toPersianDigits()
                            },
                            fontSize = if (row.rank <= 3) 20.sp else 15.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.width(if (row.rank <= 3) 34.dp else 26.dp)
                        )
                        // رکورد ۹۹ — عکس پروفایل بازیکن در برترین‌های تراویا (همان کامپوزابل برترین‌های جدول)
                        TopsAvatar(uid = row.uid, avatarV = row.avatarV, size = 40.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = row.name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (row.isSelf) FontWeight.Black else FontWeight.Bold
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "🏆 ${row.score.toString().toPersianDigits()}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = DailyGold
                            )
                            Text(
                                text = "✅${row.correct.toString().toPersianDigits()} • ${mmss(row.durationS)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ──────────────────────────── تب برترین‌های کلی ────────────────────────────

@Composable
private fun OverallTab(dcm: DCM, viewModel: PuzzleViewModel) {
    if (dcm.overallLoading && dcm.overallBoard.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) { CircularProgressIndicator() }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "🌟 برترین‌های تراویا — مجموع امتیاز کل روزها (${dcm.overallCount.toString().toPersianDigits()} بازیکن، تا ۱۰۰ نفر)",
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        dcm.myOverall?.let { mo ->
            Text(
                text = "🏆 امتیاز کلی شما: ${mo.points.toString().toPersianDigits()} • رتبه: ${mo.rank.toString().toPersianDigits()}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                color = DailyGold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        if (dcm.overallBoard.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "🌟", fontSize = 38.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "هنوز امتیازی ثبت نشده — با هر چالش، امتیاز کلی شما بیشتر می‌شود",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(dcm.overallBoard, key = { it.rank }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (row.isSelf) DailyPurple.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                RoundedCornerShape(14.dp)
                            )
                            .border(
                                1.dp,
                                if (row.isSelf) DailyPurple else Color.Transparent,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (row.rank) {
                                1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"
                                else -> row.rank.toString().toPersianDigits()
                            },
                            fontSize = if (row.rank <= 3) 20.sp else 15.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.width(if (row.rank <= 3) 34.dp else 26.dp)
                        )
                        // رکورد ۹۹ — عکس پروفایل بازیکن در برترین‌های تراویا (همان کامپوزابل برترین‌های جدول)
                        TopsAvatar(uid = row.uid, avatarV = row.avatarV, size = 40.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = row.name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (row.isSelf) FontWeight.Black else FontWeight.Bold
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Text(
                            text = "🏆 ${row.points.toString().toPersianDigits()}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = DailyGold
                        )
                    }
                }
            }
        }
    }
}

// ──────────────────────────── پنجرهٔ جایزهٔ ۳ نفر اول ────────────────────────────

@Composable
private fun RewardDialog(dcm: DCM, rw: DCM.RewardInfo, viewModel: PuzzleViewModel) {
    AlertDialog(
        onDismissRequest = { dcm.dismissReward() },
        title = { Text("🎁 جایزهٔ تراویا", fontWeight = FontWeight.Black) },
        text = {
            Text(
                "شما در چالش ${rw.date.toPersianDigits()} رتبهٔ ${rw.rank.toString().toPersianDigits()} را کسب کردید!\n\n" +
                        "جایزهٔ شما: 💎 ${rw.crystals.toString().toPersianDigits()} کریستال"
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    SoundManager.playClick()
                    dcm.claimReward { ok, info, _ ->
                        if (ok && info != null) viewModel.addCoins(info.crystals)
                    }
                },
                enabled = !dcm.rewardBusy,
                colors = ButtonDefaults.buttonColors(containerColor = DailyGold)
            ) {
                if (dcm.rewardBusy) {
                    CircularProgressIndicator(
                        color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        "دریافت ${rw.crystals.toString().toPersianDigits()} کریستال",
                        fontWeight = FontWeight.Black, color = Color.White
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { dcm.dismissReward() }) { Text("بعداً") }
        }
    )
}

@Composable
private fun CommentsTab(
    dcm: DCM,
    commentText: String,
    onCommentText: (String) -> Unit,
    commentMsg: String,
    onCommentMsg: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            if (dcm.commentsLoading && dcm.comments.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) { CircularProgressIndicator() }
                }
            }
            if (!dcm.commentsLoading && dcm.comments.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = "💬", fontSize = 34.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("اولین نظر را دربارهٔ این تست بگذارید!",
                             style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(dcm.comments, key = { it.id }) { cm ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = cm.name,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = DailyPurple
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = cm.text,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // ورودی نظر
        if (commentMsg.isNotBlank()) {
            Text(
                text = commentMsg,
                style = MaterialTheme.typography.labelSmall,
                color = if (commentMsg.startsWith("نظر")) DailyGreen else DailyRed,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commentText,
                onValueChange = { if (it.length <= 240) onCommentText(it) },
                placeholder = { Text("نظر شما دربارهٔ این تست…", fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                maxLines = 3
            )
            IconButton(
                onClick = {
                    if (commentText.isBlank()) return@IconButton
                    SoundManager.playClick()
                    dcm.postComment(commentText) { ok, msg ->
                        onCommentMsg(msg)
                        if (ok) onCommentText("")
                    }
                },
                enabled = !dcm.commentSending && commentText.isNotBlank(),
                modifier = Modifier
                    .size(46.dp)
                    .background(DailyPurple, CircleShape)
            ) {
                if (dcm.commentSending) {
                    CircularProgressIndicator(
                        color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "ارسال نظر",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
