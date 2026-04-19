package com.example.androidgeminilive.data.store

import com.example.androidgeminilive.data.entity.PendingIdentityEntity
import io.objectbox.Box

interface PendingIdentityStore {
    fun getCurrentTurnId(): String?
    fun getCurrentFaceTrackId(): Int?
    fun findByTurnId(turnId: String): PendingIdentityEntity?
    fun upsertPendingIdentity(identity: PendingIdentityEntity)
    fun attachBusinessCardImage(turnId: String, imagePath: String)
    fun setCurrentTurn(turnId: String, faceTrackId: Int)
    fun appendTranscript(turnId: String, text: String)
}

class ObjectBoxPendingIdentityStore(
    private val pendingBox: Box<PendingIdentityEntity>
) : PendingIdentityStore {

    @Volatile private var currentTurnId: String? = null
    @Volatile private var currentFaceTrackId: Int? = null

    override fun getCurrentTurnId(): String? = currentTurnId
    override fun getCurrentFaceTrackId(): Int? = currentFaceTrackId

    override fun setCurrentTurn(turnId: String, faceTrackId: Int) {
        currentTurnId = turnId
        currentFaceTrackId = faceTrackId
    }

    override fun findByTurnId(turnId: String): PendingIdentityEntity? {
        return pendingBox.all.firstOrNull { it.turnId == turnId }
    }

    override fun upsertPendingIdentity(identity: PendingIdentityEntity) {
        val now = System.currentTimeMillis()
        identity.updatedAtMs = now
        if (identity.createdAtMs == 0L) identity.createdAtMs = now
        pendingBox.put(identity)
        currentTurnId = identity.turnId
        currentFaceTrackId = identity.faceTrackId
    }

    override fun attachBusinessCardImage(turnId: String, imagePath: String) {
        val entity = findByTurnId(turnId) ?: return
        entity.latestBusinessCardImagePath = imagePath
        entity.cardExchangeDetected = true
        entity.updatedAtMs = System.currentTimeMillis()
        pendingBox.put(entity)
    }

    override fun appendTranscript(turnId: String, text: String) {
        val entity = findByTurnId(turnId) ?: return
        entity.transcript = listOfNotNull(entity.transcript, text)
            .joinToString(separator = "\n")
            .trim()
        entity.updatedAtMs = System.currentTimeMillis()
        pendingBox.put(entity)
    }
}
