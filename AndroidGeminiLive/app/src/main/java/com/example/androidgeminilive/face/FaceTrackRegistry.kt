package com.example.androidgeminilive.face

import android.graphics.Rect
import com.example.androidgeminilive.data.entity.FaceTrackStateEntity
import com.example.androidgeminilive.data.model.TrackStatus
import io.objectbox.Box

class FaceTrackRegistry(
    private val personMatcher: PersonMatcher,
    private val faceTrackBox: Box<FaceTrackStateEntity>
) {
    @Synchronized
    fun onFaceObserved(
        faceTrackId: Int,
        bbox: Rect,
        faceImagePath: String?,
        nowMs: Long
    ): FaceTrackStateEntity {
        val state = faceTrackBox.all.firstOrNull { it.faceTrackId == faceTrackId }
            ?: FaceTrackStateEntity(faceTrackId = faceTrackId, lastSeenAtMs = nowMs)

        state.lastSeenAtMs = nowMs
        state.bboxLeft = bbox.left
        state.bboxTop = bbox.top
        state.bboxRight = bbox.right
        state.bboxBottom = bbox.bottom
        if (faceImagePath != null) state.bestFaceImagePath = faceImagePath

        if (faceImagePath != null) {
            val top = personMatcher.findTopCandidates(faceImagePath, 1).firstOrNull()
            when {
                top == null -> {
                    state.status = TrackStatus.UNKNOWN.name
                    state.currentPersonCandidateId = 0
                    state.currentPersonScore = 0f
                }
                top.similarity >= 0.90f -> {
                    state.status = TrackStatus.KNOWN_CONFIRMED.name
                    state.currentPersonCandidateId = top.personId
                    state.currentPersonScore = top.similarity
                    state.lastMatchedAtMs = nowMs
                }
                top.similarity >= 0.75f -> {
                    state.status = TrackStatus.KNOWN_CANDIDATE.name
                    state.currentPersonCandidateId = top.personId
                    state.currentPersonScore = top.similarity
                    state.lastMatchedAtMs = nowMs
                }
                else -> {
                    state.status = TrackStatus.UNKNOWN.name
                    state.currentPersonCandidateId = 0
                    state.currentPersonScore = 0f
                }
            }
        }

        faceTrackBox.put(state)
        return state
    }

    fun get(faceTrackId: Int): FaceTrackStateEntity? {
        return faceTrackBox.all.firstOrNull { it.faceTrackId == faceTrackId }
    }

    fun getAll(): List<FaceTrackStateEntity> = faceTrackBox.all
}
