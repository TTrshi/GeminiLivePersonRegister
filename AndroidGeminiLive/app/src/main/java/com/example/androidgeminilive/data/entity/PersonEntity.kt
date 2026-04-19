package com.example.androidgeminilive.data.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

@Entity
data class PersonEntity(
    @Id var id: Long = 0,
    var displayNameKanji: String? = null,
    var displayNameReading: String? = null,
    var companyName: String? = null,
    var department: String? = null,
    var title: String? = null,
    var email: String? = null,
    var phone: String? = null,
    var latestSummary: String? = null,
    var latestTopicsJson: String? = null,
    var latestInterestsJson: String? = null,
    var latestFollowUpsJson: String? = null,
    var createdAtMs: Long = 0,
    var updatedAtMs: Long = 0
)
