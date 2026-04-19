package com.example.androidgeminilive.live

import android.Manifest
import androidx.annotation.RequiresPermission
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig

class BusinessCardLiveController(
    private val functionHandler: LiveFunctionHandler
) {
    private val liveModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = "gemini-2.5-flash-native-audio-preview-12-2025",
            generationConfig = liveGenerationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
            },
            tools = listOf(LiveToolsFactory.buildTool()),
            systemInstruction = content {
                text(
                    """
                    あなたは自己紹介および名刺交換をサポートします。

                    相手が自己紹介をした場合は、話された内容を引数にして extractSelfIntroduction を呼んでください。

                    名刺の画像が送られてきた場合:
                    1. markBusinessCardExchange を呼んで名刺交換を記録する。
                    2. 名刺に記載されているすべてのテキストを丁寧に読み取る。
                    3. 抽出したフィールドを引数にして saveBusinessCardData を呼ぶ。
                       - 名刺にはっきり記載されているフィールドのみ入力する。
                       - 不明瞭または記載のないフィールドは省略（含めない）する。
                       - 日本語テキストは印刷されたとおりそのまま保持する。
                       - 値を推測・補完してはいけない。

                    保存後、抽出した情報をユーザーに確認し、修正が必要かどうか尋ねてください。
                    """.trimIndent()
                )
            }
        )
    }

    private var session: LiveSession? = null

    suspend fun connect() {
        session = liveModel.connect()
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startConversation(
        onInputTranscript: ((String) -> Unit)? = null,
        onOutputTranscript: ((String) -> Unit)? = null
    ) {
        val s = requireNotNull(session) { "connect() を先に呼んでください" }
        s.startAudioConversation(
            functionCallHandler = { functionCall ->
                functionHandler.handle(functionCall)
            },
            transcriptHandler = { inputTranscript, outputTranscript ->
                inputTranscript.text?.takeIf { it.isNotBlank() }?.let { onInputTranscript?.invoke(it) }
                outputTranscript.text?.takeIf { it.isNotBlank() }?.let { onOutputTranscript?.invoke(it) }
            },
            enableInterruptions = true
        )
    }

    fun sendText(text: String) {
        session?.send(text)
    }

    // 名刺画像をLiveセッションへ直接送信し、Gemini Live 自身にOCRさせる
    fun sendBusinessCardImageForOcr(turnId: String, faceTrackId: Int, imageBytes: ByteArray) {
        session?.send(
            content {
                text(
                    """
                    名刺画像を送ります。
                    この画像を読み取り、次の手順で処理してください:
                    1. markBusinessCardExchange を呼ぶ (turnId: $turnId)
                    2. 名刺に記載されている情報を正確に読み取る
                    3. saveBusinessCardData を呼ぶ (turnId: $turnId, faceTrackId: $faceTrackId)
                    読み取れない項目は省略してください。文字を推測・補完しないでください。
                    """.trimIndent()
                )
                inlineData("image/jpeg", imageBytes)
            }
        )
    }

    fun notifyCurrentTurn(turnId: String, faceTrackId: Int, candidatePersonId: Long?) {
        session?.send(
            """
            現在のターン情報:
            - turnId: $turnId
            - faceTrackId: $faceTrackId
            - candidatePersonId: ${candidatePersonId ?: "null"}

            相手が自己紹介した場合は extractSelfIntroduction を呼んでください。
            名刺画像が送られてきた場合は読み取って saveBusinessCardData を呼んでください。
            """.trimIndent()
        )
    }

    fun stopConversation() {
        session?.stopAudioConversation()
    }

    fun close() {
        session?.close()
        session = null
    }
}
