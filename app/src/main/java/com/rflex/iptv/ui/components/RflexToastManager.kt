package com.rflex.iptv.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class RflexToastType(val accentColor: Color, val glowColor: Color, val borderColor: Color, val symbol: String) {
    INFO(Color(0xFF00E5FF), Color(0x3300E5FF), Color(0x8038BDF8), "i"),
    VALIDATION(Color(0xFFFFB020), Color(0x33FFB020), Color(0x80FFB020), "!"),
    ERROR(Color(0xFFFF4D4D), Color(0x33FF4D4D), Color(0x80FF4D4D), "×")
}
data class RflexToastData(val id: Long, val message: String, val type: RflexToastType, val durationMs: Long)
object RflexToastManager {
    var currentToast by mutableStateOf<RflexToastData?>(null)
        private set
    private var nextId = 0L
    fun show(message: String, type: RflexToastType = RflexToastType.INFO, durationMs: Long = 3500L) {
        nextId += 1
        currentToast = RflexToastData(nextId, message, type, durationMs.coerceAtLeast(1000L))
    }
    fun dismiss(id: Long? = null) {
        if (id == null || currentToast?.id == id) currentToast = null
    }
}