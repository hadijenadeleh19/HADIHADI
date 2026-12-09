package com.example

import com.example.data.PingYabPreferences
import com.example.data.ScannedConfigItem
import com.example.downloads.TxtDownloadSaver
import com.example.network.ConfigEndpointParser
import com.example.network.NativeEndpointTester
import com.example.utils.ConfigFormatter
import com.example.webview.PingYabJsBridge
import com.example.webview.PingYabWebViewFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun sanitizeTxtFileName_enforcesExtensionAndDefaults() {
    assertEquals("configs.txt", TxtDownloadSaver.sanitizeTxtFileName(null))
    assertEquals("configs.txt", TxtDownloadSaver.sanitizeTxtFileName("   "))
    assertEquals("configs.txt", TxtDownloadSaver.sanitizeTxtFileName("configs.txt"))
    assertEquals("my_list.txt", TxtDownloadSaver.sanitizeTxtFileName("my:list"))
    assertEquals("export.txt", TxtDownloadSaver.sanitizeTxtFileName("export"))
  }

  @Test
  fun inferProtocolAndLabel_detectsCorrectTypes() {
    assertEquals(
      "REALITY",
      PingYabPreferences.inferProtocol("vless://1234@1.2.3.4:443?security=reality&pbk=abc#DE-1"),
    )
    assertEquals(
      "VLESS",
      PingYabPreferences.inferProtocol("vless://1234@1.2.3.4:443?security=tls#NL-2"),
    )
    assertEquals("VMESS", PingYabPreferences.inferProtocol("vmess://eyJhZGQiOiIxLjIuMy40In0="))
    assertEquals("TROJAN", PingYabPreferences.inferProtocol("trojan://pass@host.com:443#US-1"))
    assertEquals("SS", PingYabPreferences.inferProtocol("ss://YWVzLTEyOC1nY206cGFzcw==@1.2.3.4:8388#TR"))
    assertEquals("DE-1", PingYabPreferences.inferLabel("vless://1234@1.2.3.4:443#DE-1"))
  }

  @Test
  fun configFormatter_computesAnalyticsDeduplicatesAndAppliesPrefix() {
    val items =
      listOf(
        ScannedConfigItem("vless://a@1.1.1.1:443#DE-1", "VLESS·ws", "🇩🇪 آلمان", 120, "1.1.1.1:443"),
        ScannedConfigItem("vless://b@1.1.1.1:443#DE-2", "VLESS·ws", "🇩🇪 آلمان", 150, "1.1.1.1:443"),
        ScannedConfigItem("trojan://c@2.2.2.2:443#NL-1", "TROJAN·tcp", "🇳🇱 هلند", 200, "2.2.2.2:443"),
      )

    val analytics = ConfigFormatter.computeAnalytics(items)
    assertEquals(3, analytics.totalCount)
    assertEquals(120, analytics.minMs)
    assertEquals(156, analytics.averageMs)
    assertEquals("🇩🇪 آلمان", analytics.topCountry)

    val (unique, removed) = ConfigFormatter.deduplicateScanned(items)
    assertEquals(2, unique.size)
    assertEquals(1, removed)

    val prefixed = ConfigFormatter.applyRemarkPrefix("vless://a@1.1.1.1:443#DE-1", "PingYab")
    assertTrue(prefixed.contains("PingYab%20DE-1"))
  }

  @Test
  fun configEndpointParser_extractsVlessTrojanAndTransferSizeIs10Kb() {
    val vless =
      ConfigEndpointParser.parseUri(
        "vless://11111111-1111-1111-1111-111111111111@edge.example.com:8443?type=ws&security=tls&sni=cdn.example.com&host=cdn.example.com&path=%2Fws#DE-1"
      )
    assertNotNull(vless)
    assertEquals("edge.example.com", vless!!.host)
    assertEquals(8443, vless.port)
    assertTrue(vless.useTls)
    assertEquals("cdn.example.com", vless.sni)
    assertEquals("/ws", vless.path)

    val trojan = ConfigEndpointParser.parseUri("trojan://secret@node.example.org:443#US-1")
    assertNotNull(trojan)
    assertEquals("TROJAN", trojan!!.protocol)
    assertTrue(trojan.useTls)
    assertFalse(trojan.allowInsecure)

    assertEquals(10 * 1024, NativeEndpointTester.TEST_TRANSFER_BYTES)
  }

  @Test
  fun convertPersianDigits_normalizesPersianAndArabicNumerals() {
    assertEquals("124", PingYabWebViewFactory.convertPersianDigits("۱۲۴"))
    assertEquals("350", PingYabWebViewFactory.convertPersianDigits("٣٥٠"))
    assertEquals("89", PingYabWebViewFactory.convertPersianDigits("89"))
  }

  @Test
  fun webViewConstants_matchBundledAssetAndBridge() {
    assertEquals("file:///android_asset/pingyab.html", PingYabWebViewFactory.ASSET_URL)
    assertEquals("AndroidPingYab", PingYabJsBridge.JS_BRIDGE_NAME)
  }
}
