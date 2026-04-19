package com.example.androidgeminilive.face

import com.example.androidgeminilive.data.model.RealtimeTrackState
import com.google.mlkit.vision.face.Face
import kotlin.math.abs

class RecognitionGate(
    private val minFaceArea: Int = 140 * 140,
    private val minIntervalMs: Long = 700L,
    private val maxYawAbs: Float = 20f,
    private val maxPitchAbs: Float = 20f
) {
    fun shouldRunEmbedding(state: RealtimeTrackState, face: Face, nowMs: Long): Boolean {
        val area = face.boundingBox.width() * face.boundingBox.height()
        if (area < minFaceArea) return false
        if (abs(face.headEulerAngleY) > maxYawAbs) return false
        if (abs(face.headEulerAngleX) > maxPitchAbs) return false
        if (nowMs - state.lastEmbeddingAtMs < minIntervalMs) return false
        return true
    }
}
