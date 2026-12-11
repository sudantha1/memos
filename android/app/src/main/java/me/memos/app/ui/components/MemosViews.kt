package me.memos.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoLayoutMode
import me.memos.app.data.model.MemoSortDirection
import me.memos.app.data.model.MemoSortField
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "m4a", "ogg", "flac", "aac", "opus", "webm")

internal fun isAudioAttachment(attachment: Attachment): Boolean {
    if (attachment.type.startsWith("audio/", ignoreCase = true)) return true
    val ext = attachment.filename.substringAfterLast('.', "").lowercase()
    return ext in AUDIO_EXTENSIONS && !attachment.type.startsWith("video/", ignoreCase = true)
}

internal fun isImageAttachment(attachment: Attachment): Boolean =
    attachment.type.startsWith("image/", ignoreCase = true)

internal fun parseIsoToLocalDate(raw: String): LocalDate? {
    if (raw.isBlank()) return null
    return runCatching {
        Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDate()
    }.getOrElse {
        runCatching {
            OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
        }.getOrNull()
    }
}

/**
 * Display & Sort Settings Bottom Sheet matching Memos v26 Web UI:
 * List / 2 / 3 / Auto layout modes, Full width toggle, Order by, and Direction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySettingsSheet(
    layoutMode: MemoLayoutMode,
    fullWidth: Boolean,
    sortField: MemoSortField,
    sortDirection: MemoSortDirection,
    onLayoutChange: (MemoLayoutMode) -> Unit,
    onFullWidthChange: (Boolean) -> Unit,
    onSortFieldChange: (MemoSortField) -> Unit,
    onSortDirectionChange: (MemoSortDirection) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var orderByExpanded by remember { mutableStateOf(false) }
    var directionExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Display & Sort",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            // Layout segmented bar: List | 2 | 3 | Auto
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val items = listOf(
                        Triple(MemoLayoutMode.LIST, "List", Icons.Outlined.ViewAgenda),
                        Triple(MemoLayoutMode.TWO_COL, "2", Icons.Outlined.GridView),
                        Triple(MemoLayoutMode.THREE_COL, "3", Icons.Outlined.ViewColumn),
                        Triple(MemoLayoutMode.AUTO, "Auto", Icons.Outlined.AutoAwesomeMosaic),
                    )
                    items.forEach { (mode, label, icon) ->
                        val selected = layoutMode == mode
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onLayoutChange(mode) },
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = label,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Full width switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Full width",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (layoutMode == MemoLayoutMode.AUTO) {
                        Text(
                            text = "The Auto layout always uses the full width.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = if (layoutMode == MemoLayoutMode.AUTO) true else fullWidth,
                    onCheckedChange = onFullWidthChange,
                    enabled = layoutMode != MemoLayoutMode.AUTO,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Order by selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Order by",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable { orderByExpanded = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sortField.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = orderByExpanded,
                        onDismissRequest = { orderByExpanded = false },
                    ) {
                        MemoSortField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = { Text(field.label) },
                                trailingIcon = if (sortField == field) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    orderByExpanded = false
                                    onSortFieldChange(field)
                                },
                            )
                        }
                    }
                }
            }

            // Direction selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Direction",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable { directionExpanded = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sortDirection.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = directionExpanded,
                        onDismissRequest = { directionExpanded = false },
                    ) {
                        MemoSortDirection.entries.forEach { dir ->
                            DropdownMenuItem(
                                text = { Text(dir.label) },
                                trailingIcon = if (sortDirection == dir) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    directionExpanded = false
                                    onSortDirectionChange(dir)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Month Calendar for the sidebar drawer (mirrors Memos Web left panel).
 */
