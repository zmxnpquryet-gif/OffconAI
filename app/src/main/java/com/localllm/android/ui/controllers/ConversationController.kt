package com.localllm.android.ui.controllers

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import com.localllm.android.R
import com.localllm.android.data.repository.ChatRepository
import com.localllm.android.document.DocumentChunkPreview
import com.localllm.android.document.DocumentIndex
import com.localllm.android.document.DocumentStats
import com.localllm.android.document.DocumentSummary
import com.localllm.android.i18n.LocalizedStringProvider
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Manages conversation selection, unsaved in-memory drafts, pending attachments,
 * and per-conversation Document RAG indexing/selection.
 */
internal class ConversationController(
    application: Application,
    private val scope: CoroutineScope,
    val repository: ChatRepository,
    private val strings: LocalizedStringProvider,
    private val activeModelId: () -> String,
    private val languagePreference: () -> String,
    private val onStopGeneration: () -> Unit,
    private val postStatus: (String) -> Unit
) {
    val conversations: StateFlow<List<Conversation>> = repository.conversations
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId.asStateFlow()

    private var pendingConversation: Conversation? = null
    private var messageCollectionJob: Job? = null

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private data class Draft(val text: String, val image: ChatAttachment?)
    private val inactiveDrafts = mutableMapOf<String, Draft>()
    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<ChatAttachment?>(null)
    val pendingAttachment: StateFlow<ChatAttachment?> = _pendingAttachment.asStateFlow()

    private val documentIndex = DocumentIndex(application)
    private val documentImportOwners = mutableMapOf<Any, String>()
    private val documentSelectionPrefs = application.getSharedPreferences(
        "document_selection",
        Context.MODE_PRIVATE
    )

    private val _documentStats = MutableStateFlow(DocumentStats.EMPTY)
    val documentStats: StateFlow<DocumentStats> = _documentStats.asStateFlow()

    private val _activeDocumentIds = MutableStateFlow<Set<String>>(emptySet())
    val activeDocumentIds: StateFlow<Set<String>> = _activeDocumentIds.asStateFlow()

    private val _documentLibrary = MutableStateFlow<List<DocumentSummary>>(emptyList())
    val documentLibrary: StateFlow<List<DocumentSummary>> = _documentLibrary.asStateFlow()

    private val _documentChunksByDocId = MutableStateFlow<Map<String, List<DocumentChunkPreview>>>(emptyMap())
    val documentChunksByDocId: StateFlow<Map<String, List<DocumentChunkPreview>>> = _documentChunksByDocId.asStateFlow()

    fun initialize() {
        scope.launch {
            _documentStats.value = documentIndex.stats()
            _documentLibrary.value = documentIndex.documents()
        }
        scope.launch {
            repository.pruneEmptyConversations()
            try {
                val upgraded = repository.upgradeLegacyEncryption()
                if (upgraded > 0) Log.i("ConversationController", "Upgraded $upgraded legacy encrypted rows")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ConversationController", "Legacy encryption upgrade failed: ${e.message}")
            }
            repository.conversations.collect { list ->
                if (_currentConversationId.value == null) {
                    if (list.isEmpty()) createNewConversation()
                    else selectConversation(list.first().id)
                }
            }
        }
    }

    fun createNewConversation() {
        onStopGeneration()
        showNewConversation()
    }

    fun ensureConversationId(): String {
        _currentConversationId.value?.let { return it }
        return showNewConversation()
    }

    private fun showNewConversation(rememberCurrent: Boolean = true): String {
        // A chat with no saved messages has no history row. New Chat reopens its draft.
        val pending = pendingConversation ?: newPendingConversation()
        pendingConversation = pending
        showConversation(pending.id, rememberCurrent)
        return pending.id
    }

    fun capturePendingDraft(convId: String): Conversation? =
        pendingConversation?.takeIf { it.id == convId }

    fun clearPendingDraft(convId: String) {
        if (pendingConversation?.id == convId) pendingConversation = null
    }

    fun selectConversation(conversationId: String) {
        if (_currentConversationId.value == conversationId && messageCollectionJob != null) return
        onStopGeneration()
        showConversation(conversationId)
    }

    fun deleteConversation(id: String) {
        if (_currentConversationId.value == id) onStopGeneration()
        scope.launch {
            repository.deleteConversation(id)
            clearPendingDraft(id)
            inactiveDrafts.remove(id)
            documentImportOwners.values.removeAll { it == id }
            documentSelectionPrefs.edit().remove(selectionKey(id)).apply()
            if (_currentConversationId.value == id) {
                onStopGeneration()
                val next = conversations.value.firstOrNull { it.id != id }
                if (next != null) showConversation(next.id, rememberCurrent = false)
                else showNewConversation(rememberCurrent = false)
            }
        }
    }

    fun clearAllHistory() {
        onStopGeneration()
        scope.launch {
            repository.clearAll()
            onStopGeneration()
            pendingConversation = null
            inactiveDrafts.clear()
            documentImportOwners.clear()
            documentSelectionPrefs.edit().clear().apply()
            showNewConversation(rememberCurrent = false)
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        pendingConversation?.let {
            if (it.id == id) {
                pendingConversation = it.copy(title = newTitle)
                return
            }
        }
        scope.launch {
            repository.renameConversation(id, newTitle)
        }
    }

    fun setDraftText(conversationId: String?, text: String) {
        // A dictation callback may arrive after switching to a different chat.
        if (conversationId == _currentConversationId.value) _draftText.value = text
    }

    fun setPendingAttachment(attachment: ChatAttachment?) {
        _pendingAttachment.value = attachment
    }

    fun consumePendingAttachment(): ChatAttachment? {
        val attachment = _pendingAttachment.value
        _pendingAttachment.value = null
        return attachment
    }

    suspend fun buildDocumentContext(query: String, contextWindow: Int = 4096): String? {
        val (maxChunks, maxChars) = when {
            contextWindow <= 2048 -> 2 to 1200
            contextWindow <= 4096 -> 3 to 2400
            else -> 4 to 3800
        }
        return runCatching {
            documentIndex.buildContext(
                query = query,
                documentIds = _activeDocumentIds.value,
                maxChunks = maxChunks,
                maxChars = maxChars
            )
        }.getOrNull()
    }

    fun loadDocumentChunks(documentId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && _documentChunksByDocId.value.containsKey(documentId)) return
        scope.launch {
            val chunks = runCatching { documentIndex.chunksForDocument(documentId) }.getOrNull() ?: return@launch
            _documentChunksByDocId.value = _documentChunksByDocId.value + (documentId to chunks)
        }
    }

    fun importDocument(uri: Uri, displayName: String) {
        // Indexing can finish after navigation. Deleting its chat revokes just the selection.
        val ticket = Any()
        documentImportOwners[ticket] = ensureConversationId()
        scope.launch {
            postStatus(strings.get(R.string.vm_doc_indexing, displayName))
            val result = runCatching {
                documentIndex.ingest(uri, displayName, languagePreference())
            }
            val owner = documentImportOwners.remove(ticket)
            result.onSuccess { ingested ->
                _documentChunksByDocId.value = _documentChunksByDocId.value - ingested.documentId
                if (ingested.chunkCount > 0) {
                    if (owner != null) enableDocument(owner, ingested.documentId)
                    loadDocumentChunks(ingested.documentId, forceRefresh = true)
                }
            }
            _documentStats.value = documentIndex.stats()
            _documentLibrary.value = documentIndex.documents()
            postStatus(
                result.fold(
                    onSuccess = { ingested ->
                        if (ingested.chunkCount == 0) {
                            strings.get(R.string.vm_doc_empty, displayName)
                        } else {
                            strings.get(R.string.vm_doc_indexed, ingested.chunkCount, displayName)
                        }
                    },
                    onFailure = { t ->
                        strings.get(R.string.vm_doc_failed, displayName, t.localizedMessage ?: t.message ?: "")
                    }
                )
            )
        }
    }

    fun toggleDocumentSelection(documentId: String) {
        val conversationId = _currentConversationId.value ?: ensureConversationId()
        val current = _activeDocumentIds.value
        val updated = if (documentId in current) current - documentId else current + documentId
        _activeDocumentIds.value = updated
        persistDocumentSelection(conversationId, updated)
    }

    fun deleteIndexedDocument(documentId: String) {
        val name = _documentLibrary.value.firstOrNull { it.id == documentId }?.name ?: "document"
        scope.launch {
            runCatching { documentIndex.deleteDocument(documentId) }
            pruneDocumentFromSelections(documentId)
            _documentChunksByDocId.value = _documentChunksByDocId.value - documentId
            _documentLibrary.value = documentIndex.documents()
            _documentStats.value = documentIndex.stats()
            postStatus(strings.get(R.string.vm_doc_deleted, name))
        }
    }

    fun clearDocumentIndex() {
        scope.launch {
            runCatching { documentIndex.clear() }
            documentSelectionPrefs.edit().clear().apply()
            _activeDocumentIds.value = emptySet()
            _documentLibrary.value = emptyList()
            _documentChunksByDocId.value = emptyMap()
            _documentStats.value = documentIndex.stats()
            postStatus(strings.get(R.string.vm_doc_cleared))
        }
    }

    private fun newPendingConversation(): Conversation = Conversation(
        id = UUID.randomUUID().toString(),
        title = strings.get(R.string.vm_conversation_default_title),
        modelId = activeModelId()
    )

    private fun showConversation(id: String, rememberCurrent: Boolean = true) {
        val previous = _currentConversationId.value
        if (rememberCurrent && previous != null && (_draftText.value.isNotEmpty() || _pendingAttachment.value != null)) {
            inactiveDrafts[previous] = Draft(_draftText.value, _pendingAttachment.value)
        }
        messageCollectionJob?.cancel()
        _messages.value = emptyList()
        // Input can arrive before the initial Room query selects the first conversation.
        if (previous != null || !rememberCurrent) {
            val draft = inactiveDrafts.remove(id)
            _draftText.value = draft?.text.orEmpty()
            _pendingAttachment.value = draft?.image
        }
        _activeDocumentIds.value = loadDocumentSelection(id)
        _currentConversationId.value = id
        messageCollectionJob = scope.launch {
            repository.getMessagesForConversation(id).collect { msgList ->
                if (_currentConversationId.value == id) _messages.value = msgList
            }
        }
    }

    private fun enableDocument(conversationId: String, documentId: String) {
        val updated = loadDocumentSelection(conversationId) + documentId
        persistDocumentSelection(conversationId, updated)
        if (_currentConversationId.value == conversationId) _activeDocumentIds.value = updated
    }

    private fun pruneDocumentFromSelections(documentId: String) {
        documentSelectionPrefs.all.forEach { (key, value) ->
            if (key.startsWith(SELECTION_KEY_PREFIX) && value is Set<*>) {
                val ids = value.mapNotNull { it as? String }.toSet()
                if (documentId in ids) {
                    documentSelectionPrefs.edit().putStringSet(key, ids - documentId).apply()
                }
            }
        }
        _activeDocumentIds.value = _activeDocumentIds.value - documentId
    }

    private fun selectionKey(conversationId: String) = "$SELECTION_KEY_PREFIX$conversationId"

    private fun loadDocumentSelection(conversationId: String): Set<String> =
        documentSelectionPrefs.getStringSet(selectionKey(conversationId), emptySet())
            ?.toSet()
            .orEmpty()

    private fun persistDocumentSelection(conversationId: String, documentIds: Set<String>) {
        documentSelectionPrefs.edit().putStringSet(selectionKey(conversationId), documentIds).apply()
    }

    private companion object {
        const val SELECTION_KEY_PREFIX = "doc_selection_"
    }
}
