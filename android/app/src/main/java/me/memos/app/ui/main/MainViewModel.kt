package me.memos.app.ui.main

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.memos.app.data.api.MemosApi
import me.memos.app.data.api.MemosApiException
import me.memos.app.data.datastore.UserSession
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoLayoutMode
import me.memos.app.data.model.MemoSortDirection
import me.memos.app.data.model.MemoSortField
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.model.UserStats
import me.memos.app.data.repository.MemosRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class AppSection {
    TIMELINE,
    CALENDAR,
    ATTACHMENTS,
}

data class MainUiState(
    val activeSection: AppSection = AppSection.TIMELINE,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val memos: List<Memo> = emptyList(),
    val nextPageToken: String = "",
    val error: String? = null,
    val searchQuery: String = "",
    val activeTag: String? = null,
    val selectedDate: LocalDate? = null,
    val showPinnedOnly: Boolean = false,
    val stateFilter: MemoState = MemoState.NORMAL,
    val layoutMode: MemoLayoutMode = MemoLayoutMode.LIST,
    val fullWidth: Boolean = false,
    val sortField: MemoSortField = MemoSortField.CREATE_TIME,
    val sortDirection: MemoSortDirection = MemoSortDirection.DESC,
    val userStats: UserStats? = null,
    // Calendar state
    val calendarMonth: YearMonth = YearMonth.now(),
    val calendarMemos: List<Memo> = emptyList(),
    val isLoadingCalendar: Boolean = false,
    val calendarError: String? = null,
    // Attachments gallery state
    val attachments: List<Attachment> = emptyList(),
    val attachmentsNextPageToken: String = "",
    val isLoadingAttachments: Boolean = false,
    val attachmentsError: String? = null,
    val focusedMemo: Memo? = null,
    // Composer & Edit state
    val isSending: Boolean = false,
    val composerText: String = "",
    val composerVisibility: MemoVisibility = MemoVisibility.PRIVATE,
    val composerAttachments: List<Uri> = emptyList(),
    val editingMemo: Memo? = null,
    val editText: String = "",
    val actionMessage: String? = null,
)