@Composable
fun MiniMonthCalendar(
    activeDates: Map<LocalDate, Int>,
    selectedDate: LocalDate?,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.from(selectedDate ?: LocalDate.now())) }
    val today = remember { LocalDate.now() }

    val monthTitle = remember(displayedMonth) {
        val m = displayedMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        "$m ${displayedMonth.year}"
    }

    val firstDayOfMonth = displayedMonth.atDay(1)
    val startOffset = firstDayOfMonth.dayOfWeek.value % 7 // Sun = 0 .. Sat = 6
    val gridStart = firstDayOfMonth.minusDays(startOffset.toLong())
    val totalCells = if (startOffset + displayedMonth.lengthOfMonth() > 35) 42 else 35

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month", modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month", modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(6.dp))

        // Weekday labels
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                Text(
                    text = d,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Calendar grid rows
        val rows = totalCells / 7
        for (row in 0 until rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            ) {
                for (col in 0 until 7) {
                    val date = gridStart.plusDays((row * 7 + col).toLong())
                    val inMonth = date.month == displayedMonth.month
                    val count = activeDates[date] ?: 0
                    val isToday = date == today
                    val isSelected = date == selectedDate

                    val bgColor = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        count > 0 -> MaterialTheme.colorScheme.surfaceVariant
                        else -> Color.Transparent
                    }
                    val textColor = when {
                        isSelected -> MaterialTheme.colorScheme.onPrimary
                        !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        count > 0 || isToday -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp)
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bgColor)
                            .then(
                                if (isToday && !isSelected) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(8.dp),
                                    )
                                } else Modifier,
                            )
                            .clickable { onDateClick(date) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (count > 0 || isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = textColor,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen Month Calendar view (matches Memos Web /calendar page).
 * Tapping any day jumps directly to that day's memos in Timeline.
 */
@Composable
fun FullCalendarView(
    month: YearMonth,
    memos: List<Memo>,
    sortField: MemoSortField,
    isLoading: Boolean,
    error: String?,
    attachmentUrl: (Attachment, Boolean) -> String,
    onMonthChange: (YearMonth) -> Unit,
    onDaySelected: (LocalDate) -> Unit,
    onRetry: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val memosByDay = remember(memos, sortField) {
        memos.groupBy { memo ->
            val raw = if (sortField == MemoSortField.UPDATE_TIME) {
                memo.updateTime.ifBlank { memo.createTime }
            } else {
                memo.createTime
            }
            parseIsoToLocalDate(raw)
        }
    }

    val monthTitle = remember(month) {
        val m = month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        "$m ${month.year}"
    }

    val firstDayOfMonth = month.atDay(1)
    val startOffset = firstDayOfMonth.dayOfWeek.value % 7
    val gridStart = firstDayOfMonth.minusDays(startOffset.toLong())
    val totalCells = if (startOffset + month.lengthOfMonth() > 35) 42 else 35

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Calendar Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
            }
            IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
            }
            OutlinedButton(
                onClick = { onMonthChange(YearMonth.now()) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Today", style = MaterialTheme.typography.labelMedium)
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }

        if (error != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onRetry) { Text("Retry") }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Weekday headers
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { w ->
                Text(
                    text = w,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Full month calendar cells
        val rows = totalCells / 7
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (c in 0 until 7) {
                        val date = gridStart.plusDays((r * 7 + c).toLong())
                        val inMonth = date.month == month.month
                        val dayMemos = memosByDay[date].orEmpty()
                        val isToday = date == today
                        val firstImage = dayMemos.asSequence()
                            .flatMap { it.attachments.asSequence() }
                            .firstOrNull { isImageAttachment(it) }
                        val hasVideo = dayMemos.any { m -> m.attachments.any { isVideoAttachment(it) } }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                dayMemos.isNotEmpty() -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                                inMonth -> MaterialTheme.colorScheme.surface
                                else -> MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(
                                width = if (isToday) 1.5.dp else 1.dp,
                                color = if (isToday) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (inMonth) 0.7f else 0.3f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clickable { onDaySelected(date) },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isToday) MaterialTheme.colorScheme.primary
                                                else Color.Transparent,
                                            )
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = date.dayOfMonth.toString(),
                                            fontSize = 11.sp,
                                            fontWeight = if (isToday || dayMemos.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isToday -> MaterialTheme.colorScheme.onPrimary
                                                !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    }
                                    if (dayMemos.isNotEmpty()) {
                                        Text(
                                            text = "${dayMemos.size}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }

                                if (dayMemos.isNotEmpty()) {
                                    val preview = dayMemos.first().snippet.ifBlank { dayMemos.first().content }
                                        .replace("\n", " ")
                                        .trim()
                                    if (preview.isNotBlank()) {
                                        Text(
                                            text = preview,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (firstImage != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(attachmentUrl(firstImage, true))
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(24.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                        )
                                    } else if (hasVideo) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(20.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.Black),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Outlined.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class AttachmentFilterTab(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    UNUSED("Unused"),
}

/**
 * Attachments Gallery View matching Memos Web /attachments page:
 * All / Media / Audio / Documents / Unused tabs, month grouping, video playback,
 * image preview, open linked memo, and delete unused attachments.
 */
@Composable
fun AttachmentsGalleryView(
    attachments: List<Attachment>,
    isLoading: Boolean,
    error: String?,
    hasMore: Boolean,
    attachmentUrl: (Attachment, Boolean) -> String,
    downloadAttachment: suspend (Attachment) -> java.io.File,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMemo: (String) -> Unit,
    onDeleteAttachment: (Attachment) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(AttachmentFilterTab.ALL) }
    var previewImage by remember { mutableStateOf<Attachment?>(null) }
    var previewVideo by remember { mutableStateOf<Attachment?>(null) }
    var confirmDelete by remember { mutableStateOf<Attachment?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }

    val counts = remember(attachments) {
        mapOf(
            AttachmentFilterTab.ALL to attachments.size,
            AttachmentFilterTab.MEDIA to attachments.count { isImageAttachment(it) || isVideoAttachment(it) },
            AttachmentFilterTab.AUDIO to attachments.count { isAudioAttachment(it) },
            AttachmentFilterTab.DOCUMENTS to attachments.count {
                !isImageAttachment(it) && !isVideoAttachment(it) && !isAudioAttachment(it)
            },
            AttachmentFilterTab.UNUSED to attachments.count { it.memo.isNullOrBlank() },
        )
    }

    val filtered = remember(attachments, selectedTab) {
        when (selectedTab) {
            AttachmentFilterTab.ALL -> attachments
            AttachmentFilterTab.MEDIA -> attachments.filter { isImageAttachment(it) || isVideoAttachment(it) }
            AttachmentFilterTab.AUDIO -> attachments.filter { isAudioAttachment(it) }
            AttachmentFilterTab.DOCUMENTS -> attachments.filter {
                !isImageAttachment(it) && !isVideoAttachment(it) && !isAudioAttachment(it)
            }
            AttachmentFilterTab.UNUSED -> attachments.filter { it.memo.isNullOrBlank() }
        }
    }

    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()) }

    val groupedByMonth = remember(filtered) {
        filtered.groupBy { att ->
            val d = parseIsoToLocalDate(att.createTime)
            if (d != null) d.format(monthFormatter).uppercase(Locale.getDefault()) else "RECENT"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AttachmentFilterTab.entries.forEach { tab ->
                val count = counts[tab] ?: 0
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = {
                        Text(if (count > 0) "${tab.label} ($count)" else tab.label)
                    },
                )
            }
        }

        if (isLoading && attachments.isEmpty()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (actionError != null) {
            Text(
                text = actionError!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (error != null && attachments.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onRefresh) { Text("Retry") }
                }
            }
        } else if (filtered.isEmpty() && !isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No attachments in ${selectedTab.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 165.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                groupedByMonth.forEach { (monthLabel, itemsInMonth) ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header-$monthLabel") {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 2.dp),
                        )
                    }
                    items(itemsInMonth, key = { it.name }) { attachment ->
                        val isImage = isImageAttachment(attachment)
                        val isVideo = !isImage && isVideoAttachment(attachment)
                        val isAudio = !isImage && !isVideo && isAudioAttachment(attachment)
                        val extLabel = attachment.filename.substringAfterLast('.', "")
                            .ifBlank { attachment.type.substringAfterLast('/') }
                            .uppercase(Locale.getDefault())
                            .take(6)
                        val dateText = parseIsoToLocalDate(attachment.createTime)?.format(dateFormatter).orEmpty()

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when {
                                        isImage -> previewImage = attachment
                                        isVideo -> previewVideo = attachment
                                        else -> {
                                            scope.launch {
                                                runCatching { downloadAttachment(attachment) }
                                                    .onSuccess { file -> openAttachmentFile(context, file, attachment.type) }
                                                    .onFailure { actionError = it.message ?: "Failed to open file" }
                                            }
                                        }
                                    }
                                },
                        ) {
                            Column {
                                // Media / Preview Box
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.25f)
                                        .background(if (isVideo) Color.Black else MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        isImage -> {
                                            AsyncImage(
                                                model = ImageRequest.Builder(LocalContext.current)
                                                    .data(attachmentUrl(attachment, true))
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = attachment.filename,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                        isVideo -> {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(10.dp)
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
                                        isAudio -> {
                                            Icon(
                                                Icons.Outlined.AudioFile,
                                                contentDescription = null,
                                                modifier = Modifier.size(40.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                Icons.Outlined.Description,
                                                contentDescription = null,
                                                modifier = Modifier.size(40.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                // Details & actions
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = attachment.filename.ifBlank { attachment.name.substringAfterLast('/') },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOf(extLabel, dateText).filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val linkedMemo = attachment.memo
                                        if (!linkedMemo.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.clickable { onOpenMemo(linkedMemo) },
                                            ) {
                                                Text(
                                                    text = "Memo",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        } else {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Outlined.LinkOff,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    text = "Unused",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    runCatching { downloadAttachment(attachment) }
                                                        .onSuccess { file -> openAttachmentFile(context, file, attachment.type) }
                                                        .onFailure { actionError = it.message ?: "Failed to open" }
                                                }
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                Icons.Outlined.OpenInNew,
                                                contentDescription = "Open externally",
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(
                                            onClick = { confirmDelete = attachment },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete attachment",
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                OutlinedButton(onClick = onLoadMore) { Text("Load more") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewImage != null) {
        val att = previewImage!!
        ImagePreviewDialog(
            attachment = att,
            imageUrl = attachmentUrl(att, false),
            onDismiss = { previewImage = null },
            onDownload = {
                scope.launch {
                    runCatching { downloadAttachment(att) }
                        .onSuccess { file -> openAttachmentFile(context, file, att.type) }
                        .onFailure { actionError = it.message ?: "Failed to open" }
                }
            },
        )
    }

    if (previewVideo != null) {
        val att = previewVideo!!
        VideoPlayerDialog(
            attachment = att,
            videoUrl = attachmentUrl(att, false),
            onDismiss = { previewVideo = null },
            onOpenExternal = {
                scope.launch {
                    runCatching { downloadAttachment(att) }
                        .onSuccess { file -> openAttachmentFile(context, file, att.type) }
                        .onFailure { actionError = it.message ?: "Failed to open video" }
                }
            },
        )
    }

    if (confirmDelete != null) {
        val att = confirmDelete!!
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete attachment?") },
            text = { Text("Delete \"${att.filename}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    onDeleteAttachment(att)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
        )
    }
}
