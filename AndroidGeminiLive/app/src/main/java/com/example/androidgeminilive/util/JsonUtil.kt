package com.example.androidgeminilive.util

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object JsonUtil {
    val json = Json { ignoreUnknownKeys = true }

    inline fun <reified T> toJson(value: T): String = json.encodeToString(value)

    inline fun <reified T> fromJson(text: String): T = json.decodeFromString(text)
}
