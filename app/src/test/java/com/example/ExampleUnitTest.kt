package com.example

import com.example.downloads.TxtDownloadSaver
import com.example.ui.PingYabViewModel
import com.example.webview.PingYabJsBridge
import com.example.webview.PingYabWebViewFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun viewModel_updatesProgressLoadingAndBackState() {
    val vm = PingYabViewModel()
    assertTrue(vm.uiState.value.isLoading)
    assertEquals(0, vm.uiState.value.loadProgress)
    assertFalse(vm.uiState.value.canGoBack)

    vm.onProgressChanged(120)
    assertEquals(100, vm.uiState.value.loadProgress)

    vm.onLoadingChanged(false)
    vm.onCanGoBackChanged(true)
    assertFalse(vm.uiState.value.isLoading)
    assertTrue(vm.uiState.value.canGoBack)
  }

  @Test
  fun webViewConstants_matchBundledAssetAndBridge() {
    assertEquals("file:///android_asset/pingyab.html", PingYabWebViewFactory.ASSET_URL)
    assertEquals("AndroidPingYab", PingYabJsBridge.JS_BRIDGE_NAME)
  }
}
