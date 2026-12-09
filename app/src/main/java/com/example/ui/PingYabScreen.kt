package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.NetworkTransport
import com.example.ui.components.ExportSheetContent
import com.example.ui.components.InspectorSheetContent
import com.example.ui.components.Native10KbTestDialog
import com.example.ui.components.NetworkDiagnosticsDialog
import com.example.ui.components.ProControlsSheetContent
import com.example.ui.components.VaultSheetContent
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber
import com.example.utils.ProxyClientLauncher
import com.example.webview.PingYabWebViewFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PingYabScreen(
  viewModel: PingYabViewModel = viewModel(),
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var isMoreMenuExpanded by remember { mutableStateOf(false) }

  val storagePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.onLegacyStoragePermissionResult(context, granted)
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.onNotificationPermissionResult(context, granted)
    }

  val restoreVaultLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.restoreVaultFromUri(context, uri)
      }
    }

  DisposableEffect(uiState.settings.keepScreenOn) {
    val window = (context as? Activity)?.window
    if (uiState.settings.keepScreenOn) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }

  LaunchedEffect(uiState.settings.textZoomPercent, webViewRef) {
    webViewRef?.settings?.textZoom = uiState.settings.textZoomPercent
  }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is PingYabEvent.ShowMessage -> {
          val actionLabel =
            if (event.savedUri != null) context.getString(R.string.action_share) else null
          val result =
            snackbarHostState.showSnackbar(
              message = event.message,
              actionLabel = actionLabel,
              duration = SnackbarDuration.Short,
            )
          if (result == SnackbarResult.ActionPerformed && event.savedUri != null) {
            shareSavedTxt(context, event.savedUri)
          }
        }
        PingYabEvent.RequestLegacyWritePermission -> {
          storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        PingYabEvent.RequestNotificationPermission -> {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
        PingYabEvent.TriggerHaptic -> {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
      }
    }
  }

  BackHandler(enabled = uiState.activeSheet != null || uiState.isSearchVisible || uiState.canGoBack) {
    when {
      uiState.activeSheet != null -> viewModel.closeSheet()
      uiState.isSearchVisible -> {
        webViewRef?.clearMatches()
        viewModel.setSearchVisible(false)
      }
      uiState.canGoBack -> webViewRef?.goBack()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        TopAppBar(
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface,
              titleContentColor = MaterialTheme.colorScheme.onSurface,
              actionIconContentColor = MaterialTheme.colorScheme.primary,
            ),
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Radar,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("app_title"),
              )
              NetworkStatusPill(uiState = uiState)
              if (uiState.telemetry.isScanning) {
                ScanPulsePill(readyCount = uiState.telemetry.readyCount)
              }
            }
          },
          actions = {
            IconButton(
              onClick = {
                val nextVisible = !uiState.isSearchVisible
                if (!nextVisible) webViewRef?.clearMatches()
                viewModel.setSearchVisible(nextVisible)
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("search_toggle_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = stringResource(R.string.cd_search),
              )
            }
            IconButton(
              onClick = { webViewRef?.reload() },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("reload_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.cd_reload),
              )
            }
            Box {
              IconButton(
                onClick = { isMoreMenuExpanded = true },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("more_menu_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.MoreVert,
                  contentDescription = stringResource(R.string.cd_more_menu),
                )
              }
              DropdownMenu(
                expanded = isMoreMenuExpanded,
                onDismissRequest = { isMoreMenuExpanded = false },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
              ) {
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.action_native_10kb_test)) },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Rounded.Speed,
                      contentDescription = null,
                      tint = ElectricMint,
                    )
                  },
                  onClick = {
                    isMoreMenuExpanded = false
                    PingYabWebViewFactory.stopActiveScanIfRunning(webViewRef) {
                      PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                        viewModel.startNative10KbTest(context, items) { passingMap ->
                          PingYabWebViewFactory.applyNativeTestPruning(webViewRef, passingMap)
                        }
                      }
                    }
                  },
                  modifier = Modifier.testTag("menu_native_10kb_test"),
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.action_net_diagnostics)) },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Rounded.NetworkCheck,
                      contentDescription = null,
                      tint = WarmAmber,
                    )
                  },
                  onClick = {
                    isMoreMenuExpanded = false
                    viewModel.runQuickDiagnostics()
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.action_scroll_top)) },
                  leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                  onClick = {
                    isMoreMenuExpanded = false
                    webViewRef?.scrollTo(0, 0)
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.action_scroll_bottom)) },
                  leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                  onClick = {
                    isMoreMenuExpanded = false
                    webViewRef?.pageDown(true)
                  },
                )
              }
            }
          },
        )

        AnimatedVisibility(visible = uiState.isSearchVisible) {
          FindInPageBar(
            query = uiState.searchQuery,
            matchOrdinal = uiState.searchMatchOrdinal,
            matchTotal = uiState.searchMatchTotal,
            onQueryChanged = { query ->
              viewModel.onSearchQueryChanged(query)
              if (query.isBlank()) {
                webViewRef?.clearMatches()
                viewModel.onFindResultCount(0, 0)
              } else {
                webViewRef?.findAllAsync(query)
              }
            },
            onPrevMatch = { webViewRef?.findNext(false) },
            onNextMatch = { webViewRef?.findNext(true) },
            onClose = {
              webViewRef?.clearMatches()
              viewModel.setSearchVisible(false)
            },
          )
        }

        Box(modifier = Modifier.fillMaxWidth().height(2.dp)) {
          HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
          )
          this@Column.AnimatedVisibility(
            visible = uiState.isLoading,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            LinearProgressIndicator(
              progress = { (uiState.loadProgress / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(2.dp),
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surface,
            )
          }
        }
      }
    },
    bottomBar = {
      ProActionBottomBar(
        readyCount = uiState.telemetry.readyCount,
        vaultCount = uiState.vaultConfigs.size,
        onOpenInspector = {
          PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
            viewModel.setScannedConfigs(items)
          }
          viewModel.openSheet(ProSheetTab.INSPECTOR)
        },
        onOpenVault = { viewModel.openSheet(ProSheetTab.VAULT) },
        onOpenExport = {
          viewModel.refreshInstalledClients(context)
          PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
            viewModel.setScannedConfigs(items)
          }
          viewModel.openSheet(ProSheetTab.EXPORT)
        },
        onOpenControls = { viewModel.openSheet(ProSheetTab.CONTROLS) },
      )
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      AnimatedVisibility(
        visible = uiState.networkStatus.isVpnActive && !uiState.vpnBannerDismissed,
      ) {
        VpnActiveBanner(onDismiss = viewModel::dismissVpnBanner)
      }

      Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
        AndroidView(
          modifier = Modifier.fillMaxSize().testTag("pingyab_webview"),
          factory = { ctx ->
            PingYabWebViewFactory.create(
              context = ctx,
              initialTextZoom = uiState.settings.textZoomPercent,
              onProgressChanged = viewModel::onProgressChanged,
              onLoadingChanged = viewModel::onLoadingChanged,
              onCanGoBackChanged = viewModel::onCanGoBackChanged,
              onSaveTxtRequested = { fileName, content ->
                viewModel.saveTxtFile(ctx, fileName, content)
              },
              onTextCopied = viewModel::onTextCopiedFromWeb,
              onTelemetryUpdate = viewModel::onTelemetryUpdate,
              onScanFinished = viewModel::onScanFinished,
              onFindResultCount = viewModel::onFindResultCount,
            ).also { created -> webViewRef = created }
          },
        )
      }
    }
  }

  val activeSheet = uiState.activeSheet
  if (activeSheet != null) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = viewModel::closeSheet,
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      when (activeSheet) {
        ProSheetTab.INSPECTOR -> {
          InspectorSheetContent(
            uiState = uiState,
            onRefreshExtract = {
              PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                viewModel.setScannedConfigs(items)
              }
            },
            onFilterChanged = viewModel::setInspectorProtocolFilter,
            onCountryFilterChanged = viewModel::setInspectorCountryFilter,
            onDeduplicate = {
              viewModel.deduplicateScannedConfigs(context) { remainingMap ->
                PingYabWebViewFactory.applyNativeTestPruning(webViewRef, remainingMap)
              }
            },
            onCopyTopN = { n -> viewModel.copyTopNConfigs(context, n) },
            onCopyConfig = { uri -> viewModel.copyRawText(context, uri) },
            onSaveToVault = { item ->
              viewModel.addToVault(context, item.rawUri, item.countryLabel, item.protocol)
            },
            onShareConfig = { uri -> ProxyClientLauncher.shareText(context, uri) },
          )
        }
        ProSheetTab.VAULT -> {
          VaultSheetContent(
            uiState = uiState,
            onSearchChanged = viewModel::setVaultSearchQuery,
            onFilterChanged = viewModel::setVaultProtocolFilter,
            onSaveLastCopied = { viewModel.addToVault(context, uiState.lastCopiedText) },
            onImportManualText = { raw -> viewModel.importTextToVault(context, raw) },
            onTestVault10Kb = { viewModel.testVaultWith10KbProbe(context) },
            onBackupVault = { viewModel.backupVaultToDownloads(context) },
            onRestoreVault = {
              restoreVaultLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
            },
            onCopyConfig = { uri -> viewModel.copyRawText(context, uri) },
            onCopyAllVault = { items ->
              val formatted = viewModel.formatLinesWithPrefix(items.map { it.rawUri })
              viewModel.copyRawText(context, formatted.joinToString("\n"))
            },
            onShareConfig = { uri -> ProxyClientLauncher.shareText(context, uri) },
            onDeleteConfig = viewModel::removeFromVault,
            onClearVault = viewModel::clearVault,
          )
        }
        ProSheetTab.EXPORT -> {
          val liveLines = uiState.scannedConfigs.map { it.rawUri }
          ExportSheetContent(
            uiState = uiState,
            onExportPrefixChanged = viewModel::setExportPrefix,
            onCopyTopN = { n -> viewModel.copyTopNConfigs(context, n) },
            onSavePlainTxt = {
              PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                viewModel.setScannedConfigs(items)
                viewModel.exportConfigsAsTxt(context, items.map { it.rawUri }, asBase64 = false)
              }
            },
            onSaveBase64Txt = {
              PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                viewModel.setScannedConfigs(items)
                viewModel.exportConfigsAsTxt(context, items.map { it.rawUri }, asBase64 = true)
              }
            },
            onCopyBase64 = {
              PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                viewModel.setScannedConfigs(items)
                if (items.isEmpty()) {
                  viewModel.exportConfigsAsTxt(context, emptyList(), asBase64 = true)
                } else {
                  val formatted = viewModel.formatLinesWithPrefix(items.map { it.rawUri })
                  val b64 = ProxyClientLauncher.encodeBase64Subscription(formatted)
                  viewModel.copyRawText(context, b64)
                }
              }
            },
            onShareAll = {
              PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                viewModel.setScannedConfigs(items)
                if (items.isNotEmpty()) {
                  val formatted = viewModel.formatLinesWithPrefix(items.map { it.rawUri })
                  ProxyClientLauncher.shareText(context, formatted.joinToString("\n"))
                } else {
                  viewModel.exportConfigsAsTxt(context, emptyList(), asBase64 = false)
                }
              }
            },
            onOpenClient = { client ->
              PingYabWebViewFactory.extractScannedConfigs(webViewRef) { items ->
                val list = if (items.isNotEmpty()) items.map { it.rawUri } else liveLines
                viewModel.copyAndOpenClient(context, viewModel.formatLinesWithPrefix(list), client)
              }
            },
            onClearHistory = viewModel::clearDownloadHistory,
          )
        }
        ProSheetTab.CONTROLS -> {
          ProControlsSheetContent(
            settings = uiState.settings,
            onKeepScreenOnChanged = viewModel::setKeepScreenOn,
            onNotifyOnScanFinishChanged = { enabled ->
              viewModel.setNotifyOnScanFinish(context, enabled)
            },
            onHapticsChanged = viewModel::setHapticsEnabled,
            onTextZoomChanged = viewModel::setTextZoom,
            onClearWebDataConfirmed = {
              PingYabWebViewFactory.clearAllWebData(webViewRef)
              viewModel.notifyCacheCleared(context)
              viewModel.closeSheet()
            },
          )
        }
      }
    }
  }

  if (uiState.isNativeTestDialogVisible) {
    Native10KbTestDialog(
      progress = uiState.nativeTestProgress,
      onCopyPassing = {
        val passingLines = uiState.scannedConfigs.map { it.rawUri }
        if (passingLines.isNotEmpty()) {
          viewModel.copyRawText(context, passingLines.joinToString("\n"))
        }
      },
      onDismiss = viewModel::dismissNativeTestDialog,
    )
  }

  if (uiState.isDiagnosticsDialogVisible) {
    NetworkDiagnosticsDialog(
      summary = uiState.diagnosticsSummary,
      onRerun = viewModel::runQuickDiagnostics,
      onDismiss = viewModel::dismissDiagnosticsDialog,
    )
  }
}

