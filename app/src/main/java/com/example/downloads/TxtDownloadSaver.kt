package com.example.downloads

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.File
import java.io.IOException

sealed interface SaveTxtResult {
  data class Success(val displayName: String, val uri: Uri?) : SaveTxtResult

  data object NeedsLegacyStoragePermission : SaveTxtResult

  data class Failure(val displayName: String, val message: String) : SaveTxtResult
}

object TxtDownloadSaver {

  fun sanitizeTxtFileName(rawName: String?): String {
    val cleaned =
      (rawName ?: "")
        .trim()
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim('.')
    if (cleaned.isEmpty()) return "configs.txt"
    return if (cleaned.endsWith(".txt", ignoreCase = true)) cleaned else "$cleaned.txt"
  }

  fun saveToDownloads(context: Context, rawFileName: String?, content: String): SaveTxtResult {
    val fileName = sanitizeTxtFileName(rawFileName)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      saveViaMediaStore(context, fileName, content)
    } else {
      saveLegacyDownloads(context, fileName, content)
    }
  }

  private fun saveViaMediaStore(
    context: Context,
    fileName: String,
    content: String,
  ): SaveTxtResult {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return SaveTxtResult.Failure(fileName, "MediaStore.Downloads requires API 29+")
    }
    val resolver = context.contentResolver
    val values =
      ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
      }

    val uri =
      resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: return SaveTxtResult.Failure(fileName, "Could not create MediaStore entry")

    return try {
      resolver.openOutputStream(uri)?.use { out ->
        out.write(content.toByteArray(Charsets.UTF_8))
        out.flush()
      } ?: throw IOException("Could not open output stream")

      val completedValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
      resolver.update(uri, completedValues, null, null)
      SaveTxtResult.Success(displayName = fileName, uri = uri)
    } catch (e: Exception) {
      runCatching { resolver.delete(uri, null, null) }
      SaveTxtResult.Failure(fileName, e.localizedMessage ?: "Write error")
    }
  }

  @Suppress("DEPRECATION")
  private fun saveLegacyDownloads(
    context: Context,
    fileName: String,
    content: String,
  ): SaveTxtResult {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) {
      return SaveTxtResult.NeedsLegacyStoragePermission
    }

    return try {
      val downloadsDir =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
        return SaveTxtResult.Failure(fileName, "Could not access Downloads directory")
      }
      val targetFile = uniqueTargetFile(downloadsDir, fileName)
      targetFile.writeText(content, Charsets.UTF_8)
      MediaScannerConnection.scanFile(
        context,
        arrayOf(targetFile.absolutePath),
        arrayOf("text/plain"),
        null,
      )
      SaveTxtResult.Success(displayName = targetFile.name, uri = null)
    } catch (e: Exception) {
      SaveTxtResult.Failure(fileName, e.localizedMessage ?: "Write error")
    }
  }

  private fun uniqueTargetFile(dir: File, fileName: String): File {
    val initial = File(dir, fileName)
    if (!initial.exists()) return initial
    val dotIdx = fileName.lastIndexOf('.')
    val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
    val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
    var counter = 1
    while (true) {
      val candidate = File(dir, "$base ($counter)$ext")
      if (!candidate.exists()) return candidate
      counter++
    }
  }
}
