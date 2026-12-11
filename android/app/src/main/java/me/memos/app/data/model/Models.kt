@file:OptIn(kotlinx.serialization.InternalSerializationApi::class)

package me.memos.app.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

object FlexibleLongSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleLong", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Long {
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement() as? JsonPrimitive
            return element?.longOrNull
                ?: element?.contentOrNull?.toLongOrNull()
                ?: 0L
        }
        return decoder.decodeLong()
    }

    override fun serialize(encoder: Encoder, value: Long) {
        if (encoder is JsonEncoder) {
            encoder.encodeJsonElement(JsonPrimitive(value))
        } else {
            encoder.encodeLong(value)
        }
    }
}

object FlexibleLongAsStringSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LongAsString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Long {
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement() as? JsonPrimitive
            return element?.longOrNull
                ?: element?.contentOrNull?.toLongOrNull()
                ?: 0L
        }
        return decoder.decodeString().toLongOrNull() ?: 0L
    }

    override fun serialize(encoder: Encoder, value: Long) {
        if (encoder is JsonEncoder) {
            encoder.encodeJsonElement(JsonPrimitive(value.toString()))
        } else {
            encoder.encodeString(value.toString())
        }
    }
}

enum class MemoLayoutMode {
    LIST,
    TWO_COL,
    THREE_COL,
    AUTO,
}

enum class MemoSortField(
    val orderByKey: String,
    val filterField: String,
    val label: String,
) {
    CREATE_TIME("create_time", "created_ts", "Created at"),
    UPDATE_TIME("update_time", "updated_ts", "Last updated at"),
}

enum class MemoSortDirection(
    val key: String,
    val label: String,
) {
    DESC("desc", "Newest first"),
    ASC("asc", "Oldest first"),
}

@Serializable
enum class MemoVisibility {
    @SerialName("VISIBILITY_UNSPECIFIED") VISIBILITY_UNSPECIFIED,
    @SerialName("PRIVATE") PRIVATE,
    @SerialName("PROTECTED") PROTECTED,
    @SerialName("PUBLIC") PUBLIC,
    @SerialName("SPACE") SPACE;

    companion object {
        fun from(value: String?): MemoVisibility = entries.firstOrNull { it.name == value } ?: PRIVATE
    }
}

@Serializable
enum class MemoState {
    @SerialName("STATE_UNSPECIFIED") STATE_UNSPECIFIED,
    @SerialName("NORMAL") NORMAL,
    @SerialName("ARCHIVED") ARCHIVED;

    companion object {
        fun from(value: String?): MemoState = entries.firstOrNull { it.name == value } ?: NORMAL
    }
}

@Serializable
enum class UserRole {
    @SerialName("ROLE_UNSPECIFIED") ROLE_UNSPECIFIED,
    @SerialName("ADMIN") ADMIN,
    @SerialName("USER") USER;

    companion object {
        fun from(value: String?): UserRole = entries.firstOrNull { it.name == value } ?: USER
    }
}

@Serializable
data class User(
    val name: String = "",
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val avatarUrl: String = "",
    val description: String = "",
    val role: UserRole = UserRole.ROLE_UNSPECIFIED,
    val state: MemoState = MemoState.STATE_UNSPECIFIED,
    val createTime: String = "",
    val updateTime: String = "",
)

@Serializable
data class GetCurrentUserResponse(
    val user: User? = null,
)

@Serializable
data class InstanceProfile(
    val version: String = "",
    val commit: String = "",
    val demo: Boolean = false,
    val instanceUrl: String = "",
    val accessMode: String = "",
    val needsSetup: Boolean = false,
)

@Serializable
data class Location(
    val placeholder: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
)

@Serializable
data class MemoProperty(
    val title: String = "",
    val hasLink: Boolean = false,
    val hasCode: Boolean = false,
    val hasTaskList: Boolean = false,
    val hasIncompleteTasks: Boolean = false,
    val hasInlineImage: Boolean = false,
)

