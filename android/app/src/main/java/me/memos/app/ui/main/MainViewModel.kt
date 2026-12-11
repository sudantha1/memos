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

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = !it.isLoading && it.memos.isNotEmpty(), isLoading = it.memos.isEmpty(), error = null) }
            try {
                val result = repository.listMemos(
                    pageSize = 20,
                    pageToken = null,
                    state = _uiState.value.stateFilter,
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
                    pageSize = 20,
                    pageToken = state.nextPageToken,
                    state = state.stateFilter,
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
        _uiState.update { it.copy(activeTag = tag) }
        refresh()
    }

    fun onStateFilterChanged(state: MemoState) {
        _uiState.update { it.copy(stateFilter = state, nextPageToken = "") }
        refresh()
    }

    fun onPinnedOnlyToggled() {
        _uiState.update { it.copy(showPinnedOnly = !it.showPinnedOnly) }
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
                // Refresh the single memo in place.
                val updated = repository.listMemos(
                    pageSize = 1,
                    state = _uiState.value.stateFilter,
                    filter = "name in [${MemosApi.celQuote(memo.name)}]",
                ).memos.firstOrNull()
                if (updated != null) {
                    _uiState.update { state ->
                        state.copy(memos = state.memos.map { if (it.name == updated.name) updated else it })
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
        // Always show top-level memos in the timeline (exclude comments).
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
