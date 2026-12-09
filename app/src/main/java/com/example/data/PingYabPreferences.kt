package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class PingYabPreferences(context: Context) {

  private val prefs =
    context.applicationContext.getSharedPreferences("pingyab_pro_prefs", Context.MODE_PRIVATE)

  fun loadSettings(): ProSettings {
    return ProSettings(
      keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
      textZoomPercent = prefs.getInt(KEY_TEXT_ZOOM, 100).coerceIn(80, 140),
      notifyOnScanFinish = prefs.getBoolean(KEY_NOTIFY_ON_FINISH, false),
      hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
      exportPrefix = prefs.getString(KEY_EXPORT_PREFIX, "").orEmpty(),
    )
  }

  fun saveSettings(settings: ProSettings) {
    prefs.edit()
      .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
      .putInt(KEY_TEXT_ZOOM, settings.textZoomPercent.coerceIn(80, 140))
      .putBoolean(KEY_NOTIFY_ON_FINISH, settings.notifyOnScanFinish)
      .putBoolean(KEY_HAPTICS, settings.hapticsEnabled)
      .putString(KEY_EXPORT_PREFIX, settings.exportPrefix.trim())
      .apply()
  }

  fun loadVault(): List<SavedConfigItem> {
    val raw = prefs.getString(KEY_VAULT, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            SavedConfigItem(
              id = o.optString("id", UUID.randomUUID().toString()),
              rawUri = o.getString("rawUri"),
              label = o.optString("label", "Config"),
              protocol = o.optString("protocol", "OTHER"),
              addedAtMillis = o.optLong("addedAtMillis", System.currentTimeMillis()),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  fun saveVault(items: List<SavedConfigItem>) {
    val arr = JSONArray()
    items.take(MAX_VAULT_ITEMS).forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("rawUri", item.rawUri)
          put("label", item.label)
          put("protocol", item.protocol)
          put("addedAtMillis", item.addedAtMillis)
        }
      )
    }
    prefs.edit().putString(KEY_VAULT, arr.toString()).apply()
  }

  fun loadDownloadHistory(): List<DownloadHistoryItem> {
    val raw = prefs.getString(KEY_DOWNLOAD_HISTORY, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            DownloadHistoryItem(
              id = o.optString("id", UUID.randomUUID().toString()),
              fileName = o.getString("fileName"),
              configCount = o.optInt("configCount", 0),
              isBase64 = o.optBoolean("isBase64", false),
              savedAtMillis = o.optLong("savedAtMillis", System.currentTimeMillis()),
              uriString = o.optString("uriString", "").ifBlank { null },
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  fun saveDownloadHistory(items: List<DownloadHistoryItem>) {
    val arr = JSONArray()
    items.take(MAX_HISTORY_ITEMS).forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("fileName", item.fileName)
          put("configCount", item.configCount)
          put("isBase64", item.isBase64)
          put("savedAtMillis", item.savedAtMillis)
          put("uriString", item.uriString ?: "")
        }
      )
    }
    prefs.edit().putString(KEY_DOWNLOAD_HISTORY, arr.toString()).apply()
  }

  fun exportVaultAsJson(items: List<SavedConfigItem>): String {
    val arr = JSONArray()
    items.take(MAX_VAULT_ITEMS).forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("rawUri", item.rawUri)
          put("label", item.label)
          put("protocol", item.protocol)
          put("addedAtMillis", item.addedAtMillis)
        }
      )
    }
    return arr.toString(2)
  }

  fun parseVaultBackup(rawText: String): List<SavedConfigItem> {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.startsWith("[")) {
      val jsonList =
        runCatching {
          val arr = JSONArray(trimmed)
          buildList(arr.length()) {
            for (i in 0 until arr.length()) {
              val o = arr.getJSONObject(i)
              val uri = o.optString("rawUri", "").trim()
              if (uri.contains("://")) {
                add(
                  SavedConfigItem(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    rawUri = uri,
                    label = o.optString("label", inferLabel(uri)),
                    protocol = o.optString("protocol", inferProtocol(uri)),
                    addedAtMillis = o.optLong("addedAtMillis", System.currentTimeMillis()),
                  )
                )
              }
            }
          }
        }.getOrNull()
      if (!jsonList.isNullOrEmpty()) return jsonList
    }

    return trimmed
      .lines()
      .map { it.trim() }
      .filter {
        it.startsWith("vless://", true) ||
          it.startsWith("vmess://", true) ||
          it.startsWith("trojan://", true) ||
          it.startsWith("ss://", true)
      }
      .map { line ->
        SavedConfigItem(
          id = UUID.randomUUID().toString(),
          rawUri = line,
          label = inferLabel(line),
          protocol = inferProtocol(line),
          addedAtMillis = System.currentTimeMillis(),
        )
      }
  }

  companion object {
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_TEXT_ZOOM = "text_zoom"
    private const val KEY_NOTIFY_ON_FINISH = "notify_on_finish"
    private const val KEY_HAPTICS = "haptics"
    private const val KEY_EXPORT_PREFIX = "export_prefix"
    private const val KEY_VAULT = "vault_items"
    private const val KEY_DOWNLOAD_HISTORY = "download_history"
    private const val MAX_VAULT_ITEMS = 150
    private const val MAX_HISTORY_ITEMS = 40

    fun inferProtocol(uri: String): String {
      val trimmed = uri.trim()
      val lower = trimmed.lowercase()
      return when {
        lower.startsWith("vless://") && lower.contains("security=reality") -> "REALITY"
        lower.startsWith("vless://") -> "VLESS"
        lower.startsWith("vmess://") -> "VMESS"
        lower.startsWith("trojan://") -> "TROJAN"
        lower.startsWith("ss://") -> "SS"
        else -> "CONFIG"
      }
    }

    fun inferLabel(uri: String): String {
      val hashIndex = uri.lastIndexOf('#')
      if (hashIndex >= 0 && hashIndex < uri.length - 1) {
        val rawTag = uri.substring(hashIndex + 1)
        val decoded = runCatching { java.net.URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
        if (decoded.isNotBlank()) return decoded.take(42)
      }
      val atIndex = uri.indexOf('@')
      if (atIndex >= 0) {
        val afterAt = uri.substring(atIndex + 1).substringBefore('?').substringBefore('#')
        if (afterAt.isNotBlank()) return afterAt.take(42)
      }
      return inferProtocol(uri)
    }
  }
}
