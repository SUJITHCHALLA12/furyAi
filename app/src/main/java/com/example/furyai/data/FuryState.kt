package com.example.furyai.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

data class FuryUiState(
    val isArmed: Boolean = false,
    val phase: FuryPhase = FuryPhase.DISARMED,
    val currentGoal: String = "",
    val lastSpoken: String = "Arm furyAi and say \"Fury\" when you need me, boss.",
    val logs: List<FuryLogEntry> = emptyList(),
    val pendingConfirmation: FuryConfirmation? = null,
    val lastRunTrace: FuryRunTrace? = null
)

object FuryStateHolder {
    private val _state = MutableStateFlow(FuryUiState())
    val state: StateFlow<FuryUiState> = _state.asStateFlow()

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
}
