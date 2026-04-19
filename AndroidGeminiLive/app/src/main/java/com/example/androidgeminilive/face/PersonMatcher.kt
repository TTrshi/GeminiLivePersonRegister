package com.example.androidgeminilive.face

import android.graphics.BitmapFactory
import com.example.androidgeminilive.data.entity.FaceEmbeddingEntity
import com.example.androidgeminilive.data.model.PersonMatchCandidate
import io.objectbox.Box

interface PersonMatcher {
    fun findTopCandidates(faceImagePath: String, limit: Int = 3): List<PersonMatchCandidate>
}

class ObjectBoxPersonMatcher(
    private val embeddingBox: Box<FaceEmbeddingEntity>,
    private val extractor: FaceEmbeddingExtractor
) : PersonMatcher {

    override fun findTopCandidates(faceImagePath: String, limit: Int): List<PersonMatchCandidate> {
        val bitmap = BitmapFactory.decodeFile(faceImagePath) ?: return emptyList()
        val queryEmbedding = extractor.extract(bitmap)
        val allEmbeddings = embeddingBox.all
        if (allEmbeddings.isEmpty()) return emptyList()

        val grouped = allEmbeddings.groupBy { it.personId }
        val candidates = grouped.mapNotNull { (personId, embeddings) ->
            val best = embeddings.maxByOrNull {
                FaceSimilarity.cosine(queryEmbedding, it.embedding)
            } ?: return@mapNotNull null
            PersonMatchCandidate(
                personId = personId,
                similarity = FaceSimilarity.cosine(queryEmbedding, best.embedding),
                matchedEmbeddingId = best.id
            )
        }

        return candidates.sortedByDescending { it.similarity }.take(limit)
    }
}
