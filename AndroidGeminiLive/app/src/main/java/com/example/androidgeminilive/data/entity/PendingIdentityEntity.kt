package com.example.androidgeminilive.data.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

@Entity
data class PendingIdentityEntity(
    @Id var id: Long = 0,
    var turnId: String = "",
    var faceTrackId: Int = -1,
    var candidatePersonId: Long = 0,
    var spokenName: String? = null,
    var spokenCompany: String? = null,
    var spokenDepartment: String? = null,
    var spokenTitle: String? = null,
    var transcript: String? = null,
    var faceImagePath: String? = null,
    var cardExchangeDetected: Boolean = false,
    var latestBusinessCardImagePath: String? = null,
    var createdAtMs: Long = 0,
    var updatedAtMs: Long = 0
)
