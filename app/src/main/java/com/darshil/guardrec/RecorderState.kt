package com.darshil.guardrec

import kotlinx.coroutines.flow.MutableStateFlow

/** Shared state between the recorder service and the UI. */
object RecorderState {
    val isRecording = MutableStateFlow(false)
    val lastSavedFile = MutableStateFlow<String?>(null)
}
