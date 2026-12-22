package com.aistudio.sharhdarmatn.online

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.ui.NativeAdSlot
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.toPersianDigits
import com.aistudio.sharhdarmatn.online.AccountingManager
import com.aistudio.sharhdarmatn.online.DuelManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * رکورد ۹۹ — صفحات اجتماعی جدید: «افراد آنلاین» و «دوستان».
 * هر ردیف با لمس، پروفایل عمومی بازیکن را باز می‌کند (openPublicProfile با from=این صفحه).
 */

/** نقطهٔ وضعیت آنلاین — سبز = آنلاین، خاکستری = آفلاین */
@Composable
private fun OnlineDot(online: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(12.dp)
            .background(
                if (online) Color(0xFF27AE60) else Color(0xFFB9B2A4),
                CircleShape
            )
            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
    )
}

/** ردیف مشترک اجتماعی: آواتار + نقطهٔ آنلاین + نام + زیرنویس + فلش */
@Composable
private fun SocialRow(
    uid: String,
    avatarV: String?,
    title: String,
    subtitle: String,
    online: Boolean?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            TopsAvatar(uid = uid, avatarV = avatarV, size = 44.dp)
            if (online != null) {
                OnlineDot(
                    online = online,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** سربرگ مشترک: دکمهٔ بازگشت + عنوان */
@Composable
private fun SocialScreenHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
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
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
            )
        )
        Box(modifier = Modifier.size(48.dp))
    }
}

private fun personSubtitle(rankName: String?, points: Int): String {
    val parts = ArrayList<String>(2)
    if (!rankName.isNullOrBlank()) parts.add(rankName)
    parts.add("${points.toString().toPersianDigits()} امتیاز")
    return parts.joinToString(" • ")
}

// ─────────────────────────── افراد آنلاین ───────────────────────────

@Composable
fun OnlinePeopleScreen(viewModel: PuzzleViewModel) {
    val sm = SocialManager
    // واکشی اول + تازه‌سازی هر ۱۵ ثانیه تا وقتی صفحه باز است
    LaunchedEffect(Unit) {
        sm.loadOnlinePeople()
        while (isActive) {
            delay(15_000L)
            sm.loadOnlinePeople()
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        SocialScreenHeader(title = "افراد آنلاین") {
            SoundManager.playClick()
            viewModel.navigateTo(Screen.HOME)
        }
        Spacer(modifier = Modifier.height(8.dp))

        // ── رکورد ۱۰۴ — تبلیغ همسان (همان placement/layout صفحهٔ برترین‌ها) ──
        NativeAdSlot(modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "🌐 ${sm.onlinePeople.size.toString().toPersianDigits()} نفر در ۵ دقیقهٔ اخیر سینک داشته‌اند — لمس کنید تا پروفایلش را ببینید",
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))

        // ── رکورد ۱۰۴ — جستجوی کلی بازیکنان با نام: از بین «همهٔ» کاربران
        //    (نه فقط آنلاین‌ها) — endpoint سرور: /api/v1/social/search ──
        var searchQuery by remember { mutableStateOf("") }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                if (it.isBlank()) sm.clearSearch()
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("🔍 جستجوی نام بازیکن میان همهٔ کاربران…") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { sm.searchPeople(searchQuery) }),
            trailingIcon = {
                IconButton(
                    onClick = { sm.searchPeople(searchQuery) },
                    enabled = searchQuery.trim().length >= 2 && !sm.isSearchLoading
                ) {
                    Icon(imageVector = Icons.Default.Search, contentDescription = "جستجو")
                }
            }
        )
        Spacer(modifier = Modifier.height(8.dp))

        val results = sm.searchResults
        if (results != null) {
            // حالت نتیجهٔ جستجو — لیست آنلاین‌ها جای خود را به نتایج می‌دهد
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (results.isEmpty()) "🔍 بازیکنی با این نام پیدا نشد"
                    else "🔍 ${results.size.toString().toPersianDigits()} بازیکن پیدا شد",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    SoundManager.playClick()
                    searchQuery = ""
                    sm.clearSearch()
                }) {
                    Text(text = "بستن", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(results, key = { it.device }) { p ->
                    SocialRow(
                        uid = p.device,
                        avatarV = p.avatarV,
                        title = p.nickname,
                        subtitle = personSubtitle(p.rankName, p.points),
                        online = null,
                        onClick = {
                            SoundManager.playClick()
                            viewModel.openPublicProfile(p.device, Screen.ONLINE_PEOPLE)
                        }
                    )
                }
            }
        } else if (sm.onlinePeople.isEmpty() && sm.isOnlineLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
        } else if (sm.onlinePeople.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "الان هیچ‌کسی آنلاین نیست\nکمی بعد دوباره نگاه کنید",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(sm.onlinePeople, key = { it.device }) { p ->
                    SocialRow(
                        uid = p.device,
                        avatarV = p.avatarV,
                        title = p.nickname,
                        subtitle = personSubtitle(p.rankName, p.points),
                        online = true,
                        onClick = {
                            SoundManager.playClick()
                            viewModel.openPublicProfile(p.device, Screen.ONLINE_PEOPLE)
                        }
                    )
                }
            }
        }
    }
}

