package com.aistudio.sharhdarmatn.online

import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * NewsManager — اطلاعیه‌های سرورداری (رکورد ۱۲۹).
 * لیست باکس‌ها (خواننده/لایک/نظر) + متن کامل + لایک/نظر + لایکرها؛
 * هویت همان device_id و اپ شرح (sharh) — الگوی SocialManager بزرگسال (الگوی SocialManager).
 */
object NewsManager {
    private const val TAG = "NewsManager"
    private const val BASE_URL = ServerConfig.HTTP
    private const val APP = ServerConfig.APP_ID

    private var scope: CoroutineScope? = null
    private fun deviceId(): String = AccountingManager.getDeviceId()

    fun ensureInit(context: android.content.Context, coroutineScope: CoroutineScope) {
        scope = coroutineScope
    }

    // ── وضعیت‌های UI ──
    class NewsItem(
        val id: Int,
        val title: String,
        val excerpt: String,
        val reads: Int,
        val likes: Int,
        val comments: Int,
        val nImages: Int,
        val coverId: Int?,
        val pinned: Boolean,
        val publishedAt: String?,
        val likedByMe: Boolean,
        val readByMe: Boolean,
    )

    class NewsDetail(
        val id: Int,
        val title: String,
        val body: String,
        val reads: Int,
        val likes: Int,
        val comments: Int,
        val likedByMe: Boolean,
        val pinned: Boolean,
        val publishedAt: String?,
        val imageIds: List<Int>,
    )

    class Liker(
        val deviceId: String,
        val nickname: String,
        val points: Int,
        val online: Boolean,
        val rankName: String?,
        val avatarV: String?,
    )

    class Comment(
        val id: Int,
        val deviceId: String,
        val body: String,
        val createdAt: String,
        val nickname: String,
        val points: Int,
        val online: Boolean,
        val avatarV: String?,
        val canDelete: Boolean,
        val rankName: String?,
    )

    var listLoading by mutableStateOf(false)
        private set
    var newsList by mutableStateOf<List<NewsItem>>(emptyList())
        private set
    var listEndReached by mutableStateOf(false)
        private set
    /** نشان دکمهٔ خانه — تعداد اطلاعیهٔ خوانده‌نشده (سرور) */
    var unreadCount by mutableIntStateOf(0)
        private set

    var detailLoading by mutableStateOf(false)
        private set
    var detail by mutableStateOf<NewsDetail?>(null)
        private set
    /** با بازشدن متن کامل به‌روز می‌شود تا شمارندهٔ لیست هم تازه شود */
    var listTick by mutableIntStateOf(0)
        private set

    var likeBusy by mutableStateOf(false)
        private set
    var likersLoading by mutableStateOf(false)
        private set
    var likers by mutableStateOf<List<Liker>>(emptyList())
        private set
    var showLikers by mutableStateOf(false)
        private set

    var comments by mutableStateOf<List<Comment>>(emptyList())
        private set
    var commentsLoading by mutableStateOf(false)
        private set
    var commentBusy by mutableStateOf(false)
        private set
    /** پیام کوتاه برای توست (لایک/نظر/خطا) */
    var feedback by mutableStateOf<String?>(null)
        private set

    fun clearFeedback() { feedback = null }