@Composable
private fun NetworkStatusPill(uiState: PingYabUiState) {
  val status = uiState.networkStatus
  val (label, tint, icon) =
    when {
      status.isVpnActive -> Triple("VPN", WarmAmber, Icons.Rounded.WarningAmber)
      status.transport == NetworkTransport.WIFI ->
        Triple(stringResource(R.string.net_wifi), ElectricMint, Icons.Rounded.Wifi)
      status.transport == NetworkTransport.CELLULAR ->
        Triple(stringResource(R.string.net_cellular), ElectricMint, Icons.Rounded.Wifi)
      status.isOnline -> Triple("آنلاین", ElectricMint, Icons.Rounded.Wifi)
      else -> Triple(stringResource(R.string.net_offline), MaterialTheme.colorScheme.error, Icons.Rounded.WifiOff)
    }

  Surface(
    color = tint.copy(alpha = 0.14f),
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
      Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
  }
}

@Composable
private fun ScanPulsePill(readyCount: Int) {
  Surface(
    color = ElectricMint.copy(alpha = 0.16f),
    shape = RoundedCornerShape(20.dp),
  ) {
    Text(
      text = "اسکن • $readyCount",
      style = MaterialTheme.typography.labelLarge,
      color = ElectricMint,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      maxLines = 1,
    )
  }
}