// ─────────────────────────── دوستان ───────────────────────────

@Composable
fun FriendsScreen(viewModel: PuzzleViewModel) {
    val sm = SocialManager
    val context = LocalContext.current
    var pendingRemove by remember { mutableStateOf<SocialManager.FriendEntry?>(null) }
    var toastMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // رکورد ۱۰۵ — نشان قرمز دکمهٔ «دوستان» با باز شدن همین صفحه صفر می‌شود
        // (فرستنده‌های فعلی «دیده‌شده» می‌شوند؛ درخواست جدید بعدی دوباره بج می‌گیرد)
        sm.onFriendsScreenOpened()
        sm.loadFriends()
    }
    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            toastMsg = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        SocialScreenHeader(title = "دوستان") {
            SoundManager.playClick()
            viewModel.navigateTo(Screen.HOME)
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (sm.isFriendsLoading && sm.friendsList.isEmpty() && sm.friendRequestsIn.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── درخواست‌های دوستیِ بازِ دریافتی ──
                if (sm.friendRequestsIn.isNotEmpty()) {
                    Text(
                        text = "🔔 درخواست دوستی (${sm.friendRequestsIn.size.toString().toPersianDigits()})",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Start
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    sm.friendRequestsIn.forEach { rq ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                                    RoundedCornerShape(14.dp)
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // رکورد ۱۰۵ — لمس نام/آواتار درخواست‌دهنده = باز شدن پروفایلش
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        SoundManager.playClick()
                                        viewModel.openPublicProfile(rq.device, Screen.FRIENDS)
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    TopsAvatar(uid = rq.device, avatarV = rq.avatarV, size = 44.dp)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rq.nickname,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "مشاهدهٔ پروفایل",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    SoundManager.playClick()
                                    sm.respondFriendRequest(rq.device, true) { _, msg -> toastMsg = msg }
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = Color(0xFF27AE60)
                                )
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("پذیرش", fontWeight = FontWeight.Black)
                            }
                            TextButton(
                                onClick = {
                                    SoundManager.playClick()
                                    sm.respondFriendRequest(rq.device, false) { _, msg -> toastMsg = msg }
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("رد")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // ── فهرست دوستان ──
                Text(
                    text = "👥 دوستان (${sm.friendsList.size.toString().toPersianDigits()})",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (sm.friendsList.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "هنوز دوستی ندارید\nاز صفحهٔ پروفایل هر بازیکن «افزودن به دوستان» را بزنید",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    sm.friendsList.forEach { fr ->
                        Box {
                            SocialRow(
                                uid = fr.device,
                                avatarV = fr.avatarV,
                                title = fr.nickname,
                                subtitle = (if (fr.online) "🟢 آنلاین" else "⚫ آفلاین") +
                                        (personSubtitle(fr.rankName, fr.points)
                                            .takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                                online = null,   // نقطهٔ وضعیت داخل زیرنویس می‌آید تا جای نام کم نشود
                                onClick = {
                                    SoundManager.playClick()
                                    viewModel.openPublicProfile(fr.device, Screen.FRIENDS)
                                }
                            )
                            IconButton(
                                onClick = {
                                    SoundManager.playClick()
                                    pendingRemove = fr
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 26.dp)
                                    .size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonRemove,
                                    contentDescription = "حذف دوست",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    // ── تأیید حذف دوستی ──
    pendingRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    "حذف دوست؟",
                    fontWeight = FontWeight.Black,
                )
            },
            text = {
                Text(
                    "${target.nickname} از فهرست دوستان شما حذف می‌شود.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = target
                    pendingRemove = null
                    sm.removeFriend(t.device) { _, msg -> toastMsg = msg }
                }) {
                    Text("حذف", color = Color(0xFFC49A45), fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) { Text("انصراف") }
            }
        )
    }
}

// ─────────────────────────── پیام‌های من (رکورد ۱۱۴) ───────────────────────────

/**
 * صفحهٔ «پیام‌های من» — پیام‌های خصوصی دریافتی و ارسالی:
 * خوانده/نخوانده، دیدن پروفایل طرف، پاسخ و حذف. (درخواست کاربر)
 */
@Composable
fun MessagesScreen(viewModel: PuzzleViewModel) {
    val sm = SocialManager
    val context = LocalContext.current
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var replyTo by remember { mutableStateOf<SocialManager.DmItem?>(null) }

    // رکورد ۱۱۸ — ورود به صفحه = همه خوانده می‌شود؛ بَج قرمز خانه همان لحظه پاک می‌شود
    LaunchedEffect(Unit) { sm.openDmInbox() }
    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            toastMsg = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        SocialScreenHeader(title = "پیام‌های من") {
            SoundManager.playClick()
            viewModel.navigateTo(Screen.HOME)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (sm.dmUnread > 0)
                "📬 ${sm.dmUnread.toString().toPersianDigits()} پیام خوانده‌نشده"
            else
                "پیام‌های دریافتی و ارسالی شما",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))

        when {
            sm.isDmLoading && sm.dmInbox.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            sm.dmInbox.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "📭", fontSize = 44.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "هنوز پیامی ندارید\nاز صفحهٔ پروفایل بازیکنان به آن‌ها پیام بدهید",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(sm.dmInbox, key = { it.id }) { m ->
                        DmRow(
                            item = m,
                            onOpenProfile = {
                                SoundManager.playClick()
                                sm.markDmRead(m.id)
                                viewModel.openPublicProfile(m.peerDevice, Screen.MESSAGES)
                            },
                            onReply = {
                                SoundManager.playClick()
                                sm.markDmRead(m.id)
                                replyTo = m
                            },
                            onDelete = {
                                SoundManager.playClick()
                                sm.deleteDm(m.id) { _, msg -> toastMsg = msg }
                            }
                        )
                    }
                }
            }
        }
    }

    replyTo?.let { item ->
        DmReplyDialog(
            item = item,
            onDismiss = { replyTo = null },
            onSent = { text ->
                replyTo = null
                sm.sendMessage(item.peerDevice, text) { ok, msg ->
                    toastMsg = msg
                    if (ok) sm.loadDmInbox(silent = true)
                }
            }
        )
    }
}

/** یک ردیف پیام — خوانده‌نشده‌ها با قاب و نشان مشخص می‌شوند */
@Composable
private fun DmRow(
    item: SocialManager.DmItem,
    onOpenProfile: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
) {
    val unread = !item.read && !item.mine
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (unread) accent.copy(alpha = 0.10f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                RoundedCornerShape(14.dp)
            )
            .border(
                1.dp,
                accent.copy(alpha = if (unread) 0.45f else 0.14f),
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TopsAvatar(uid = item.peerDevice, avatarV = item.peerAvatarV, size = 40.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.peerName + if (item.mine) " • ارسالی شما" else "",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = SocialManager.relativeTime(item.createdAt),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    ),
                    maxLines = 1
                )
            }
            if (unread) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFFE53935), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "جدید",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onOpenProfile) {
                Text("👤 پروفایل", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
            TextButton(onClick = onReply) {
                Text(
                    "↩️ پاسخ",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )
            }
            TextButton(onClick = onDelete) {
                Text(
                    "🗑 حذف",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFC49A45)
                    )
                )
            }
        }
    }
}

/** پنجرهٔ پاسخ به پیام */
@Composable
private fun DmReplyDialog(
    item: SocialManager.DmItem,
    onDismiss: () -> Unit,
    onSent: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "پاسخ به ${item.peerName}",
                fontWeight = FontWeight.Black,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "پیام او: ${item.text}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("پاسخ شما…") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSent(text.trim()) },
                enabled = text.isNotBlank()
            ) {
                Text("ارسال", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
    )
}