    // ── HTTP (الگوی SocialManager) ──
    private suspend fun httpGet(url: String): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return@withContext null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Log.d(TAG, "get failed: ${e.message}")
            null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) { }
        }
    }

    private suspend fun postJson(url: String, body: JSONObject): Pair<JSONObject?, String?> =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { os ->
                    os.write(body.toString().toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                val code = connection.responseCode
                if (code in 200..299) {
                    Pair(JSONObject(connection.inputStream.bufferedReader().use { it.readText() }), null)
                } else {
                    val err = try {
                        connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    } catch (_: Exception) { "" }
                    Log.d(TAG, "http $code from $url — $err")
                    val detail = try {
                        JSONObject(err).optString("detail", "").ifBlank { null }
                    } catch (_: Exception) { null }
                    Pair(null, detail ?: "خطای سرور ($code)")
                }
            } catch (e: Exception) {
                Log.d(TAG, "post failed: ${e.message}")
                Pair(null, "اتصال برقرار نشد — اینترنت را بررسی کنید")
            } finally {
                try { connection?.disconnect() } catch (_: Exception) { }
            }
        }

    // ── پارس‌ها ──
    private fun parseItem(o: JSONObject): NewsItem = NewsItem(
        id = o.optInt("id", 0),
        title = o.optString("title", ""),
        excerpt = o.optString("excerpt", ""),
        reads = o.optInt("reads", 0),
        likes = o.optInt("likes", 0),
        comments = o.optInt("comments", 0),
        nImages = o.optInt("n_images", 0),
        coverId = if (o.has("cover_id")) o.optInt("cover_id") else null,
        pinned = o.optBoolean("pinned", false),
        publishedAt = if (o.isNull("published_at")) null else o.optString("published_at"),
        likedByMe = o.optBoolean("liked_by_me", false),
        readByMe = o.optBoolean("read_by_me", false),
    )

    private fun parseLiker(o: JSONObject): Liker = Liker(
        deviceId = o.optString("device_id", ""),
        nickname = o.optString("nickname", "جدول‌باز"),
        points = o.optInt("total_points", 0),
        online = o.optBoolean("online", false),
        rankName = if (o.has("rank_name") && !o.isNull("rank_name")) o.optString("rank_name") else null,
        avatarV = if (o.has("avatar_v") && !o.isNull("avatar_v")) o.optString("avatar_v") else null,
    )

    private fun parseComment(o: JSONObject): Comment = Comment(
        id = o.optInt("id", 0),
        deviceId = o.optString("device_id", ""),
        body = o.optString("body", ""),
        createdAt = o.optString("created_at", ""),
        nickname = o.optString("nickname", "جدول‌باز"),
        points = o.optInt("total_points", 0),
        online = o.optBoolean("online", false),
        avatarV = if (o.has("avatar_v") && !o.isNull("avatar_v")) o.optString("avatar_v") else null,
        canDelete = o.optBoolean("can_delete", false),
        rankName = if (o.has("rank_name") && !o.isNull("rank_name")) o.optString("rank_name") else null,
    )

    // ── فراخوانی‌ها ──
    /** لیست اطلاعیه‌ها (صفحه‌بندی) — refresh=true از اول */
    fun loadNews(refresh: Boolean) {
        val s = scope ?: return
        if (listLoading) return
        if (!refresh && listEndReached) return
        s.launch {
            listLoading = true
            try {
                val me = deviceId()
                val offset = if (refresh) 0 else newsList.size
                val url = "$BASE_URL/api/v1/news/list?app=$APP&limit=30&offset=$offset" +
                        if (me.isNotBlank()) "&viewer=$me" else ""
                val resp = httpGet(url)
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        val items = (0 until arr.length()).map { parseItem(arr.getJSONObject(it)) }
                        newsList = if (refresh) items else newsList + items
                        listEndReached = items.size < 30
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadNews: ${e.message}")
            } finally {
                listLoading = false
            }
        }
    }

    /** نشان خوانده‌نشده برای دکمهٔ خانه */
    fun loadBadge() {
        val s = scope ?: return
        val me = deviceId()
        if (me.isBlank()) return
        s.launch {
            try {
                val resp = httpGet("$BASE_URL/api/v1/news/badge?app=$APP&device=$me")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) unreadCount = obj.optInt("unread", 0)
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadBadge: ${e.message}")
            }
        }
    }

    /** متن کامل اطلاعیه + ثبت خودکار «خواندن» */
    fun loadDetail(id: Int) {
        val s = scope ?: return
        s.launch {
            detailLoading = true
            detail = null
            comments = emptyList()
            try {
                val me = deviceId()
                val url = "$BASE_URL/api/v1/news/item/$id?app=$APP" +
                        if (me.isNotBlank()) "&viewer=$me" else ""
                val resp = httpGet(url)
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("image_ids") ?: JSONArray()
                        detail = NewsDetail(
                            id = obj.optInt("id", id),
                            title = obj.optString("title", ""),
                            body = obj.optString("body", ""),
                            reads = obj.optInt("reads", 0),
                            likes = obj.optInt("likes", 0),
                            comments = obj.optInt("comments", 0),
                            likedByMe = obj.optBoolean("liked_by_me", false),
                            pinned = obj.optBoolean("pinned", false),
                            publishedAt = if (obj.isNull("published_at")) null else obj.optString("published_at"),
                            imageIds = (0 until arr.length()).map { arr.getInt(it) },
                        )
                        // ثبت خواندن (idempotent) + تازه‌سازی نشان و شمارندهٔ لیست
                        if (me.isNotBlank()) {
                            postJson("$BASE_URL/api/v1/news/item/$id/read", JSONObject().put("device_id", me))
                            loadBadge()
                            listTick++
                        }
                        loadComments(id)
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "loadDetail: ${e.message}")
            } finally {
                detailLoading = false
            }
        }
    }

    /** لایک/حذف لایک — بعد از پاس، شمارندهٔ جزئیات به‌روز می‌شود */
    fun toggleLike(id: Int, liked: Boolean) {
        val s = scope ?: return
        if (likeBusy) return
        val me = deviceId()
        if (me.isBlank()) { feedback = "اول در تنظیمات پروفایل بساز"; return }
        s.launch {
            likeBusy = true
            try {
                val (obj, err) = postJson(
                    "$BASE_URL/api/v1/news/item/$id/like",
                    JSONObject().put("device_id", me).put("app", APP).put("liked", liked))
                if (obj?.optBoolean("ok") == true) {
                    detail?.let { d ->
                        if (d.id == id) {
                            detail = NewsDetail(d.id, d.title, d.body, d.reads,
                                obj.optInt("likes", d.likes), d.comments,
                                obj.optBoolean("liked", liked), d.pinned, d.publishedAt, d.imageIds)
                        }
                    }
                    listTick++
                    feedback = if (liked) "❤️ لایک شد" else "لایک برداشته شد"
                } else feedback = err ?: "خطا"
            } finally {
                likeBusy = false
            }
        }
    }

    /** فهرست لایکرها (پنجره) */
    fun loadLikers(id: Int) {
        val s = scope ?: return
        s.launch {
            likersLoading = true
            showLikers = true
            likers = emptyList()
            try {
                val resp = httpGet("$BASE_URL/api/v1/news/item/$id/likers?app=$APP")
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        likers = (0 until arr.length()).map { parseLiker(arr.getJSONObject(it)) }
                    }
                }
            } finally {
                likersLoading = false
            }
        }
    }

    fun closeLikers() { showLikers = false }

    /** نظرات اطلاعیه */
    fun loadComments(id: Int) {
        val s = scope ?: return
        s.launch {
            commentsLoading = true
            try {
                val me = deviceId()
                val url = "$BASE_URL/api/v1/news/item/$id/comments?app=$APP" +
                        if (me.isNotBlank()) "&viewer=$me" else ""
                val resp = httpGet(url)
                if (resp != null) {
                    val obj = JSONObject(resp)
                    if (obj.optBoolean("ok")) {
                        val arr = obj.optJSONArray("list") ?: JSONArray()
                        comments = (0 until arr.length()).map { parseComment(arr.getJSONObject(it)) }
                    }
                }
            } finally {
                commentsLoading = false
            }
        }
    }

    /** ارسال نظر */
    fun postComment(id: Int, body: String) {
        val s = scope ?: return
        if (commentBusy) return
        val text = body.trim()
        if (text.isEmpty()) return
        val me = deviceId()
        if (me.isBlank()) { feedback = "اول در تنظیمات پروفایل بساز"; return }
        s.launch {
            commentBusy = true
            try {
                val (obj, err) = postJson(
                    "$BASE_URL/api/v1/news/item/$id/comment",
                    JSONObject().put("device_id", me).put("app", APP).put("body", text))
                if (obj?.optBoolean("ok") == true) {
                    feedback = "💬 نظر ثبت شد"
                    loadComments(id)
                    detail?.let { d ->
                        if (d.id == id) detail = NewsDetail(d.id, d.title, d.body, d.reads, d.likes,
                            obj.optInt("comments", d.comments + 1), d.likedByMe, d.pinned, d.publishedAt, d.imageIds)
                    }
                    listTick++
                } else feedback = err ?: "خطا در ثبت نظر"
            } finally {
                commentBusy = false
            }
        }
    }

    /** حذف نظر خودم */
    fun deleteComment(newsId: Int, commentId: Int) {
        val s = scope ?: return
        val me = deviceId()
        if (me.isBlank()) return
        s.launch {
            try {
                val (obj, _) = postJson(
                    "$BASE_URL/api/v1/news/comment/delete",
                    JSONObject().put("device_id", me).put("news_id", newsId).put("comment_id", commentId))
                if (obj?.optBoolean("ok") == true) {
                    feedback = "نظر حذف شد"
                    loadComments(newsId)
                    detail?.let { d ->
                        if (d.id == newsId) detail = NewsDetail(d.id, d.title, d.body, d.reads, d.likes,
                            obj.optInt("comments", d.comments - 1), d.likedByMe, d.pinned, d.publishedAt, d.imageIds)
                    }
                    listTick++
                }
            } catch (e: Exception) {
                Log.d(TAG, "deleteComment: ${e.message}")
            }
        }
    }

    /** آدرس عکس اطلاعیه برای AsyncImage */
    fun imageUrl(imageId: Int): String = "$BASE_URL/api/v1/news/image/$imageId"
}
