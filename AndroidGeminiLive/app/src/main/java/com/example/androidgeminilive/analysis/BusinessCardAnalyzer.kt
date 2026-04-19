package com.example.androidgeminilive.analysis

import com.example.androidgeminilive.data.model.BusinessCardFields
import com.example.androidgeminilive.util.FileUtil
import com.example.androidgeminilive.util.JsonUtil
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content

class BusinessCardAnalyzer {
    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-2.5-flash"
        )
    }

    suspend fun extractFromFile(cardImagePath: String): BusinessCardFields {
        val bytes = FileUtil.readBytes(cardImagePath)

        val prompt = """
            Extract business card information from this image.
            Return STRICT JSON only with these keys:
            {
              "nameKanji": string|null,
              "nameReading": string|null,
              "companyName": string|null,
              "department": string|null,
              "title": string|null,
              "email": string|null,
              "phone": string|null,
              "confidence": number|null,
              "rawText": string|null
            }
            Rules:
            - Do not invent values.
            - If unclear, return null.
            - Preserve Japanese text exactly if visible.
            - If the reading/furigana is not visible, return null.
        """.trimIndent()

        val response = model.generateContent(
            content {
                text(prompt)
                inlineData("image/jpeg", bytes)
            }
        )

        return JsonUtil.fromJson(response.text?.trim().orEmpty())
    }
}
