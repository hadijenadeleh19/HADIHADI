package com.example.data

import android.net.Uri

enum class NetworkTransport {
  WIFI,
  CELLULAR,
  OTHER,
  OFFLINE,
}

data class NetworkStatus(
  val transport: NetworkTransport = NetworkTransport.OFFLINE,
  val isVpnActive: Boolean = false,
) {
  val isOnline: Boolean
    get() = transport != NetworkTransport.OFFLINE
}

data class ScanTelemetry(
  val isScanning: Boolean = false,
  val statusText: String = "",
  val readyCount: Int = 0,
)

data class ScannedConfigItem(
  val rawUri: String,
  val protocol: String,
  val countryLabel: String,
  val latencyMs: Int,
  val hostPort: String,
)

data class SavedConfigItem(
  val id: String,
  val rawUri: String,
  val label: String,
  val protocol: String,
  val addedAtMillis: Long,
)

data class DownloadHistoryItem(
  val id: String,
  val fileName: String,
  val configCount: Int,
  val isBase64: Boolean,
  val savedAtMillis: Long,
  val uriString: String? = null,
)

data class ProSettings(
  val keepScreenOn: Boolean = false,
  val textZoomPercent: Int = 100,
  val notifyOnScanFinish: Boolean = false,
  val hapticsEnabled: Boolean = true,
  val exportPrefix: String = "",
)

data class InstalledProxyClient(
  val packageName: String,
  val displayName: String,
)

val DOWNLOAD_URI_HELPER: (DownloadHistoryItem) -> Uri? = { item ->
  item.uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
}
