package com.example.androidgeminilive.util

import android.content.Context
import java.io.File

object FileUtil {
    fun saveJpegToAppFiles(
        context: Context,
        bytes: ByteArray,
        directoryName: String,
        fileName: String
    ): String {
        val dir = File(context.filesDir, directoryName)
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun readBytes(path: String): ByteArray = File(path).readBytes()
}
