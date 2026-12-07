package com.coutts.medtracker.ui.ocr

import android.content.Context
import android.net.Uri
import com.coutts.medtracker.domain.ocr.OcrTextBlock

/**
 * Flavor-abstracted offline OCR text extractor so `full` and `play` use bundled on-device
 * Google ML Kit Text Recognition while `foss` compiles with zero proprietary ML Kit or C++ `.so`
 * dependencies.
 */
interface OcrTextExtractor {
  val isAvailable: Boolean

  suspend fun extractTextBlocks(
    context: Context,
    imageUri: Uri,
  ): List<OcrTextBlock>
}