class MainViewModel(
    private val repository: MemosRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var calendarJob: Job? = null
    private var attachmentsJob: Job? = null
    private var initialized = false

    fun initialize(session: UserSession) {
        if (initialized) return
        initialized = true
        _uiState.update {
            it.copy(
                layoutMode = session.layoutMode,
                fullWidth = session.fullWidth,
                sortField = session.sortField,
                sortDirection = session.sortDirection,
            )
        }
        refresh()
        loadStats(session.userName)
    }

    fun selectSection(section: AppSection) {
        _uiState.update { it.copy(activeSection = section) }
        when (section) {
            AppSection.TIMELINE -> {
                if (_uiState.value.memos.isEmpty() && !_uiState.value.isLoading) refresh()
            }
            AppSection.CALENDAR -> loadCalendarMonth(_uiState.value.calendarMonth)
            AppSection.ATTACHMENTS -> {
                if (_uiState.value.attachments.isEmpty() && !_uiState.value.isLoadingAttachments) {
                    loadAttachments(force = true)
                }
            }
        }
    }

    fun setLayoutMode(mode: MemoLayoutMode) {
        _uiState.update { it.copy(layoutMode = mode) }
        viewModelScope.launch { repository.saveLayoutMode(mode) }
    }

    fun setFullWidth(enabled: Boolean) {
        _uiState.update { it.copy(fullWidth = enabled) }
        viewModelScope.launch { repository.saveFullWidth(enabled) }
    }

    fun setSortField(field: MemoSortField) {
        if (_uiState.value.sortField == field) return
        _uiState.update { it.copy(sortField = field, nextPageToken = "") }
        viewModelScope.launch { repository.saveSortField(field) }
        refresh()
        if (_uiState.value.activeSection == AppSection.CALENDAR) {
            loadCalendarMonth(_uiState.value.calendarMonth)
        }
    }

    fun setSortDirection(direction: MemoSortDirection) {
        if (_uiState.value.sortDirection == direction) return
        _uiState.update { it.copy(sortDirection = direction, nextPageToken = "") }
        viewModelScope.launch { repository.saveSortDirection(direction) }
        refresh()
    }

    fun jumpToDate(date: LocalDate?) {
        _uiState.update {
            it.copy(
                selectedDate = date,
                activeSection = AppSection.TIMELINE,
                stateFilter = MemoState.NORMAL,
                nextPageToken = "",
            )
        }
        refresh()
    }

    fun changeCalendarMonth(month: YearMonth) {
        _uiState.update { it.copy(calendarMonth = month) }
        loadCalendarMonth(month)
    }

    fun loadCalendarMonth(month: YearMonth = _uiState.value.calendarMonth) {
        calendarJob?.cancel()
        calendarJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCalendar = true, calendarError = null) }
            try {
                val zone = ZoneId.systemDefault()
                val startSec = month.atDay(1).atStartOfDay(zone).toEpochSecond()
                val endSec = month.plusMonths(1).atDay(1).atStartOfDay(zone).toEpochSecond()
                val timeField = _uiState.value.sortField.filterField
                val monthFilter = MemosApi.buildFilter(
                    "parent == null",
                    "$timeField >= timestamp($startSec) && $timeField < timestamp($endSec)",
                )
                val orderBy = "${_uiState.value.sortField.orderByKey} asc"

                val all = mutableListOf<Memo>()
                var token: String? = null
                var pages = 0
                do {
                    val res = repository.listMemos(
                        pageSize = 200,
                        pageToken = token,
                        state = MemoState.NORMAL,
                        orderBy = orderBy,
                        filter = monthFilter,
                    )
                    all.addAll(res.memos)
                    token = res.nextPageToken.takeIf { it.isNotBlank() }
                    pages++
                } while (token != null && pages < 5)

                _uiState.update {
                    it.copy(
                        calendarMemos = all,
                        isLoadingCalendar = false,
                        calendarError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingCalendar = false,
                        calendarError = friendlyError(e),
                    )
                }
            }
        }
    }

    fun loadAttachments(force: Boolean = false) {
        if (!force && _uiState.value.isLoadingAttachments) return
        attachmentsJob?.cancel()
        attachmentsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAttachments = true, attachmentsError = null) }
            try {
                val res = repository.listAttachments(pageSize = 100, pageToken = null)
                _uiState.update {
                    it.copy(
                        attachments = res.attachments,
                        attachmentsNextPageToken = res.nextPageToken,
                        isLoadingAttachments = false,
                        attachmentsError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingAttachments = false,
                        attachmentsError = friendlyError(e),
                    )
                }
            }
        }
    }

    fun loadMoreAttachments() {
        val state = _uiState.value
        if (state.isLoadingAttachments || state.attachmentsNextPageToken.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAttachments = true) }
            try {
                val res = repository.listAttachments(
                    pageSize = 100,
                    pageToken = state.attachmentsNextPageToken,
                )
                _uiState.update {
                    it.copy(
                        attachments = (it.attachments + res.attachments).distinctBy { a -> a.name },
                        attachmentsNextPageToken = res.nextPageToken,
                        isLoadingAttachments = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingAttachments = false,
                        attachmentsError = friendlyError(e),
                    )
                }
            }
        }
    }

    fun deleteAttachment(attachment: Attachment) {
        viewModelScope.launch {
            try {
                repository.deleteAttachment(attachment.name)
                _uiState.update { state ->
                    state.copy(
                        attachments = state.attachments.filterNot { it.name == attachment.name },
                        actionMessage = "Attachment deleted",
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(actionMessage = friendlyError(e)) }
            }
        }
    }

    fun openMemoByName(memoName: String) {
        if (memoName.isBlank()) return
        val cached = _uiState.value.memos.firstOrNull { it.name == memoName }
        if (cached != null) {
            _uiState.update { it.copy(focusedMemo = cached) }
            return
        }
        viewModelScope.launch {
            runCatching { repository.getMemo(memoName) }
                .onSuccess { memo -> _uiState.update { it.copy(focusedMemo = memo) } }
                .onFailure { e -> _uiState.update { it.copy(actionMessage = friendlyError(e as Exception)) } }
        }
    }

    fun dismissFocusedMemo() {
        _uiState.update { it.copy(focusedMemo = null) }
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = !it.isLoading && it.memos.isNotEmpty(),
                    isLoading = it.memos.isEmpty(),
                    error = null,
                )
            }
            try {
                val result = repository.listMemos(
                    pageSize = 30,
                    pageToken = null,
                    state = _uiState.value.stateFilter,
                    orderBy = currentOrderBy(),
                    filter = buildFilter(),
                )
                _uiState.update {
                    it.copy(
                        memos = result.memos,
                        nextPageToken = result.nextPageToken,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = friendlyError(e),
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isRefreshing || state.isLoadingMore) return
        if (state.nextPageToken.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, error = null) }
            try {
                val result = repository.listMemos(
                    pageSize = 30,
                    pageToken = state.nextPageToken,
                    state = state.stateFilter,
                    orderBy = currentOrderBy(),
                    filter = buildFilter(),
                )
                _uiState.update {
                    val merged = (it.memos + result.memos).distinctBy { memo -> memo.name }
                    it.copy(
                        memos = merged,
                        nextPageToken = result.nextPageToken,
                        isLoadingMore = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingMore = false, error = friendlyError(e)) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            refresh()
        }
    }

    fun onTagSelected(tag: String?) {
        _uiState.update {
            it.copy(
                activeTag = tag,
                activeSection = AppSection.TIMELINE,
                nextPageToken = "",
            )
        }
        refresh()
    }

    fun onStateFilterChanged(state: MemoState) {
        _uiState.update {
            it.copy(
                stateFilter = state,
                activeSection = AppSection.TIMELINE,
                nextPageToken = "",
            )
        }
        refresh()
    }

    fun onPinnedOnlyToggled() {
        _uiState.update {
            it.copy(
                showPinnedOnly = !it.showPinnedOnly,
                activeSection = AppSection.TIMELINE,
            )
        }
        refresh()
    }

    fun clearAllFilters() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                activeTag = null,
                selectedDate = null,
                showPinnedOnly = false,
                stateFilter = MemoState.NORMAL,
                activeSection = AppSection.TIMELINE,
                nextPageToken = "",
            )
        }
        refresh()
    }

    fun onComposerTextChanged(text: String) {
        _uiState.update { it.copy(composerText = text) }
    }

    fun onComposerVisibilityChanged(visibility: MemoVisibility) {
        _uiState.update { it.copy(composerVisibility = visibility) }
    }

    fun addComposerAttachments(uris: List<Uri>) {
        _uiState.update { it.copy(composerAttachments = (it.composerAttachments + uris).distinct()) }
    }

    fun removeComposerAttachment(uri: Uri) {
        _uiState.update { it.copy(composerAttachments = it.composerAttachments - uri) }
    }

    fun clearComposer() {
        _uiState.update {
            it.copy(
                composerText = "",
                composerAttachments = emptyList(),
                composerVisibility = MemoVisibility.PRIVATE,
            )
        }
    }

    fun sendMemo(userName: String) {
        val state = _uiState.value
        val content = state.composerText.trim()
        if (content.isBlank() && state.composerAttachments.isEmpty()) return
        if (state.isSending) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, error = null) }
            try {
                val created = if (state.composerAttachments.isEmpty()) {
                    repository.createMemo(content = content, visibility = state.composerVisibility)
                } else {
                    repository.createMemoWithAttachments(
                        content = content,
                        visibility = state.composerVisibility,
                        attachmentUris = state.composerAttachments,
                    )
                }
                _uiState.update {
                    it.copy(
                        isSending = false,
                        composerText = "",
                        composerAttachments = emptyList(),
                        composerVisibility = MemoVisibility.PRIVATE,
                        actionMessage = "Memo saved",
                        memos = listOf(created) + it.memos.filterNot { m -> m.name == created.name },
                    )
                }
                loadStats(userName)
            } catch (e: Exception) {
                _uiState.update { it.copy(isSending = false, error = friendlyError(e)) }
            }
        }
    }

    fun startEdit(memo: Memo) {
        _uiState.update { it.copy(editingMemo = memo, editText = memo.content) }
    }

    fun onEditTextChanged(text: String) {
        _uiState.update { it.copy(editText = text) }
    }

    fun cancelEdit() {
        _uiState.update { it.copy(editingMemo = null, editText = "") }
    }

    fun confirmEdit() {
        val memo = _uiState.value.editingMemo ?: return
        val newContent = _uiState.value.editText
        if (newContent == memo.content) {
            cancelEdit()
            return
        }
        viewModelScope.launch {
            try {
                val updated = repository.updateMemoContent(memo.name, newContent)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.map { if (it.name == updated.name) updated else it },
                        focusedMemo = if (state.focusedMemo?.name == updated.name) updated else state.focusedMemo,
                        editingMemo = null,
                        editText = "",
                        actionMessage = "Memo updated",
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun togglePinned(memo: Memo) {
        viewModelScope.launch {
            try {
                val updated = repository.updateMemoPinned(memo.name, !memo.pinned)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.map { if (it.name == updated.name) updated else it },
                        focusedMemo = if (state.focusedMemo?.name == updated.name) updated else state.focusedMemo,
                        actionMessage = if (updated.pinned) "Pinned" else "Unpinned",
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun archiveMemo(memo: Memo) {
        viewModelScope.launch {
            try {
                repository.updateMemoState(memo.name, MemoState.ARCHIVED)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.filterNot { it.name == memo.name },
                        focusedMemo = if (state.focusedMemo?.name == memo.name) null else state.focusedMemo,
                        actionMessage = "Archived",
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun restoreMemo(memo: Memo) {
        viewModelScope.launch {
            try {
                repository.updateMemoState(memo.name, MemoState.NORMAL)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.filterNot { it.name == memo.name },
                        focusedMemo = if (state.focusedMemo?.name == memo.name) null else state.focusedMemo,
                        actionMessage = "Restored",
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun deleteMemo(memo: Memo, userName: String) {
        viewModelScope.launch {
            try {
                repository.deleteMemo(memo.name)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.filterNot { it.name == memo.name },
                        focusedMemo = if (state.focusedMemo?.name == memo.name) null else state.focusedMemo,
                        actionMessage = "Deleted",
                    )
                }
                loadStats(userName)
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun toggleReaction(memo: Memo, reactionType: String, currentUserName: String) {
        viewModelScope.launch {
            try {
                val existing = memo.reactions.firstOrNull {
                    it.reactionType == reactionType && it.creator == currentUserName
                }
                if (existing != null) {
                    repository.deleteReaction(existing.name)
                } else {
                    repository.upsertReaction(memo.name, reactionType)
                }
                val updated = repository.getMemo(memo.name)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.map { if (it.name == updated.name) updated else it },
                        focusedMemo = if (state.focusedMemo?.name == updated.name) updated else state.focusedMemo,
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun addAttachmentsToMemo(memo: Memo, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                val updated = repository.addAttachmentsToMemo(memo, uris)
                _uiState.update { state ->
                    state.copy(
                        memos = state.memos.map { if (it.name == updated.name) updated else it },
                        focusedMemo = if (state.focusedMemo?.name == updated.name) updated else state.focusedMemo,
                        actionMessage = "Attachment uploaded",
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = friendlyError(e)) }
            }
        }
    }

    fun saveSharedContent(text: String, imageUris: List<Uri>, visibility: MemoVisibility, userName: String) {
        if (text.isBlank() && imageUris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, error = null) }
            try {
                val created = if (imageUris.isEmpty()) {
                    repository.createMemo(content = text, visibility = visibility)
                } else {
                    repository.createMemoWithAttachments(
                        content = text,
                        visibility = visibility,
                        attachmentUris = imageUris,
                    )
                }
                _uiState.update { state ->
                    state.copy(
                        isSending = false,
                        actionMessage = "Shared content saved to Memos",
                        memos = if (state.stateFilter == MemoState.NORMAL) {
                            listOf(created) + state.memos.filterNot { it.name == created.name }
                        } else {
                            state.memos
                        },
                    )
                }
                loadStats(userName)
            } catch (e: Exception) {
                _uiState.update { it.copy(isSending = false, error = friendlyError(e)) }
            }
        }
    }

    fun consumeActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun currentOrderBy(): String {
        val state = _uiState.value
        val timeClause = "${state.sortField.orderByKey} ${state.sortDirection.key}"
        return "pinned desc, $timeClause"
    }

    private fun buildFilter(): String? {
        val state = _uiState.value
        val filters = mutableListOf<String>()
        filters.add("parent == null")

        val query = state.searchQuery.trim()
        if (query.isNotBlank()) {
            filters.add("content.contains(${MemosApi.celQuote(query)})")
        }
        val tag = state.activeTag
        if (!tag.isNullOrBlank()) {
            filters.add("tag in [${MemosApi.celQuote(tag)}]")
        }
        if (state.showPinnedOnly) {
            filters.add("pinned == true")
        }
        val day = state.selectedDate
        if (day != null) {
            val zone = ZoneId.systemDefault()
            val startSec = day.atStartOfDay(zone).toEpochSecond()
            val endSec = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
            val timeField = state.sortField.filterField
            filters.add("$timeField >= timestamp($startSec) && $timeField < timestamp($endSec)")
        }
        return MemosApi.buildFilter(*filters.toTypedArray())
    }

    private fun loadStats(userName: String) {
        if (userName.isBlank()) return
        viewModelScope.launch {
            runCatching { repository.getUserStats(userName) }
                .onSuccess { stats -> _uiState.update { it.copy(userStats = stats) } }
        }
    }

    private fun friendlyError(e: Exception): String = when (e) {
        is MemosApiException -> when (e.code) {
            401, 403 -> "Authentication failed. Check your Personal Access Token."
            404 -> "Not found. Check your server URL / Memos version."
            else -> e.message
        }
        else -> e.message ?: "Something went wrong"
    }

    companion object {
        fun factory(repository: MemosRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(repository) as T
                }
            }
    }
}
