package me.memos.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.memos.app.data.api.MemosApi
import me.memos.app.data.datastore.AppPreferences
import me.memos.app.data.datastore.ThemeMode
import me.memos.app.data.datastore.UserSession
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.InstanceProfile
import me.memos.app.data.model.ListAttachmentsResponse
import me.memos.app.data.model.ListMemosResponse
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoLayoutMode
import me.memos.app.data.model.MemoSortDirection
import me.memos.app.data.model.MemoSortField
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.model.User
import me.memos.app.data.model.UserStats
import okhttp3.Request
import java.io.File

class MemosRepository(
    private val context: Context,
    private val preferences: AppPreferences,
    val api: MemosApi = MemosApi(),
) {
    val session: Flow<UserSession> = preferences.session

    suspend fun currentSession(): UserSession = preferences.session.first()

    suspend fun saveConnection(baseUrl: String, token: String) {
        preferences.saveConnection(baseUrl, token)
    }

    suspend fun saveThemeMode(mode: ThemeMode) = preferences.saveThemeMode(mode)

    suspend fun saveDynamicColor(enabled: Boolean) = preferences.saveDynamicColor(enabled)

    suspend fun saveLayoutMode(mode: MemoLayoutMode) = preferences.saveLayoutMode(mode)

    suspend fun saveFullWidth(enabled: Boolean) = preferences.saveFullWidth(enabled)

    suspend fun saveSortField(field: MemoSortField) = preferences.saveSortField(field)

    suspend fun saveSortDirection(direction: MemoSortDirection) = preferences.saveSortDirection(direction)

    suspend fun logout() = preferences.clearSession()

    suspend fun verifyConnection(baseUrl: String, token: String): User = withContext(Dispatchers.IO) {
        val normalized = baseUrl.trim().trimEnd('/')
        api.getCurrentUser(normalized, token)
    }

    suspend fun testConnection(baseUrl: String, token: String): User = withContext(Dispatchers.IO) {
        val normalized = baseUrl.trim().trimEnd('/')
        val user = api.getCurrentUser(normalized, token)
        preferences.saveConnection(normalized, token)
        preferences.saveUserProfile(
            userName = user.name,
            username = user.username,
            displayName = user.displayName,
            avatarUrl = user.avatarUrl,
            role = user.role.name,
        )
        user
    }

    suspend fun getInstanceProfile(): InstanceProfile? = withContext(Dispatchers.IO) {
        val s = currentSession()
        if (s.baseUrl.isBlank()) return@withContext null
        runCatching { api.getInstanceProfile(s.normalizedBaseUrl, s.token) }.getOrNull()
    }

    suspend fun refreshCurrentUser(): User = withContext(Dispatchers.IO) {
        val s = requireSession()
        val user = api.getCurrentUser(s.normalizedBaseUrl, s.token)
        preferences.saveUserProfile(
            userName = user.name,
            username = user.username,
            displayName = user.displayName,
            avatarUrl = user.avatarUrl,
            role = user.role.name,
        )
        user
    }

    suspend fun listMemos(
        pageSize: Int = 20,
        pageToken: String? = null,
        state: MemoState = MemoState.NORMAL,
        orderBy: String = "pinned desc, create_time desc",
        filter: String? = null,
    ): ListMemosResponse = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.listMemos(
            baseUrl = s.normalizedBaseUrl,
            token = s.token,
            pageSize = pageSize,
            pageToken = pageToken,
            state = state,
            orderBy = orderBy,
            filter = filter,
        )
    }

    suspend fun getMemo(memoName: String): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.getMemo(s.normalizedBaseUrl, s.token, memoName)
    }

    suspend fun createMemo(
        content: String,
        visibility: MemoVisibility = MemoVisibility.PRIVATE,
        attachments: List<Attachment> = emptyList(),
    ): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.createMemo(
            baseUrl = s.normalizedBaseUrl,
            token = s.token,
            content = content,
            visibility = visibility,
            attachments = attachments,
        )
    }

    suspend fun updateMemoContent(memoName: String, content: String): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.updateMemo(s.normalizedBaseUrl, s.token, memoName, listOf("content"), content = content)
    }

    suspend fun updateMemoPinned(memoName: String, pinned: Boolean): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.updateMemo(s.normalizedBaseUrl, s.token, memoName, listOf("pinned"), pinned = pinned)
    }

    suspend fun updateMemoState(memoName: String, state: MemoState): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.updateMemo(s.normalizedBaseUrl, s.token, memoName, listOf("state"), state = state)
    }

    suspend fun updateMemoVisibility(memoName: String, visibility: MemoVisibility): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.updateMemo(s.normalizedBaseUrl, s.token, memoName, listOf("visibility"), visibility = visibility)
    }

    suspend fun deleteMemo(memoName: String) = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.deleteMemo(s.normalizedBaseUrl, s.token, memoName)
    }

    suspend fun upsertReaction(memoName: String, reactionType: String) = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.upsertReaction(s.normalizedBaseUrl, s.token, memoName, reactionType)
    }

    suspend fun deleteReaction(reactionName: String) = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.deleteReaction(s.normalizedBaseUrl, s.token, reactionName)
    }

    suspend fun getUserStats(userName: String): UserStats = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.getUserStats(s.normalizedBaseUrl, s.token, userName)
    }

    suspend fun listAttachments(
        pageSize: Int = 100,
        pageToken: String? = null,
        filter: String? = null,
    ): ListAttachmentsResponse = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.listAttachments(
            baseUrl = s.normalizedBaseUrl,
            token = s.token,
            pageSize = pageSize,
            pageToken = pageToken,
            filter = filter,
        )
    }

    suspend fun deleteAttachment(attachmentName: String) = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.deleteAttachment(s.normalizedBaseUrl, s.token, attachmentName)
    }

    suspend fun uploadAttachment(
        uri: Uri,
        memoName: String? = null,
        onProgress: ((committed: Long, total: Long) -> Unit)? = null,
    ): Attachment = withContext(Dispatchers.IO) {
        val s = requireSession()
        val meta = readUriMeta(uri)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Cannot read file")
        api.uploadAttachmentChunked(
            baseUrl = s.normalizedBaseUrl,
            token = s.token,
            filename = meta.name,
            mimeType = meta.mimeType,
            data = bytes,
            memo = memoName,
            onProgress = onProgress,
        )
    }

    suspend fun setMemoAttachments(memoName: String, attachments: List<Attachment>) = withContext(Dispatchers.IO) {
        val s = requireSession()
        api.setMemoAttachments(s.normalizedBaseUrl, s.token, memoName, attachments)
    }

    /**
     * Uploads attachments, then creates a memo that references them.
     * This ensures the memo is created with the attachments linked.
     */
    suspend fun createMemoWithAttachments(
        content: String,
        visibility: MemoVisibility = MemoVisibility.PRIVATE,
        attachmentUris: List<Uri>,
        onProgress: ((index: Int, total: Int) -> Unit)? = null,
    ): Memo = withContext(Dispatchers.IO) {
        val uploaded = mutableListOf<Attachment>()
        attachmentUris.forEachIndexed { index, uri ->
            onProgress?.invoke(index, attachmentUris.size)
            uploaded.add(uploadAttachment(uri, memoName = null))
        }
        val memo = createMemo(content, visibility, attachments = uploaded.map { Attachment(name = it.name, filename = it.filename, type = it.type) })
        // If the server ignored attachments on create, ensure they are linked.
        if (attachmentUris.isNotEmpty() && memo.attachments.isEmpty()) {
            val s = requireSession()
            api.setMemoAttachments(s.normalizedBaseUrl, s.token, memo.name, uploaded.map { Attachment(name = it.name) })
            api.getMemo(s.normalizedBaseUrl, s.token, memo.name)
        } else {
            memo
        }
    }

    /**
     * Uploads attachments and links them to an existing memo (replacing/merging as needed).
     */
    suspend fun addAttachmentsToMemo(
        memo: Memo,
        attachmentUris: List<Uri>,
        onProgress: ((index: Int, total: Int) -> Unit)? = null,
    ): Memo = withContext(Dispatchers.IO) {
        val s = requireSession()
        val uploaded = mutableListOf<Attachment>()
        attachmentUris.forEachIndexed { index, uri ->
            onProgress?.invoke(index, attachmentUris.size)
            uploaded.add(uploadAttachment(uri, memoName = memo.name))
        }
        // Also set the full attachment list explicitly for robustness.
        val merged = (memo.attachments + uploaded).distinctBy { it.name }
        api.setMemoAttachments(s.normalizedBaseUrl, s.token, memo.name, merged.map { Attachment(name = it.name) })
        api.getMemo(s.normalizedBaseUrl, s.token, memo.name)
    }

    fun attachmentUrl(baseUrl: String, attachment: Attachment, thumbnail: Boolean = false): String {
        if (attachment.externalLink.isNotBlank()) return attachment.externalLink
        return api.attachmentFileUrl(baseUrl, attachment, thumbnail)
    }

    suspend fun downloadAttachmentToCache(attachment: Attachment): File = withContext(Dispatchers.IO) {
        val s = requireSession()
        val url = attachmentUrl(s.normalizedBaseUrl, attachment, thumbnail = false)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${s.token}")
            .get()
            .build()
        apiClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download failed (${response.code})")
            }
            val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
            val safeName = attachment.filename.ifBlank { "attachment-${MemosApi.resourceId(attachment.name)}" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(dir, "${MemosApi.resourceId(attachment.name)}-$safeName")
            response.body?.byteStream()?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Empty response")
            target
        }
    }

    private fun apiClient(): okhttp3.OkHttpClient = api.httpClient

    private suspend fun requireSession(): UserSession {
        val s = currentSession()
        if (!s.isConfigured) throw IllegalStateException("Server connection is not configured")
        return s
    }

    private data class UriMeta(val name: String, val mimeType: String, val size: Long)

    private fun readUriMeta(uri: Uri): UriMeta {
        val resolver = context.contentResolver
        var name = "attachment"
        var size = -1L
        val mimeType = resolver.getType(uri) ?: guessMimeType(name)

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                if (sizeIndex >= 0) size = cursor.getLong(sizeIndex)
            }
        }
        val resolvedMime = if (mimeType == "application/octet-stream" || mimeType.isBlank()) guessMimeType(name) else mimeType
        return UriMeta(name = name, mimeType = resolvedMime, size = size)
    }

    private fun guessMimeType(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".gif") -> "image/gif"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".heic") -> "image/heic"
            lower.endsWith(".heif") -> "image/heif"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".txt") -> "text/plain"
            lower.endsWith(".md") -> "text/markdown"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".zip") -> "application/zip"
            else -> "application/octet-stream"
        }
    }
}
