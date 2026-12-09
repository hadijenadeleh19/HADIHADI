package com.example

import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.example.downloads.TxtDownloadSaver
import com.example.webview.PingYabJsBridge
import com.example.webview.PingYabWebViewFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches PingYab`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("PingYab", context.getString(R.string.app_name))
  }

  @Test
  fun `bundled pingyab html asset exists`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("pingyab.html").bufferedReader().use { it.readText() }
    assertTrue(html.contains("پینگ‌یاب ۲"))
    assertTrue(html.contains("configs.txt"))
  }

  @Test
  fun `sanitizeTxtFileName enforces txt extension and strips illegal characters`() {
    assertEquals("configs.txt", TxtDownloadSaver.sanitizeTxtFileName(null))
    assertEquals("configs.txt", TxtDownloadSaver.sanitizeTxtFileName("   "))
    assertEquals("configs.txt", TxtDownloadSaver.sanitizeTxtFileName("configs.txt"))
    assertEquals("my_list.txt", TxtDownloadSaver.sanitizeTxtFileName("my:list"))
  }

  @Test
  fun `js bridge copies text to Android clipboard`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bridge = PingYabJsBridge(context, { _, _ -> }, {}, { _, _, _ -> }, { _, _ -> })
    val sample = "vless://11111111-1111-1111-1111-111111111111@example.com:443#DE-1"

    val copied = bridge.copyText(sample)

    assertTrue(copied)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
    assertEquals(sample, clipText)
  }

  @Test
  fun `webView is configured with JS, DOM storage, and local asset`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val webView: WebView =
      PingYabWebViewFactory.create(
        context = context,
        initialTextZoom = 100,
        onProgressChanged = {},
        onLoadingChanged = {},
        onCanGoBackChanged = {},
        onSaveTxtRequested = { _, _ -> },
        onTextCopied = {},
        onTelemetryUpdate = { _, _, _ -> },
        onScanFinished = { _, _ -> },
        onFindResultCount = { _, _ -> },
      )

    assertNotNull(webView)
    assertTrue(webView.settings.javaScriptEnabled)
    assertTrue(webView.settings.domStorageEnabled)
    assertTrue(webView.settings.allowFileAccess)
  }
}
