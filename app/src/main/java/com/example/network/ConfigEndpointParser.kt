package com.example.network

import android.util.Base64
import com.example.data.ScannedConfigItem
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

data class ParsedEndpoint(
  val rawUri: String,
  val protocol: String,
  val host: String,
  val port: Int,
  val useTls: Boolean,
  val sni: String,
  val hostHeader: String,
  val path: String,
  val allowInsecure: Boolean,
)

object ConfigEndpointParser {

  fun parse(item: ScannedConfigItem): ParsedEndpoint? = parseUri(item.rawUri)

  fun parseUri(rawUri: String): ParsedEndpoint? {
    val trimmed = rawUri.trim()
    val lower = trimmed.lowercase()
    return when {
      lower.startsWith("vmess://") -> parseVmess(trimmed)
      lower.startsWith("vless://") -> parseUrlBased(trimmed, defaultTls = false, protoLabel = "VLESS")
      lower.startsWith("trojan://") -> parseUrlBased(trimmed, defaultTls = true, protoLabel = "TROJAN")
      lower.startsWith("ss://") -> parseShadowsocks(trimmed)
      else -> null
    }
  }

  private fun parseVmess(rawUri: String): ParsedEndpoint? {
    return runCatching {
      val b64 = rawUri.substringAfter("vmess://").substringBefore('#').trim()
      val jsonText = decodeBase64Flexible(b64)
      val json = JSONObject(jsonText)
      val host = json.optString("add", "").trim()
      val port = json.optString("port", "").toIntOrNull() ?: json.optInt("port", 0)
      if (host.isEmpty() || port !in 1..65535) return null
      val tls = json.optString("tls", "").equals("tls", ignoreCase = true)
      val hostHeader = json.optString("host", "").trim()
      val sni = json.optString("sni", "").trim().ifEmpty { hostHeader.ifEmpty { host } }
      val path = json.optString("path", "/").trim().ifEmpty { "/" }
      val allowInsecure = json.optBoolean("allowInsecure", false) || json.optInt("allowInsecure", 0) == 1
      ParsedEndpoint(
        rawUri = rawUri,
        protocol = "VMESS",
        host = host,
        port = port,
        useTls = tls,
        sni = sni,
        hostHeader = hostHeader.ifEmpty { sni },
        path = if (path.startsWith('/')) path else "/$path",
        allowInsecure = allowInsecure,
      )
    }.getOrNull()
  }

  private fun parseUrlBased(rawUri: String, defaultTls: Boolean, protoLabel: String): ParsedEndpoint? {
    return runCatching {
      val uri = URI(rawUri)
      val host = (uri.host ?: return null).removeSurrounding("[", "]")
      val port = if (uri.port > 0) uri.port else 443
      if (host.isEmpty() || port !in 1..65535) return null

      val params = parseQueryParams(uri.rawQuery.orEmpty())
      val security = params["security"]?.lowercase() ?: if (defaultTls) "tls" else "none"
      val useTls = security == "tls" || security == "reality"
      val hostHeader = params["host"].orEmpty().trim()
      val sni = params["sni"].orEmpty().trim().ifEmpty { hostHeader.ifEmpty { host } }
      val path = params["path"].orEmpty().trim().ifEmpty { "/" }
      val allowInsecure =
        params["allowInsecure"] == "1" ||
          params["allowInsecure"].equals("true", ignoreCase = true) ||
          params["insecure"] == "1"
      val proto = if (security == "reality") "REALITY" else protoLabel

      ParsedEndpoint(
        rawUri = rawUri,
        protocol = proto,
        host = host,
        port = port,
        useTls = useTls,
        sni = sni,
        hostHeader = hostHeader.ifEmpty { sni },
        path = if (path.startsWith('/')) path else "/$path",
        allowInsecure = allowInsecure,
      )
    }.getOrNull()
  }

  private fun parseShadowsocks(rawUri: String): ParsedEndpoint? {
    return runCatching {
      var body = rawUri.substringAfter("ss://").substringBefore('#').substringBefore('?')
      if (!body.contains('@')) {
        body = decodeBase64Flexible(body)
      }
      val hostPort = body.substringAfterLast('@').substringBefore('/')
      val colonIdx = hostPort.lastIndexOf(':')
      if (colonIdx <= 0) return null
      val host = hostPort.substring(0, colonIdx).removeSurrounding("[", "]").trim()
      val port = hostPort.substring(colonIdx + 1).toIntOrNull() ?: return null
      if (host.isEmpty() || port !in 1..65535) return null
      ParsedEndpoint(
        rawUri = rawUri,
        protocol = "SS",
        host = host,
        port = port,
        useTls = false,
        sni = host,
        hostHeader = host,
        path = "/",
        allowInsecure = false,
      )
    }.getOrNull()
  }

  private fun parseQueryParams(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val map = mutableMapOf<String, String>()
    for (pair in rawQuery.split('&')) {
      val idx = pair.indexOf('=')
      if (idx > 0) {
        val k = decodeUrlSafe(pair.substring(0, idx))
        val v = decodeUrlSafe(pair.substring(idx + 1))
        map[k] = v
      }
    }
    return map
  }

  private fun decodeUrlSafe(value: String): String {
    return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
  }

  private fun decodeBase64Flexible(input: String): String {
    var normalized = input.replace(Regex("\\s"), "").replace('-', '+').replace('_', '/')
    while (normalized.length % 4 != 0) normalized += "="
    val bytes = Base64.decode(normalized, Base64.DEFAULT)
    return String(bytes, Charsets.UTF_8)
  }
}
