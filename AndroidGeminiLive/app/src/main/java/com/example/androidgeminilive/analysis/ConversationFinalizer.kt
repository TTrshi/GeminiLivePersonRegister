package com.example.androidgeminilive.analysis

import com.example.androidgeminilive.data.entity.PersonEntity
import com.example.androidgeminilive.data.model.BusinessCardFields
import com.example.androidgeminilive.data.model.PersonConversationSummary
import com.example.androidgeminilive.data.repository.PersonRepository
import com.example.androidgeminilive.util.JsonUtil
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend

class ConversationFinalizer(
    private val personRepository: PersonRepository
) {
    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-2.5-flash"
        )
    }

    suspend fun finalizeConversation(
        personId: Long,
        turnId: String,
        transcript: String,
        knownPerson: PersonEntity?,
        card: BusinessCardFields?
    ) {
        val prompt = """
            You summarize networking/business conversations for contact management.
            Return STRICT JSON only with this schema:
            {
              "summaryText": string,
              "topics": string[],
              "interests": string[],
              "followUps": string[],
              "promisedActions": string[],
              "notesForNextConversation": string[],
              "confidence": number|null
            }

            Rules:
            - Do not invent facts.
            - Prefer business card data for official identity details.
            - Prefer transcript for interests, discussion topics, and follow-ups.
            - If unclear, omit rather than guess.

            Known person:
            - name: ${knownPerson?.displayNameKanji}
            - company: ${knownPerson?.companyName}
            - department: ${knownPerson?.department}
            - title: ${knownPerson?.title}

            Business card:
            - nameKanji: ${card?.nameKanji}
            - nameReading: ${card?.nameReading}
            - companyName: ${card?.companyName}
            - department: ${card?.department}
            - title: ${card?.title}
            - email: ${card?.email}
            - phone: ${card?.phone}

            Transcript:
            $transcript
        """.trimIndent()

        val response = model.generateContent(prompt)
        val summary = JsonUtil.fromJson<PersonConversationSummary>(response.text.orEmpty())

        personRepository.saveConversationSummary(
            personId = personId,
            turnId = turnId,
            summary = summary,
            rawTranscript = transcript
        )
    }
}