@Composable
private fun VpnActiveBanner(onDismiss: () -> Unit) {
  Surface(
    color = WarmAmber.copy(alpha = 0.15f),
    modifier = Modifier.fillMaxWidth().testTag("vpn_warning_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Rounded.WarningAmber,
        contentDescription = null,
        tint = WarmAmber,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.vpn_warning_title),
        style = MaterialTheme.typography.bodyMedium,
        color = WarmAmber,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          Icons.Rounded.Close,
          contentDescription = stringResource(R.string.cd_close_search),
          tint = WarmAmber,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun FindInPageBar(
  query: String,
  matchOrdinal: Int,
  matchTotal: Int,
  onQueryChanged: (String) -> Unit,
  onPrevMatch: () -> Unit,
  onNextMatch: () -> Unit,
  onClose: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChanged,
      singleLine = true,
      placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1) },
      modifier = Modifier.weight(1f).testTag("find_in_page_input"),
    )
    if (query.isNotEmpty()) {
      Text(
        text = "$matchOrdinal/$matchTotal",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
    }
    IconButton(onClick = onPrevMatch, modifier = Modifier.minimumInteractiveComponentSize()) {
      Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.cd_prev_match))
    }
    IconButton(onClick = onNextMatch, modifier = Modifier.minimumInteractiveComponentSize()) {
      Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.cd_next_match))
    }
    IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
      Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_search))
    }
  }
}

