package com.vignan.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AttendanceUiState(
    val rollNumber: String = "",
    val password: String = "",
    val rememberMe: Boolean = true,
    val isInitializing: Boolean = true,
    val isSessionActive: Boolean = false,
    val isLoading: Boolean = false,
    val liveResponse: LiveAttendanceResponse? = null,
    val attendanceData: AttendanceResponse? = null,
    val errorMessage: String? = null,
    val lastFetchDurationMs: Long? = null,
    val fetchSequence: Int = 0,
)

/** Owns session, cache, and fetch state for the main screen across configuration changes. */
class AttendanceViewModel(
    val repository: AttendanceRepository = AttendanceRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(AttendanceUiState())
    val uiState: StateFlow<AttendanceUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    init {
        viewModelScope.launch { AppSettings.load() }
        observeCache()
        observeInvalidations()
        bootstrapSession()
    }

    private fun observeCache() {
        viewModelScope.launch {
            AttendanceCache.snapshot.collect { entry ->
                val response = entry?.response ?: return@collect
                _uiState.update {
                    it.copy(
                        liveResponse = response,
                        attendanceData = response.toAttendanceResponse(),
                    )
                }
            }
        }
    }

    private fun observeInvalidations() {
        viewModelScope.launch {
            AttendanceCache.invalidations.collect {
                val cur = _uiState.value
                if (cur.isInitializing || !cur.isSessionActive) return@collect
                _uiState.update {
                    it.copy(
                        isSessionActive = false,
                        liveResponse = null,
                        attendanceData = null,
                        errorMessage = it.errorMessage ?: "Session expired. Please log in again.",
                    )
                }
            }
        }
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            val stored = repository.getStoredCredentials()
            val cached = repository.getCachedAttendanceResponse()
            val now = System.currentTimeMillis()

            if (stored != null && repository.isSessionValid(stored, now)) {
                _uiState.update {
                    it.copy(
                        rollNumber = stored.rollNo,
                        password = stored.password,
                        rememberMe = stored.rememberMe,
                        isSessionActive = true,
                        liveResponse = cached ?: it.liveResponse,
                        attendanceData = cached?.toAttendanceResponse() ?: it.attendanceData,
                        isInitializing = false,
                        isLoading = true,
                    )
                }

                val fetchStartedAt = System.currentTimeMillis()
                val result = repository.fetchLiveAttendance(
                    rollNo = stored.rollNo,
                    password = stored.password,
                    rememberMe = stored.rememberMe,
                    currentTimeMs = now,
                )
                val duration = System.currentTimeMillis() - fetchStartedAt
                result.onFailure { error ->
                    val friendlyMsg = error.toUserMessage()
                    if (_uiState.value.attendanceData == null) {
                        _uiState.update {
                            it.copy(errorMessage = friendlyMsg, isSessionActive = false)
                        }
                    } else {
                        _snackbarEvents.tryEmit(friendlyMsg)
                    }
                }
                _uiState.update {
                    it.copy(lastFetchDurationMs = duration, isLoading = false)
                }
            } else {
                _uiState.update {
                    it.copy(
                        rollNumber = stored?.rollNo ?: it.rollNumber,
                        rememberMe = stored?.rememberMe ?: it.rememberMe,
                        isSessionActive = false,
                        isInitializing = false,
                    )
                }
            }
        }
    }

    fun onRollNumberChange(value: String) {
        _uiState.update { it.copy(rollNumber = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onRememberMeChange(value: Boolean) {
        _uiState.update { it.copy(rememberMe = value) }
    }

    fun fetchAttendance() {
        val snapshot = _uiState.value
        if (snapshot.rollNumber.isBlank() || snapshot.password.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Please enter both Registration Number and Password.")
            }
            return
        }
        if (snapshot.isLoading) return

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val fetchStartedAt = System.currentTimeMillis()
            val result = repository.fetchLiveAttendance(
                rollNo = snapshot.rollNumber,
                password = snapshot.password,
                rememberMe = snapshot.rememberMe,
            )
            val duration = System.currentTimeMillis() - fetchStartedAt
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSessionActive = true) }
                },
                onFailure = { error ->
                    val friendlyMsg = error.toUserMessage()
                    if (_uiState.value.attendanceData == null) {
                        _uiState.update {
                            it.copy(errorMessage = friendlyMsg, isSessionActive = false)
                        }
                    } else {
                        _snackbarEvents.tryEmit(friendlyMsg)
                    }
                },
            )
            _uiState.update {
                it.copy(
                    lastFetchDurationMs = duration,
                    fetchSequence = it.fetchSequence + 1,
                    isLoading = false,
                )
            }
        }
    }

    fun logout() {
        viewModelScope.launch { repository.logout() }
        _uiState.update {
            it.copy(
                isSessionActive = false,
                liveResponse = null,
                attendanceData = null,
                rollNumber = "",
                password = "",
                errorMessage = null,
            )
        }
    }
}
