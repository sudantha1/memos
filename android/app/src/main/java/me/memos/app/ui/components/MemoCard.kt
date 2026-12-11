package me.memos.app.ui.components

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Attachment
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoSortField
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoCard(
    memo: Memo,
    baseUrl: String,
    currentUserName: String,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onReaction: (String) -> Unit,
    onAddAttachment: () -> Unit,
    onTagClick: (String) -> Unit,
    attachmentUrl: (Attachment, Boolean) -> String,
    downloadAttachment: suspend (Attachment) -> java.io.File,
    modifier: Modifier = Modifier,
    sortField: MemoSortField = MemoSortField.CREATE_TIME,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReactionPicker by remember { mutableStateOf(false) }
    var previewAttachment by remember { mutableStateOf<Attachment?>(null) }
    var previewVideo by remember { mutableStateOf<Attachment?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(if (compact) 10.dp else 14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val timeText = remember(memo.createTime, memo.updateTime, sortField) {
                    if (sortField == MemoSortField.UPDATE_TIME && memo.updateTime.isNotBlank()) {
                        "Last updated at ${formatMemoTime(memo.updateTime)}"
                    } else {
                        formatMemoTime(memo.createTime)
                    }
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (memo.pinned) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Outlined.PushPin,
                        contentDescription = "Pinned",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (!compact) {
                    Spacer(Modifier.width(6.dp))
                    VisibilityBadge(memo.visibility)
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = "Memo actions",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = { menuExpanded = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (memo.pinned) "Unpin" else "Pin") },
                            leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                            onClick = { menuExpanded = false; onTogglePin() },
                        )
                        DropdownMenuItem(
                            text = { Text("Add attachment") },
                            leadingIcon = { Icon(Icons.Outlined.Attachment, null) },
                            onClick = { menuExpanded = false; onAddAttachment() },
                        )
                        if (memo.state == MemoState.ARCHIVED) {
                            DropdownMenuItem(
                                text = { Text("Restore") },
                                leadingIcon = { Icon(Icons.Outlined.Restore, null) },
                                onClick = { menuExpanded = false; onRestore() },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Archive") },
                                leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                                onClick = { menuExpanded = false; onArchive() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                            onClick = { menuExpanded = false; showDeleteConfirm = true },
                        )
                    }
                }
            }

            if (memo.content.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                MemoMarkdown(
                    content = memo.content,
                    onTagClick = onTagClick,
                )
            }

            if (memo.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    memo.tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.clickable { onTagClick(tag) },
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (memo.attachments.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                AttachmentRow(
                    attachments = memo.attachments,
                    attachmentUrl = attachmentUrl,
                    compact = compact,
                    onImageClick = { previewAttachment = it },
                    onVideoClick = { previewVideo = it },
                    onFileClick = { attachment ->
                        scope.launch {
                            runCatching { downloadAttachment(attachment) }
                                .onSuccess { file -> openAttachmentFile(context, file, attachment.type) }
                                .onFailure { actionError = it.message ?: "Failed to open attachment" }
                        }
                    },
                )
            }

            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val grouped = memo.reactions.groupBy { it.reactionType }
                grouped.forEach { (type, reactions) ->
                    val mine = reactions.any { it.creator == currentUserName }
                    AssistChip(
                        onClick = { onReaction(type) },
                        label = { Text("$type ${reactions.size}", style = MaterialTheme.typography.labelSmall) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ),
                        border = null,
                    )
                }
                AssistChip(
                    onClick = { showReactionPicker = true },
                    label = { if (!compact) Text("React", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Outlined.AddReaction, null, modifier = Modifier.size(15.dp)) },
                    border = null,
                )
            }

            if (actionError != null) {
                Spacer(Modifier.height(6.dp))
                Text(actionError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete memo?") },
            text = { Text("This permanently deletes the memo. This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete() }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showReactionPicker) {
        var query by remember { mutableStateOf("") }
        val options = remember(query) { EmojiCatalog.find(query) }
        AlertDialog(
            onDismissRequest = { showReactionPicker = false },
            title = { Text("Add reaction") },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search emoji") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        gridItems(options, key = { it.emoji + it.name }) { option ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showReactionPicker = false
                                        onReaction(option.emoji)
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = option.emoji,
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showReactionPicker = false }) { Text("Cancel") }
            },
        )
    }

    if (previewAttachment != null) {
        val attachment = previewAttachment!!
        ImagePreviewDialog(
            attachment = attachment,
            imageUrl = attachmentUrl(attachment, false),
            onDismiss = { previewAttachment = null },
            onDownload = {
                scope.launch {
                    runCatching { downloadAttachment(attachment) }
                        .onSuccess { file -> openAttachmentFile(context, file, attachment.type) }
                        .onFailure { actionError = it.message ?: "Failed to download" }
                }
            },
        )
    }

    if (previewVideo != null) {
        val attachment = previewVideo!!
        VideoPlayerDialog(
            attachment = attachment,
            videoUrl = attachmentUrl(attachment, false),
            onDismiss = { previewVideo = null },
            onOpenExternal = {
                scope.launch {
                    runCatching { downloadAttachment(attachment) }
                        .onSuccess { file -> openAttachmentFile(context, file, attachment.type) }
                        .onFailure { actionError = it.message ?: "Failed to open video" }
                }
            },
        )
    }
}

@Composable
private fun VisibilityBadge(visibility: MemoVisibility) {
    val label = when (visibility) {
        MemoVisibility.PRIVATE -> "Only me"
        MemoVisibility.PROTECTED -> "Workspace"
        MemoVisibility.PUBLIC -> "Public"
        MemoVisibility.SPACE -> "Space"
        MemoVisibility.VISIBILITY_UNSPECIFIED -> "Only me"
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AttachmentRow(
    attachments: List<Attachment>,
    attachmentUrl: (Attachment, Boolean) -> String,
    compact: Boolean,
    onImageClick: (Attachment) -> Unit,
    onVideoClick: (Attachment) -> Unit,
    onFileClick: (Attachment) -> Unit,
) {
    val images = attachments.filter { it.type.startsWith("image/", ignoreCase = true) }
    val videos = attachments.filter { !it.type.startsWith("image/", ignoreCase = true) && isVideoAttachment(it) }
    val files = attachments.filter { !it.type.startsWith("image/", ignoreCase = true) && !isVideoAttachment(it) }

    if (images.isNotEmpty()) {
        if (images.size == 1) {
            val attachment = images.first()
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(attachmentUrl(attachment, false))
                    .crossfade(true)
                    .build(),
                contentDescription = attachment.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (compact) 1.15f else 1.45f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onImageClick(attachment) },
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(images, key = { it.name }) { attachment ->
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(attachmentUrl(attachment, true))
                            .crossfade(true)
                            .build(),
                        contentDescription = attachment.filename,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(if (compact) 96.dp else 140.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onImageClick(attachment) },
                    )
                }
            }
        }
    }

    if (videos.isNotEmpty()) {
        if (images.isNotEmpty()) Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            videos.forEach { attachment ->
                // Memos Web style dark video card with play badge
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clickable { onVideoClick(attachment) },
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Videocam,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = attachment.filename.ifBlank { MemosApiLike.resourceId(attachment.name) },
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sizeText = formatSize(attachment.size)
                                if (sizeText.isNotBlank()) {
                                    Text(
                                        text = sizeText,
                                        color = Color.White.copy(alpha = 0.65f),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.PlayArrow,
                                    contentDescription = "Play video",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (files.isNotEmpty()) {
        if (images.isNotEmpty() || videos.isNotEmpty()) Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            files.forEach { attachment ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onFileClick(attachment) },
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Attachment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                attachment.filename.ifBlank { MemosApiLike.resourceId(attachment.name) },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                formatSize(attachment.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ImagePreviewDialog(
    attachment: Attachment,
    imageUrl: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        attachment.filename,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    TextButton(onClick = onDownload) { Text("Open") }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(imageUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = attachment.filename,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        }
    }
}

private fun formatMemoTime(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        val instant = Instant.parse(raw)
        val millis = instant.toEpochMilli()
        val now = System.currentTimeMillis()
        val diffHours = (now - millis) / (1000L * 60L * 60L)
        if (diffHours in 0..23) {
            DateUtils.getRelativeTimeSpanString(
                millis, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
            ).toString()
        } else {
            DateTimeFormatter.ofPattern("EEE, MMM d")
                .withZone(ZoneId.systemDefault())
                .format(instant)
        }
    }.getOrElse {
        runCatching {
            val odt = OffsetDateTime.parse(raw)
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(odt)
        }.getOrDefault(raw)
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1 -> String.format("%.1f MB", mb)
        kb >= 1 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}

internal fun openAttachmentFile(context: android.content.Context, file: java.io.File, mimeType: String) {
    val uri = androidx.core.content.FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType.ifBlank { "*/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Open attachment"))
}

private object MemosApiLike {
    fun resourceId(name: String): String = name.substringAfterLast('/')
}
