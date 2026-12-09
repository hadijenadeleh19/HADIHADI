package com.example.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import com.example.R
import com.example.data.InstalledProxyClient

object ProxyClientLauncher {

  private val KNOWN_CLIENTS =
    listOf(
      InstalledProxyClient("com.v2ray.ang", "v2rayNG"),
      InstalledProxyClient("app.hiddify.com", "Hiddify"),
      InstalledProxyClient("fr.hiddify.app", "Hiddify Next"),
      InstalledProxyClient("moe.nb4a", "NekoBox"),
      InstalledProxyClient("com.github.kr328.clash", "Clash"),
    )

  fun findInstalledClients(context: Context): List<InstalledProxyClient> {
    val pm = context.packageManager
    return KNOWN_CLIENTS.filter { client ->
      isPackageInstalled(pm, client.packageName) &&
        pm.getLaunchIntentForPackage(client.packageName) != null
    }
  }

  fun launchClient(context: Context, packageName: String): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    return runCatching {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun encodeBase64Subscription(configs: List<String>): String {
    val joined = configs.joinToString("\n")
    return Base64.encodeToString(joined.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
  }

  fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    return runCatching {
      val clipboard =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
      clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
      true
    }.getOrDefault(false)
  }

  fun shareText(context: Context, text: String, title: String? = null) {
    runCatching {
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, text)
        }
      context.startActivity(
        Intent.createChooser(intent, title ?: context.getString(R.string.action_share))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  @Suppress("DEPRECATION")
  private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        pm.getPackageInfo(packageName, 0)
      }
      true
    } catch (_: Exception) {
      false
    }
  }
}
