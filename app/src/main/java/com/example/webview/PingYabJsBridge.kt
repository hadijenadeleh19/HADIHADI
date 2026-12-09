package com.example.webview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class PingYabJsBridge(
  private val context: Context,
  private val onSaveTxtRequested: (fileName: String, content: String) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun copyText(text: String?): Boolean {
    val safeText = text ?: return false
    if (Looper.myLooper() == Looper.getMainLooper()) {
      return writeClipboard(safeText)
    }

    val result = AtomicBoolean(false)
    val latch = CountDownLatch(1)
    mainHandler.post {
      try {
        result.set(writeClipboard(safeText))
      } finally {
        latch.countDown()
      }
    }
    latch.await(2, TimeUnit.SECONDS)
    return result.get()
  }

  @JavascriptInterface
  fun saveTxtFile(fileName: String?, content: String?) {
    val safeName = fileName?.takeIf { it.isNotBlank() } ?: "configs.txt"
    val safeContent = content ?: ""
    mainHandler.post { onSaveTxtRequested(safeName, safeContent) }
  }

  private fun writeClipboard(text: String): Boolean {
    return try {
      val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return false
      clipboard.setPrimaryClip(ClipData.newPlainText("PingYab Configs", text))
      true
    } catch (_: Exception) {
      false
    }
  }

  companion object {
    const val JS_BRIDGE_NAME = "AndroidPingYab"
  }
}
