package com.coutts.medtracker.ui.ocr

import android.content.Context
import android.net.Uri
import com.coutts.medtracker.domain.ocr.OcrTextBlock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

object FlavorOcrTextExtractor : OcrTextExtractor {
  override val isAvailable: Boolean = true

  override suspend fun extractTextBlocks(
    context: Context,
    imageUri: Uri,
  ): List<OcrTextBlock> {
    val appCtx = context.applicationContext ?: context
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    try {
      val inputImage = InputImage.fromFilePath(appCtx, imageUri)
      val visionText = awaitVisionText(recognizer, inputImage)
      return visionTextToBlocks(visionText)
    } finally {
      runCatching { recognizer.close() }
    }
  }

  private fun visionTextToBlocks(visionText: Text): List<OcrTextBlock> {
    return visionText.textBlocks
      .sortedWith(
        compareBy<Text.TextBlock>(
          { it.boundingBox?.top ?: Int.MAX_VALUE },
          { it.boundingBox?.left ?: Int.MAX_VALUE },
        ),
      )
      .mapNotNull { block ->
        val orderedLines =
          block.lines
            .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
        if (orderedLines.isEmpty()) {
          null
        } else {
          OcrTextBlock(
            lines = orderedLines,
            topY = block.boundingBox?.top ?: 0,
          )
        }
      }
  }

  private suspend fun awaitVisionText(
    recognizer: TextRecognizer,
    inputImage: InputImage,
  ): Text =
    suspendCancellableCoroutine { continuation ->
      recognizer
        .process(inputImage)
        .addOnSuccessListener { result ->
          if (continuation.isActive) {
            continuation.resume(result)
          }
        }
        .addOnFailureListener { error ->
          if (continuation.isActive) {
            continuation.resumeWithException(error)
          }
        }
        .addOnCanceledListener {
          if (continuation.isActive) {
            continuation.cancel()
          }
        }
    }
}
