package com.example.furyai.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class FuryPhase(val label: String) {
    DISARMED("Standby Offline"),
    LISTENING_WAKE("Listening for \"Fury\""),
    AWAKE("Awake — Listening, boss"),
    SPEAKING("Speaking"),
    EXECUTING("Autopilot Executing"),
    CONFIRMING("Awaiting Confirmation"),
    ERROR("Attention Needed")
}

data class FuryLogEntry(
    val id: Long = System.nanoTime(),
    val timestamp: String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
    val category: String, // WAKE, USER, FURY, ACTION, ERROR
    val title: String,
    val detail: String = ""
)

/** A pending sensitive-action confirmation. For a send it carries the draft the owner is approving. */
data class FuryConfirmation(
    val prompt: String,
    val recipient: String = "",
    val draftText: String = ""
)

/**
 * The trace of the most recent run (issue #19): the goal plus the executed
 * steps as action kinds with their target label or package. Typed text,
 * screenshots and secrets are never recorded here.
 */
data class FuryRunTrace(
    val goal: String,
    val steps: List<String> = emptyList()
)

@Serializable
data class FuryChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val timestamp: String,
    val timestampEpochMillis: Long = System.currentTimeMillis()
)

data class FuryChatConversation(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val messages: List<FuryChatMessage>
)

data class FuryUiState(
    val isArmed: Boolean = false,
    val phase: FuryPhase = FuryPhase.DISARMED,
    val currentGoal: String = "",
    val lastSpoken: String = "Arm furyAi and say \"Fury\" when you need me, boss.",
    val currentChatId: String = UUID.randomUUID().toString(),
    val chatMessages: List<FuryChatMessage> = emptyList(),
    val chatHistory: List<FuryChatConversation> = emptyList(),
    val chatHistoryError: String? = null,
    val logs: List<FuryLogEntry> = emptyList(),
    val pendingConfirmation: FuryConfirmation? = null,
    val lastRunTrace: FuryRunTrace? = null
)

object FuryStateHolder {
    private val _state = MutableStateFlow(FuryUiState())
    private val chatMessageIds = AtomicLong(System.nanoTime())
    private val historyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyReady = CompletableDeferred<Unit>()
    @Volatile
    private var historyContext: Context? = null
    private val userStartedNewChat = AtomicBoolean(false)
    val state: StateFlow<FuryUiState> = _state.asStateFlow()

    @Synchronized
    fun initializeChatHistory(context: Context) {
        if (historyContext != null) return
        val appContext = context.applicationContext
        historyContext = appContext
        historyScope.launch {
            try {
                val loaded = FuryChatHistoryStore.load(appContext)
                val largestMessageId = loaded.conversations
                    .flatMap { it.messages }
                    .maxOfOrNull { it.id } ?: 0L
                chatMessageIds.updateAndGet { maxOf(it, largestMessageId) }
                _state.update { current ->
                    val restoredChat = loaded.conversations.firstOrNull()
                        ?.takeIf { current.chatMessages.isEmpty() && !userStartedNewChat.get() }
                    current.copy(
                        currentChatId = restoredChat?.id ?: current.currentChatId,
                        chatMessages = restoredChat?.messages?.takeLast(MAX_CHAT_MESSAGES)
                            ?: current.chatMessages,
                        chatHistory = FuryChatHistoryStore.merge(
                            current.chatHistory,
                            loaded.conversations
                        ),
                        chatHistoryError = loaded.warning
                    )
                }
            } catch (_: Exception) {
                _state.update {
                    it.copy(chatHistoryError = "Chat history could not be loaded.")
                }
            } finally {
                historyReady.complete(Unit)
            }
        }
    }

    fun setArmed(armed: Boolean) {
        _state.update {
            it.copy(
                isArmed = armed,
                phase = if (armed) FuryPhase.LISTENING_WAKE else FuryPhase.DISARMED
            )
        }
    }

    fun setPhase(phase: FuryPhase) {
        _state.update { it.copy(phase = phase) }
    }

    fun setCurrentGoal(goal: String) {
        _state.update { it.copy(currentGoal = goal) }
    }

    fun setLastSpoken(text: String) {
        _state.update { it.copy(lastSpoken = text) }
    }

    @Synchronized
    fun addChatMessage(fromUser: Boolean, text: String) {
        if (text.isBlank()) return
        val message = FuryChatMessage(
            id = chatMessageIds.incrementAndGet(),
            fromUser = fromUser,
            text = text,
            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
            timestampEpochMillis = System.currentTimeMillis()
        )
        _state.update { current ->
            current.copy(
                chatMessages = (current.chatMessages + message).takeLast(MAX_CHAT_MESSAGES),
                chatHistory = FuryChatHistoryStore.upsert(
                    current.chatHistory,
                    current.currentChatId,
                    message
                ),
                chatHistoryError = null
            )
        }
        persistChatMessage(_state.value.currentChatId, message)
    }

    @Synchronized
    fun startNewChat() {
        userStartedNewChat.set(true)
        _state.update {
            it.copy(
                currentChatId = UUID.randomUUID().toString(),
                chatMessages = emptyList(),
                chatHistoryError = null
            )
        }
    }

    private fun persistChatMessage(chatId: String, message: FuryChatMessage) {
        val context = historyContext ?: return
        historyScope.launch {
            historyReady.await()
            try {
                FuryChatHistoryStore.append(context, chatId, message)
            } catch (_: Exception) {
                _state.update {
                    it.copy(chatHistoryError = "Chat history could not be saved on this device.")
                }
            }
        }
    }

    fun addLog(category: String, title: String, detail: String = "") {
        val entry = FuryLogEntry(category = category, title = title, detail = detail)
        _state.update { current ->
            current.copy(logs = (listOf(entry) + current.logs).take(100))
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    fun setLastRunTrace(trace: FuryRunTrace) {
        _state.update { it.copy(lastRunTrace = trace) }
    }

    // The on-screen Allow/Deny card and the spoken confirmation race on this deferred:
    // whichever answer arrives first decides. Created per confirmation, never reused.
    @Volatile
    private var confirmationAnswer: CompletableDeferred<Boolean>? = null

    fun setPendingConfirmation(confirmation: FuryConfirmation) {
        confirmationAnswer = CompletableDeferred()
        _state.update { it.copy(pendingConfirmation = confirmation) }
    }

    fun clearPendingConfirmation() {
        confirmationAnswer = null
        _state.update { it.copy(pendingConfirmation = null) }
    }

    /** The deferred the confirmation waiter races against the voice answer, if a card is up. */
    fun pendingConfirmationAnswer(): CompletableDeferred<Boolean>? = confirmationAnswer

    /** Called by the Fury Core Allow/Deny buttons. A late tap after an answer is a no-op. */
    fun answerConfirmation(allowed: Boolean) {
        confirmationAnswer?.complete(allowed)
    }

    // Take control: set by the Fury Core button, consumed by the engine between steps
    // and again right after each planner reply (that reply is then discarded).
    @Volatile
    private var takeControlRequested = false

    fun requestTakeControl() {
        takeControlRequested = true
    }

    /** Returns true once per request, then clears the flag. */
    fun consumeTakeControlRequest(): Boolean {
        val requested = takeControlRequested
        takeControlRequested = false
        return requested
    }

    private const val MAX_CHAT_MESSAGES = 100
}
