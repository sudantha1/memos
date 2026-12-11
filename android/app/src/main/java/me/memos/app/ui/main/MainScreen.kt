package me.memos.app.ui.main

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import me.memos.app.SharedPayload
import me.memos.app.data.datastore.UserSession
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoLayoutMode
import me.memos.app.data.model.MemoSortField
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.repository.MemosRepository
import me.memos.app.ui.components.AttachmentsGalleryView
import me.memos.app.ui.components.DisplaySettingsSheet
import me.memos.app.ui.components.FullCalendarView
import me.memos.app.ui.components.MemoCard
import me.memos.app.ui.components.MiniMonthCalendar
import me.memos.app.ui.components.parseIsoToLocalDate
import java.time.format.DateTimeFormatter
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
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val gridState = rememberLazyStaggeredGridState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showDisplaySheet by rememberSaveable { mutableStateOf(false) }
    var pendingAttachmentMemo by remember { mutableStateOf<Memo?>(null) }
    var pendingShare by remember { mutableStateOf<SharedPayload?>(null) }
    var shareText by rememberSaveable { mutableStateOf("") }
    var shareVisibility by rememberSaveable { mutableStateOf(MemoVisibility.PRIVATE.name) }

    val composerAttachmentPicker = rememberLauncherForActivityResult(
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

    val shareAttachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val current = pendingShare
        if (current != null && uris.isNotEmpty()) {
            pendingShare = current.copy(imageUris = (current.imageUris + uris).distinct())
        }
    }

    LaunchedEffect(session.userName) {
        vm.initialize(session)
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
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = gridState.layoutInfo.totalItemsCount
            lastVisible >= total - 4 && total > 0
        }
    }
    LaunchedEffect(shouldLoadMoreList, shouldLoadMoreGrid, state.nextPageToken, state.isLoadingMore, state.isLoading) {
        if (state.activeSection == AppSection.TIMELINE && (shouldLoadMoreList || shouldLoadMoreGrid)) {
            vm.loadMore()
        }
    }

    // Active dates map for MiniCalendar (from UserStats timestamps)
    val activeDates = remember(state.userStats, state.sortField) {
        val timestamps = if (state.sortField == MemoSortField.UPDATE_TIME) {
            state.userStats?.memoUpdatedTimestamps?.ifEmpty { state.userStats?.memoCreatedTimestamps }.orEmpty()
        } else {
            state.userStats?.memoCreatedTimestamps.orEmpty()
        }
        timestamps.mapNotNull { parseIsoToLocalDate(it) }.groupingBy { it }.eachCount()
    }

    val sortedTags = remember(state.userStats) {
        state.userStats?.tagCounts?.entries
            ?.sortedByDescending { it.value }
            .orEmpty()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    // Drawer Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Home,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Home",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Settings", modifier = Modifier.size(18.dp))
                        }
                    }

                    // Quick icon strip: Timeline | Calendar | Attachments | Display
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DrawerQuickIcon(
                            selected = state.activeSection == AppSection.TIMELINE && state.stateFilter == MemoState.NORMAL,
                            icon = Icons.Outlined.Inbox,
                            contentDescription = "Timeline",
                            onClick = {
                                vm.onStateFilterChanged(MemoState.NORMAL)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DrawerQuickIcon(
                            selected = state.activeSection == AppSection.CALENDAR,
                            icon = Icons.Outlined.CalendarMonth,
                            contentDescription = "Calendar",
                            onClick = {
                                vm.selectSection(AppSection.CALENDAR)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DrawerQuickIcon(
                            selected = state.activeSection == AppSection.ATTACHMENTS,
                            icon = Icons.Outlined.AttachFile,
                            contentDescription = "Attachments",
                            onClick = {
                                vm.selectSection(AppSection.ATTACHMENTS)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DrawerQuickIcon(
                            selected = false,
                            icon = Icons.Outlined.Tune,
                            contentDescription = "Display & Sort",
                            onClick = {
                                scope.launch { drawerState.close() }
                                showDisplaySheet = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )

                    // Scrollable body: Mini Calendar + Views + Tags
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        MiniMonthCalendar(
                            activeDates = activeDates,
                            selectedDate = state.selectedDate,
                            onDateClick = { date ->
                                vm.jumpToDate(if (state.selectedDate == date) null else date)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "Views",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        NavigationDrawerItem(
                            selected = state.activeSection == AppSection.TIMELINE && state.stateFilter == MemoState.NORMAL && !state.showPinnedOnly && state.activeTag == null && state.selectedDate == null,
                            onClick = {
                                vm.clearAllFilters()
                                scope.launch { drawerState.close() }
                            },
                            icon = { Icon(Icons.Outlined.Inbox, null, modifier = Modifier.size(18.dp)) },
                            label = { Text("All Memos") },
                        )
                        NavigationDrawerItem(
                            selected = state.activeSection == AppSection.TIMELINE && state.showPinnedOnly,
                            onClick = {
                                vm.onPinnedOnlyToggled()
                                scope.launch { drawerState.close() }
                            },
                            icon = { Icon(Icons.Outlined.PushPin, null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Pinned") },
                        )
                        NavigationDrawerItem(
                            selected = state.activeSection == AppSection.TIMELINE && state.stateFilter == MemoState.ARCHIVED,
                            onClick = {
                                vm.onStateFilterChanged(MemoState.ARCHIVED)
                                scope.launch { drawerState.close() }
                            },
                            icon = { Icon(Icons.Outlined.Archive, null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Archived") },
                        )

                        if (sortedTags.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Tags",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                            sortedTags.forEach { (tag, count) ->
                                val isSelected = state.activeTag == tag && state.activeSection == AppSection.TIMELINE
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else androidx.compose.ui.graphics.Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.onTagSelected(if (state.activeTag == tag) null else tag)
                                            scope.launch { drawerState.close() }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.Tag,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = count.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )

                    // User footer (matches bottom-left profile bar in Memos Web)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Outlined.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = session.displayName.ifBlank { session.username.ifBlank { "Account" } },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        Column {
                            val titleText = when (state.activeSection) {
                                AppSection.TIMELINE -> if (state.stateFilter == MemoState.ARCHIVED) "Archived" else "Home"
                                AppSection.CALENDAR -> "Calendar"
                                AppSection.ATTACHMENTS -> "Attachments"
                            }
                            Text(titleText, fontWeight = FontWeight.SemiBold)
                            val subtitle = when (state.activeSection) {
                                AppSection.TIMELINE -> "${state.sortField.label} · ${state.sortDirection.label}"
                                AppSection.CALENDAR -> "Tap a day to jump"
                                AppSection.ATTACHMENTS -> "${state.attachments.size} file(s)"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        if (state.activeSection == AppSection.TIMELINE) {
                            IconButton(onClick = { showDisplaySheet = true }) {
                                Icon(Icons.Outlined.Tune, contentDescription = "Layout & Sort")
                            }
                            IconButton(onClick = { showSearch = !showSearch }) {
                                Icon(Icons.Outlined.Search, contentDescription = "Search")
                            }
                        }
                        IconButton(
                            onClick = {
                                vm.selectSection(
                                    if (state.activeSection == AppSection.CALENDAR) AppSection.TIMELINE
                                    else AppSection.CALENDAR,
                                )
                            },
                        ) {
                            Icon(
                                Icons.Outlined.CalendarMonth,
                                contentDescription = "Calendar",
                                tint = if (state.activeSection == AppSection.CALENDAR) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                vm.selectSection(
                                    if (state.activeSection == AppSection.ATTACHMENTS) AppSection.TIMELINE
                                    else AppSection.ATTACHMENTS,
                                )
                            },
                        ) {
                            Icon(
                                Icons.Outlined.AttachFile,
                                contentDescription = "Attachments",
                                tint = if (state.activeSection == AppSection.ATTACHMENTS) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            bottomBar = {
                if (state.activeSection == AppSection.TIMELINE) {
                    ComposerBar(
                        text = state.composerText,
                        visibility = state.composerVisibility,
                        attachmentCount = state.composerAttachments.size,
                        isSending = state.isSending,
                        onTextChange = vm::onComposerTextChanged,
                        onVisibilityChange = vm::onComposerVisibilityChanged,
                        onPickAttachments = { composerAttachmentPicker.launch(arrayOf("*/*")) },
                        onSend = { vm.sendMemo(session.userName) },
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (state.activeSection) {
                    AppSection.CALENDAR -> {
                        FullCalendarView(
                            month = state.calendarMonth,
                            memos = state.calendarMemos,
                            sortField = state.sortField,
                            isLoading = state.isLoadingCalendar,
                            error = state.calendarError,
                            attachmentUrl = { att, thumb ->
                                repository.attachmentUrl(session.normalizedBaseUrl, att, thumb)
                            },
                            onMonthChange = vm::changeCalendarMonth,
                            onDaySelected = { day -> vm.jumpToDate(day) },
                            onRetry = { vm.loadCalendarMonth(state.calendarMonth) },
                        )
                    }

                    AppSection.ATTACHMENTS -> {
                        AttachmentsGalleryView(
                            attachments = state.attachments,
                            isLoading = state.isLoadingAttachments,
                            error = state.attachmentsError,
                            hasMore = state.attachmentsNextPageToken.isNotBlank(),
                            attachmentUrl = { att, thumb ->
                                repository.attachmentUrl(session.normalizedBaseUrl, att, thumb)
                            },
                            downloadAttachment = { att -> repository.downloadAttachmentToCache(att) },
                            onLoadMore = vm::loadMoreAttachments,
                            onRefresh = { vm.loadAttachments(force = true) },
                            onOpenMemo = vm::openMemoByName,
                            onDeleteAttachment = vm::deleteAttachment,
                        )
                    }

                    AppSection.TIMELINE -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (showSearch) {
                                OutlinedTextField(
                                    value = state.searchQuery,
                                    onValueChange = vm::onSearchQueryChanged,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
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
                                    shape = RoundedCornerShape(14.dp),
                                )
                            }

                            // Active filter strip (Selected Day / Tag / Pinned / Archived)
                            val hasActiveFilters = state.selectedDate != null ||
                                state.activeTag != null ||
                                state.showPinnedOnly ||
                                state.stateFilter == MemoState.ARCHIVED

                            if (hasActiveFilters) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    state.selectedDate?.let { date ->
                                        val label = date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()))
                                        InputChip(
                                            selected = true,
                                            onClick = { vm.jumpToDate(null) },
                                            label = { Text(label) },
                                            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, modifier = Modifier.size(16.dp)) },
                                            trailingIcon = { Icon(Icons.Outlined.Close, null, modifier = Modifier.size(16.dp)) },
                                        )
                                    }
                                    state.activeTag?.let { tag ->
                                        InputChip(
                                            selected = true,
                                            onClick = { vm.onTagSelected(null) },
                                            label = { Text("#$tag") },
                                            trailingIcon = { Icon(Icons.Outlined.Close, null, modifier = Modifier.size(16.dp)) },
                                        )
                                    }
                                    if (state.showPinnedOnly) {
                                        InputChip(
                                            selected = true,
                                            onClick = { vm.onPinnedOnlyToggled() },
                                            label = { Text("Pinned") },
                                            leadingIcon = { Icon(Icons.Outlined.PushPin, null, modifier = Modifier.size(16.dp)) },
                                            trailingIcon = { Icon(Icons.Outlined.Close, null, modifier = Modifier.size(16.dp)) },
                                        )
                                    }
                                    if (state.stateFilter == MemoState.ARCHIVED) {
                                        InputChip(
                                            selected = true,
                                            onClick = { vm.onStateFilterChanged(MemoState.NORMAL) },
                                            label = { Text("Archived") },
                                            trailingIcon = { Icon(Icons.Outlined.Close, null, modifier = Modifier.size(16.dp)) },
                                        )
                                    }
                                }
                            } else if (sortedTags.isNotEmpty()) {
                                // Quick tag strip when no modal filter is active
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilterChip(
                                        selected = state.showPinnedOnly,
                                        onClick = { vm.onPinnedOnlyToggled() },
                                        label = { Text("Pinned") },
                                        leadingIcon = { Icon(Icons.Outlined.PushPin, null, modifier = Modifier.size(15.dp)) },
                                    )
                                    sortedTags.take(12).forEach { (tag, _) ->
                                        AssistChip(
                                            onClick = { vm.onTagSelected(tag) },
                                            label = { Text("#$tag") },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = MaterialTheme.colorScheme.surface,
                                            ),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                                    modifier = Modifier.size(44.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Spacer(Modifier.height(10.dp))
                                                Text(
                                                    text = when {
                                                        state.selectedDate != null -> "No memos on this day"
                                                        state.stateFilter == MemoState.ARCHIVED -> "No archived memos"
                                                        else -> "No memos yet"
                                                    },
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                if (hasActiveFilters) {
                                                    Spacer(Modifier.height(8.dp))
                                                    TextButton(onClick = { vm.clearAllFilters() }) {
                                                        Text("Clear filters")
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        val horizontalPad = if (state.fullWidth || state.layoutMode == MemoLayoutMode.AUTO) 4.dp else 12.dp

                                        if (state.layoutMode == MemoLayoutMode.LIST) {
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
                                                        sortField = state.sortField,
                                                        compact = false,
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
                                                        downloadAttachment = { attachment ->
                                                            repository.downloadAttachmentToCache(attachment)
                                                        },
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
                                            val columns = when (state.layoutMode) {
                                                MemoLayoutMode.TWO_COL -> StaggeredGridCells.Fixed(2)
                                                MemoLayoutMode.THREE_COL -> StaggeredGridCells.Fixed(3)
                                                MemoLayoutMode.AUTO -> StaggeredGridCells.Adaptive(minSize = 220.dp)
                                                MemoLayoutMode.LIST -> StaggeredGridCells.Fixed(1)
                                            }
                                            LazyVerticalStaggeredGrid(
                                                columns = columns,
                                                state = gridState,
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
                                                        sortField = state.sortField,
                                                        compact = true,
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
                                                        downloadAttachment = { attachment ->
                                                            repository.downloadAttachmentToCache(attachment)
                                                        },
                                                    )
                                                }
                                                if (state.isLoadingMore) {
                                                    item(span = StaggeredGridItemSpan.FullLine) {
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
                                                item(span = StaggeredGridItemSpan.FullLine) {
                                                    Spacer(Modifier.height(80.dp))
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
    }

    // Display & Sort Settings Bottom Sheet
    if (showDisplaySheet) {
        DisplaySettingsSheet(
            layoutMode = state.layoutMode,
            fullWidth = state.fullWidth,
            sortField = state.sortField,
            sortDirection = state.sortDirection,
            onLayoutChange = vm::setLayoutMode,
            onFullWidthChange = vm::setFullWidth,
            onSortFieldChange = vm::setSortField,
            onSortDirectionChange = vm::setSortDirection,
            onDismiss = { showDisplaySheet = false },
        )
    }

    // Focused Memo Preview Dialog (opened when tapping "Memo" on an attachment)
    val focused = state.focusedMemo
    if (focused != null) {
        Dialog(
            onDismissRequest = { vm.dismissFocusedMemo() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                MemoCard(
                    memo = focused,
                    baseUrl = session.normalizedBaseUrl,
                    currentUserName = session.userName,
                    sortField = state.sortField,
                    compact = false,
                    onEdit = {
                        vm.dismissFocusedMemo()
                        vm.startEdit(focused)
                    },
                    onTogglePin = { vm.togglePinned(focused) },
                    onArchive = { vm.archiveMemo(focused) },
                    onRestore = { vm.restoreMemo(focused) },
                    onDelete = { vm.deleteMemo(focused, session.userName) },
                    onReaction = { reaction -> vm.toggleReaction(focused, reaction, session.userName) },
                    onAddAttachment = {
                        pendingAttachmentMemo = focused
                        memoAttachmentPicker.launch(arrayOf("*/*"))
                    },
                    onTagClick = { tag ->
                        vm.dismissFocusedMemo()
                        vm.onTagSelected(tag)
                    },
                    attachmentUrl = { attachment, thumb ->
                        repository.attachmentUrl(session.normalizedBaseUrl, attachment, thumb)
                    },
                    downloadAttachment = { attachment ->
                        repository.downloadAttachmentToCache(attachment)
                    },
                )
            }
        }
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
                        TextButton(onClick = { shareAttachmentPicker.launch(arrayOf("*/*")) }) {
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
private fun DrawerQuickIcon(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(19.dp),
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
