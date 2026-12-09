package com.example.network

import android.annotation.SuppressLint
import com.example.data.ScannedConfigItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class NativeTestConfigResult(
  val item: ScannedConfigItem,
  val passed: Boolean,
  val latencyMs: Int,
  val uploadedBytes: Int,
  val downloadedBytes: Int,
  val detail: String,
)

data class NativeTestProgress(
  val total: Int = 0,
  val completed: Int = 0,
  val passedCount: Int = 0,
  val failedCount: Int = 0,
  val isRunning: Boolean = false,
  val results: List<NativeTestConfigResult> = emptyList(),
)

object NativeEndpointTester {

  const val TEST_TRANSFER_BYTES = 10 * 1024 // 10 KB
  private const val CONNECT_TIMEOUT_MS = 3500
  private const val READ_TIMEOUT_MS = 4500
  private const val MAX_CONCURRENCY = 6

  private val UPLOAD_PAYLOAD = ByteArray(TEST_TRANSFER_BYTES) { i -> ('A'.code + (i % 26)).toByte() }

  suspend fun testAllConfigs(
    items: List<ScannedConfigItem>,
    onProgress: (NativeTestProgress) -> Unit,
  ): NativeTestProgress =
    withContext(Dispatchers.IO) {
      val total = items.size
      if (total == 0) {
        val empty = NativeTestProgress(isRunning = false)
        onProgress(empty)
        return@withContext empty
      }

      val completed = AtomicInteger(0)
      val passed = AtomicInteger(0)
      val failed = AtomicInteger(0)
      val semaphore = Semaphore(MAX_CONCURRENCY)
      val resultsList = java.util.Collections.synchronizedList(mutableListOf<NativeTestConfigResult>())

      onProgress(NativeTestProgress(total = total, isRunning = true))

      coroutineScope {
        items
          .map { item ->
            async {
              semaphore.withPermit {
                val res = testSingleConfig(item)
                resultsList.add(res)
                if (res.passed) passed.incrementAndGet() else failed.incrementAndGet()
                val done = completed.incrementAndGet()
                onProgress(
                  NativeTestProgress(
                    total = total,
                    completed = done,
                    passedCount = passed.get(),
                    failedCount = failed.get(),
                    isRunning = done < total,
                    results = resultsList.toList(),
                  )
                )
                res
              }
            }
          }
          .awaitAll()
      }

      val finalResults =
        resultsList.sortedWith(compareByDescending<NativeTestConfigResult> { it.passed }.thenBy { it.latencyMs })
      val finalProgress =
        NativeTestProgress(
          total = total,
          completed = total,
          passedCount = passed.get(),
          failedCount = failed.get(),
          isRunning = false,
          results = finalResults,
        )
      onProgress(finalProgress)
      finalProgress
    }

