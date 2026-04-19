package com.example.androidgeminilive.camera

import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.androidgeminilive.face.RealtimeRecognitionPipeline
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetector

class RealtimeFaceAnalyzer(
    private val detector: FaceDetector,
    private val pipeline: RealtimeRecognitionPipeline
) : ImageAnalysis.Analyzer {

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                pipeline.onFacesDetected(
                    imageProxy = imageProxy,
                    faces = faces,
                    frameTimestampMs = System.currentTimeMillis()
                )
            }
            .addOnFailureListener { /* 無視 */ }
            .addOnCompleteListener { imageProxy.close() }
    }
}
