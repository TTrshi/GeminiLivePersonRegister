package com.example.androidgeminilive.coordinator

import android.Manifest
import android.content.Context
import androidx.annotation.RequiresPermission
import com.example.androidgeminilive.analysis.ConversationFinalizer
import com.example.androidgeminilive.data.model.BusinessCardFields
import com.example.androidgeminilive.data.model.TrackStatus
import com.example.androidgeminilive.data.model.TurnConversationBuffer
import com.example.androidgeminilive.data.repository.PersonRepository
import com.example.androidgeminilive.data.store.PendingIdentityStore
import com.example.androidgeminilive.live.BusinessCardLiveController
import com.example.androidgeminilive.util.FileUtil

class BusinessIntroductionOrchestrator(
    private val context: Context,
    private val pendingStore: PendingIdentityStore,
    private val repository: PersonRepository,
    private val introTurnCoordinator: IntroTurnCoordinator,
    private val liveController: BusinessCardLiveController,
    private val conversationFinalizer: ConversationFinalizer
) {
    private val transcriptBuffers = linkedMapOf<String, TurnConversationBuffer>()

    suspend fun connectLive() {
        liveController.connect()
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startLiveConversation() {
        liveController.startConversation(
            onInputTranscript = { text ->
                val turnId = pendingStore.getCurrentTurnId()
                if (turnId != null) {
                    pendingStore.appendTranscript(turnId, text)
                    transcriptBuffers[turnId]?.append(text)
                    introTurnCoordinator.appendTranscript(text)
                }
            },
            onOutputTranscript = { /* 不要なら無視 */ }
        )
    }

    fun beginIntroductionForFaceTrack(activeFaceTrackId: Int) {
        val turn = introTurnCoordinator.beginIntroTurn(activeFaceTrackId)
        transcriptBuffers[turn.turnId] = TurnConversationBuffer(
            turnId = turn.turnId,
            faceTrackId = turn.activeFaceTrackId,
            personCandidateId = turn.initialCandidatePersonId
        )

        liveController.notifyCurrentTurn(
            turnId = turn.turnId,
            faceTrackId = turn.activeFaceTrackId,
            candidatePersonId = turn.initialCandidatePersonId
        )

        when (turn.initialTrackStatus) {
            TrackStatus.KNOWN_CONFIRMED ->
                liveController.sendText("以前お会いした方の可能性があります。違っていればお名前とご所属をお願いします。")
            TrackStatus.KNOWN_CANDIDATE ->
                liveController.sendText("お名前とご所属を確認させてください。")
            else ->
                liveController.sendText("はじめまして。お名前とご所属をお願いします。")
        }
    }

    // 名刺画像を保存し、Gemini Live セッションへ直接送信してOCRを依頼する
    fun onBusinessCardCaptured(turnId: String, jpegBytes: ByteArray) {
        val path = FileUtil.saveJpegToAppFiles(
            context = context,
            bytes = jpegBytes,
            directoryName = "business_cards",
            fileName = "$turnId.jpg"
        )
        pendingStore.attachBusinessCardImage(turnId, path)

        val pending = pendingStore.findByTurnId(turnId) ?: return
        liveController.sendBusinessCardImageForOcr(
            turnId = pending.turnId,
            faceTrackId = pending.faceTrackId,
            imageBytes = jpegBytes
        )
    }

    suspend fun finishConversationAndSummarize() {
        val turnId = pendingStore.getCurrentTurnId() ?: return
        val pending = pendingStore.findByTurnId(turnId) ?: return

        val personId = when {
            pending.candidatePersonId > 0L -> pending.candidatePersonId
            else -> repository.saveBusinessCardResult(
                pending = pending,
                fields = BusinessCardFields(
                    nameKanji = pending.spokenName,
                    companyName = pending.spokenCompany,
                    department = pending.spokenDepartment,
                    title = pending.spokenTitle
                )
            )
        }

        val knownPerson = repository.findPersonById(personId)
        val latestCard = repository.findLatestBusinessCardForPerson(personId)
        val cardFields = latestCard?.let {
            BusinessCardFields(
                nameKanji = it.nameKanji,
                nameReading = it.nameReading,
                companyName = it.companyName,
                department = it.department,
                title = it.title,
                email = it.email,
                phone = it.phone,
                confidence = it.extractionConfidence,
                rawText = it.rawOcrText
            )
        }

        val transcript = transcriptBuffers[turnId]?.fullTranscript() ?: pending.transcript.orEmpty()

        conversationFinalizer.finalizeConversation(
            personId = personId,
            turnId = turnId,
            transcript = transcript,
            knownPerson = knownPerson,
            card = cardFields
        )

        repository.deletePendingByTurnId(turnId)
        transcriptBuffers.remove(turnId)
        introTurnCoordinator.finishTurn(confirm = true)
    }

    fun stopLiveConversation() {
        liveController.stopConversation()
    }

    fun closeLive() {
        liveController.close()
    }
}