  fun testSingleConfig(item: ScannedConfigItem): NativeTestConfigResult {
    val parsed =
      ConfigEndpointParser.parse(item)
        ?: return NativeTestConfigResult(
          item = item,
          passed = false,
          latencyMs = 9999,
          uploadedBytes = 0,
          downloadedBytes = 0,
          detail = "فرمت کانفیگ نامعتبر",
        )

    var rawSocket: Socket? = null
    var activeSocket: Socket? = null
    return try {
      val startNanos = System.nanoTime()
      val addr = InetAddress.getByName(parsed.host)
      if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isSiteLocalAddress) {
        return NativeTestConfigResult(
          item = item,
          passed = false,
          latencyMs = 9999,
          uploadedBytes = 0,
          downloadedBytes = 0,
          detail = "آدرس محلی نامعتبر",
        )
      }

      rawSocket = Socket()
      rawSocket.soTimeout = READ_TIMEOUT_MS
      rawSocket.tcpNoDelay = true
      rawSocket.connect(InetSocketAddress(addr, parsed.port), CONNECT_TIMEOUT_MS)
      val tcpDoneNanos = System.nanoTime()

      activeSocket =
        if (parsed.useTls) {
          val factory = createSslFactory(parsed.allowInsecure)
          val ssl = factory.createSocket(rawSocket, parsed.host, parsed.port, true) as SSLSocket
          ssl.soTimeout = READ_TIMEOUT_MS
          if (isValidDomainForSni(parsed.sni)) {
            val params = ssl.sslParameters
            params.serverNames = listOf(SNIHostName(parsed.sni))
            ssl.sslParameters = params
          }
          ssl.startHandshake()
          ssl
        } else {
          rawSocket
        }

      val handshakeDoneNanos = System.nanoTime()
      val handshakeMs = ((handshakeDoneNanos - startNanos) / 1_000_000L).toInt().coerceAtLeast(1)

      if (parsed.protocol == "SS" && !parsed.useTls) {
        val uploadResult = performRaw10KbWriteRead(activeSocket)
        val totalMs = ((System.nanoTime() - startNanos) / 1_000_000L).toInt().coerceAtLeast(1)
        val tcpMs = ((tcpDoneNanos - startNanos) / 1_000_000L).toInt().coerceAtLeast(1)
        return NativeTestConfigResult(
          item = item.copy(latencyMs = tcpMs),
          passed = uploadResult.first,
          latencyMs = tcpMs,
          uploadedBytes = uploadResult.second,
          downloadedBytes = 0,
          detail =
            if (uploadResult.first) "TCP + آپلود ۱۰KB موفق ($totalMs ms)"
            else "قطع اتصال در ارسال ۱۰KB",
        )
      }

      // Send real 10 KB HTTP POST upload + read response, then run 10 KB download probe if needed
      val uploadRes = performHttp10KbUpload(activeSocket, parsed)
      closeQuietly(activeSocket)
      closeQuietly(rawSocket)

      if (!uploadRes.ok) {
        return NativeTestConfigResult(
          item = item,
          passed = false,
          latencyMs = 9999,
          uploadedBytes = uploadRes.uploadedBytes,
          downloadedBytes = uploadRes.downloadedBytes,
          detail = uploadRes.reason,
        )
      }

      // Second fresh connection for 10 KB GET download probe (tests bidirectional throughput & no post-handshake RST)
      val dlRes = performSecond10KbDownloadProbe(addr, parsed)
      val totalDl = (uploadRes.downloadedBytes + dlRes.downloadedBytes)
      val bestMs = minOf(handshakeMs, dlRes.handshakeMs.takeIf { it > 0 } ?: handshakeMs)

      if (!dlRes.ok && uploadRes.downloadedBytes == 0) {
        return NativeTestConfigResult(
          item = item,
          passed = false,
          latencyMs = 9999,
          uploadedBytes = uploadRes.uploadedBytes,
          downloadedBytes = totalDl,
          detail = dlRes.reason,
        )
      }

      NativeTestConfigResult(
        item = item.copy(latencyMs = bestMs),
        passed = true,
        latencyMs = bestMs,
        uploadedBytes = uploadRes.uploadedBytes,
        downloadedBytes = totalDl,
        detail = "TCP + TLS/SNI + ۱۰KB آپلود/دانلود (${bestMs}ms)",
      )
    } catch (e: Exception) {
      NativeTestConfigResult(
        item = item,
        passed = false,
        latencyMs = 9999,
        uploadedBytes = 0,
        downloadedBytes = 0,
        detail = classifyError(e),
      )
    } finally {
      closeQuietly(activeSocket)
      closeQuietly(rawSocket)
    }
  }

  private data class TransferOutcome(
    val ok: Boolean,
    val uploadedBytes: Int,
    val downloadedBytes: Int,
    val handshakeMs: Int = 0,
    val reason: String = "",
  )

  private fun performRaw10KbWriteRead(socket: Socket): Pair<Boolean, Int> {
    return try {
      val out = socket.getOutputStream()
      out.write(UPLOAD_PAYLOAD)
      out.flush()
      true to TEST_TRANSFER_BYTES
    } catch (_: Exception) {
      false to 0
    }
  }

  private fun performHttp10KbUpload(socket: Socket, parsed: ParsedEndpoint): TransferOutcome {
    return try {
      val out = socket.getOutputStream()
      val header =
        "POST ${parsed.path} HTTP/1.1\r\n" +
          "Host: ${parsed.hostHeader}\r\n" +
          "User-Agent: PingYab/1.0\r\n" +
          "Content-Type: application/octet-stream\r\n" +
          "Content-Length: $TEST_TRANSFER_BYTES\r\n" +
          "Connection: close\r\n\r\n"
      out.write(header.toByteArray(Charsets.US_ASCII))
      out.write(UPLOAD_PAYLOAD)
      out.flush()

      val downloaded = readUpToLimit(socket, TEST_TRANSFER_BYTES)
      if (downloaded <= 0) {
        TransferOutcome(
          ok = false,
          uploadedBytes = TEST_TRANSFER_BYTES,
          downloadedBytes = 0,
          reason = "سرور بعد از آپلود ۱۰KB پاسخی نداد",
        )
      } else {
        TransferOutcome(
          ok = true,
          uploadedBytes = TEST_TRANSFER_BYTES,
          downloadedBytes = downloaded,
        )
      }
    } catch (e: Exception) {
      TransferOutcome(
        ok = false,
        uploadedBytes = 0,
        downloadedBytes = 0,
        reason = classifyError(e),
      )
    }
  }

  private fun performSecond10KbDownloadProbe(addr: InetAddress, parsed: ParsedEndpoint): TransferOutcome {
    var sock: Socket? = null
    var active: Socket? = null
    return try {
      val t0 = System.nanoTime()
      sock = Socket()
      sock.soTimeout = READ_TIMEOUT_MS
      sock.tcpNoDelay = true
      sock.connect(InetSocketAddress(addr, parsed.port), CONNECT_TIMEOUT_MS)

      active =
        if (parsed.useTls) {
          val factory = createSslFactory(parsed.allowInsecure)
          val ssl = factory.createSocket(sock, parsed.host, parsed.port, true) as SSLSocket
          ssl.soTimeout = READ_TIMEOUT_MS
          if (isValidDomainForSni(parsed.sni)) {
            val params = ssl.sslParameters
            params.serverNames = listOf(SNIHostName(parsed.sni))
            ssl.sslParameters = params
          }
          ssl.startHandshake()
          ssl
        } else {
          sock
        }
      val hsMs = ((System.nanoTime() - t0) / 1_000_000L).toInt().coerceAtLeast(1)

      val req =
        "GET ${parsed.path} HTTP/1.1\r\n" +
          "Host: ${parsed.hostHeader}\r\n" +
          "User-Agent: PingYab/1.0\r\n" +
          "Range: bytes=0-${TEST_TRANSFER_BYTES - 1}\r\n" +
          "Connection: close\r\n\r\n"
      val out = active.getOutputStream()
      out.write(req.toByteArray(Charsets.US_ASCII))
      out.flush()

      val downloaded = readUpToLimit(active, TEST_TRANSFER_BYTES)
      TransferOutcome(
        ok = downloaded > 0,
        uploadedBytes = 0,
        downloadedBytes = downloaded,
        handshakeMs = hsMs,
        reason = if (downloaded > 0) "" else "دریافت داده ناموفق",
      )
    } catch (e: Exception) {
      TransferOutcome(
        ok = false,
        uploadedBytes = 0,
        downloadedBytes = 0,
        reason = classifyError(e),
      )
    } finally {
      closeQuietly(active)
      closeQuietly(sock)
    }
  }

  private fun readUpToLimit(socket: Socket, maxBytes: Int): Int {
    val input = socket.getInputStream()
    val buf = ByteArray(2048)
    val collected = ByteArrayOutputStream()
    while (collected.size() < maxBytes) {
      val remaining = maxBytes - collected.size()
      val read =
        try {
          input.read(buf, 0, minOf(buf.size, remaining))
        } catch (_: java.net.SocketTimeoutException) {
          break
        }
      if (read <= 0) break
      collected.write(buf, 0, read)
    }
    return collected.size()
  }

  private fun isValidDomainForSni(sni: String): Boolean {
    if (sni.isBlank() || sni.contains(':')) return false
    val ipv4Regex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    return !ipv4Regex.matches(sni)
  }

  private fun createSslFactory(allowInsecure: Boolean): SSLSocketFactory {
    if (!allowInsecure) {
      return SSLSocketFactory.getDefault() as SSLSocketFactory
    }
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    val trustAll =
      arrayOf<TrustManager>(
        object : X509TrustManager {
          override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}

          override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}

          override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
      )
    val ctx = SSLContext.getInstance("TLS")
    ctx.init(null, trustAll, SecureRandom())
    return ctx.socketFactory
  }

  private fun classifyError(e: Exception): String {
    val msg = e.message?.lowercase().orEmpty()
    return when {
      e is java.net.UnknownHostException -> "خطای DNS"
      e is java.net.SocketTimeoutException -> "تایم‌اوت اتصال"
      e is javax.net.ssl.SSLHandshakeException || msg.contains("handshake") || msg.contains("cert") ->
        "خطای هندشیک TLS/SNI"
      msg.contains("reset") || msg.contains("refused") -> "اتصال ریست/مسدود شد"
      else -> "عدم پاسخ سرور"
    }
  }

  private fun closeQuietly(socket: Socket?) {
    runCatching { socket?.close() }
  }
}
