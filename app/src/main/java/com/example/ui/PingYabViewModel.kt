package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.DownloadHistoryItem
import com.example.data.InstalledProxyClient
import com.example.data.NetworkStatus
import com.example.data.PingYabPreferences
import com.example.data.ProSettings
import com.example.data.SavedConfigItem
import com.example.data.ScanTelemetry
import com.example.data.ScannedConfigItem
import com.example.downloads.SaveTxtResult
import com.example.downloads.TxtDownloadSaver
import com.example.network.ConnectivityDiagnostics
import com.example.network.DiagnosticsSummary
import com.example.network.NativeEndpointTester
import com.example.network.NativeTestProgress
import com.example.network.NetworkMonitor
import com.example.notifications.ScanNotificationHelper
import com.example.utils.ConfigFormatter
import com.example.utils.ProxyClientLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ProSheetTab {
  INSPECTOR,
  VAULT,
  EXPORT,
  CONTROLS,
}

data class PendingTxtExport(
  val fileName: String,
  val content: String,
  val configCount: Int,
  val isBase64: Boolean,
)

data class PingYabUiState(
  val loadProgress: Int = 0,
  val isLoading: Boolean = true,
  val canGoBack: Boolean = false,
  val networkStatus: NetworkStatus = NetworkStatus(),
  val vpnBannerDismissed: Boolean = false,
  val telemetry: ScanTelemetry = ScanTelemetry(),
  val settings: ProSettings = ProSettings(),
  val scannedConfigs: List<ScannedConfigItem> = emptyList(),
  val inspectorProtocolFilter: String = "ALL",
  val inspectorCountryFilter: String = "ALL",
  val vaultConfigs: List<SavedConfigItem> = emptyList(),
  val vaultSearchQuery: String = "",
  val vaultProtocolFilter: String = "ALL",
  val downloadHistory: List<DownloadHistoryItem> = emptyList(),
  val installedClients: List<InstalledProxyClient> = emptyList(),
  val lastCopiedText: String = "",
  val activeSheet: ProSheetTab? = null,
  val isSearchVisible: Boolean = false,
  val searchQuery: String = "",
  val searchMatchOrdinal: Int = 0,
  val searchMatchTotal: Int = 0,
  val isNativeTestDialogVisible: Boolean = false,
  val nativeTestProgress: NativeTestProgress = NativeTestProgress(),
  val isDiagnosticsDialogVisible: Boolean = false,
  val diagnosticsSummary: DiagnosticsSummary = DiagnosticsSummary(),
)

sealed interface PingYabEvent {
  data class ShowMessage(val message: String, val savedUri: Uri? = null) : PingYabEvent

  data object RequestLegacyWritePermission : PingYabEvent

  data object RequestNotificationPermission : PingYabEvent

  data object TriggerHaptic : PingYabEvent
}

class PingYabViewModel(application: Application) : AndroidViewModel(application) {

  private val prefs = PingYabPreferences(application)
  private val networkMonitor = NetworkMonitor(application)

  private val _uiState =
    MutableStateFlow(
      PingYabUiState(
        settings = prefs.loadSettings(),
        vaultConfigs = prefs.loadVault(),
        downloadHistory = prefs.loadDownloadHistory(),
        installedClients = ProxyClientLauncher.findInstalledClients(application),
      )
    )
  val uiState: StateFlow<PingYabUiState> = _uiState.asStateFlow()

  private val _events = Channel<PingYabEvent>(Channel.BUFFERED)
  val events = _events.receiveAsFlow()

  private var pendingExport: PendingTxtExport? = null
  private var nativeTestJob: Job? = null

