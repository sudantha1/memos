package me.memos.app.ui.main

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Attachment
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import me.memos.app.SharedPayload
import me.memos.app.data.datastore.UserSession
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.repository.MemosRepository
import me.memos.app.ui.components.MemoCard
import me.memos.app.ui.components.VideoPlayerDialog
import me.memos.app.ui.components.isVideoAttachment
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    repository: MemosRepository,
    session: UserSession,
    sharedPayload: SharedPayload?,
    onSharedPayloadConsumed: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val vm: MainViewModel = viewModel(factory = MainViewModel.factory(repository))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val staggeredState = rememberLazyStaggeredGridState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showLayoutMenu by remember { mutableStateOf(false) }
    var pendingAttachmentMemo by remember { mutableStateOf<Memo?>(null) }
    var pendingShare by remember { mutableStateOf<SharedPayload?>(null) }
    var shareText by rememberSaveable { mutableStateOf("") }
    var shareVisibility by rememberSaveable { mutableStateOf(MemoVisibility.PRIVATE.name) }

    // Gallery preview states
    var galleryPreviewImage by remember { mutableStateOf<Attachment?>(null) }
    var galleryPreviewVideo by remember { mutableStateOf<Attachment?>(null) }

    val composerImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) vm.addComposerAttachments(uris)
    }

    val memoAttachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val target = pendingAttachmentMemo
        if (target != null && uris.isNotEmpty()) {
            vm.addAttachmentsToMemo(target, uris)
        }
        pendingAttachmentMemo = null
    }

    val shareImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val current = pendingShare
        if (current != null && uris.isNotEmpty()) {
            pendingShare = current.copy(imageUris = (current.imageUris + uris).distinct())
        }
    }

    LaunchedEffect(session.userName) {
        vm.initialize(session.userName)
    }

    LaunchedEffect(sharedPayload) {
        if (sharedPayload != null && !sharedPayload.isEmpty) {
            pendingShare = sharedPayload
            shareText = sharedPayload.text
            shareVisibility = MemoVisibility.PRIVATE.name
            onSharedPayloadConsumed()
        }
    }

    LaunchedEffect(state.actionMessage) {
        val msg = state.actionMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        vm.consumeActionMessage()
    }

    val shouldLoadMoreList by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = listState.layoutInfo.totalItemsCount
            lastVisible >= total - 4 && total > 0
        }
    }
    val shouldLoadMoreGrid by remember {
        derivedStateOf {
            val lastVisible = staggeredState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = staggeredState.layoutInfo.totalItemsCount
            lastVisible >= total - 4 && total > 0
        }
    }
    LaunchedEffect(shouldLoadMoreList, shouldLoadMoreGrid, state.nextPageToken, state.isLoadingMore, state.isLoading) {
        if (state.activeSection == MainSection.TIMELINE && (shouldLoadMoreList || shouldLoadMoreGrid)) {
            vm.loadMore()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            vm.selectCalendarDate(null)
                            vm.setActiveSection(MainSection.TIMELINE)
                        },
                    ) {
                        Icon(
                            Icons.Outlined.Home,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = when (state.activeSection) {
                                    MainSection.TIMELINE -> "Home"
                                    MainSection.CALENDAR -> "Calendar"
                                    MainSection.ATTACHMENTS -> "Attachments"
                                },
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val subtitle = session.displayName.ifBlank { session.username }
                            if (subtitle.isNotBlank()) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                actions = {
                    // Layout & Sort popover button (matches screenshot toolbar)
                    Box {
                        IconButton(
                            onClick = { showLayoutMenu = true },
                        ) {
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = "Layout & Sort",
                                tint = if (state.layoutColumns != LayoutColumns.LIST || state.sortField != SortField.CREATED_AT || state.sortDirection != SortDirection.DESC) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                        LayoutAndSortMenu(
                            expanded = showLayoutMenu,
                            onDismiss = { showLayoutMenu = false },
                            selectedColumns = state.layoutColumns,
                            onSelectColumns = {
                                vm.setLayoutColumns(it)
                                if (state.activeSection != MainSection.TIMELINE) {
                                    vm.setActiveSection(MainSection.TIMELINE)
                                }
                            },
                            fullWidth = state.fullWidth,
                            onToggleFullWidth = vm::setFullWidth,
                            sortField = state.sortField,
                            onSelectSortField = vm::setSortField,
                            sortDirection = state.sortDirection,
                            onSelectSortDirection = vm::setSortDirection,
                        )
                    }

                    // Calendar view toggle
                    IconButton(
                        onClick = {
                            val next = if (state.activeSection == MainSection.CALENDAR) MainSection.TIMELINE else MainSection.CALENDAR
                            vm.setActiveSection(next)
                        },
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = "Calendar",
                            tint = if (state.activeSection == MainSection.CALENDAR || state.selectedDate != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    // Attachments gallery toggle
                    IconButton(
                        onClick = {
                            val next = if (state.activeSection == MainSection.ATTACHMENTS) MainSection.TIMELINE else MainSection.ATTACHMENTS
                            vm.setActiveSection(next)
                        },
                    ) {
                        Icon(
                            Icons.Outlined.Attachment,
                            contentDescription = "Attachments",
                            tint = if (state.activeSection == MainSection.ATTACHMENTS) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    // Search toggle
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (showSearch && state.activeSection != MainSection.TIMELINE) {
                                vm.setActiveSection(MainSection.TIMELINE)
                            }
                        },
                    ) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Search",
                            tint = if (showSearch || state.searchQuery.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    // Settings
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (state.activeSection == MainSection.TIMELINE) {
                ComposerBar(
                    text = state.composerText,
                    visibility = state.composerVisibility,
                    attachmentCount = state.composerAttachments.size,
                    isSending = state.isSending,
                    onTextChange = vm::onComposerTextChanged,
                    onVisibilityChange = vm::onComposerVisibilityChanged,
                    onPickAttachments = { composerImagePicker.launch(arrayOf("*/*")) },
                    onSend = { vm.sendMemo(session.userName) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state.activeSection) {
                MainSection.CALENDAR -> {
                    CalendarSectionView(
                        month = state.calendarMonth,
                        selectedDate = state.selectedDate,
                        memos = state.calendarMemos,
                        isLoading = state.isCalendarLoading,
                        baseUrl = session.normalizedBaseUrl,
                        attachmentUrl = { att, thumb -> repository.attachmentUrl(session.normalizedBaseUrl, att, thumb) },
                        onMonthChange = vm::setCalendarMonth,
                        onSelectDate = vm::selectCalendarDate,
                        onBackToTimeline = { vm.setActiveSection(MainSection.TIMELINE) },
                    )
                }

                MainSection.ATTACHMENTS -> {
                    AttachmentsGallerySection(
                        attachments = state.attachments,
                        isLoading = state.isAttachmentsLoading,
                        selectedTab = state.attachmentTab,
                        onSelectTab = vm::setAttachmentTab,
                        onRefresh = vm::loadAttachments,
                        attachmentUrl = { att, thumb -> repository.attachmentUrl(session.normalizedBaseUrl, att, thumb) },
                        onOpenImage = { galleryPreviewImage = it },
                        onOpenVideo = { galleryPreviewVideo = it },
                        onOpenFile = { att ->
                            scope.launch {
                                runCatching { repository.downloadAttachmentToCache(att) }
                                    .onSuccess { file -> openDownloadedFile(context, file, att.type) }
                            }
                        },
                        onJumpToMemo = { memoName -> vm.openMemoByName(memoName) },
                    )
                }

                MainSection.TIMELINE -> {
                    if (showSearch) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = vm::onSearchQueryChanged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            placeholder = { Text("Search memos...") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            trailingIcon = {
                                if (state.searchQuery.isNotBlank()) {
                                    IconButton(onClick = { vm.onSearchQueryChanged("") }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                        )
                    }

                    // Filter bar: Memos / Archived / Pinned / Active Date Jump chip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = state.stateFilter == MemoState.NORMAL,
                            onClick = { vm.onStateFilterChanged(MemoState.NORMAL) },
                            label = { Text("Memos") },
                            leadingIcon = { Icon(Icons.Outlined.Inbox, null, modifier = Modifier.size(18.dp)) },
                        )
                        FilterChip(
                            selected = state.stateFilter == MemoState.ARCHIVED,
                            onClick = { vm.onStateFilterChanged(MemoState.ARCHIVED) },
                            label = { Text("Archived") },
                            leadingIcon = { Icon(Icons.Outlined.Archive, null, modifier = Modifier.size(18.dp)) },
                        )
                        FilterChip(
                            selected = state.showPinnedOnly,
                            onClick = { vm.onPinnedOnlyToggled() },
                            label = { Text("Pinned") },
                            leadingIcon = { Icon(Icons.Outlined.PushPin, null, modifier = Modifier.size(18.dp)) },
                        )
                        if (state.selectedDate != null) {
                            val dateLabel = state.selectedDate!!.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
                            FilterChip(
                                selected = true,
                                onClick = { vm.selectCalendarDate(null) },
                                label = { Text(dateLabel) },
                                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Clear date", modifier = Modifier.size(16.dp)) },
                            )
                        }
                    }

                    // Tag chips
                    val tags = state.userStats?.tagCounts?.entries
                        ?.sortedByDescending { it.value }
                        ?.map { it.key }
                        .orEmpty()
                    if (tags.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = { vm.onTagSelected(null) },
                                label = { Text("All tags") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (state.activeTag == null) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface,
                                ),
                                border = null,
                            )
                            tags.forEach { tag ->
                                AssistChip(
                                    onClick = { vm.onTagSelected(if (state.activeTag == tag) null else tag) },
                                    label = { Text("#$tag") },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (state.activeTag == tag) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface,
                                    ),
                                    border = null,
                                )
                            }
                        }
                    }

                    if (state.isLoading && state.memos.isEmpty()) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (state.error != null && state.memos.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Text(state.error!!, color = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.height(12.dp))
                                TextButton(onClick = { vm.refresh() }) { Text("Retry") }
                            }
                        }
                    } else {
                        PullToRefreshBox(
                            isRefreshing = state.isRefreshing,
                            onRefresh = { vm.refresh() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (state.memos.isEmpty() && !state.isLoading) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Outlined.Inbox,
                                            contentDescription = null,
                                            modifier = Modifier.size(48.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            when {
                                                state.selectedDate != null -> "No memos on ${state.selectedDate}"
                                                state.stateFilter == MemoState.ARCHIVED -> "No archived memos"
                                                else -> "No memos yet"
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (state.selectedDate != null) {
                                            Spacer(Modifier.height(8.dp))
                                            TextButton(onClick = { vm.selectCalendarDate(null) }) {
                                                Text("Show all dates")
                                            }
                                        }
                                    }
                                }
                            } else {
                                val screenWidthDp = LocalConfiguration.current.screenWidthDp
                                val resolvedColumns = when (state.layoutColumns) {
                                    LayoutColumns.LIST -> 1
                                    LayoutColumns.TWO -> 2
                                    LayoutColumns.THREE -> 3
                                    LayoutColumns.AUTO -> (screenWidthDp / 260).coerceIn(1, 4)
                                }
                                val horizontalPad = if (state.fullWidth || resolvedColumns > 1) 6.dp else 14.dp

                                if (resolvedColumns == 1) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(state.memos, key = { it.name }) { memo ->
                                            MemoCard(
                                                memo = memo,
                                                baseUrl = session.normalizedBaseUrl,
                                                currentUserName = session.userName,
                                                onEdit = { vm.startEdit(memo) },
                                                onTogglePin = { vm.togglePinned(memo) },
                                                onArchive = { vm.archiveMemo(memo) },
                                                onRestore = { vm.restoreMemo(memo) },
                                                onDelete = { vm.deleteMemo(memo, session.userName) },
                                                onReaction = { reaction -> vm.toggleReaction(memo, reaction, session.userName) },
                                                onAddAttachment = {
                                                    pendingAttachmentMemo = memo
                                                    memoAttachmentPicker.launch(arrayOf("*/*"))
                                                },
                                                onTagClick = { tag -> vm.onTagSelected(tag) },
                                                attachmentUrl = { attachment, thumb ->
                                                    repository.attachmentUrl(session.normalizedBaseUrl, attachment, thumb)
                                                },
                                                downloadAttachment = { attachment -> repository.downloadAttachmentToCache(attachment) },
                                            )
                                        }
                                        if (state.isLoadingMore) {
                                            item {
                                                Box(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .padding(16.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                                }
                                            }
                                        }
                                        item { Spacer(Modifier.height(80.dp)) }
                                    }
                                } else {
                                    LazyVerticalStaggeredGrid(
                                        columns = StaggeredGridCells.Fixed(resolvedColumns),
                                        state = staggeredState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalItemSpacing = 8.dp,
                                    ) {
                                        staggeredItems(state.memos, key = { it.name }) { memo ->
                                            MemoCard(
                                                memo = memo,
                                                baseUrl = session.normalizedBaseUrl,
                                                currentUserName = session.userName,
                                                onEdit = { vm.startEdit(memo) },
                                                onTogglePin = { vm.togglePinned(memo) },
                                                onArchive = { vm.archiveMemo(memo) },
                                                onRestore = { vm.restoreMemo(memo) },
                                                onDelete = { vm.deleteMemo(memo, session.userName) },
                                                onReaction = { reaction -> vm.toggleReaction(memo, reaction, session.userName) },
                                                onAddAttachment = {
                                                    pendingAttachmentMemo = memo
                                                    memoAttachmentPicker.launch(arrayOf("*/*"))
                                                },
                                                onTagClick = { tag -> vm.onTagSelected(tag) },
                                                attachmentUrl = { attachment, thumb ->
                                                    repository.attachmentUrl(session.normalizedBaseUrl, attachment, thumb)
                                                },
                                                downloadAttachment = { attachment -> repository.downloadAttachmentToCache(attachment) },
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

    // Highlighted Memo dialog (when jumping from Attachments gallery -> Memo)
    val highlighted = state.highlightedMemo
    if (highlighted != null) {
        Dialog(
            onDismissRequest = { vm.dismissHighlightedMemo() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Source Memo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp),
                        )
                        IconButton(onClick = { vm.dismissHighlightedMemo() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close")
                        }
                    }
                    MemoCard(
                        memo = highlighted,
                        baseUrl = session.normalizedBaseUrl,
                        currentUserName = session.userName,
                        onEdit = {
                            vm.dismissHighlightedMemo()
                            vm.startEdit(highlighted)
                        },
                        onTogglePin = { vm.togglePinned(highlighted) },
                        onArchive = { vm.archiveMemo(highlighted) },
                        onRestore = { vm.restoreMemo(highlighted) },
                        onDelete = { vm.deleteMemo(highlighted, session.userName) },
                        onReaction = { reaction -> vm.toggleReaction(highlighted, reaction, session.userName) },
                        onAddAttachment = {
                            pendingAttachmentMemo = highlighted
                            memoAttachmentPicker.launch(arrayOf("*/*"))
                        },
                        onTagClick = { tag ->
                            vm.dismissHighlightedMemo()
                            vm.onTagSelected(tag)
                        },
                        attachmentUrl = { attachment, thumb ->
                            repository.attachmentUrl(session.normalizedBaseUrl, attachment, thumb)
                        },
                        downloadAttachment = { attachment -> repository.downloadAttachmentToCache(attachment) },
                    )
                }
            }
        }
    }

    // Gallery Image Preview Dialog
    if (galleryPreviewImage != null) {
        val attachment = galleryPreviewImage!!
        Dialog(
            onDismissRequest = { galleryPreviewImage = null },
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
                        TextButton(onClick = { galleryPreviewImage = null }) { Text("Close") }
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(repository.attachmentUrl(session.normalizedBaseUrl, attachment, false))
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

    // Gallery Video Player
    if (galleryPreviewVideo != null) {
        val attachment = galleryPreviewVideo!!
        VideoPlayerDialog(
            attachment = attachment,
            videoUrl = repository.attachmentUrl(session.normalizedBaseUrl, attachment, false),
            onDismiss = { galleryPreviewVideo = null },
            onOpenExternal = {
                scope.launch {
                    runCatching { repository.downloadAttachmentToCache(attachment) }
                        .onSuccess { file -> openDownloadedFile(context, file, attachment.type) }
                }
            },
        )
    }

    // Edit dialog
    val editing = state.editingMemo
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { vm.cancelEdit() },
            title = { Text("Edit memo") },
            text = {
                OutlinedTextField(
                    value = state.editText,
                    onValueChange = vm::onEditTextChanged,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 12,
                    placeholder = { Text("Memo content (Markdown supported)") },
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmEdit() }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelEdit() }) { Text("Cancel") }
            },
        )
    }

    // Share dialog
    val share = pendingShare
    if (share != null) {
        val shareVis = runCatching { MemoVisibility.valueOf(shareVisibility) }.getOrDefault(MemoVisibility.PRIVATE)
        AlertDialog(
            onDismissRequest = { pendingShare = null },
            title = { Text("Save to Memos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = shareText,
                        onValueChange = { shareText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 8,
                        label = { Text("Content") },
                    )
                    if (share.imageUris.isNotEmpty()) {
                        Text(
                            "${share.imageUris.size} attachment(s) ready",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { shareImagePicker.launch(arrayOf("*/*")) }) {
                            Text("Add file")
                        }
                        Spacer(Modifier.weight(1f))
                        VisibilitySelector(
                            visibility = shareVis,
                            onChange = { shareVisibility = it.name },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val payload = share.copy(text = shareText)
                        pendingShare = null
                        vm.saveSharedContent(payload.text, payload.imageUris, shareVis, session.userName)
                    },
                    enabled = !state.isSending,
                ) {
                    Text(if (state.isSending) "Saving..." else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingShare = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun LayoutAndSortMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    selectedColumns: LayoutColumns,
    onSelectColumns: (LayoutColumns) -> Unit,
    fullWidth: Boolean,
    onToggleFullWidth: (Boolean) -> Unit,
    sortField: SortField,
    onSelectSortField: (SortField) -> Unit,
    sortDirection: SortDirection,
    onSelectSortDirection: (SortDirection) -> Unit,
) {
    var orderByMenu by remember { mutableStateOf(false) }
    var directionMenu by remember { mutableStateOf(false) }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(300.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Column selector: List | 2 | 3 | Auto
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                LayoutColumns.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = selectedColumns == option,
                        onClick = { onSelectColumns(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, LayoutColumns.entries.size),
                        icon = {},
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val icon = when (option) {
                                    LayoutColumns.LIST -> Icons.Outlined.ViewAgenda
                                    LayoutColumns.TWO -> Icons.Outlined.ViewColumn
                                    LayoutColumns.THREE -> Icons.Outlined.ViewStream
                                    LayoutColumns.AUTO -> Icons.Outlined.GridView
                                }
                                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(option.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        },
                    )
                }
            }

            // Full width toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Full width", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    if (selectedColumns == LayoutColumns.AUTO) {
                        Text(
                            "Auto layout always uses full width",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = fullWidth || selectedColumns == LayoutColumns.AUTO,
                    enabled = selectedColumns != LayoutColumns.AUTO,
                    onCheckedChange = onToggleFullWidth,
                )
            }

            HorizontalDivider()

            // Order by selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Order by", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Box {
                    OutlinedButton(
                        onClick = { orderByMenu = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(sortField.label, style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(expanded = orderByMenu, onDismissRequest = { orderByMenu = false }) {
                        SortField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    Text(if (sortField == field) "${field.label} ✓" else field.label)
                                },
                                onClick = {
                                    orderByMenu = false
                                    onSelectSortField(field)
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
                Text("Direction", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Box {
                    OutlinedButton(
                        onClick = { directionMenu = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(sortDirection.label, style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(expanded = directionMenu, onDismissRequest = { directionMenu = false }) {
                        SortDirection.entries.forEach { dir ->
                            DropdownMenuItem(
                                text = {
                                    Text(if (sortDirection == dir) "${dir.label} ✓" else dir.label)
                                },
                                onClick = {
                                    directionMenu = false
                                    onSelectSortDirection(dir)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarSectionView(
    month: YearMonth,
    selectedDate: LocalDate?,
    memos: List<Memo>,
    isLoading: Boolean,
    baseUrl: String,
    attachmentUrl: (Attachment, Boolean) -> String,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
    onBackToTimeline: () -> Unit,
) {
    val memosByDate = remember(memos) {
        memos.mapNotNull { memo ->
            val d = parseMemoLocalDate(memo.createTime)
            if (d != null) d to memo else null
        }.groupBy({ it.first }, { it.second })
    }

    val firstOfMonth = month.atDay(1)
    // Sunday-start offset (0 = Sun, 1 = Mon, ... 6 = Sat)
    val startOffset = firstOfMonth.dayOfWeek.value % 7
    val daysInMonth = month.lengthOfMonth()
    val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
    val today = LocalDate.now()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Month header + Today + prev/next buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onMonthChange(YearMonth.now()) }) {
                Text("Today")
            }
            IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
            }
            IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Weekday headers (Sun .. Sat)
        Row(modifier = Modifier.fillMaxWidth()) {
            val days = listOf(
                DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
            )
            days.forEach { dow ->
                Text(
                    text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Calendar grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(totalCells) { index ->
                val dayNum = index - startOffset + 1
                val cellDate = when {
                    dayNum < 1 -> month.minusMonths(1).atEndOfMonth().plusDays(dayNum.toLong())
                    dayNum > daysInMonth -> month.plusMonths(1).atDay(dayNum - daysInMonth)
                    else -> month.atDay(dayNum)
                }
                val inCurrentMonth = dayNum in 1..daysInMonth
                val dayMemos = memosByDate[cellDate].orEmpty()
                val isToday = cellDate == today
                val isSelected = cellDate == selectedDate

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        dayMemos.isNotEmpty() -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        else -> MaterialTheme.colorScheme.surface.copy(alpha = if (inCurrentMonth) 0.5f else 0.2f)
                    },
                    border = if (isToday) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .aspectRatio(0.72f)
                        .clickable { onSelectDate(cellDate) },
                ) {
                    Column(
                        modifier = Modifier.padding(5.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = cellDate.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isToday || dayMemos.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                                color = if (inCurrentMonth) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            )
                            if (dayMemos.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }

                        if (dayMemos.isNotEmpty()) {
                            val firstTag = dayMemos.flatMap { it.tags }.firstOrNull()
                            val firstImage = dayMemos.flatMap { it.attachments }
                                .firstOrNull { it.type.startsWith("image/", ignoreCase = true) }

                            if (firstTag != null) {
                                Text(
                                    text = "#$firstTag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            } else {
                                Text(
                                    text = "${dayMemos.size} memo${if (dayMemos.size > 1) "s" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedDate != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Filtered: ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row {
                    TextButton(onClick = { onSelectDate(null) }) { Text("Clear") }
                    TextButton(onClick = onBackToTimeline) { Text("View Memos") }
                }
            }
        }
    }
}

@Composable
private fun AttachmentsGallerySection(
    attachments: List<Attachment>,
    isLoading: Boolean,
    selectedTab: AttachmentTab,
    onSelectTab: (AttachmentTab) -> Unit,
    onRefresh: () -> Unit,
    attachmentUrl: (Attachment, Boolean) -> String,
    onOpenImage: (Attachment) -> Unit,
    onOpenVideo: (Attachment) -> Unit,
    onOpenFile: (Attachment) -> Unit,
    onJumpToMemo: (String) -> Unit,
) {
    val mediaItems = remember(attachments) {
        attachments.filter { it.type.startsWith("image/", ignoreCase = true) || isVideoAttachment(it) }
    }
    val audioItems = remember(attachments) {
        attachments.filter { it.type.startsWith("audio/", ignoreCase = true) }
    }
    val docItems = remember(attachments) {
        attachments.filter {
            !it.type.startsWith("image/", ignoreCase = true) &&
                !isVideoAttachment(it) &&
                !it.type.startsWith("audio/", ignoreCase = true)
        }
    }

    val filtered = when (selectedTab) {
        AttachmentTab.ALL -> attachments
        AttachmentTab.MEDIA -> mediaItems
        AttachmentTab.AUDIO -> audioItems
        AttachmentTab.DOCUMENTS -> docItems
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter chips: All | Media | Audio | Documents (matches screenshot)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AttachmentTab.entries.forEach { tab ->
                val count = when (tab) {
                    AttachmentTab.ALL -> attachments.size
                    AttachmentTab.MEDIA -> mediaItems.size
                    AttachmentTab.AUDIO -> audioItems.size
                    AttachmentTab.DOCUMENTS -> docItems.size
                }
                val icon = when (tab) {
                    AttachmentTab.ALL -> Icons.Outlined.ViewAgenda
                    AttachmentTab.MEDIA -> Icons.Outlined.PermMedia
                    AttachmentTab.AUDIO -> Icons.Outlined.Audiotrack
                    AttachmentTab.DOCUMENTS -> Icons.Outlined.Description
                }
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { onSelectTab(tab) },
                    label = { Text("${tab.label} ($count)") },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (filtered.isEmpty() && !isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.Attachment,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("No attachments found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 165.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                gridItems(filtered, key = { it.name }) { att ->
                    val isImage = att.type.startsWith("image/", ignoreCase = true)
                    val isVideo = isVideoAttachment(att)
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when {
                                    isImage -> onOpenImage(att)
                                    isVideo -> onOpenVideo(att)
                                    else -> onOpenFile(att)
                                }
                            },
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.25f)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    isImage -> {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(attachmentUrl(att, true))
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = att.filename,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    isVideo -> {
                                        Icon(
                                            Icons.Outlined.PlayCircle,
                                            contentDescription = "Play video",
                                            modifier = Modifier.size(46.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            if (att.type.startsWith("audio/", ignoreCase = true)) Icons.Outlined.Audiotrack
                                            else Icons.Outlined.Description,
                                            contentDescription = null,
                                            modifier = Modifier.size(40.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = att.filename.ifBlank { att.name.substringAfterLast('/') },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                val ext = att.filename.substringAfterLast('.', "").uppercase()
                                    .ifBlank { att.type.substringAfterLast('/').uppercase() }
                                val dateStr = parseMemoLocalDate(att.createTime)
                                    ?.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
                                    .orEmpty()
                                Text(
                                    text = listOf(ext, dateStr).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!att.memo.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(
                                        onClick = { onJumpToMemo(att.memo) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp),
                                    ) {
                                        Text("Memo", style = MaterialTheme.typography.labelSmall)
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

private fun openDownloadedFile(context: android.content.Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(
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
