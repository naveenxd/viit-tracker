package com.vignan.tracker

import androidx.lifecycle.ViewModel

/** Owns the repository for the main screen so it survives rotation/process recreation. */
class AttendanceViewModel : ViewModel() {
    val repository: AttendanceRepository = AttendanceRepository()
}
