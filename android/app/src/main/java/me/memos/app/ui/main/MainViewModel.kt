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
import me.memos.app.data.model.Attachment
import me.memos.app.data.model.Memo
import me.memos.app.data.model.MemoState
import me.memos.app.data.model.MemoVisibility
import me.memos.app.data.model.UserStats
import me.memos.app.data.repository.MemosRepository
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class LayoutColumns(val label: String) {
    LIST("List"),
    TWO("2"),
    THREE("3"),
    AUTO("Auto"),
}

enum class SortField(val label: String, val protoField: String) {
    CREATED_AT("Created at", "create_time"),
    UPDATED_AT("Last updated at", "update_time"),
}

enum class SortDirection(val label: String, val sqlDir: String) {
    DESC("Newest first", "desc"),
    ASC("Oldest first", "asc"),
}

enum class MainSection {
    TIMELINE,
    CALENDAR,
    ATTACHMENTS,
}

enum class AttachmentTab(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
}

data class MainUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val memos: List<Memo> = emptyList(),
    val nextPageToken: String = "",
    val error: String? = null,
    val searchQuery: String = "",
    val activeTag: String? = null,
    val showPinnedOnly: Boolean = false,
    val stateFilter: MemoState = MemoState.NORMAL,
    val userStats: UserStats? = null,

    // Layout & Sort
    val layoutColumns: LayoutColumns = LayoutColumns.LIST,
    val fullWidth: Boolean = false,
    val sortField: SortField = SortField.CREATED_AT,
    val sortDirection: SortDirection = SortDirection.DESC,

    // Sections: Timeline / Calendar / Attachments
    val activeSection: MainSection = MainSection.TIMELINE,
    val calendarMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate? = null,
    val calendarMemos: List<Memo> = emptyList(),
    val isCalendarLoading: Boolean = false,

    // Attachments gallery
    val attachments: List<Attachment> = emptyList(),
    val isAttachmentsLoading: Boolean = false,
    val attachmentTab: AttachmentTab = AttachmentTab.ALL,
    val highlightedMemo: Memo? = null,

    // Composer & Edit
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
    private var initialized = false

    fun initialize(userName: String) {
        if (initialized) return
        initialized = true
        refresh()
        loadStats(userName)
    }

    private fun buildOrderBy(): String {
        val state = _uiState.value
        return "pinned desc, ${state.sortField.protoField} ${state.sortDirection.sqlDir}"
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
                    pageSize = 25,
                    pageToken = null,
                    state = _uiState.value.stateFilter,
                    orderBy = buildOrderBy(),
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
                    pageSize = 25,
                    pageToken = state.nextPageToken,
                    state = state.stateFilter,
                    orderBy = buildOrderBy(),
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

    // Layout & Sort handlers
    fun setLayoutColumns(columns: LayoutColumns) {
        _uiState.update { it.copy(layoutColumns = columns) }
    }

    fun setFullWidth(enabled: Boolean) {
        _uiState.update { it.copy(fullWidth = enabled) }
    }

    fun setSortField(field: SortField) {
        if (_uiState.value.sortField == field) return
        _uiState.update { it.copy(sortField = field, nextPageToken = "") }
        refresh()
    }

    fun setSortDirection(direction: SortDirection) {
        if (_uiState.value.sortDirection == direction) return
        _uiState.update { it.copy(sortDirection = direction, nextPageToken = "") }
        refresh()
    }

    // Section navigation (Timeline / Calendar / Attachments)
    fun setActiveSection(section: MainSection) {
        _uiState.update { it.copy(activeSection = section) }
        when (section) {
            MainSection.CALENDAR -> loadCalendarMemos()
            MainSection.ATTACHMENTS -> loadAttachments()
            MainSection.TIMELINE -> Unit
        }
    }

    fun setCalendarMonth(month: YearMonth) {
        _uiState.update { it.copy(calendarMonth = month) }
        loadCalendarMemos()
    }

    fun selectCalendarDate(date: LocalDate?) {
        _uiState.update {
            it.copy(
                selectedDate = date,
                activeSection = if (date != null) MainSection.TIMELINE else it.activeSection,
                nextPageToken = "",
            )
        }
        refresh()
    }

    fun loadCalendarMemos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCalendarLoading = true) }
            try {
                // Fetch up to 200 memos to accurately mark active days & thumbnails on the calendar
                val res = repository.listMemos(
                    pageSize = 200,
                    state = MemoState.NORMAL,
                    orderBy = "create_time desc",
                    filter = "parent == null",
                )
                _uiState.update {
                    it.copy(
                        calendarMemos = res.memos,
                        isCalendarLoading = false,
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isCalendarLoading = false) }
            }
        }
    }

    fun setAttachmentTab(tab: AttachmentTab) {
        _uiState.update { it.copy(attachmentTab = tab) }
    }

    fun loadAttachments() {
        viewModelScope.launch {
            _uiState.update { it.copy(isAttachmentsLoading = true) }
            try {
                val res = repository.listAttachments(pageSize = 200)
                val list = res.attachments.ifEmpty {
                    // Fallback: collect attachments from loaded memos if /api/attachments returns empty
                    _uiState.value.memos.flatMap { memo ->
                        memo.attachments.map { att ->
                            if (att.memo.isNullOrBlank()) att.copy(memo = memo.name) else att
                        }
                    }.distinctBy { it.name }
                }
                _uiState.update {
                    it.copy(
                        attachments = list,
                        isAttachmentsLoading = false,
                    )
                }
            } catch (e: Exception) {
                // Fallback to memo attachments on error
                val fallback = _uiState.value.memos.flatMap { memo ->
                    memo.attachments.map { att ->
                        if (att.memo.isNullOrBlank()) att.copy(memo = memo.name) else att
                    }
                }.distinctBy { it.name }
                _uiState.update {
                    it.copy(
                        attachments = fallback,
                        isAttachmentsLoading = false,
                        actionMessage = if (fallback.isEmpty()) friendlyError(e) else null,
                    )
                }
            }
        }
    }

    fun openMemoByName(memoName: String) {
        if (memoName.isBlank()) return
        val existing = _uiState.value.memos.firstOrNull { it.name == memoName }
            ?: _uiState.value.calendarMemos.firstOrNull { it.name == memoName }
        if (existing != null) {
            _uiState.update { it.copy(highlightedMemo = existing) }
            return
        }
        viewModelScope.launch {
            runCatching { repository.getMemo(memoName) }
                .onSuccess { memo -> _uiState.update { it.copy(highlightedMemo = memo) } }
                .onFailure { e ->
                    _uiState.update { it.copy(actionMessage = friendlyError(e as? Exception ?: Exception(e))) }
                }
        }
    }

    fun dismissHighlightedMemo() {
        _uiState.update { it.copy(highlightedMemo = null) }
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
                activeSection = MainSection.TIMELINE,
            )
        }
        refresh()
    }

    fun onStateFilterChanged(state: MemoState) {
        _uiState.update {
            it.copy(
                stateFilter = state,
                activeSection = MainSection.TIMELINE,
                nextPageToken = "",
            )
        }
        refresh()
    }

    fun onPinnedOnlyToggled() {
        _uiState.update {
            it.copy(
                showPinnedOnly = !it.showPinnedOnly,
                activeSection = MainSection.TIMELINE,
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
        _uiState.update { it.copy(composerText = "", composerAttachments = emptyList(), composerVisibility = MemoVisibility.PRIVATE) }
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
                        highlightedMemo = if (state.highlightedMemo?.name == updated.name) updated else state.highlightedMemo,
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
                        highlightedMemo = if (state.highlightedMemo?.name == updated.name) updated else state.highlightedMemo,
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
                        highlightedMemo = if (state.highlightedMemo?.name == memo.name) null else state.highlightedMemo,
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
                        highlightedMemo = if (state.highlightedMemo?.name == memo.name) null else state.highlightedMemo,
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
                        highlightedMemo = if (state.highlightedMemo?.name == memo.name) null else state.highlightedMemo,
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
                val updated = repository.listMemos(
                    pageSize = 1,
                    state = _uiState.value.stateFilter,
                    filter = "name in [${MemosApi.celQuote(memo.name)}]",
                ).memos.firstOrNull()
                if (updated != null) {
                    _uiState.update { state ->
                        state.copy(
                            memos = state.memos.map { if (it.name == updated.name) updated else it },
                            highlightedMemo = if (state.highlightedMemo?.name == updated.name) updated else state.highlightedMemo,
                        )
                    }
                } else {
                    refresh()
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
                        highlightedMemo = if (state.highlightedMemo?.name == updated.name) updated else state.highlightedMemo,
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

    private fun buildFilter(): String? {
        val filters = mutableListOf<String>()
        filters.add("parent == null")
        val query = _uiState.value.searchQuery.trim()
        if (query.isNotBlank()) {
            filters.add("content.contains(${MemosApi.celQuote(query)})")
        }
        val tag = _uiState.value.activeTag
        if (!tag.isNullOrBlank()) {
            filters.add("tag in [${MemosApi.celQuote(tag)}]")
        }
        if (_uiState.value.showPinnedOnly) {
            filters.add("pinned == true")
        }
        val date = _uiState.value.selectedDate
        if (date != null) {
            val zone = ZoneId.systemDefault()
            val startInstant = date.atStartOfDay(zone).toInstant()
            val endInstant = date.plusDays(1).atStartOfDay(zone).toInstant()
            val fmt = DateTimeFormatter.ISO_INSTANT
            filters.add("create_time >= ${MemosApi.celQuote(fmt.format(startInstant))}")
            filters.add("create_time < ${MemosApi.celQuote(fmt.format(endInstant))}")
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

internal fun parseMemoLocalDate(raw: String): LocalDate? {
    if (raw.isBlank()) return null
    return runCatching {
        Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDate()
    }.getOrElse {
        runCatching {
            OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
        }.getOrNull()
    }
}
