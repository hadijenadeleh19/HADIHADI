package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class EndpointCheckResult(
  val label: String,
  val host: String,
  val reachable: Boolean,
  val latencyMs: Int,
  val note: String,
)

data class DiagnosticsSummary(
  val isRunning: Boolean = false,
  val checks: List<EndpointCheckResult> = emptyList(),
)

object ConnectivityDiagnostics {

  suspend fun runQuickDiagnostics(): DiagnosticsSummary =
    withContext(Dispatchers.IO) {
      val results = coroutineScope {
        val cf = async { probeTcp("Cloudflare DoH", "1.1.1.1", 443, "سالم برای تست DoH") }
        val gg = async { probeTcp("Google DNS", "8.8.8.8", 443, "دسترسی اینترنت بین‌الملل") }
        val gh =
          async {
            probeTcp(
              "GitHub Raw",
              "raw.githubusercontent.com",
              443,
              "دریافت مستقیم منابع بدون آینه",
            )
          }
        listOf(cf.await(), gg.await(), gh.await())
      }
      DiagnosticsSummary(isRunning = false, checks = results)
    }

  private fun probeTcp(
    label: String,
    host: String,
    port: Int,
    okNote: String,
  ): EndpointCheckResult {
    var socket: Socket? = null
    return try {
      val t0 = System.nanoTime()
      socket = Socket()
      socket.connect(InetSocketAddress(host, port), 3000)
      val ms = ((System.nanoTime() - t0) / 1_000_000L).toInt().coerceAtLeast(1)
      EndpointCheckResult(
        label = label,
        host = "$host:$port",
        reachable = true,
        latencyMs = ms,
        note = okNote,
      )
    } catch (_: Exception) {
      val failNote =
        if (host.contains("github")) "گیت‌هاب مستقیم در دسترس نیست (استفاده از آینه)"
        else "عدم پاسخ در ۳ ثانیه"
      EndpointCheckResult(
        label = label,
        host = "$host:$port",
        reachable = false,
        latencyMs = -1,
        note = failNote,
      )
    } finally {
      runCatching { socket?.close() }
    }
  }
}
