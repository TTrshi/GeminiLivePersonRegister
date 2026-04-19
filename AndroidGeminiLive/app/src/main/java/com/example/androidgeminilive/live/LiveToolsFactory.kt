package com.example.androidgeminilive.live

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool

object LiveToolsFactory {

    // Gemini Live 自身が名刺画像を見てフィールドを抽出し、この関数を呼ぶ
    fun buildSaveBusinessCardDataFunction(): FunctionDeclaration {
        return FunctionDeclaration(
            name = "saveBusinessCardData",
            description = "Save extracted business card fields to the database. Call this after reading a business card image sent in this conversation.",
            parameters = mapOf(
                "turnId" to Schema.string(description = "The current introduction turn ID."),
                "nameKanji" to Schema.string(nullable = true, description = "Full name in Kanji as printed on the card."),
                "nameReading" to Schema.string(nullable = true, description = "Reading (furigana) of the name if visible on the card."),
                "companyName" to Schema.string(nullable = true, description = "Company or organization name."),
                "department" to Schema.string(nullable = true, description = "Department or division."),
                "title" to Schema.string(nullable = true, description = "Job title or position."),
                "email" to Schema.string(nullable = true, description = "Email address."),
                "phone" to Schema.string(nullable = true, description = "Phone number.")
            ),
            optionalParameters = listOf(
                "nameKanji", "nameReading", "companyName", "department", "title", "email", "phone"
            )
        )
    }

    fun buildExtractSelfIntroductionFunction(): FunctionDeclaration {
        return FunctionDeclaration(
            name = "extractSelfIntroduction",
            description = "Save the person's spoken self-introduction details for the current turn.",
            parameters = mapOf(
                "turnId" to Schema.string(description = "The current introduction turn ID."),
                "spokenName" to Schema.string(nullable = true, description = "The spoken full name, if available."),
                "company" to Schema.string(nullable = true, description = "The spoken company name, if available."),
                "department" to Schema.string(nullable = true, description = "The spoken department, if available."),
                "title" to Schema.string(nullable = true, description = "The spoken title, if available.")
            ),
            optionalParameters = listOf("spokenName", "company", "department", "title")
        )
    }

    fun buildMarkBusinessCardExchangeFunction(): FunctionDeclaration {
        return FunctionDeclaration(
            name = "markBusinessCardExchange",
            description = "Mark that a business card has been exchanged or shown for the current turn.",
            parameters = mapOf(
                "turnId" to Schema.string(description = "The current introduction turn ID.")
            ),
            optionalParameters = emptyList()
        )
    }

    fun buildTool(): Tool {
        return Tool.functionDeclarations(
            listOf(
                buildSaveBusinessCardDataFunction(),
                buildExtractSelfIntroductionFunction(),
                buildMarkBusinessCardExchangeFunction()
            )
        )
    }
}
