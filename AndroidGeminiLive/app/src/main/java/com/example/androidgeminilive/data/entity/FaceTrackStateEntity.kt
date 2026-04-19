package com.example.androidgeminilive.data.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

@Entity
data class FaceTrackStateEntity(
    @Id var id: Long = 0,
    var faceTrackId: Int = -1,
    var status: String = "UNKNOWN",
    var currentPersonCandidateId: Long = 0,
    var currentPersonScore: Float = 0f,
    var lastMatchedAtMs: Long = 0,
    var lastSeenAtMs: Long = 0,
    var bboxLeft: Int = 0,
    var bboxTop: Int = 0,
    var bboxRight: Int = 0,
    var bboxBottom: Int = 0,
    var bestFaceImagePath: String? = null,
    var introTurnId: String? = null,
    var pendingRegistrationId: String? = null
)
