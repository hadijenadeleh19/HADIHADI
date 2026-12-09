package com.example.webview

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import com.example.utils.ProxyClientLauncher
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class PingYabJsBridge(
  private val context: Context,
  private val onSaveTxtRequested: (fileName: String, content: String) -> Unit,
  private val onTextCopied: (text: String) -> Unit,
  private val onTelemetryUpdate: (isScanning: Boolean, statusText: String, readyCount: Int) -> Unit,
  private val onScanFinished: (statusText: String, readyCount: Int) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun copyText(text: String?): Boolean {
    val safeText = text ?: return false
    if (Looper.myLooper() == Looper.getMainLooper()) {
      val ok = ProxyClientLauncher.copyToClipboard(context, "PingYab Configs", safeText)
      if (ok) onTextCopied(safeText)
      return ok
    }

    val result = AtomicBoolean(false)
    val latch = CountDownLatch(1)
    mainHandler.post {
      try {
        val ok = ProxyClientLauncher.copyToClipboard(context, "PingYab Configs", safeText)
        if (ok) onTextCopied(safeText)
        result.set(ok)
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

  @JavascriptInterface
  fun onTelemetry(isScanning: Boolean, statusText: String?, readyCount: Int) {
    val safeStatus = statusText.orEmpty()
    mainHandler.post { onTelemetryUpdate(isScanning, safeStatus, readyCount) }
  }

  @JavascriptInterface
  fun onScanCompleted(statusText: String?, readyCount: Int) {
    val safeStatus = statusText.orEmpty()
    mainHandler.post { onScanFinished(safeStatus, readyCount) }
  }

  companion object {
    const val JS_BRIDGE_NAME = "AndroidPingYab"
  }
}
