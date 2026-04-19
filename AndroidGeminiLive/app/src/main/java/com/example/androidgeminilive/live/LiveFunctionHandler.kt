package com.example.androidgeminilive.live

import com.example.androidgeminilive.data.model.BusinessCardFields
import com.example.androidgeminilive.data.repository.PersonRepository
import com.example.androidgeminilive.data.store.PendingIdentityStore
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// BusinessCardAnalyzer への依存を排除。
// OCR は Gemini Live 自身が名刺画像を見て行い、saveBusinessCardData として結果を渡す。
class LiveFunctionHandler(
    private val pendingStore: PendingIdentityStore,
    private val personRepository: PersonRepository
) {
    fun handle(functionCall: FunctionCallPart): FunctionResponsePart {
        return when (functionCall.name) {
            "saveBusinessCardData" -> runBlocking { handleSaveBusinessCardData(functionCall) }
            "extractSelfIntroduction" -> runBlocking { handleExtractSelfIntroduction(functionCall) }
            "markBusinessCardExchange" -> runBlocking { handleMarkBusinessCardExchange(functionCall) }
            else -> error(functionCall, "Unknown function")
        }
    }

    // Gemini Live が名刺画像を読み取って抽出したフィールドを受け取り、DBへ保存する
    private suspend fun handleSaveBusinessCardData(functionCall: FunctionCallPart): FunctionResponsePart {
        val turnId = functionCall.args["turnId"]?.toString()?.trim('"')?.takeIf { it.isNotBlank() }
            ?: pendingStore.getCurrentTurnId()
            ?: return error(functionCall, "turnId not found")

        val pending = pendingStore.findByTurnId(turnId)
            ?: return error(functionCall, "pending identity not found")

        // null または文字列 "null" を除外するヘルパー
        fun arg(key: String): String? =
            functionCall.args[key]?.toString()?.trim('"')
                ?.takeIf { it.isNotBlank() && it.lowercase() != "null" }

        val fields = BusinessCardFields(
            nameKanji = arg("nameKanji"),
            nameReading = arg("nameReading"),
            companyName = arg("companyName"),
            department = arg("department"),
            title = arg("title"),
            email = arg("email"),
            phone = arg("phone")
        )

        return try {
            val personId = personRepository.saveBusinessCardResult(pending, fields)
            FunctionResponsePart(
                name = functionCall.name,
                response = buildJsonObject {
                    put("success", true)
                    put("turnId", pending.turnId)
                    put("faceTrackId", pending.faceTrackId)
                    put("personId", personId)
                    put("nameKanji", fields.nameKanji)
                    put("companyName", fields.companyName)
                },
                id = functionCall.id
            )
        } catch (e: Throwable) {
            error(functionCall, "Save failed: ${e.message}")
        }
    }

    private suspend fun handleExtractSelfIntroduction(functionCall: FunctionCallPart): FunctionResponsePart {
        val turnId = functionCall.args["turnId"]?.toString()?.trim('"')?.takeIf { it.isNotBlank() }
            ?: pendingStore.getCurrentTurnId()
            ?: return error(functionCall, "turnId not found")

        val pending = pendingStore.findByTurnId(turnId)
            ?: return error(functionCall, "pending identity not found")

        pending.spokenName = functionCall.args["spokenName"]?.toString()?.trim('"') ?: pending.spokenName
        pending.spokenCompany = functionCall.args["company"]?.toString()?.trim('"') ?: pending.spokenCompany
        pending.spokenDepartment = functionCall.args["department"]?.toString()?.trim('"') ?: pending.spokenDepartment
        pending.spokenTitle = functionCall.args["title"]?.toString()?.trim('"') ?: pending.spokenTitle
        pending.updatedAtMs = System.currentTimeMillis()
        pendingStore.upsertPendingIdentity(pending)

        return FunctionResponsePart(
            name = functionCall.name,
            response = buildJsonObject {
                put("success", true)
                put("turnId", turnId)
                put("faceTrackId", pending.faceTrackId)
            },
            id = functionCall.id
        )
    }

    private suspend fun handleMarkBusinessCardExchange(functionCall: FunctionCallPart): FunctionResponsePart {
        val turnId = functionCall.args["turnId"]?.toString()?.trim('"')?.takeIf { it.isNotBlank() }
            ?: pendingStore.getCurrentTurnId()
            ?: return error(functionCall, "turnId not found")

        val pending = pendingStore.findByTurnId(turnId)
            ?: return error(functionCall, "pending identity not found")

        pending.cardExchangeDetected = true
        pending.updatedAtMs = System.currentTimeMillis()
        pendingStore.upsertPendingIdentity(pending)

        return FunctionResponsePart(
            name = functionCall.name,
            response = buildJsonObject {
                put("success", true)
                put("turnId", turnId)
                put("faceTrackId", pending.faceTrackId)
            },
            id = functionCall.id
        )
    }

    private fun error(functionCall: FunctionCallPart, reason: String): FunctionResponsePart {
        return FunctionResponsePart(
            name = functionCall.name,
            response = buildJsonObject {
                put("success", false)
                put("reason", reason)
            },
            id = functionCall.id
        )
    }
}
