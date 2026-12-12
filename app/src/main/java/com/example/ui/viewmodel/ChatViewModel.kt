package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"

sealed interface ChatUiState {
    data object Idle : ChatUiState
    data object Loading : ChatUiState
    data class Streaming(val text: String) : ChatUiState
    data class Error(val message: String) : ChatUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ChatRepository by lazy {
        val db = AppDatabase.getInstance(application)
        ChatRepository(db.chatDao(), application.applicationContext)
    }

    private val _currentSessionId = MutableStateFlow<Long?>(null)
    val currentSessionId: StateFlow<Long?> = _currentSessionId.asStateFlow()

    val sessions: StateFlow<List<ChatSessionEntity>> = repository.observeSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val messages: StateFlow<List<ChatMessageEntity>> = _currentSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList())
            else repository.observeMessages(sessionId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Idle)
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    private var activeGenerationJob: Job? = null

    fun onInputTextChanged(newText: String) {
        _inputText.value = newText
    }

    fun attachImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun clearAttachment() {
        _attachedImageUri.value = null
    }

    fun clearError() {
        if (_uiState.value is ChatUiState.Error) {
            _uiState.value = ChatUiState.Idle
        }
    }

    fun startNewChat() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _currentSessionId.value = null
        _uiState.value = ChatUiState.Idle
        _attachedImageUri.value = null
    }

    fun selectSession(sessionId: Long) {
        if (_currentSessionId.value == sessionId) return
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _currentSessionId.value = sessionId
        _uiState.value = ChatUiState.Idle
        _attachedImageUri.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_currentSessionId.value == sessionId) {
                activeGenerationJob?.cancel()
                _currentSessionId.value = null
                _uiState.value = ChatUiState.Idle
            }
            repository.deleteSession(sessionId)
        }
    }

    fun sendQuickPrompt(prompt: String, startFreshSession: Boolean = false) {
        if (startFreshSession) {
            startNewChat()
        }
        _inputText.value = prompt
        sendMessage()
    }

    fun sendMessage() {
        val trimmedPrompt = _inputText.value.trim()
        val imageUri = _attachedImageUri.value
        if (trimmedPrompt.isEmpty() && imageUri == null) return
        if (_uiState.value is ChatUiState.Loading || _uiState.value is ChatUiState.Streaming) return

        _inputText.value = ""
        _attachedImageUri.value = null

        val promptForTitle = trimmedPrompt.ifEmpty { "Image Query" }

        activeGenerationJob = viewModelScope.launch {
            try {
                val sessionId = _currentSessionId.value ?: run {
                    val createdId = repository.createSession(promptForTitle)
                    _currentSessionId.value = createdId
                    createdId
                }

                val existingHistory = repository.getMessagesOnce(sessionId)
                if (existingHistory.isEmpty()) {
                    repository.updateSessionTitle(sessionId, promptForTitle)
                }

                val effectivePrompt = trimmedPrompt.ifEmpty {
                    "Analyze this attached image and explain how it relates to RIT Hassan or my query."
                }

                repository.saveMessage(
                    sessionId = sessionId,
                    role = "user",
                    content = effectivePrompt,
                    imageUri = imageUri?.toString()
                )

                generateAndPersistAssistantReply(
                    sessionId = sessionId,
                    historyBeforeTurn = existingHistory,
                    userPrompt = effectivePrompt,
                    imageUriString = imageUri?.toString()
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun stopGeneration() {
        val currentState = _uiState.value
        val sessionId = _currentSessionId.value
        activeGenerationJob?.cancel()
        activeGenerationJob = null

        if (currentState is ChatUiState.Streaming && currentState.text.isNotBlank() && sessionId != null) {
            val partial = currentState.text
            viewModelScope.launch {
                repository.saveMessage(
                    sessionId = sessionId,
                    role = "model",
                    content = partial
                )
            }
        }
        _uiState.value = ChatUiState.Idle
    }

    fun regenerateLastResponse() {
        val sessionId = _currentSessionId.value ?: return
        if (_uiState.value is ChatUiState.Loading || _uiState.value is ChatUiState.Streaming) return

        activeGenerationJob = viewModelScope.launch {
            try {
                val allMessages = repository.getMessagesOnce(sessionId)
                val lastUserIndex = allMessages.indexOfLast { it.role == "user" }
                if (lastUserIndex < 0) return@launch

                val lastUserMessage = allMessages[lastUserIndex]
                // Remove any assistant/error messages after the last user message
                allMessages.drop(lastUserIndex + 1).forEach { trailing ->
                    repository.deleteMessage(trailing.id)
                }

                val historyBeforeTurn = allMessages.take(lastUserIndex)
                generateAndPersistAssistantReply(
                    sessionId = sessionId,
                    historyBeforeTurn = historyBeforeTurn,
                    userPrompt = lastUserMessage.content,
                    imageUriString = lastUserMessage.imageUri
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    private suspend fun generateAndPersistAssistantReply(
        sessionId: Long,
        historyBeforeTurn: List<ChatMessageEntity>,
        userPrompt: String,
        imageUriString: String?
    ) {
        _uiState.value = ChatUiState.Loading
        try {
            val fullReply = repository.streamReply(
                historyMessages = historyBeforeTurn,
                userPrompt = userPrompt,
                imageUriString = imageUriString,
                onChunk = { accumulated ->
                    _uiState.value = ChatUiState.Streaming(accumulated)
                }
            )

            if (fullReply.isNotBlank()) {
                repository.saveMessage(
                    sessionId = sessionId,
                    role = "model",
                    content = fullReply
                )
                _uiState.value = ChatUiState.Idle
            } else {
                _uiState.value = ChatUiState.Error("RIT AI returned an empty response. Please try again.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out after fallback attempt", e)
            _uiState.value = ChatUiState.Error(
                "Response timed out. Please check your connection and try again."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
            val detail = if (cause != null && cause !== e) {
                "${e.localizedMessage ?: "AI error"} (${cause.javaClass.simpleName}: ${cause.localizedMessage ?: cause.message.orEmpty()})"
            } else {
                e.localizedMessage ?: "Unable to reach RIT AI right now. Please try again."
            }
            Log.e(TAG, "Firebase AI generation failed: $detail", e)
            _uiState.value = ChatUiState.Error(detail)
        }
    }
}
