package com.example.androidgeminilive.data.repository

import android.graphics.BitmapFactory
import com.example.androidgeminilive.data.entity.BusinessCardEntity
import com.example.androidgeminilive.data.entity.ConversationSummaryEntity
import com.example.androidgeminilive.data.entity.FaceEmbeddingEntity
import com.example.androidgeminilive.data.entity.FaceTrackStateEntity
import com.example.androidgeminilive.data.entity.PendingIdentityEntity
import com.example.androidgeminilive.data.entity.PersonEntity
import com.example.androidgeminilive.data.model.BusinessCardFields
import com.example.androidgeminilive.data.model.PersonConversationSummary
import com.example.androidgeminilive.data.model.TrackStatus
import com.example.androidgeminilive.face.FaceEmbeddingExtractor
import com.example.androidgeminilive.util.JsonUtil
import io.objectbox.Box
import kotlin.math.max

class PersonRepository(
    private val personBox: Box<PersonEntity>,
    private val businessCardBox: Box<BusinessCardEntity>,
    private val summaryBox: Box<ConversationSummaryEntity>,
    private val pendingBox: Box<PendingIdentityEntity>,
    private val faceTrackBox: Box<FaceTrackStateEntity>,
    private val embeddingBox: Box<FaceEmbeddingEntity>,
    private val embeddingExtractor: FaceEmbeddingExtractor
) {
    fun findPersonById(personId: Long): PersonEntity? {
        if (personId <= 0L) return null
        return personBox.get(personId)
    }

    fun saveBusinessCardResult(
        pending: PendingIdentityEntity,
        fields: BusinessCardFields
    ): Long {
        val now = System.currentTimeMillis()
        val existing = pending.candidatePersonId.takeIf { it > 0L }?.let { personBox.get(it) }

        val person = if (existing == null) {
            PersonEntity(
                displayNameKanji = fields.nameKanji ?: pending.spokenName,
                displayNameReading = fields.nameReading,
                companyName = fields.companyName ?: pending.spokenCompany,
                department = fields.department ?: pending.spokenDepartment,
                title = fields.title ?: pending.spokenTitle,
                email = fields.email,
                phone = fields.phone,
                createdAtMs = now,
                updatedAtMs = now
            )
        } else {
            existing.apply {
                displayNameKanji = fields.nameKanji ?: displayNameKanji
                displayNameReading = fields.nameReading ?: displayNameReading
                companyName = fields.companyName ?: companyName
                department = fields.department ?: department
                title = fields.title ?: title
                email = fields.email ?: email
                phone = fields.phone ?: phone
                updatedAtMs = now
            }
        }

        val personId = personBox.put(person)

        businessCardBox.put(
            BusinessCardEntity(
                turnId = pending.turnId,
                personId = personId,
                nameKanji = fields.nameKanji,
                nameReading = fields.nameReading,
                companyName = fields.companyName,
                department = fields.department,
                title = fields.title,
                email = fields.email,
                phone = fields.phone,
                rawOcrText = fields.rawText,
                extractionConfidence = fields.confidence ?: 0f,
                cardImagePath = pending.latestBusinessCardImagePath,
                createdAtMs = now
            )
        )

        saveFaceEmbeddingIfPossible(personId, pending.faceImagePath)

        val faceTrackState = faceTrackBox.all.firstOrNull { it.faceTrackId == pending.faceTrackId }
        if (faceTrackState != null) {
            faceTrackState.status = TrackStatus.KNOWN_CONFIRMED.name
            faceTrackState.currentPersonCandidateId = personId
            faceTrackState.currentPersonScore = max(faceTrackState.currentPersonScore, 0.95f)
            faceTrackState.lastMatchedAtMs = now
            faceTrackBox.put(faceTrackState)
        }

        return personId
    }

    private fun saveFaceEmbeddingIfPossible(personId: Long, faceImagePath: String?) {
        if (faceImagePath.isNullOrBlank()) return
        val bitmap = BitmapFactory.decodeFile(faceImagePath) ?: return
        val embedding = embeddingExtractor.extract(bitmap)
        embeddingBox.put(
            FaceEmbeddingEntity(
                personId = personId,
                embedding = embedding,
                qualityScore = 1.0f,
                imagePath = faceImagePath,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    fun saveConversationSummary(
        personId: Long,
        turnId: String,
        summary: PersonConversationSummary,
        rawTranscript: String?
    ) {
        val now = System.currentTimeMillis()
        summaryBox.put(
            ConversationSummaryEntity(
                personId = personId,
                turnId = turnId,
                summaryText = summary.summaryText,
                topicsJson = JsonUtil.toJson(summary.topics),
                interestsJson = JsonUtil.toJson(summary.interests),
                followUpsJson = JsonUtil.toJson(summary.followUps),
                promisedActionsJson = JsonUtil.toJson(summary.promisedActions),
                notesForNextConversationJson = JsonUtil.toJson(summary.notesForNextConversation),
                rawTranscript = rawTranscript,
                createdAtMs = now
            )
        )

        val person = personBox.get(personId) ?: return
        person.latestSummary = summary.summaryText
        person.latestTopicsJson = JsonUtil.toJson(summary.topics)
        person.latestInterestsJson = JsonUtil.toJson(summary.interests)
        person.latestFollowUpsJson = JsonUtil.toJson(summary.followUps)
        person.updatedAtMs = now
        personBox.put(person)
    }

    fun deletePendingByTurnId(turnId: String) {
        val target = pendingBox.all.firstOrNull { it.turnId == turnId } ?: return
        pendingBox.remove(target)
    }

    fun findLatestBusinessCardForPerson(personId: Long): BusinessCardEntity? {
        return businessCardBox.all
            .filter { it.personId == personId }
            .maxByOrNull { it.createdAtMs }
    }
}