  init {
    networkMonitor.start()
    viewModelScope.launch {
      networkMonitor.status.collect { status ->
        _uiState.update {
          it.copy(
            networkStatus = status,
            vpnBannerDismissed = if (!status.isVpnActive) false else it.vpnBannerDismissed,
          )
        }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    networkMonitor.stop()
  }

  fun refreshInstalledClients(context: Context) {
    val clients = ProxyClientLauncher.findInstalledClients(context)
    _uiState.update { it.copy(installedClients = clients) }
  }

  fun onProgressChanged(progress: Int) {
    _uiState.update { it.copy(loadProgress = progress.coerceIn(0, 100)) }
  }

  fun onLoadingChanged(isLoading: Boolean) {
    _uiState.update { it.copy(isLoading = isLoading) }
  }

  fun onCanGoBackChanged(canGoBack: Boolean) {
    _uiState.update { it.copy(canGoBack = canGoBack) }
  }

  fun onTelemetryUpdate(isScanning: Boolean, statusText: String, readyCount: Int) {
    _uiState.update {
      it.copy(
        telemetry =
          ScanTelemetry(
            isScanning = isScanning,
            statusText = statusText,
            readyCount = readyCount,
          )
      )
    }
  }

  fun onScanFinished(statusText: String, readyCount: Int) {
    val ctx = getApplication<Application>()
    _uiState.update {
      it.copy(
        telemetry =
          ScanTelemetry(
            isScanning = false,
            statusText = statusText,
            readyCount = readyCount,
          )
      )
    }
    if (_uiState.value.settings.hapticsEnabled) {
      viewModelScope.launch { _events.send(PingYabEvent.TriggerHaptic) }
    }
    if (_uiState.value.settings.notifyOnScanFinish && readyCount > 0) {
      ScanNotificationHelper.showScanCompleted(ctx, readyCount)
    }
  }

  fun onTextCopiedFromWeb(text: String) {
    _uiState.update { it.copy(lastCopiedText = text) }
    if (_uiState.value.settings.hapticsEnabled) {
      viewModelScope.launch { _events.send(PingYabEvent.TriggerHaptic) }
    }
  }

  fun dismissVpnBanner() {
    _uiState.update { it.copy(vpnBannerDismissed = true) }
  }

  fun openSheet(tab: ProSheetTab) {
    _uiState.update { it.copy(activeSheet = tab) }
  }

  fun closeSheet() {
    _uiState.update { it.copy(activeSheet = null) }
  }

  fun setScannedConfigs(items: List<ScannedConfigItem>) {
    _uiState.update {
      it.copy(scannedConfigs = items.sortedBy { item -> item.latencyMs })
    }
  }

  fun setInspectorProtocolFilter(protocol: String) {
    _uiState.update { it.copy(inspectorProtocolFilter = protocol) }
  }

  fun setInspectorCountryFilter(country: String) {
    _uiState.update { it.copy(inspectorCountryFilter = country) }
  }

  fun setSearchVisible(visible: Boolean) {
    _uiState.update {
      if (!visible) {
        it.copy(isSearchVisible = false, searchQuery = "", searchMatchOrdinal = 0, searchMatchTotal = 0)
      } else {
        it.copy(isSearchVisible = true)
      }
    }
  }

  fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun onFindResultCount(activeOrdinal: Int, total: Int) {
    _uiState.update {
      it.copy(
        searchMatchOrdinal = if (total > 0) activeOrdinal + 1 else 0,
        searchMatchTotal = total,
      )
    }
  }

  fun setKeepScreenOn(enabled: Boolean) {
    updateSettings { it.copy(keepScreenOn = enabled) }
  }

  fun setTextZoom(percent: Int) {
    updateSettings { it.copy(textZoomPercent = percent.coerceIn(80, 140)) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    updateSettings { it.copy(hapticsEnabled = enabled) }
  }

  fun setExportPrefix(prefix: String) {
    updateSettings { it.copy(exportPrefix = prefix.take(20)) }
  }

  fun setNotifyOnScanFinish(context: Context, enabled: Boolean) {
    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        viewModelScope.launch { _events.send(PingYabEvent.RequestNotificationPermission) }
        return
      }
    }
    updateSettings { it.copy(notifyOnScanFinish = enabled) }
  }

  fun onNotificationPermissionResult(context: Context, granted: Boolean) {
    updateSettings { it.copy(notifyOnScanFinish = granted) }
    if (!granted) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_notification_permission_denied)))
      }
    }
  }

  fun copyRawText(context: Context, text: String) {
    val ok = ProxyClientLauncher.copyToClipboard(context, "PingYab Configs", text)
    viewModelScope.launch {
      if (ok) {
        _uiState.update { it.copy(lastCopiedText = text) }
        if (_uiState.value.settings.hapticsEnabled) {
          _events.send(PingYabEvent.TriggerHaptic)
        }
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_copied)))
      } else {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_copy_failed)))
      }
    }
  }

  fun addToVault(context: Context, rawUri: String, labelOverride: String? = null, protocolOverride: String? = null) {
    val lines = rawUri.lines().map { it.trim() }.filter { it.contains("://") }
    val toInsert = if (lines.isNotEmpty()) lines else listOf(rawUri.trim()).filter { it.isNotEmpty() }
    if (toInsert.isEmpty()) return

    val existingUris = _uiState.value.vaultConfigs.map { it.rawUri }.toMutableSet()
    val newItems =
      toInsert.mapNotNull { line ->
        if (!existingUris.add(line)) null
        else {
          SavedConfigItem(
            id = UUID.randomUUID().toString(),
            rawUri = line,
            label = labelOverride?.takeIf { toInsert.size == 1 && it.isNotBlank() }
              ?: PingYabPreferences.inferLabel(line),
            protocol = protocolOverride?.takeIf { toInsert.size == 1 && it.isNotBlank() }
              ?: PingYabPreferences.inferProtocol(line),
            addedAtMillis = System.currentTimeMillis(),
          )
        }
      }

    if (newItems.isNotEmpty()) {
      val updated = newItems + _uiState.value.vaultConfigs
      prefs.saveVault(updated)
      _uiState.update { it.copy(vaultConfigs = updated) }
    }
    viewModelScope.launch {
      if (_uiState.value.settings.hapticsEnabled) _events.send(PingYabEvent.TriggerHaptic)
      _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_added_to_vault)))
    }
  }

  fun removeFromVault(id: String) {
    val updated = _uiState.value.vaultConfigs.filterNot { it.id == id }
    prefs.saveVault(updated)
    _uiState.update { it.copy(vaultConfigs = updated) }
  }

  fun clearVault() {
    prefs.saveVault(emptyList())
    _uiState.update { it.copy(vaultConfigs = emptyList()) }
  }

  fun setVaultSearchQuery(query: String) {
    _uiState.update { it.copy(vaultSearchQuery = query) }
  }

  fun setVaultProtocolFilter(protocol: String) {
    _uiState.update { it.copy(vaultProtocolFilter = protocol) }
  }

  fun exportConfigsAsTxt(
    context: Context,
    configs: List<String>,
    asBase64: Boolean,
  ) {
    if (configs.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    val fileName = if (asBase64) "pingyab_sub_$stamp.txt" else "pingyab_$stamp.txt"
    val formatted = formatLinesWithPrefix(configs)
    val payload =
      if (asBase64) ProxyClientLauncher.encodeBase64Subscription(formatted)
      else formatted.joinToString("\n")
    saveTxtFile(
      context = context,
      fileName = fileName,
      content = payload,
      configCount = formatted.size,
      isBase64 = asBase64,
    )
  }

  fun formatLinesWithPrefix(configs: List<String>): List<String> {
    val prefix = _uiState.value.settings.exportPrefix
    return if (prefix.isBlank()) configs
    else configs.map { ConfigFormatter.applyRemarkPrefix(it, prefix) }
  }

  fun saveTxtFile(
    context: Context,
    fileName: String,
    content: String,
    configCount: Int = content.lines().count { it.isNotBlank() },
    isBase64: Boolean = false,
  ) {
    val appContext = context.applicationContext
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          TxtDownloadSaver.saveToDownloads(appContext, fileName, content)
        }
      when (result) {
        is SaveTxtResult.Success -> {
          pendingExport = null
          val historyEntry =
            DownloadHistoryItem(
              id = UUID.randomUUID().toString(),
              fileName = result.displayName,
              configCount = configCount,
              isBase64 = isBase64,
              savedAtMillis = System.currentTimeMillis(),
              uriString = result.uri?.toString(),
            )
          val updatedHistory = listOf(historyEntry) + _uiState.value.downloadHistory
          prefs.saveDownloadHistory(updatedHistory)
          _uiState.update { it.copy(downloadHistory = updatedHistory) }
          if (_uiState.value.settings.hapticsEnabled) {
            _events.send(PingYabEvent.TriggerHaptic)
          }
          _events.send(
            PingYabEvent.ShowMessage(
              message = appContext.getString(R.string.msg_saved_downloads, result.displayName),
              savedUri = result.uri,
            )
          )
        }
        SaveTxtResult.NeedsLegacyStoragePermission -> {
          pendingExport = PendingTxtExport(fileName, content, configCount, isBase64)
          _events.send(PingYabEvent.RequestLegacyWritePermission)
        }
        is SaveTxtResult.Failure -> {
          pendingExport = null
          _events.send(
            PingYabEvent.ShowMessage(
              message = appContext.getString(R.string.msg_save_failed, result.displayName)
            )
          )
        }
      }
    }
  }

  fun onLegacyStoragePermissionResult(context: Context, granted: Boolean) {
    val pending = pendingExport
    if (granted && pending != null) {
      saveTxtFile(context, pending.fileName, pending.content, pending.configCount, pending.isBase64)
    } else {
      pendingExport = null
      viewModelScope.launch {
        _events.send(
          PingYabEvent.ShowMessage(
            message = context.getString(R.string.msg_storage_permission_denied)
          )
        )
      }
    }
  }

  fun copyAndOpenClient(context: Context, configs: List<String>, client: InstalledProxyClient) {
    if (configs.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    ProxyClientLauncher.copyToClipboard(context, "PingYab Configs", configs.joinToString("\n"))
    if (!ProxyClientLauncher.launchClient(context, client.packageName)) {
      ProxyClientLauncher.shareText(context, configs.joinToString("\n"))
    }
  }

  fun clearDownloadHistory() {
    prefs.saveDownloadHistory(emptyList())
    _uiState.update { it.copy(downloadHistory = emptyList()) }
  }

  fun notifyCacheCleared(context: Context) {
    viewModelScope.launch {
      _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_cache_cleared)))
    }
  }

  fun startNative10KbTest(
    context: Context,
    items: List<ScannedConfigItem>,
    onPruneWebView: (Map<String, Int>) -> Unit,
  ) {
    if (items.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    nativeTestJob?.cancel()
    _uiState.update {
      it.copy(
        scannedConfigs = items,
        isNativeTestDialogVisible = true,
        nativeTestProgress = NativeTestProgress(total = items.size, isRunning = true),
      )
    }
    nativeTestJob =
      viewModelScope.launch {
        val finalProgress =
          NativeEndpointTester.testAllConfigs(items) { progress ->
            _uiState.update { it.copy(nativeTestProgress = progress) }
          }
        val passingItems =
          finalProgress.results
            .filter { it.passed }
            .map { it.item.copy(latencyMs = it.latencyMs) }
            .sortedBy { it.latencyMs }
        val passingMap = passingItems.associate { it.rawUri to it.latencyMs }

        _uiState.update {
          it.copy(
            scannedConfigs = passingItems,
            telemetry = it.telemetry.copy(isScanning = false, readyCount = passingItems.size),
          )
        }
        onPruneWebView(passingMap)

        if (_uiState.value.settings.hapticsEnabled) {
          _events.send(PingYabEvent.TriggerHaptic)
        }
        _events.send(
          PingYabEvent.ShowMessage(
            message =
              context.getString(
                R.string.msg_native_test_summary,
                passingItems.size,
                finalProgress.failedCount,
              )
          )
        )
      }
  }

  fun dismissNativeTestDialog() {
    nativeTestJob?.cancel()
    nativeTestJob = null
    _uiState.update {
      it.copy(
        isNativeTestDialogVisible = false,
        nativeTestProgress = it.nativeTestProgress.copy(isRunning = false),
      )
    }
  }

  fun deduplicateScannedConfigs(
    context: Context,
    onPruneWebView: (Map<String, Int>) -> Unit,
  ) {
    val current = _uiState.value.scannedConfigs
    if (current.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    val (unique, removed) = ConfigFormatter.deduplicateScanned(current)
    _uiState.update {
      it.copy(
        scannedConfigs = unique,
        telemetry = it.telemetry.copy(readyCount = unique.size),
      )
    }
    if (removed > 0) {
      onPruneWebView(unique.associate { it.rawUri to it.latencyMs })
    }
    viewModelScope.launch {
      _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_dedup_done, removed)))
    }
  }

  fun copyTopNConfigs(context: Context, limit: Int) {
    val top = _uiState.value.scannedConfigs.sortedBy { it.latencyMs }.take(limit).map { it.rawUri }
    if (top.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    val formatted = formatLinesWithPrefix(top)
    copyRawText(context, formatted.joinToString("\n"))
  }

  fun importTextToVault(context: Context, rawText: String) {
    val parsed = prefs.parseVaultBackup(rawText)
    if (parsed.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_vault_restore_failed)))
      }
      return
    }
    val existing = _uiState.value.vaultConfigs.map { it.rawUri }.toMutableSet()
    val newOnes = parsed.filter { existing.add(it.rawUri) }
    val updated = newOnes + _uiState.value.vaultConfigs
    prefs.saveVault(updated)
    _uiState.update { it.copy(vaultConfigs = updated) }
    viewModelScope.launch {
      if (_uiState.value.settings.hapticsEnabled) _events.send(PingYabEvent.TriggerHaptic)
      _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_vault_imported, newOnes.size)))
    }
  }

  fun testVaultWith10KbProbe(context: Context) {
    val vault = _uiState.value.vaultConfigs
    if (vault.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    val items =
      vault.map {
        ScannedConfigItem(
          rawUri = it.rawUri,
          protocol = it.protocol,
          countryLabel = it.label,
          latencyMs = 9999,
          hostPort = "",
        )
      }
    nativeTestJob?.cancel()
    _uiState.update {
      it.copy(
        isNativeTestDialogVisible = true,
        nativeTestProgress = NativeTestProgress(total = items.size, isRunning = true),
      )
    }
    nativeTestJob =
      viewModelScope.launch {
        val finalProgress =
          NativeEndpointTester.testAllConfigs(items) { progress ->
            _uiState.update { it.copy(nativeTestProgress = progress) }
          }
        val passingUris = finalProgress.results.filter { it.passed }.map { it.item.rawUri }.toSet()
        val updatedVault = vault.filter { it.rawUri in passingUris }
        prefs.saveVault(updatedVault)
        _uiState.update { it.copy(vaultConfigs = updatedVault) }

        if (_uiState.value.settings.hapticsEnabled) {
          _events.send(PingYabEvent.TriggerHaptic)
        }
        _events.send(
          PingYabEvent.ShowMessage(
            context.getString(
              R.string.msg_native_test_summary,
              updatedVault.size,
              finalProgress.failedCount,
            )
          )
        )
      }
  }

  fun backupVaultToDownloads(context: Context) {
    val vault = _uiState.value.vaultConfigs
    if (vault.isEmpty()) {
      viewModelScope.launch {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_no_configs_found)))
      }
      return
    }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    val fileName = "pingyab_vault_$stamp.txt"
    val jsonPayload = prefs.exportVaultAsJson(vault)
    saveTxtFile(
      context = context,
      fileName = fileName,
      content = jsonPayload,
      configCount = vault.size,
      isBase64 = false,
    )
  }

  fun restoreVaultFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val content =
        withContext(Dispatchers.IO) {
          runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          }.getOrNull()
        }
      if (content.isNullOrBlank()) {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_vault_restore_failed)))
        return@launch
      }
      val parsed = prefs.parseVaultBackup(content)
      if (parsed.isEmpty()) {
        _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_vault_restore_failed)))
        return@launch
      }
      val existing = _uiState.value.vaultConfigs.map { it.rawUri }.toMutableSet()
      val merged = parsed.filter { existing.add(it.rawUri) } + _uiState.value.vaultConfigs
      prefs.saveVault(merged)
      _uiState.update { it.copy(vaultConfigs = merged) }
      _events.send(PingYabEvent.ShowMessage(context.getString(R.string.msg_vault_restored, parsed.size)))
    }
  }

  fun runQuickDiagnostics() {
    _uiState.update {
      it.copy(
        isDiagnosticsDialogVisible = true,
        diagnosticsSummary = DiagnosticsSummary(isRunning = true),
      )
    }
    viewModelScope.launch {
      val summary = ConnectivityDiagnostics.runQuickDiagnostics()
      _uiState.update { it.copy(diagnosticsSummary = summary) }
    }
  }

  fun dismissDiagnosticsDialog() {
    _uiState.update { it.copy(isDiagnosticsDialogVisible = false) }
  }

  private fun updateSettings(transform: (ProSettings) -> ProSettings) {
    val updated = transform(_uiState.value.settings)
    prefs.saveSettings(updated)
    _uiState.update { it.copy(settings = updated) }
  }
}
