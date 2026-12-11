package me.memos.app.data.api

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import me.memos.app.data.model.ApiError
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.GetCurrentUserResponse
import me.memos.app.data.model.InstanceProfile
import me.memos.app.data.model.ListMemoAttachmentsResponse
import me.memos.app.data.model.ListMemosResponse
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.model.Reaction
import me.memos.app.data.model.UploadAttachmentResponse
import me.memos.app.data.model.User
import me.memos.app.data.model.UserStats
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MemosApiException(
    val code: Int,
    override val message: String,
    val body: String? = null,
) : IOException(message)

class MemosApi(
    val httpClient: OkHttpClient = defaultClient(),
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
        coerceInputValues = true
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        fun resourceId(name: String): String = name.substringAfterLast('/')

        fun memoName(idOrName: String): String =
            if (idOrName.startsWith("memos/")) idOrName else "memos/$idOrName"

        fun attachmentName(idOrName: String): String =
            if (idOrName.startsWith("attachments/")) idOrName else "attachments/$idOrName"

        fun celQuote(value: String): String = buildString {
            append('"')
            for (c in value) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }

        fun buildFilter(vararg parts: String?): String? {
            val filtered = parts.filter { !it.isNullOrBlank() }
            return when (filtered.size) {
                0 -> null
                1 -> filtered.first()
                else -> filtered.joinToString(" && ") { "($it)" }
            }
        }
    }

    private fun buildUrl(baseUrl: String, path: String, query: Map<String, String?> = emptyMap()): HttpUrl {
        val normalized = baseUrl.trim().trimEnd('/')
        val base = "$normalized$path".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid server URL: $baseUrl")
        return base.newBuilder().apply {
            query.forEach { (k, v) ->
                if (!v.isNullOrBlank()) addQueryParameter(k, v)
            }
        }.build()
    }

    private fun authBuilder(token: String): Request.Builder = Request.Builder()
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/json")

    private fun <T> parseJson(body: String, deserializer: kotlinx.serialization.DeserializationStrategy<T>): T {
        return try {
            json.decodeFromString(deserializer, body)
        } catch (e: SerializationException) {
            throw MemosApiException(-1, "Failed to parse server response: ${e.message}", body)
        }
    }

    private fun executeRaw(request: Request): String {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = runCatching {
                    json.decodeFromString(ApiError.serializer(), raw).message
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "HTTP ${response.code} ${response.message}"
                throw MemosApiException(response.code, msg, raw)
            }
            return raw
        }
    }

    private fun get(baseUrl: String, token: String, path: String, query: Map<String, String?> = emptyMap()): String {
        val req = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .get()
            .build()
        return executeRaw(req)
    }

    private fun postJson(baseUrl: String, token: String, path: String, jsonBody: String, query: Map<String, String?> = emptyMap()): String {
        val req = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRaw(req)
    }

    private fun patchJson(baseUrl: String, token: String, path: String, jsonBody: String, query: Map<String, String?> = emptyMap()): String {
        val req = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRaw(req)
    }

    private fun delete(baseUrl: String, token: String, path: String, query: Map<String, String?> = emptyMap()) {
        val req = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .delete()
            .build()
        executeRaw(req)
    }

    fun getCurrentUser(baseUrl: String, token: String): User {
        val body = get(baseUrl, token, "/api/auth/me")
        val wrapped = runCatching { parseJson(body, GetCurrentUserResponse.serializer()) }.getOrNull()
        return wrapped?.user ?: parseJson(body, User.serializer())
    }

    fun getInstanceProfile(baseUrl: String, token: String? = null): InstanceProfile {
        val builder = if (!token.isNullOrBlank()) authBuilder(token) else Request.Builder()
        val req = builder
            .url(buildUrl(baseUrl, "/api/instance/profile"))
            .get()
            .build()
        return parseJson(executeRaw(req), InstanceProfile.serializer())
    }

    fun listMemos(
        baseUrl: String,
        token: String,
        pageSize: Int = 20,
        pageToken: String? = null,
        state: MemoState = MemoState.NORMAL,
        orderBy: String = "pinned desc, create_time desc",
        filter: String? = null,
    ): ListMemosResponse {
        val query = mutableMapOf<String, String?>(
            "pageSize" to pageSize.toString(),
            "orderBy" to orderBy,
            "state" to state.name,
        )
        if (!pageToken.isNullOrBlank()) query["pageToken"] = pageToken
        if (!filter.isNullOrBlank()) query["filter"] = filter
        val body = get(baseUrl, token, "/api/memos", query)
        return parseJson(body, ListMemosResponse.serializer())
    }

    fun getMemo(baseUrl: String, token: String, memoName: String): Memo {
        val id = resourceId(memoName)
        val body = get(baseUrl, token, "/api/memos/$id")
        return parseJson(body, Memo.serializer())
    }

    fun createMemo(
        baseUrl: String,
        token: String,
        content: String,
        visibility: MemoVisibility = MemoVisibility.PRIVATE,
        attachments: List<Attachment> = emptyList(),
    ): Memo {
        val payload = buildJsonObject {
            put("content", content)
            put("visibility", visibility.name)
            put("state", MemoState.NORMAL.name)
            if (attachments.isNotEmpty()) {
                put("attachments", json.encodeToJsonElement(ListSerializer(Attachment.serializer()), attachments))
            }
        }
        val body = postJson(baseUrl, token, "/api/memos", json.encodeToString(JsonObject.serializer(), payload))
        return parseJson(body, Memo.serializer())
    }

    fun updateMemo(
        baseUrl: String,
        token: String,
        memoName: String,
        updateMask: List<String>,
        content: String? = null,
        visibility: MemoVisibility? = null,
        state: MemoState? = null,
        pinned: Boolean? = null,
        attachments: List<Attachment>? = null,
    ): Memo {
        val id = resourceId(memoName)
        val payload = buildJsonObject {
            if (content != null) put("content", content)
            if (visibility != null) put("visibility", visibility.name)
            if (state != null) put("state", state.name)
            if (pinned != null) put("pinned", pinned)
            if (attachments != null) {
                put("attachments", json.encodeToJsonElement(ListSerializer(Attachment.serializer()), attachments))
            }
        }
        val body = patchJson(
            baseUrl = baseUrl,
            token = token,
            path = "/api/memos/$id",
            jsonBody = json.encodeToString(JsonObject.serializer(), payload),
            query = mapOf("updateMask" to updateMask.joinToString(",")),
        )
        return parseJson(body, Memo.serializer())
    }

    fun deleteMemo(baseUrl: String, token: String, memoName: String) {
        val id = resourceId(memoName)
        delete(baseUrl, token, "/api/memos/$id")
    }

    fun upsertReaction(baseUrl: String, token: String, memoName: String, reactionType: String): Reaction {
        val id = resourceId(memoName)
        val payload = buildJsonObject {
            put("reaction", buildJsonObject {
                put("contentId", "memos/$id")
                put("reactionType", reactionType)
            })
        }
        val body = postJson(baseUrl, token, "/api/memos/$id/reactions", json.encodeToString(JsonObject.serializer(), payload))
        return parseJson(body, Reaction.serializer())
    }

    fun deleteReaction(baseUrl: String, token: String, reactionName: String) {
        val parts = reactionName.split('/')
        val memoId = parts.getOrNull(1) ?: return
        val reactionId = parts.lastOrNull() ?: return
        delete(baseUrl, token, "/api/memos/$memoId/reactions/$reactionId")
    }

    fun listAttachments(
        baseUrl: String,
        token: String,
        pageSize: Int = 100,
        pageToken: String? = null,
        filter: String? = null,
    ): ListMemoAttachmentsResponse {
        val query = mutableMapOf<String, String?>(
            "pageSize" to pageSize.toString(),
        )
        if (!pageToken.isNullOrBlank()) query["pageToken"] = pageToken
        if (!filter.isNullOrBlank()) query["filter"] = filter
        val body = get(baseUrl, token, "/api/attachments", query)
        return parseJson(body, ListMemoAttachmentsResponse.serializer())
    }

    fun uploadAttachmentChunked(
        baseUrl: String,
        token: String,
        filename: String,
        mimeType: String,
        data: ByteArray,
        memo: String? = null,
        onProgress: ((committed: Long, total: Long) -> Unit)? = null,
    ): Attachment {
        val chunkSize = 512 * 1024
        val total = data.size.toLong()
        var uploadId: String? = null
        var offset = 0

        if (data.isEmpty()) {
            val payload = buildJsonObject {
                put("spec", buildJsonObject {
                    put("attachment", buildJsonObject {
                        put("filename", filename)
                        put("type", mimeType)
                        if (!memo.isNullOrBlank()) put("memo", memo)
                    })
                    put("totalSize", "0")
                })
                put("writeOffset", "0")
                put("data", "")
                put("finishWrite", true)
            }
            val responseBody = postJson(baseUrl, token, "/api/attachments:upload", json.encodeToString(JsonObject.serializer(), payload))
            val parsed = parseJson(responseBody, UploadAttachmentResponse.serializer())
            return parsed.attachment ?: throw MemosApiException(-2, "Empty upload failed", responseBody)
        }

        while (offset < data.size) {
            val end = minOf(offset + chunkSize, data.size)
            val slice = data.copyOfRange(offset, end)
            val isLast = end >= data.size
            val b64 = android.util.Base64.encodeToString(slice, android.util.Base64.NO_WRAP)

            val payload = buildJsonObject {
                if (uploadId == null) {
                    put("spec", buildJsonObject {
                        put("attachment", buildJsonObject {
                            put("filename", filename)
                            put("type", mimeType)
                            if (!memo.isNullOrBlank()) put("memo", memo)
                        })
                        put("totalSize", total.toString())
                    })
                } else {
                    put("uploadId", uploadId)
                }
                put("writeOffset", offset.toString())
                put("data", b64)
                put("finishWrite", isLast)
            }

            val responseBody = postJson(
                baseUrl, token, "/api/attachments:upload",
                json.encodeToString(JsonObject.serializer(), payload),
            )
            val parsed = parseJson(responseBody, UploadAttachmentResponse.serializer())
            uploadId = parsed.uploadId.ifBlank { uploadId }
            offset = end
            onProgress?.invoke(offset.toLong(), total)
            if (isLast) {
                return parsed.attachment
                    ?: throw MemosApiException(-2, "Upload finalized but server returned no attachment", responseBody)
            }
        }
        throw MemosApiException(-2, "Upload did not complete")
    }

    fun setMemoAttachments(baseUrl: String, token: String, memoName: String, attachments: List<Attachment>) {
        val id = resourceId(memoName)
        val payload = buildJsonObject {
            put("name", "memos/$id")
            put("attachments", json.encodeToJsonElement(ListSerializer(Attachment.serializer()), attachments))
        }
        patchJson(baseUrl, token, "/api/memos/$id/attachments", json.encodeToString(JsonObject.serializer(), payload))
    }

    fun getUserStats(baseUrl: String, token: String, userName: String): UserStats {
        val userId = resourceId(userName)
        val body = get(baseUrl, token, "/api/users/$userId:getStats")
        return parseJson(body, UserStats.serializer())
    }

    fun attachmentFileUrl(baseUrl: String, attachment: Attachment, thumbnail: Boolean = false): String {
        val normalized = baseUrl.trim().trimEnd('/')
        val name = attachment.name
        val filename = URLEncoder.encode(attachment.filename, "UTF-8").replace("+", "%20")
        val base = "$normalized/file/$name/$filename"
        return if (thumbnail) "$base?thumbnail=true" else base
    }
}
