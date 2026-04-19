package com.example.androidgeminilive.coordinator

import com.example.androidgeminilive.data.entity.PendingIdentityEntity
import com.example.androidgeminilive.data.model.IntroTurn
import com.example.androidgeminilive.data.model.TrackStatus
import com.example.androidgeminilive.data.store.PendingIdentityStore
import com.example.androidgeminilive.face.FaceTrackRegistry

class IntroTurnCoordinator(
    private val pendingIdentityStore: PendingIdentityStore,
    private val faceTrackRegistry: FaceTrackRegistry
) {
    @Volatile private var currentTurn: IntroTurn? = null

    @Synchronized
    fun beginIntroTurn(
        activeFaceTrackId: Int,
        nowMs: Long = System.currentTimeMillis()
    ): IntroTurn {
        val state = faceTrackRegistry.get(activeFaceTrackId)
        val turn = IntroTurn(
            turnId = "intro_$nowMs",
            startedAtMs = nowMs,
            activeFaceTrackId = activeFaceTrackId,
            initialTrackStatus = state?.status?.let { TrackStatus.valueOf(it) } ?: TrackStatus.UNKNOWN,
            initialCandidatePersonId = state?.currentPersonCandidateId?.takeIf { it > 0L }
        )

        currentTurn = turn
        pendingIdentityStore.setCurrentTurn(turn.turnId, turn.activeFaceTrackId)
        pendingIdentityStore.upsertPendingIdentity(
            PendingIdentityEntity(
                turnId = turn.turnId,
                faceTrackId = turn.activeFaceTrackId,
                candidatePersonId = turn.initialCandidatePersonId ?: 0,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )
        return turn
    }

    @Synchronized
    fun appendTranscript(text: String) {
        val turn = currentTurn ?: return
        turn.transcript = listOfNotNull(turn.transcript, text).joinToString("\n").trim()
        pendingIdentityStore.appendTranscript(turn.turnId, text)
    }

    @Synchronized
    fun attachExtractedInfo(
        spokenName: String?,
        spokenCompany: String?,
        spokenDepartment: String?,
        spokenTitle: String?
    ) {
        val turn = currentTurn ?: return
        turn.spokenName = spokenName ?: turn.spokenName
        turn.spokenCompany = spokenCompany ?: turn.spokenCompany
        turn.spokenDepartment = spokenDepartment ?: turn.spokenDepartment
        turn.spokenTitle = spokenTitle ?: turn.spokenTitle

        val pending = pendingIdentityStore.findByTurnId(turn.turnId) ?: return
        pending.spokenName = turn.spokenName
        pending.spokenCompany = turn.spokenCompany
        pending.spokenDepartment = turn.spokenDepartment
        pending.spokenTitle = turn.spokenTitle
        pending.updatedAtMs = System.currentTimeMillis()
        pendingIdentityStore.upsertPendingIdentity(pending)
    }

    @Synchronized
    fun markBusinessCardExchangeDetected() {
        val turn = currentTurn ?: return
        turn.cardExchangeDetected = true
        val pending = pendingIdentityStore.findByTurnId(turn.turnId) ?: return
        pending.cardExchangeDetected = true
        pending.updatedAtMs = System.currentTimeMillis()
        pendingIdentityStore.upsertPendingIdentity(pending)
    }

    @Synchronized
    fun getCurrentTurn(): IntroTurn? = currentTurn

    @Synchronized
    fun finishTurn(confirm: Boolean) {
        currentTurn?.confirmed = confirm
        currentTurn = null
    }
}
