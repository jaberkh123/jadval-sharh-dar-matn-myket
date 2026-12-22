package com.aistudio.sharhdarmatn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.online.NewsManager
import com.aistudio.sharhdarmatn.online.OnlineAvatars

import kotlinx.coroutines.flow.distinctUntilChanged
import android.widget.Toast

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  اطلاعیه‌ها (رکورد ۱۲۹) — لیست باکس‌ها + متن کامل + لایک/لایکرها/نظرها.
 *  کلیک هر نام/آواتار → پروفایل همان بازیکن (openPublicProfile با ذخیرهٔ مبدا).
 * ────────────────────────────────────────────────────────────────────────────
 */

private const val NEWS_TAG = "NewsScreens"

/** ردیف آمار باکس — ❤️ و 👁 و 💬 با شمارندهٔ فارسی */
@Composable
private fun NewsStatsRow(item: NewsManager.NewsItem, onLikers: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "👁 ${item.reads.toString().toPersianDigits()}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.clickable { onLikers() }
        ) {
            Text(
                text = if (item.likedByMe) "❤️" else "🤍",
                fontSize = 15.sp
            )
            Text(
                text = item.likes.toString().toPersianDigits(),
                style = MaterialTheme.typography.labelLarge,
                color = if (item.likedByMe) Color(0xFFE53935)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        Text(
            text = "💬 ${item.comments.toString().toPersianDigits()}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        if (item.nImages > 0) {
            Text(
                text = "🖼 ${item.nImages.toString().toPersianDigits()}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (item.pinned) Text(text = "📌", fontSize = 14.sp)
    }
}

/** باکس اطلاعیه در لیست — کاور + عنوان + خلاصه + آمار */
@Composable
private fun NewsCard(item: NewsManager.NewsItem, onClick: () -> Unit, onLikers: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(0.97f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (item.coverId != null) {
                AsyncImage(
                    model = NewsManager.imageUrl(item.coverId),
                    contentDescription = "عکس اطلاعیه",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                )
            }
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                if (item.excerpt.isNotBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = item.excerpt,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                NewsStatsRow(item, onLikers)
            }
        }
    }
}

/** صفحهٔ لیست اطلاعیه‌ها */
@Composable
fun NewsListScreen(viewModel: PuzzleViewModel) {
    val nm = NewsManager
    val context = LocalContext.current
    val listState = rememberLazyListState()

    // لود اولین صفحه + نشان خوانده‌نشده
    LaunchedEffect(Unit) {
        nm.loadBadge()
        if (nm.newsList.isEmpty()) nm.loadNews(true)
    }
    // تیک به‌روزرسانی شمارنده‌ها (لایک/خواندن از صفحهٔ جزئیات)
    LaunchedEffect(nm.listTick) {
        if (nm.listTick > 0 && nm.newsList.isNotEmpty()) nm.loadNews(true)
    }
    // صفحه‌بندی: نزدیک انتها = صفحهٔ بعد
    LaunchedEffect(listState, nm.newsList.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last ->
                if (nm.newsList.isNotEmpty() && !nm.listEndReached && !nm.listLoading &&
                    last >= nm.newsList.size - 4
                ) nm.loadNews(false)
            }
    }
    // توست فیدبک‌ها
    LaunchedEffect(nm.feedback) {
        nm.feedback?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            nm.clearFeedback()
        }
    }

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            GameHeaderBar(
                title = "اطلاعیه‌ها",
                subtitle = "اخبار و رویدادهای بازی",
                onBack = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.HOME)
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (nm.listLoading && nm.newsList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (nm.newsList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = "📭", fontSize = 36.sp)
                            Text(
                                text = "هنوز اطلاعیه‌ای منتشر نشده",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(nm.newsList.size) { i ->
                        val item = nm.newsList[i]
                        NewsCard(
                            item = item,
                            onClick = {
                                SoundManager.playClick()
                                viewModel.openNewsDetail(item.id)
                            },
                            onLikers = {
                                SoundManager.playClick()
                                nm.loadLikers(item.id)
                            }
                        )
                    }
                    if (nm.listLoading) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(14.dp)) }
                }
            }
        }
    }

    // پنجرهٔ لایکرها
    if (nm.showLikers) {
        NewsLikersDialog(viewModel)
    }
}

/** پنجرهٔ کسانی که لایک کرده‌اند — کلیک هر اسم/آواتار → پروفایل */
@Composable
fun NewsLikersDialog(viewModel: PuzzleViewModel) {
    val nm = NewsManager
    Dialog(onDismissRequest = { nm.closeLikers() }) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "❤️ کسانی که لایک کردند",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (nm.likersLoading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(30.dp))
                    }
                } else if (nm.likers.isEmpty()) {
                    Text(
                        text = "هنوز کسی لایک نکرده",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 380.dp)
                    ) {
                        items(nm.likers.size) { i ->
                            val p = nm.likers[i]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .clickable {
                                        SoundManager.playClick()
                                        nm.closeLikers()
                                        viewModel.openPublicProfile(p.deviceId, Screen.NEWS)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    NewsAvatar(uid = p.deviceId, avatarV = p.avatarV, size = 40.dp)
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .align(Alignment.BottomEnd)
                                            .background(
                                                if (p.online) Color(0xFF27AE60) else Color(0xFFB9B2A4),
                                                CircleShape
                                            )
                                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.nickname,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = p.points.toString().toPersianDigits() + " امتیاز" +
                                                if (p.online) " — 🟢 آنلاین" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { nm.closeLikers() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) { Text("بستن") }
            }
        }
    }
}

