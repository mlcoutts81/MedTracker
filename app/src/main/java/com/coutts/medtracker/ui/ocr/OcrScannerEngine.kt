package com.coutts.medtracker.ui.ocr

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.domain.ocr.PrescriptionOcrParser
import com.coutts.medtracker.domain.ocr.PrescriptionScanParseResult
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TempCameraCaptureTarget(
  val file: File,
  val contentUri: Uri,
)

/**
 * 100% offline OCR execution helper delegating to [FlavorOcrTextExtractor] with strict ephemeral
 * cache cleanup. Temporary camera captures live exclusively in `cacheDir/ocr_captures/` and are
 * deleted in a `finally {}` block the instant text recognition finishes.
 */
object OcrScannerEngine {

  private const val OCR_CACHE_SUBDIR = "ocr_captures"

  val isAvailable: Boolean
    get() = BuildConfig.HAS_OCR_SCANNER && FlavorOcrTextExtractor.isAvailable

  fun createTempCameraCaptureTarget(context: Context): TempCameraCaptureTarget {
    val captureDir = File(context.cacheDir, OCR_CACHE_SUBDIR).apply { mkdirs() }
    sweepOcrCacheDirectory(context)
    val prefix = if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "supplement_scan_" else "prescription_scan_"
    val tempFile = File.createTempFile(prefix, ".jpg", captureDir)
    val authority = "${BuildConfig.APPLICATION_ID}.ocr.fileprovider"
    val uri = FileProvider.getUriForFile(context, authority, tempFile)
    return TempCameraCaptureTarget(file = tempFile, contentUri = uri)
  }

  fun deleteTempCaptureSafe(file: File?) {
    runCatching {
      if (file != null && file.exists()) {
        file.delete()
      }
    }
  }

  fun sweepOcrCacheDirectory(context: Context) {
    runCatching {
      val captureDir = File(context.cacheDir, OCR_CACHE_SUBDIR)
      captureDir.listFiles()?.forEach { file ->
        runCatching { file.delete() }
      }
    }
  }

  suspend fun processImageUriAndCleanup(
    context: Context,
    imageUri: Uri,
    tempCaptureFileToDelete: File? = null,
  ): Result<PrescriptionScanParseResult> =
    withContext(Dispatchers.IO) {
      val appCtx = context.applicationContext ?: context
      try {
        runCatching {
          check(isAvailable) { "Offline OCR scanner is not available in this build." }
          val blocks = FlavorOcrTextExtractor.extractTextBlocks(appCtx, imageUri)
          val activeRegion = ThemePreferencesRepository.peekOrReadAppRegion(appCtx)
          PrescriptionOcrParser.parseBlocks(
            blocks = blocks,
            region = activeRegion,
            isSupplementFlavor = BuildConfig.IS_SUPPLEMENT_FLAVOR,
          )
        }
      } finally {
        deleteTempCaptureSafe(tempCaptureFileToDelete)
        if (tempCaptureFileToDelete != null) {
          sweepOcrCacheDirectory(appCtx)
        }
      }
    }
}
