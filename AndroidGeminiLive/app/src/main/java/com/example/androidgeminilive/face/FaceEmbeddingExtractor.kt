package com.example.androidgeminilive.face

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class FaceEmbeddingExtractor(
    context: Context,
    modelAssetName: String = "mobile_face_net.tflite"
) {
    private val interpreter: Interpreter

    init {
        val modelBytes = context.assets.open(modelAssetName).readBytes()
        val modelBuffer = ByteBuffer.allocateDirect(modelBytes.size).apply {
            order(ByteOrder.nativeOrder())
            put(modelBytes)
            rewind()
        }
        val options = Interpreter.Options().apply {
            numThreads = 2
        }
        interpreter = Interpreter(modelBuffer, options)
    }

    fun extract(faceBitmap: Bitmap): FloatArray {
        val input = preprocess(faceBitmap)
        val output = Array(1) { FloatArray(128) }
        interpreter.run(input, output)
        return l2Normalize(output[0])
    }

    private fun preprocess(bitmap: Bitmap): Array<Array<Array<FloatArray>>> {
        val resized = Bitmap.createScaledBitmap(bitmap, 112, 112, true)
        val input = Array(1) { Array(112) { Array(112) { FloatArray(3) } } }
        for (y in 0 until 112) {
            for (x in 0 until 112) {
                val pixel = resized.getPixel(x, y)
                input[0][y][x][0] = (((pixel shr 16) and 0xFF) - 127.5f) / 128f
                input[0][y][x][1] = (((pixel shr 8) and 0xFF) - 127.5f) / 128f
                input[0][y][x][2] = ((pixel and 0xFF) - 127.5f) / 128f
            }
        }
        return input
    }

    private fun l2Normalize(v: FloatArray): FloatArray {
        var sum = 0f
        for (x in v) sum += x * x
        val norm = sqrt(sum).coerceAtLeast(1e-6f)
        return FloatArray(v.size) { i -> v[i] / norm }
    }
}