/** ردیف نظر — آواتار + نام (کلیک‌پذیر به پروفایل) + متن + حذف اگر خودم */
@Composable
private fun NewsCommentRow(
    c: NewsManager.Comment,
    onProfile: () -> Unit,
    onDelete: () -> Unit
) {
    val sm = OnlineAvatars
    var bmp by remember(c.deviceId, c.avatarV, sm.avatarTick) {
        mutableStateOf(sm.cachedAvatar(c.deviceId))
    }
    LaunchedEffect(c.deviceId, c.avatarV) {
        if (bmp == null && c.avatarV != null && c.deviceId.isNotBlank()) {
            sm.loadAvatar(c.deviceId) { loaded -> if (loaded != null) bmp = loaded }
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.clickable { onProfile() }) {
                if (bmp != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = "عکس ${c.nickname}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "👤", fontSize = 16.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f).clickable { onProfile() }) {
                Text(
                    text = c.nickname + (if (c.online) " 🟢" else ""),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!c.rankName.isNullOrBlank()) {
                    Text(
                        text = c.rankName!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
            if (c.canDelete) {
                Text(
                    text = "🗑",
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clickable { onDelete() }
                        .padding(6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = c.body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}

/** صفحهٔ متن کامل اطلاعیه — لایک، لایکرها، نظرها */
@Composable
fun NewsDetailScreen(viewModel: PuzzleViewModel) {
    val nm = NewsManager
    val context = LocalContext.current
    var commentInput by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<NewsManager.Comment?>(null) }

    LaunchedEffect(Unit) {
        nm.feedback?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            nm.clearFeedback()
        }
    }

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            GameHeaderBar(
                title = "اطلاعیه",
                onBack = {
                    SoundManager.playClick()
                    viewModel.closeNewsDetail()
                }
            )

            val d = nm.detail
            if (nm.detailLoading || d == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(
                        text = d.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = d.publishedAt ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                // عکس‌ها
                items(d.imageIds.size) { i ->
                    AsyncImage(
                        model = NewsManager.imageUrl(d.imageIds[i]),
                        contentDescription = "عکس اطلاعیه",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
                item {
                    Text(
                        text = d.body,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)
                    )
                }
                item {
                    // ردیف لایک — شمارنده کلیک‌پذیر = فهرست لایکرها
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable(enabled = !nm.likeBusy) {
                                SoundManager.playClick()
                                nm.toggleLike(d.id, !d.likedByMe)
                            }
                        ) {
                            Icon(
                                imageVector = if (d.likedByMe) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "لایک",
                                tint = if (d.likedByMe) Color(0xFFE53935)
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "لایک " + d.likes.toString().toPersianDigits(),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "❤️ ${d.likes.toString().toPersianDigits()} نفر لایک کردند — ببین چه کسانی",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                SoundManager.playClick()
                                nm.loadLikers(d.id)
                            }
                        )
                    }
                }
                // نظرات
                item {
                    Text(
                        text = "💬 نظرات (${d.comments.toString().toPersianDigits()})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                if (nm.commentsLoading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp))
                        }
                    }
                } else if (nm.comments.isEmpty()) {
                    item {
                        Text(
                            text = "اولین نظر را شما بنویسید ✍️",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                } else {
                    items(nm.comments.size) { i ->
                        val c = nm.comments[i]
                        NewsCommentRow(
                            c = c,
                            onProfile = {
                                SoundManager.playClick()
                                viewModel.openPublicProfile(c.deviceId, Screen.NEWS_DETAIL)
                            },
                            onDelete = { pendingDelete = c }
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(4.dp)) }
            }

            // ورودی نظر
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commentInput,
                    onValueChange = { if (it.length <= 500) commentInput = it },
                    placeholder = { Text("نظرت را بنویس… 😊") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        SoundManager.playClick()
                        nm.postComment(d.id, commentInput)
                        commentInput = ""
                    },
                    enabled = !nm.commentBusy && commentInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC49A45))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "ارسال",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        }
    }

    // پنجرهٔ لایکرها
    if (nm.showLikers) {
        NewsLikersDialog(viewModel)
    }

    // تأیید حذف نظر خودم
    pendingDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف نظر") },
            text = { Text("نظرت حذف شود؟") },
            confirmButton = {
                TextButton(onClick = {
                    SoundManager.playClick()
                    nm.detail?.id?.let { nid -> nm.deleteComment(nid, c.id) }
                    pendingDelete = null
                }) { Text("حذف", color = Color(0xFFE53935)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("انصراف") }
            }
        )
    }
}

/** آواتار کاربر خبری — معادل TopsAvatar بزرگسال روی OnlineAvatars شرح (پورت v3.2.4) */
@Composable
private fun NewsAvatar(uid: String, avatarV: String?, size: Dp) {
    val sm = OnlineAvatars
    var bmp by remember(uid, avatarV, sm.avatarTick) { mutableStateOf(sm.cachedAvatar(uid)) }
    LaunchedEffect(uid, avatarV) {
        if (bmp == null && uid.isNotBlank()) {
            sm.loadAvatar(uid) { loaded -> if (loaded != null) bmp = loaded }
        }
    }
    if (bmp != null) {
        androidx.compose.foundation.Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = "عکس کاربر",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) { Text(text = "👤", fontSize = 16.sp) }
    }
}

/** پورت شرح v3.2.4 — معادل PersianText بزرگسال: تبدیل ارقام لاتین به فارسی */
internal fun Int.toFaDigits(): String = this.toString().toPersianDigits()
internal fun Long.toFaDigits(): String = this.toString().toPersianDigits()
internal fun String.toFaString(): String = this.toPersianDigits()
