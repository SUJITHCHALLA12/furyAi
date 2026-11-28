package com.example.furyai.data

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

data class FuryUiState(
    val isArmed: Boolean = false,
    val phase: FuryPhase = FuryPhase.DISARMED,
    val currentGoal: String = "",
    val lastSpoken: String = "Arm furyAi and say \"Fury\" when you need me, boss.",
    val logs: List<FuryLogEntry> = emptyList()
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
}
