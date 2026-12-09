package com.example.utils

import android.util.Base64
import com.example.data.ScannedConfigItem
import org.json.JSONObject
import java.net.URLEncoder

data class ScanAnalytics(
  val totalCount: Int = 0,
  val averageMs: Int = 0,
  val minMs: Int = 0,
  val topCountry: String = "—",
  val protocolBreakdown: Map<String, Int> = emptyMap(),
)

object ConfigFormatter {

  fun computeAnalytics(items: List<ScannedConfigItem>): ScanAnalytics {
    if (items.isEmpty()) return ScanAnalytics()
    val validLatencies = items.map { it.latencyMs }.filter { it in 1..9000 }
    val avg = if (validLatencies.isNotEmpty()) validLatencies.average().toInt() else 0
    val min = validLatencies.minOrNull() ?: 0
    val topCountry =
      items
        .groupBy { it.countryLabel.ifBlank { "نامشخص" } }
        .maxByOrNull { it.value.size }
        ?.key
        ?: "—"
    val breakdown =
      items.groupingBy { normalizeProtocolName(it.protocol) }.eachCount()
    return ScanAnalytics(
      totalCount = items.size,
      averageMs = avg,
      minMs = min,
      topCountry = topCountry,
      protocolBreakdown = breakdown,
    )
  }

  fun normalizeProtocolName(rawProtocol: String): String {
    val upper = rawProtocol.uppercase()
    return when {
      upper.contains("REALITY") -> "REALITY"
      upper.contains("VLESS") -> "VLESS"
      upper.contains("VMESS") -> "VMESS"
      upper.contains("TROJAN") -> "TROJAN"
      upper.contains("SS") -> "SS"
      else -> "OTHER"
    }
  }

  fun deduplicateScanned(items: List<ScannedConfigItem>): Pair<List<ScannedConfigItem>, Int> {
    val seenEndpoints = HashSet<String>(items.size)
    val unique = ArrayList<ScannedConfigItem>(items.size)
    for (item in items) {
      val key =
        if (item.hostPort.isNotBlank()) {
          "${normalizeProtocolName(item.protocol)}|${item.hostPort.lowercase()}"
        } else {
          item.rawUri.substringBefore('#')
        }
      if (seenEndpoints.add(key)) {
        unique.add(item)
      }
    }
    return unique to (items.size - unique.size)
  }

  fun applyRemarkPrefix(rawUri: String, prefix: String): String {
    val cleanPrefix = prefix.trim()
    if (cleanPrefix.isEmpty()) return rawUri
    val trimmed = rawUri.trim()
    if (trimmed.startsWith("vmess://", ignoreCase = true)) {
      return runCatching {
        val b64 = trimmed.substringAfter("vmess://").substringBefore('#')
        var norm = b64.replace(Regex("\\s"), "").replace('-', '+').replace('_', '/')
        while (norm.length % 4 != 0) norm += "="
        val json = JSONObject(String(Base64.decode(norm, Base64.DEFAULT), Charsets.UTF_8))
        val oldPs = json.optString("ps", "VMess")
        if (!oldPs.startsWith(cleanPrefix)) {
          json.put("ps", "$cleanPrefix $oldPs")
        }
        "vmess://" + Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
      }.getOrDefault(trimmed)
    }

    val hashIdx = trimmed.lastIndexOf('#')
    val base = if (hashIdx >= 0) trimmed.substring(0, hashIdx) else trimmed
    val existingTag =
      if (hashIdx >= 0 && hashIdx < trimmed.length - 1) {
        runCatching { java.net.URLDecoder.decode(trimmed.substring(hashIdx + 1), "UTF-8") }
          .getOrDefault(trimmed.substring(hashIdx + 1))
      } else {
        ""
      }
    val newTag =
      if (existingTag.startsWith(cleanPrefix)) existingTag
      else if (existingTag.isBlank()) cleanPrefix
      else "$cleanPrefix $existingTag"
    val encoded = URLEncoder.encode(newTag, "UTF-8").replace("+", "%20")
    return "$base#$encoded"
  }
}
