package me.memos.app.ui.main

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.memos.app.SharedPayload
import me.memos.app.data.datastore.UserSession
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.repository.MemosRepository
import me.memos.app.ui.components.MemoCard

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
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showSearch by rememberSaveable { mutableStateOf(false) }
    var pendingAttachmentMemo by remember { mutableStateOf<Memo?>(null) }
    var pendingShare by remember { mutableStateOf<SharedPayload?>(null) }
    var shareText by rememberSaveable { mutableStateOf("") }
    var shareVisibility by rememberSaveable { mutableStateOf(MemoVisibility.PRIVATE.name) }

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

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = listState.layoutInfo.totalItemsCount
            lastVisible >= total - 4 && total > 0
        }
    }
    LaunchedEffect(shouldLoadMore, state.nextPageToken, state.isLoadingMore, state.isLoading) {
        if (shouldLoadMore) vm.loadMore()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Memos", fontWeight = FontWeight.SemiBold)
                        val subtitle = session.displayName.ifBlank { session.username }
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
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
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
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

            // State tabs + pinned filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                                    if (state.stateFilter == MemoState.ARCHIVED) "No archived memos" else "No memos yet",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Write something below to save your first memo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
                    }
                }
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
                            "${share.imageUris.size} image(s) attached",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { shareImagePicker.launch(arrayOf("image/*")) }) {
                            Text("Add image")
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
