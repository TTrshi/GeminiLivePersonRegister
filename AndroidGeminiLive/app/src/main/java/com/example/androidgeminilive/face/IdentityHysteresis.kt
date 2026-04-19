package com.example.androidgeminilive.face

class IdentityHysteresis(
    private val switchMargin: Float = 0.05f,
    private val minConfirmedHoldMs: Long = 2_000L
) {
    fun shouldSwitch(
        currentPersonId: Long?,
        currentScore: Float,
        newPersonId: Long?,
        newScore: Float,
        confirmedAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (currentPersonId == null) return true
        if (newPersonId == null) return false
        if (currentPersonId == newPersonId) return true
        if (nowMs - confirmedAtMs < minConfirmedHoldMs) return false
        return newScore >= currentScore + switchMargin
    }
}