@Composable
private fun ProActionBottomBar(
  readyCount: Int,
  vaultCount: Int,
  onOpenInspector: () -> Unit,
  onOpenVault: () -> Unit,
  onOpenExport: () -> Unit,
  onOpenControls: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 3.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BottomProTabItem(
          icon = Icons.AutoMirrored.Rounded.ListAlt,
          label = if (readyCount > 0) "نتایج ($readyCount)" else stringResource(R.string.tab_inspector),
          tint = ElectricMint,
          onClick = onOpenInspector,
          testTag = "tab_inspector_button",
          modifier = Modifier.weight(1f),
        )
        BottomProTabItem(
          icon = Icons.Rounded.Bookmark,
          label = if (vaultCount > 0) "خزانه ($vaultCount)" else stringResource(R.string.tab_vault),
          tint = WarmAmber,
          onClick = onOpenVault,
          testTag = "tab_vault_button",
          modifier = Modifier.weight(1f),
        )
        BottomProTabItem(
          icon = Icons.Rounded.Download,
          label = stringResource(R.string.tab_export),
          tint = MaterialTheme.colorScheme.onSurface,
          onClick = onOpenExport,
          testTag = "tab_export_button",
          modifier = Modifier.weight(1f),
        )
        BottomProTabItem(
          icon = Icons.Rounded.Settings,
          label = stringResource(R.string.tab_controls),
          tint = MaterialTheme.colorScheme.onSurface,
          onClick = onOpenControls,
          testTag = "tab_controls_button",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun BottomProTabItem(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .minimumInteractiveComponentSize()
        .padding(vertical = 6.dp, horizontal = 4.dp)
        .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    Spacer(Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun shareSavedTxt(context: android.content.Context, uri: Uri) {
  runCatching {
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(
      Intent.createChooser(shareIntent, context.getString(R.string.action_share))
    )
  }
}
