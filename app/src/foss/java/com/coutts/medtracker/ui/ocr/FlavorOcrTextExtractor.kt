package com.coutts.medtracker.ui.ocr

import android.content.Context
import android.net.Uri
import com.coutts.medtracker.domain.ocr.OcrTextBlock

/**
 * Pure FOSS no-op OCR stub with zero Google ML Kit or native C++ `.so` dependencies.
 */
object FlavorOcrTextExtractor : OcrTextExtractor {
  override val isAvailable: Boolean = false

  override suspend fun extractTextBlocks(
    context: Context,
    imageUri: Uri,
  ): List<OcrTextBlock> {
    throw UnsupportedOperationException("OCR label scanning is not bundled in the FOSS edition.")
  }
}
