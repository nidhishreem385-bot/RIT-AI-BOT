package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.ai.RitCollegeKnowledge
import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

private const val TAG = "ChatRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION_PX = 1600

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ChatRepository(
    private val chatDao: ChatDao,
    private val appContext: Context
) {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(RitCollegeKnowledge.SYSTEM_INSTRUCTION)
            }
        )

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency crisp.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    fun observeSessions(): Flow<List<ChatSessionEntity>> = chatDao.observeAllSessions()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessagesForSession(sessionId)

    suspend fun getMessagesOnce(sessionId: Long): List<ChatMessageEntity> =
        chatDao.getMessagesForSessionOnce(sessionId)

    suspend fun createSession(initialTitle: String): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertSession(
            ChatSessionEntity(
                title = initialTitle.take(60),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateSessionTitle(sessionId: Long, title: String) {
        chatDao.updateSessionMetadata(
            sessionId = sessionId,
            title = title.take(60),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteSession(sessionId: Long) {
        chatDao.deleteSessionById(sessionId)
    }

    suspend fun saveMessage(
        sessionId: Long,
        role: String,
        content: String,
        imageUri: String? = null,
        isError: Boolean = false
    ): Long {
        val id = chatDao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                content = content,
                imageUri = imageUri,
                timestamp = System.currentTimeMillis(),
                isError = isError
            )
        )
        chatDao.touchSession(sessionId, System.currentTimeMillis())
        return id
    }

    suspend fun deleteMessage(messageId: Long) {
        chatDao.deleteMessageById(messageId)
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessageEntity>,
        userPrompt: String,
        imageUriString: String?,
        onChunk: (accumulatedText: String) -> Unit
    ): String {
        val chatHistory: List<Content> = historyMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .map { msg ->
                content(role = if (msg.role == "user") "user" else "model") {
                    text(msg.content)
                }
            }

        val bitmap: Bitmap? = imageUriString?.let { loadScaledBitmap(Uri.parse(it)) }

        val userTurnContent: Content = content("user") {
            if (bitmap != null) {
                image(bitmap)
            }
            if (userPrompt.isNotBlank()) {
                text(userPrompt)
            } else if (bitmap != null) {
                text("Please examine this image and help me understand it in the context of RIT Hassan.")
            }
        }

        val requestContents: List<Content> = chatHistory + userTurnContent

        return runWithFallback { model ->
            val accumulatedText = StringBuilder()
            try {
                model.generateContentStream(requestContents).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulatedText.append(delta)
                        onChunk(accumulatedText.toString())
                    }
                }
                accumulatedText.toString()
            } catch (e: UnknownException) {
                if (accumulatedText.isNotEmpty() || hasNonTransientCause(e)) {
                    throw e
                }
                Log.w(TAG, "Streaming hit UnknownException (${e.cause?.javaClass?.simpleName}); retrying unary", e)
                val response = model.generateContent(requestContents)
                val text = response.text.orEmpty()
                if (text.isNotEmpty()) {
                    onChunk(text)
                }
                text
            }
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error (${e.javaClass.simpleName}: ${e.cause?.message}); falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun hasNonTransientCause(t: Throwable): Boolean {
        val fullMessage = collectCauseMessages(t).lowercase()
        return "app check" in fullMessage || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMessage)
    }

    private fun collectCauseMessages(t: Throwable): String = buildString {
        var current: Throwable? = t
        var depth = 0
        while (current != null && depth < 10) {
            append(current.message.orEmpty()).append(' ')
            current = current.cause
            depth++
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (hasNonTransientCause(e)) {
            return false
        }
        val fullMessage = collectCauseMessages(e).lowercase()
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in fullMessage }
        }
        if (e is UnknownException) {
            var current: Throwable? = e.cause
            var depth = 0
            while (current != null && depth < 10) {
                if (current is IOException || current is ClosedReceiveChannelException) {
                    return true
                }
                current = current.cause
                depth++
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in fullMessage }
        }
        return false
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > MAX_IMAGE_DIMENSION_PX) {
                        val scale = MAX_IMAGE_DIMENSION_PX.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return@withContext null

            val width = rawBitmap.width
            val height = rawBitmap.height
            val maxSide = maxOf(width, height)
            if (maxSide > MAX_IMAGE_DIMENSION_PX) {
                val ratio = MAX_IMAGE_DIMENSION_PX.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    rawBitmap,
                    (width * ratio).toInt().coerceAtLeast(1),
                    (height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                rawBitmap
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image URI: $uri", e)
            null
        }
    }
}
