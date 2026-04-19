package com.example.androidgeminilive.data.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

@Entity
data class FaceEmbeddingEntity(
    @Id var id: Long = 0,
    var personId: Long = 0,
    var embedding: FloatArray = FloatArray(128),
    var qualityScore: Float = 0f,
    var imagePath: String? = null,
    var createdAtMs: Long = 0
)
