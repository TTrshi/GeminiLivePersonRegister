package com.example.androidgeminilive.data.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

@Entity
data class BusinessCardEntity(
    @Id var id: Long = 0,
    var turnId: String = "",
    var personId: Long = 0,
    var nameKanji: String? = null,
    var nameReading: String? = null,
    var companyName: String? = null,
    var department: String? = null,
    var title: String? = null,
    var email: String? = null,
    var phone: String? = null,
    var rawOcrText: String? = null,
    var extractionConfidence: Float = 0f,
    var cardImagePath: String? = null,
    var createdAtMs: Long = 0
)
