package com.example.androidgeminilive.data.model

import android.graphics.Rect
import kotlinx.serialization.Serializable

// ============================================================
//  シリアライズ可能なモデル
// ============================================================

@Serializable
data class BusinessCardFields(
    val nameKanji: String? = null,
    val nameReading: String? = null,
    val companyName: String? = null,
    val department: String? = null,
    val title: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val confidence: Float? = null,
    val rawText: String? = null
)

@Serializable
data class PersonConversationSummary(
    val summaryText: String,
    val topics: List<String> = emptyList(),
    val interests: List<String> = emptyList(),
    val followUps: List<String> = emptyList(),
    val promisedActions: List<String> = emptyList(),
    val notesForNextConversation: List<String> = emptyList(),
    val confidence: Float? = null
)

// ============================================================
//  ドメイン Enum
// ============================================================

enum class TrackStatus {
    UNKNOWN,
    KNOWN_CANDIDATE,
    KNOWN_CONFIRMED,
    REGISTERING_NEW,
    TEMP_LOST
}

enum class IdentityState {
    UNKNOWN,
    CANDIDATE,
    CONFIRMED
}

// ============================================================
//  ドメインデータクラス
// ============================================================

data class PersonMatchCandidate(
    val personId: Long,
    val similarity: Float,
    val matchedEmbeddingId: Long? = null
)

data class TurnConversationBuffer(
    val turnId: String,
    val faceTrackId: Int,
    val personCandidateId: Long?,
    val transcriptParts: MutableList<String> = mutableListOf()
) {
    fun append(text: String) {
        if (text.isNotBlank()) transcriptParts += text
    }

    fun fullTranscript(): String = transcriptParts.joinToString("\n")
}

data class IntroTurn(
    val turnId: String,
    val startedAtMs: Long,
    val activeFaceTrackId: Int,
    val initialTrackStatus: TrackStatus,
    val initialCandidatePersonId: Long?,
    var transcript: String? = null,
    var spokenName: String? = null,
    var spokenCompany: String? = null,
    var spokenDepartment: String? = null,
    var spokenTitle: String? = null,
    var cardExchangeDetected: Boolean = false,
    var confirmed: Boolean = false
)

data class RecognitionEvent(
    val personId: Long?,
    val similarity: Float,
    val timestampMs: Long
)

data class RealtimeTrackState(
    val faceTrackId: Int,
    var lastSeenAtMs: Long = 0L,
    var lastEmbeddingAtMs: Long = 0L,
    var stableFrameCount: Int = 0,
    var lastBoundingBox: Rect? = null,
    var candidatePersonId: Long? = null,
    var candidateScore: Float = 0f,
    var confirmedPersonId: Long? = null,
    var confirmScore: Float = 0f,
    var confirmedAtMs: Long = 0L,
    val history: ArrayDeque<RecognitionEvent> = ArrayDeque()
)

data class ResolvedIdentity(
    val identityState: IdentityState,
    val personId: Long?,
    val score: Float
)
