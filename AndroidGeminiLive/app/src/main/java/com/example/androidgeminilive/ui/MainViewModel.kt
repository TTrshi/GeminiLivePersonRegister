package com.example.androidgeminilive.ui

import android.app.Application
import android.content.Context
import androidx.camera.core.ImageAnalysis
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.androidgeminilive.ServiceLocator
import com.example.androidgeminilive.camera.FaceDetectorFactory
import com.example.androidgeminilive.camera.RealtimeFaceAnalyzer
import com.example.androidgeminilive.coordinator.BusinessIntroductionOrchestrator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class MainUiState(
    val isConnected: Boolean = false,
    val isConversationActive: Boolean = false,
    val statusText: String = "待機中",
    val inputTranscript: String = "",
    val activeFaceTrackId: Int? = null,
    val error: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState

    val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private val orchestrator: BusinessIntroductionOrchestrator =
        ServiceLocator.createOrchestrator()

    private val pipeline = ServiceLocator.createRealtimeRecognitionPipeline()

    val faceAnalyzer: RealtimeFaceAnalyzer by lazy {
        RealtimeFaceAnalyzer(
            detector = FaceDetectorFactory().create(),
            pipeline = pipeline
        )
    }

    val imageAnalysis: ImageAnalysis by lazy {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(cameraExecutor, faceAnalyzer) }
    }

    fun connectLive() {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(statusText = "Gemini Live に接続中...")
                orchestrator.connectLive()
                _uiState.value = _uiState.value.copy(isConnected = true, statusText = "接続済み")
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "接続エラー: ${e.message}")
            }
        }
    }

    @androidx.annotation.RequiresPermission(android.Manifest.permission.RECORD_AUDIO)
    fun startConversation() {
        if (!_uiState.value.isConnected) return
        orchestrator.startLiveConversation()
        _uiState.value = _uiState.value.copy(isConversationActive = true, statusText = "会話中")
    }

    fun beginIntroductionForCurrentFace() {
        val trackId = pipeline.getAllStates().firstOrNull()?.faceTrackId ?: return
        _uiState.value = _uiState.value.copy(activeFaceTrackId = trackId)
        orchestrator.beginIntroductionForFaceTrack(trackId)
        _uiState.value = _uiState.value.copy(statusText = "自己紹介ターン開始 (trackId=$trackId)")
    }

    fun finishConversation() {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(statusText = "会話を要約中...")
                orchestrator.finishConversationAndSummarize()
                _uiState.value = _uiState.value.copy(
                    isConversationActive = false,
                    statusText = "保存完了",
                    inputTranscript = ""
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "要約エラー: ${e.message}")
            }
        }
    }

    fun stopConversation() {
        orchestrator.stopLiveConversation()
        _uiState.value = _uiState.value.copy(isConversationActive = false, statusText = "停止中")
    }

    fun dismissError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        super.onCleared()
        orchestrator.closeLive()
        cameraExecutor.shutdown()
    }
}
