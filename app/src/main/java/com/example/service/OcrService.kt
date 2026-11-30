package com.example.service

import android.graphics.Bitmap
import com.example.model.OcrLanguage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrWordBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class OcrResult(
    val fullText: String,
    val lineBoxes: List<OcrWordBox>
)

class OcrService {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeBitmap(bitmap: Bitmap, language: OcrLanguage = OcrLanguage.ENGLISH): OcrResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result: Text = suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    if (cont.isActive) cont.resume(visionText)
                }
                .addOnFailureListener { exc ->
                    if (cont.isActive) cont.resumeWithException(exc)
                }
        }
        val boxes = mutableListOf<OcrWordBox>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val rect = line.boundingBox
                if (rect != null && line.text.isNotBlank()) {
                    boxes.add(
                        OcrWordBox(
                            text = line.text,
                            left = rect.left,
                            top = rect.top,
                            right = rect.right,
                            bottom = rect.bottom
                        )
                    )
                }
            }
        }
        return OcrResult(
            fullText = result.text,
            lineBoxes = boxes
        )
    }
}