@Serializable
data class Attachment(
    val name: String = "",
    val creator: String = "",
    val filename: String = "",
    val type: String = "",
    val content: String? = null,
    val externalLink: String = "",
    val memo: String? = null,
    @Serializable(with = FlexibleLongAsStringSerializer::class)
    val size: Long = 0L,
    val createTime: String = "",
)

@Serializable
data class ListAttachmentsResponse(
    val attachments: List<Attachment> = emptyList(),
    val nextPageToken: String = "",
)

@Serializable
data class Reaction(
    val name: String = "",
    val creator: String = "",
    val reactionType: String = "",
    val createTime: String = "",
)

@Serializable
data class MemoRelationMemoRef(
    val name: String = "",
    val snippet: String = "",
)

@Serializable
data class MemoRelation(
    val memo: MemoRelationMemoRef? = null,
    val relatedMemo: MemoRelationMemoRef? = null,
    val type: String = "",
)

@Serializable
data class Memo(
    val name: String = "",
    val creator: String = "",
    val space: String? = null,
    val content: String = "",
    val location: Location? = null,
    val visibility: MemoVisibility = MemoVisibility.VISIBILITY_UNSPECIFIED,
    val state: MemoState = MemoState.STATE_UNSPECIFIED,
    val pinned: Boolean = false,
    val attachments: List<Attachment> = emptyList(),
    val relations: List<MemoRelation> = emptyList(),
    val reactions: List<Reaction> = emptyList(),
    val parent: String? = null,
    val tags: List<String> = emptyList(),
    val property: MemoProperty? = null,
    val snippet: String = "",
    val createTime: String = "",
    val updateTime: String = "",
    val commentCount: Int = 0,
)

@Serializable
data class ListMemosResponse(
    val memos: List<Memo> = emptyList(),
    val nextPageToken: String = "",
)

@Serializable
data class ListMemoAttachmentsResponse(
    val attachments: List<Attachment> = emptyList(),
    val nextPageToken: String = "",
)

@Serializable
data class ListMemoReactionsResponse(
    val reactions: List<Reaction> = emptyList(),
    val nextPageToken: String = "",
)

@Serializable
data class UpsertMemoReactionRequest(
    val reaction: Reaction,
)

@Serializable
data class SetMemoAttachmentsRequest(
    val name: String,
    val attachments: List<Attachment>,
)

@Serializable
data class MemoTypeStats(
    val linkCount: Int = 0,
    val codeCount: Int = 0,
    val todoCount: Int = 0,
    val undoCount: Int = 0,
)

@Serializable
data class UserStats(
    val name: String = "",
    val totalMemoCount: Int = 0,
    val memoTypeStats: MemoTypeStats? = null,
    val tagCounts: Map<String, Int> = emptyMap(),
    val pinnedMemos: List<String> = emptyList(),
    val memoCreatedTimestamps: List<String> = emptyList(),
    val memoUpdatedTimestamps: List<String> = emptyList(),
    @Serializable(with = FlexibleLongAsStringSerializer::class)
    val attachmentStorageBytes: Long = 0L,
)

@Serializable
data class ListUserStatsResponse(
    val userStats: List<UserStats> = emptyList(),
)

@Serializable
data class ApiError(
    val code: Int = 0,
    val message: String = "",
    val details: List<kotlinx.serialization.json.JsonElement> = emptyList(),
)

@Serializable
data class UploadAttachmentSpec(
    val attachment: Attachment,
    val attachmentId: String? = null,
    @Serializable(with = FlexibleLongAsStringSerializer::class)
    val totalSize: Long = 0L,
)

@Serializable
data class UploadAttachmentRequest(
    val spec: UploadAttachmentSpec? = null,
    val uploadId: String? = null,
    @Serializable(with = FlexibleLongAsStringSerializer::class)
    val writeOffset: Long = 0L,
    val data: String? = null,
    val finishWrite: Boolean = false,
)

@Serializable
data class UploadAttachmentResponse(
    val uploadId: String = "",
    @Serializable(with = FlexibleLongAsStringSerializer::class)
    val committedSize: Long = 0L,
    val maxChunkSize: Int = 0,
    val attachment: Attachment? = null,
)
