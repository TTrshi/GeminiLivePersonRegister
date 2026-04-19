package com.example.androidgeminilive.face

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.camera.core.ImageProxy
import com.example.androidgeminilive.data.model.IdentityState
import com.example.androidgeminilive.data.model.RealtimeTrackState
import com.example.androidgeminilive.data.model.RecognitionEvent
import com.example.androidgeminilive.util.BitmapUtil
import com.example.androidgeminilive.util.FileUtil
import com.example.androidgeminilive.util.toBitmap
import com.google.mlkit.vision.face.Face

class RealtimeRecognitionPipeline(
    private val appContext: Context,
    private val matcher: PersonMatcher,
    private val gate: RecognitionGate,
    private val resolver: TemporalIdentityResolver,
    private val hysteresis: IdentityHysteresis
) {
    private val trackStates = LinkedHashMap<Int, RealtimeTrackState>()

    fun onFacesDetected(imageProxy: ImageProxy, faces: List<Face>, frameTimestampMs: Long) {
        for (face in faces) {
            val trackId = face.trackingId ?: continue
            val state = trackStates.getOrPut(trackId) { RealtimeTrackState(faceTrackId = trackId) }

            state.lastSeenAtMs = frameTimestampMs
            state.lastBoundingBox = face.boundingBox
            state.stableFrameCount += 1

            if (!gate.shouldRunEmbedding(state, face, frameTimestampMs)) continue

            val faceBitmap = cropFaceBitmap(imageProxy, face.boundingBox) ?: continue

            val imagePath = FileUtil.saveJpegToAppFiles(
                context = appContext,
                bytes = BitmapUtil.bitmapToJpeg(faceBitmap, 90),
                directoryName = "face_cache",
                fileName = "track_${trackId}_$frameTimestampMs.jpg"
            )

            state.lastEmbeddingAtMs = frameTimestampMs

            val top = matcher.findTopCandidates(imagePath, 1).firstOrNull()
            state.history.addLast(
                RecognitionEvent(
                    personId = top?.personId,
                    similarity = top?.similarity ?: 0f,
                    timestampMs = frameTimestampMs
                )
            )
            while (state.history.size > 10) state.history.removeFirst()

            val resolved = resolver.resolve(state, frameTimestampMs)
            when (resolved.identityState) {
                IdentityState.CONFIRMED -> {
                    if (hysteresis.shouldSwitch(
                            currentPersonId = state.confirmedPersonId,
                            currentScore = state.confirmScore,
                            newPersonId = resolved.personId,
                            newScore = resolved.score,
                            confirmedAtMs = state.confirmedAtMs,
                            nowMs = frameTimestampMs
                        )
                    ) {
                        state.confirmedPersonId = resolved.personId
                        state.confirmScore = resolved.score
                        state.confirmedAtMs = frameTimestampMs
                    }
                }
                IdentityState.CANDIDATE -> {
                    state.candidatePersonId = resolved.personId
                    state.candidateScore = resolved.score
                }
                IdentityState.UNKNOWN -> Unit
            }
        }

        evictStale(frameTimestampMs)
    }

    fun getState(faceTrackId: Int): RealtimeTrackState? = trackStates[faceTrackId]
    fun getAllStates(): List<RealtimeTrackState> = trackStates.values.toList()

    private fun evictStale(nowMs: Long) {
        val iter = trackStates.iterator()
        while (iter.hasNext()) {
            if (nowMs - iter.next().value.lastSeenAtMs > 2_000L) iter.remove()
        }
    }

    private fun cropFaceBitmap(imageProxy: ImageProxy, box: Rect): Bitmap? {
        val bitmap = imageProxy.toBitmap() ?: return null
        val left = box.left.coerceAtLeast(0)
        val top = box.top.coerceAtLeast(0)
        val right = box.right.coerceAtMost(bitmap.width)
        val bottom = box.bottom.coerceAtMost(bitmap.height)
        val width = (right - left).coerceAtLeast(1)
        val height = (bottom - top).coerceAtLeast(1)
        return try {
            Bitmap.createBitmap(bitmap, left, top, width, height)
        } catch (_: Throwable) {
            null
        }
    }
}
