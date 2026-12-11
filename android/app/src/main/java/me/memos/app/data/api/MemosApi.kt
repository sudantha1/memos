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
import me.memos.app.data.model.ListAttachmentsResponse
import me.memos.app.data.model.ListMemosResponse
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.model.Reaction
import me.memos.app.data.model.SetMemoAttachmentsRequest
import me.memos.app.data.model.UploadAttachmentRequest
import me.memos.app.data.model.UploadAttachmentResponse
import me.memos.app.data.model.UploadAttachmentSpec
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

        /** Escapes a value for use inside a CEL string literal (JSON string quoting). */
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

    // region generic

    private fun buildUrl(baseUrl: String, path: String, query: Map<String, String?> = emptyMap()): HttpUrl {
        val normalized = baseUrl.trim().trimEnd('/')
        val full = "$normalized$path"
        val builder = full.toHttpUrlOrNull()?.newBuilder()
            ?: throw MemosApiException(-1, "Invalid server URL: $baseUrl")
        for ((k, v) in query) {
            if (v != null) builder.addQueryParameter(k, v)
        }
        return builder.build()
    }

    private fun authBuilder(token: String): Request.Builder = Request.Builder()
        .header("Authorization", "Bearer ${token.trim()}")
        .header("Accept", "application/json")

    private fun <T> parseJson(body: String, deserializer: kotlinx.serialization.DeserializationStrategy<T>): T {
        try {
            return json.decodeFromString(deserializer, body)
        } catch (e: SerializationException) {
            throw MemosApiException(-2, "Unexpected server response", body)
        } catch (e: IllegalArgumentException) {
            throw MemosApiException(-2, "Unexpected server response", body)
        }
    }

    private fun <T> execute(request: Request, deserializer: kotlinx.serialization.DeserializationStrategy<T>): T {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    json.decodeFromString(ApiError.serializer(), body).message
                        .ifBlank { response.message }
                } catch (_: Exception) {
                    body.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                }
                throw MemosApiException(response.code, message, body)
            }
            if (body.isBlank()) {
                // Some endpoints return empty body (delete, set attachments). Handle generically.
                throw MemosApiException(-2, "Empty response from server", body)
            }
            return parseJson(body, deserializer)
        }
    }

    private fun executeEmpty(request: Request) {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    json.decodeFromString(ApiError.serializer(), body).message
                        .ifBlank { response.message }
                } catch (_: Exception) {
                    body.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                }
                throw MemosApiException(response.code, message, body)
            }
        }
    }

    private fun get(baseUrl: String, token: String, path: String, query: Map<String, String?> = emptyMap()): String {
        val request = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    json.decodeFromString(ApiError.serializer(), body).message
                        .ifBlank { response.message }
                } catch (_: Exception) {
                    body.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                }
                throw MemosApiException(response.code, message, body)
            }
            return body
        }
    }

    private fun postJson(baseUrl: String, token: String, path: String, jsonBody: String, query: Map<String, String?> = emptyMap()): String {
        val request = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    json.decodeFromString(ApiError.serializer(), body).message
                        .ifBlank { response.message }
                } catch (_: Exception) {
                    body.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                }
                throw MemosApiException(response.code, message, body)
            }
            return body
        }
    }

    private fun patchJson(baseUrl: String, token: String, path: String, jsonBody: String, query: Map<String, String?> = emptyMap()): String {
        val request = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    json.decodeFromString(ApiError.serializer(), body).message
                        .ifBlank { response.message }
                } catch (_: Exception) {
                    body.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                }
                throw MemosApiException(response.code, message, body)
            }
            return body
        }
    }

    private fun delete(baseUrl: String, token: String, path: String, query: Map<String, String?> = emptyMap()) {
        val request = authBuilder(token)
            .url(buildUrl(baseUrl, path, query))
            .delete()
            .build()
        executeEmpty(request)
    }

    // endregion

    // region auth / profile

    /** GET /api/auth/me - verifies token validity and returns the current user. */
    fun getCurrentUser(baseUrl: String, token: String): User {
        val body = get(baseUrl, token, "/api/auth/me")
        val parsed = parseJson(body, GetCurrentUserResponse.serializer())
        return parsed.user ?: throw MemosApiException(-2, "Server returned no user", body)
    }

    /** GET /api/instance/profile - public instance profile (version/mode). */
    fun getInstanceProfile(baseUrl: String, token: String? = null): InstanceProfile {
        val builder = Request.Builder()
            .url(buildUrl(baseUrl, "/api/instance/profile"))
            .header("Accept", "application/json")
            .get()
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer ${token.trim()}")
        httpClient.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw MemosApiException(response.code, body.ifBlank { response.message }, body)
            }
            return parseJson(body, InstanceProfile.serializer())
        }
    }

    // endregion

    // region memos

    /**
     * GET /api/memos
     * Memos v26.11.3 list endpoint (NOT /api/v1/memos).
     */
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

    /** GET /api/memos/{memo} */
    fun getMemo(baseUrl: String, token: String, memoName: String): Memo {
        val id = resourceId(memoName)
        val body = get(baseUrl, token, "/api/memos/$id")
        return parseJson(body, Memo.serializer())
    }

    /**
     * POST /api/memos
     * Body is the Memo object (per proto google.api.http body="memo").
     */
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
                // attachments as array of objects with name
                put("attachments", json.encodeToJsonElement(ListSerializer(Attachment.serializer()), attachments))
            }
        }
        val body = postJson(baseUrl, token, "/api/memos", json.encodeToString(JsonObject.serializer(), payload))
        return parseJson(body, Memo.serializer())
    }

    /**
     * PATCH /api/memos/{memo}?updateMask=...
     * Body is the Memo object. updateMask is a comma-separated list of proto field names.
     */
    fun updateMemo(
        baseUrl: String,
        token: String,
        memoName: String,
        updateMask: List<String>,
        content: String? = null,
        visibility: MemoVisibility? = null,
        state: MemoState? = null,
        pinned: Boolean? = null,
        createTime: String? = null,
        updateTime: String? = null,
        attachments: List<Attachment>? = null,
    ): Memo {
        val id = resourceId(memoName)
        val payload = buildJsonObject {
            put("name", memoName(id))
            if (content != null) put("content", content)
            if (visibility != null) put("visibility", visibility.name)
            if (state != null) put("state", state.name)
            if (pinned != null) put("pinned", pinned)
            if (createTime != null) put("createTime", createTime)
            if (updateTime != null) put("updateTime", updateTime)
            if (attachments != null) {
                put("attachments", json.encodeToJsonElement(ListSerializer(Attachment.serializer()), attachments))
            }
        }
        val body = patchJson(
            baseUrl, token,
            "/api/memos/$id",
            json.encodeToString(JsonObject.serializer(), payload),
            mapOf("updateMask" to updateMask.joinToString(",")),
        )
        return parseJson(body, Memo.serializer())
    }

    /** DELETE /api/memos/{memo} */
    fun deleteMemo(baseUrl: String, token: String, memoName: String) {
        val id = resourceId(memoName)
        delete(baseUrl, token, "/api/memos/$id")
    }

    // endregion

    // region reactions

    /**
     * POST /api/memos/{memo}/reactions
     * Body is UpsertMemoReactionRequest (body="*" in proto) with reaction.reactionType.
     */
    fun upsertReaction(baseUrl: String, token: String, memoName: String, reactionType: String): Reaction {
        val id = resourceId(memoName)
        val payload = buildJsonObject {
            put("reaction", buildJsonObject {
                put("reactionType", reactionType)
            })
        }
        val body = postJson(baseUrl, token, "/api/memos/$id/reactions", json.encodeToString(JsonObject.serializer(), payload))
        return parseJson(body, Reaction.serializer())
    }

    /** DELETE /api/memos/{memo}/reactions/{reaction} */
    fun deleteReaction(baseUrl: String, token: String, reactionName: String) {
        // reactionName is like memos/{memo}/reactions/{reaction}
        val parts = reactionName.removePrefix("memos/").split("/reactions/")
        if (parts.size != 2) throw MemosApiException(-1, "Invalid reaction name: $reactionName")
        val memoId = parts[0]
        val reactionId = parts[1]
        delete(baseUrl, token, "/api/memos/$memoId/reactions/$reactionId")
    }

    // endregion

    // region attachments

    /**
     * GET /api/attachments
     * Lists attachments accessible to the authenticated user.
     */
    fun listAttachments(
        baseUrl: String,
        token: String,
        pageSize: Int = 100,
        pageToken: String? = null,
        filter: String? = null,
    ): ListAttachmentsResponse {
        val query = mutableMapOf<String, String?>(
            "pageSize" to pageSize.toString(),
        )
        if (!pageToken.isNullOrBlank()) query["pageToken"] = pageToken
        if (!filter.isNullOrBlank()) query["filter"] = filter
        val body = get(baseUrl, token, "/api/attachments", query)
        return parseJson(body, ListAttachmentsResponse.serializer())
    }

    /** DELETE /api/attachments/{attachment} */
    fun deleteAttachment(baseUrl: String, token: String, attachmentName: String) {
        val id = resourceId(attachmentName)
        delete(baseUrl, token, "/api/attachments/$id")
    }

    /**
     * POST /api/attachments
     * Simple inline-content upload (base64). Body is Attachment (body="attachment").
     * Useful for small files.
     */
    fun createAttachment(
        baseUrl: String,
        token: String,
        filename: String,
        type: String,
        contentBase64: String,
        memo: String? = null,
    ): Attachment {
        val payload = buildJsonObject {
            put("filename", filename)
            put("type", type)
            put("content", contentBase64)
            if (!memo.isNullOrBlank()) put("memo", memo)
        }
        val body = postJson(baseUrl, token, "/api/attachments", json.encodeToString(JsonObject.serializer(), payload))
        return parseJson(body, Attachment.serializer())
    }

    /**
     * POST /api/attachments:upload
     * Chunked upload endpoint (verified in proto: AttachmentService.UploadAttachment).
     * Sends the file in <= maxChunkSize chunks (server default 2 MiB). The first request
     * carries the spec and the first chunk; subsequent requests carry upload_id.
     */
    fun uploadAttachmentChunked(
        baseUrl: String,
        token: String,
        filename: String,
        mimeType: String,
        data: ByteArray,
        memo: String? = null,
        onProgress: ((committed: Long, total: Long) -> Unit)? = null,
    ): Attachment {
        val totalSize = data.size.toLong()
        val b64 = java.util.Base64.getEncoder()
        var uploadId: String? = null
        var committed: Long = 0
        var maxChunk = 2 * 1024 * 1024 // 2 MiB default; server reports actual max_chunk_size

        while (true) {
            val remaining = (totalSize - committed).toInt().coerceAtLeast(0)
            val thisChunk = minOf(remaining, maxChunk)
            val willFinish = committed + thisChunk >= totalSize

            val payload = buildJsonObject {
                if (uploadId == null) {
                    put("spec", buildJsonObject {
                        put("attachment", buildJsonObject {
                            put("filename", filename)
                            put("type", mimeType)
                            if (!memo.isNullOrBlank()) put("memo", memo)
                        })
                        put("totalSize", totalSize.toString())
                    })
                } else {
                    put("uploadId", uploadId)
                }
                put("writeOffset", committed.toString())
                if (thisChunk > 0) {
                    val bytes = data.copyOfRange(committed.toInt(), (committed + thisChunk).toInt())
                    put("data", b64.encodeToString(bytes))
                }
                put("finishWrite", willFinish)
            }

            val responseBody = postJson(
                baseUrl, token, "/api/attachments:upload",
                json.encodeToString(JsonObject.serializer(), payload),
            )
            val parsed = parseJson(responseBody, UploadAttachmentResponse.serializer())
            if (parsed.uploadId.isNotBlank()) uploadId = parsed.uploadId
            if (parsed.maxChunkSize > 0) maxChunk = parsed.maxChunkSize
            committed = parsed.committedSize
            onProgress?.invoke(committed, totalSize)

            if (parsed.attachment != null) return parsed.attachment
            if (willFinish) {
                throw MemosApiException(-2, "Upload finalized but server returned no attachment", responseBody)
            }
        }
    }

    /**
     * PATCH /api/memos/{memo}/attachments
     * Replaces the full set of attachments on a memo.
     */
    fun setMemoAttachments(baseUrl: String, token: String, memoName: String, attachments: List<Attachment>) {
        val id = resourceId(memoName)
        val payload = buildJsonObject {
            put("name", memoName(id))
            put("attachments", json.encodeToJsonElement(ListSerializer(Attachment.serializer()), attachments))
        }
        val request = authBuilder(token)
            .url(buildUrl(baseUrl, "/api/memos/$id/attachments"))
            .patch(json.encodeToString(JsonObject.serializer(), payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeEmpty(request)
    }

    // endregion

    // region stats

    /** GET /api/users/{user}:getStats */
    fun getUserStats(baseUrl: String, token: String, userName: String): UserStats {
        // userName is "users/{id}"
        val userId = resourceId(userName)
        val body = get(baseUrl, token, "/api/users/$userId:getStats")
        return parseJson(body, UserStats.serializer())
    }

    // endregion

    // region helpers for attachment URLs

    /**
     * Build a browser/file URL for an attachment.
     * Server route: GET /file/attachments/{uid}/{filename}
     * (confirmed from server/fileserver/fileserver.go and web/src/utils/attachment.ts)
     */
    fun attachmentFileUrl(baseUrl: String, attachment: Attachment, thumbnail: Boolean = false): String {
        val normalized = baseUrl.trim().trimEnd('/')
        val name = attachment.name // attachments/{uid}
        val filename = URLEncoder.encode(attachment.filename, "UTF-8").replace("+", "%20")
        val base = "$normalized/file/$name/$filename"
        return if (thumbnail) "$base?thumbnail=true" else base
    }
}
