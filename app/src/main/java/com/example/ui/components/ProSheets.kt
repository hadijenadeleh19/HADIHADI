package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.DownloadHistoryItem
import com.example.data.InstalledProxyClient
import com.example.data.ProSettings
import com.example.data.SavedConfigItem
import com.example.data.ScannedConfigItem
import com.example.ui.PingYabUiState
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber
import com.example.utils.ConfigFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val PROTOCOLS = listOf("ALL", "REALITY", "VLESS", "VMESS", "TROJAN", "SS")

@Composable
fun InspectorSheetContent(
  uiState: PingYabUiState,
  onRefreshExtract: () -> Unit,
  onFilterChanged: (String) -> Unit,
  onCountryFilterChanged: (String) -> Unit,
  onDeduplicate: () -> Unit,
  onCopyTopN: (Int) -> Unit,
  onCopyConfig: (String) -> Unit,
  onSaveToVault: (ScannedConfigItem) -> Unit,
  onShareConfig: (String) -> Unit,
) {
  val countries =
    remember(uiState.scannedConfigs) {
      listOf("ALL") + uiState.scannedConfigs.map { it.countryLabel }.filter { it.isNotBlank() }.distinct()
    }

  val filtered =
    remember(uiState.scannedConfigs, uiState.inspectorProtocolFilter, uiState.inspectorCountryFilter) {
      uiState.scannedConfigs.filter { item ->
        val matchesProto =
          uiState.inspectorProtocolFilter == "ALL" ||
            item.protocol.contains(uiState.inspectorProtocolFilter, ignoreCase = true)
        val matchesCountry =
          uiState.inspectorCountryFilter == "ALL" || item.countryLabel == uiState.inspectorCountryFilter
        matchesProto && matchesCountry
      }
    }

  val analytics = remember(filtered) { ConfigFormatter.computeAnalytics(filtered) }

  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("بازرس نتایج زنده", style = MaterialTheme.typography.titleMedium)
        Text(
          text = "مرتب‌شده بر اساس کمترین پینگ (${filtered.size} کانفیگ)",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      OutlinedButton(
        onClick = onRefreshExtract,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("inspector_refresh_button"),
      ) {
        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("بروزرسانی")
      }
    }

    if (analytics.totalCount > 0) {
      Spacer(Modifier.height(8.dp))
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "بهترین: ${analytics.minMs}ms",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricMint,
          )
          Text(
            text = "میانگین: ${analytics.averageMs}ms",
            style = MaterialTheme.typography.labelLarge,
            color = WarmAmber,
          )
          Text(
            text = analytics.topCountry,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onCopyTopN(3) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Text("کپی ۳ تای برتر")
        }
        OutlinedButton(
          onClick = { onCopyTopN(5) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Text("کپی ۵ تای برتر")
        }
        OutlinedButton(
          onClick = onDeduplicate,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("حذف تکراری‌ها")
        }
      }
    }

    Spacer(Modifier.height(8.dp))
    ProtocolFilterRow(selected = uiState.inspectorProtocolFilter, onSelected = onFilterChanged)

    if (countries.size > 2) {
      Spacer(Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        countries.forEach { country ->
          val label = if (country == "ALL") "همه کشورها" else country
          FilterChip(
            selected = uiState.inspectorCountryFilter == country,
            onClick = { onCountryFilterChanged(country) },
            label = { Text(label) },
          )
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    if (filtered.isEmpty()) {
      EmptySheetState(
        title = "هنوز کانفیگی دریافت نشده",
        subtitle = "ابتدا در صفحه اصلی دکمه «شروع اسکن» را بزنید و سپس بروزرسانی را لمس کنید.",
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(filtered, key = { it.rawUri }) { item ->
          val pingColor =
            when {
              item.latencyMs < 200 -> ElectricMint
              item.latencyMs < 400 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
              else -> WarmAmber
            }
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = item.countryLabel,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Surface(
                  color = pingColor.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = if (item.latencyMs < 9999) "${item.latencyMs}ms" else "آماده",
                    color = pingColor,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
              Spacer(Modifier.height(4.dp))
              Text(
                text = "${item.protocol} • ${item.hostPort.ifBlank { item.rawUri.take(36) }}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { onCopyConfig(item.rawUri) },
                  modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("کپی")
                }
                OutlinedButton(
                  onClick = { onSaveToVault(item) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Rounded.BookmarkAdd, contentDescription = "ذخیره در خزانه", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                  onClick = { onShareConfig(item.rawUri) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری", modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun VaultSheetContent(
  uiState: PingYabUiState,
  onSearchChanged: (String) -> Unit,
  onFilterChanged: (String) -> Unit,
  onSaveLastCopied: () -> Unit,
  onImportManualText: (String) -> Unit,
  onTestVault10Kb: () -> Unit,
  onBackupVault: () -> Unit,
  onRestoreVault: () -> Unit,
  onCopyConfig: (String) -> Unit,
  onCopyAllVault: (List<SavedConfigItem>) -> Unit,
  onShareConfig: (String) -> Unit,
  onDeleteConfig: (String) -> Unit,
  onClearVault: () -> Unit,
) {
  var showImportDialog by remember { mutableStateOf(false) }
  var importText by remember { mutableStateOf("") }

  val filtered =
    remember(uiState.vaultConfigs, uiState.vaultSearchQuery, uiState.vaultProtocolFilter) {
      uiState.vaultConfigs.filter { item ->
        val matchesProto =
          uiState.vaultProtocolFilter == "ALL" ||
            item.protocol.contains(uiState.vaultProtocolFilter, ignoreCase = true)
        val q = uiState.vaultSearchQuery.trim()
        val matchesQuery =
          q.isEmpty() ||
            item.label.contains(q, ignoreCase = true) ||
            item.rawUri.contains(q, ignoreCase = true)
        matchesProto && matchesQuery
      }
    }

  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("خزانه کانفیگ‌های منتخب", style = MaterialTheme.typography.titleMedium)
        Text(
          text = "${uiState.vaultConfigs.size} کانفیگ ذخیره‌شده دائمی",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
          onClick = { showImportDialog = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("vault_import_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("افزودن")
        }
        if (uiState.lastCopiedText.contains("://")) {
          OutlinedButton(
            onClick = onSaveLastCopied,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("vault_save_last_button"),
          ) {
            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
          }
        }
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(onClick = onTestVault10Kb, modifier = Modifier.minimumInteractiveComponentSize()) {
        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricMint)
        Spacer(Modifier.width(4.dp))
        Text("تست ۱۰KB خزانه")
      }
      OutlinedButton(onClick = onBackupVault, modifier = Modifier.minimumInteractiveComponentSize()) {
        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("پشتیبان‌گیری")
      }
      OutlinedButton(onClick = onRestoreVault, modifier = Modifier.minimumInteractiveComponentSize()) {
        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("بازیابی")
      }
    }

    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
      value = uiState.vaultSearchQuery,
      onValueChange = onSearchChanged,
      singleLine = true,
      placeholder = { Text("جست‌وجو در نام یا آدرس کانفیگ…") },
      modifier = Modifier.fillMaxWidth().testTag("vault_search_input"),
    )
    Spacer(Modifier.height(8.dp))
    ProtocolFilterRow(selected = uiState.vaultProtocolFilter, onSelected = onFilterChanged)

    if (filtered.isNotEmpty()) {
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { onCopyAllVault(filtered) },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("کپی همه (${filtered.size})")
        }
        OutlinedButton(
          onClick = onClearVault,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Rounded.DeleteSweep, contentDescription = "پاک کردن خزانه", modifier = Modifier.size(18.dp))
        }
      }
    }

    Spacer(Modifier.height(10.dp))

    if (filtered.isEmpty()) {
      EmptySheetState(
        title = "خزانه خالی است",
        subtitle = "از بخش «بازرس نتایج» کانفیگ‌ها را ذخیره کنید یا با دکمه «افزودن» متن کانفیگ‌ها را وارد نمایید.",
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(filtered, key = { it.id }) { item ->
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${item.protocol} • ${item.rawUri.take(44)}…",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = { onCopyConfig(item.rawUri) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "کپی")
              }
              IconButton(
                onClick = { onShareConfig(item.rawUri) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری")
              }
              IconButton(
                onClick = { onDeleteConfig(item.id) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  Icons.Rounded.BookmarkRemove,
                  contentDescription = "حذف از خزانه",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showImportDialog) {
    AlertDialog(
      onDismissRequest = { showImportDialog = false },
      title = { Text("افزودن دستی کانفیگ به خزانه") },
      text = {
        OutlinedTextField(
          value = importText,
          onValueChange = { importText = it },
          minLines = 4,
          maxLines = 8,
          placeholder = { Text("لینک‌های vless://، vmess://، trojan:// یا ss:// را اینجا قرار دهید…") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onImportManualText(importText)
            importText = ""
            showImportDialog = false
          }
        ) {
          Text("افزودن")
        }
      },
      dismissButton = {
        TextButton(onClick = { showImportDialog = false }) { Text("انصراف") }
      },
    )
  }
}

@Composable
fun ExportSheetContent(
  uiState: PingYabUiState,
  onExportPrefixChanged: (String) -> Unit,
  onCopyTopN: (Int) -> Unit,
  onSavePlainTxt: () -> Unit,
  onSaveBase64Txt: () -> Unit,
  onCopyBase64: () -> Unit,
  onShareAll: () -> Unit,
  onOpenClient: (InstalledProxyClient) -> Unit,
  onClearHistory: () -> Unit,
) {
  val readyCount = uiState.scannedConfigs.size
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("خروجی پیشرفته و انتقال به کلاینت", style = MaterialTheme.typography.titleMedium)
    Text(
      text =
        if (readyCount > 0) "$readyCount کانفیگ آماده برای خروجی یا انتقال مستقیم"
        else "پس از پایان اسکن، گزینه‌های خروجی روی نتایج زنده اعمال می‌شوند.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
      value = uiState.settings.exportPrefix,
      onValueChange = onExportPrefixChanged,
      singleLine = true,
      label = { Text("پیشوند دلخواه روی اسم کانفیگ‌ها (اختیاری)") },
      placeholder = { Text("مثلاً PingYab") },
      modifier = Modifier.fillMaxWidth(),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = { onCopyTopN(5) },
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
      ) {
        Text("کپی ۵ تای برتر")
      }
      OutlinedButton(
        onClick = { onCopyTopN(10) },
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
      ) {
        Text("کپی ۱۰ تای برتر")
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onSavePlainTxt,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_plain_txt_button"),
      ) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("فایل TXT ساده")
      }
      Button(
        onClick = onSaveBase64Txt,
        colors = ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
        ),
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_base64_txt_button"),
      ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("فایل ساب Base64")
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = onCopyBase64,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("کپی ساب Base64")
      }
      OutlinedButton(
        onClick = onShareAll,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("اشتراک‌گذاری همه")
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    Text("باز کردن سریع در اپلیکیشن پروکسی", style = MaterialTheme.typography.titleMedium)
    if (uiState.installedClients.isEmpty()) {
      Text(
        text = "اپلیکیشن v2rayNG یا Hiddify روی دستگاه شناسایی نشد؛ می‌توانید از «اشتراک‌گذاری همه» استفاده کنید.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        uiState.installedClients.forEach { client ->
          Button(
            onClick = { onOpenClient(client) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("کپی و باز کردن ${client.displayName}")
          }
        }
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("تاریخچه دانلودهای TXT", style = MaterialTheme.typography.titleMedium)
      }
      if (uiState.downloadHistory.isNotEmpty()) {
        TextButton(onClick = onClearHistory) { Text("پاک کردن") }
      }
    }

    if (uiState.downloadHistory.isEmpty()) {
      Text(
        text = "هنوز فایلی ذخیره نشده است.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      uiState.downloadHistory.take(8).forEach { entry ->
        DownloadHistoryRow(entry)
      }
    }

    Spacer(Modifier.height(20.dp))
  }
}

@Composable
private fun DownloadHistoryRow(entry: DownloadHistoryItem) {
  val timeText =
    remember(entry.savedAtMillis) {
      SimpleDateFormat("HH:mm • MM/dd", Locale.getDefault()).format(Date(entry.savedAtMillis))
    }
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(entry.fileName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(
          text = "${entry.configCount} کانفیگ • ${if (entry.isBase64) "Base64" else "متن ساده"} • $timeText",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun ProControlsSheetContent(
  settings: ProSettings,
  onKeepScreenOnChanged: (Boolean) -> Unit,
  onNotifyOnScanFinishChanged: (Boolean) -> Unit,
  onHapticsChanged: (Boolean) -> Unit,
  onTextZoomChanged: (Int) -> Unit,
  onClearWebDataConfirmed: () -> Unit,
) {
  var showClearDialog by remember { mutableStateOf(false) }

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("تنظیمات حرفه‌ای اپلیکیشن", style = MaterialTheme.typography.titleMedium)

    ControlSwitchRow(
      icon = Icons.Rounded.ScreenLockPortrait,
      title = "نگه داشتن صفحه روشن هنگام اسکن",
      subtitle = "جلوگیری از خاموش شدن نمایشگر در اسکن‌های طولانی",
      checked = settings.keepScreenOn,
      onCheckedChange = onKeepScreenOnChanged,
      testTag = "switch_keep_screen_on",
    )

    ControlSwitchRow(
      icon = Icons.Rounded.NotificationsActive,
      title = "اعلان پایان اسکن",
      subtitle = "ارسال نوتیفیکیشن به محض آماده شدن نتایج",
      checked = settings.notifyOnScanFinish,
      onCheckedChange = onNotifyOnScanFinishChanged,
      testTag = "switch_notify_scan",
    )

    ControlSwitchRow(
      icon = Icons.Rounded.Vibration,
      title = "بازخورد لرزشی (Haptic)",
      subtitle = "ویبره کوتاه هنگام کپی، ذخیره فایل و پایان اسکن",
      checked = settings.hapticsEnabled,
      onCheckedChange = onHapticsChanged,
      testTag = "switch_haptics",
    )

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      shape = RoundedCornerShape(16.dp),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("بزرگنمایی متن صفحه", style = MaterialTheme.typography.titleMedium)
          }
          TextButton(onClick = { onTextZoomChanged(100) }) {
            Text("${settings.textZoomPercent}% (بازنشانی)")
          }
        }
        Slider(
          value = settings.textZoomPercent.toFloat(),
          onValueChange = { onTextZoomChanged((it / 5f).roundToInt() * 5) },
          valueRange = 80f..140f,
          steps = 11,
          colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
          ),
        )
      }
    }

    OutlinedButton(
      onClick = { showClearDialog = true },
      modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("clear_web_data_button"),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
    ) {
      Icon(
        Icons.Rounded.DeleteSweep,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text("پاکسازی کش مرورگر و اسکن‌های ذخیره‌شده", color = MaterialTheme.colorScheme.error)
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          Icons.Rounded.Info,
          contentDescription = null,
          tint = ElectricMint,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "PingYab v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(20.dp))
  }

  if (showClearDialog) {
    AlertDialog(
      onDismissRequest = { showClearDialog = false },
      title = { Text("پاکسازی کش و تاریخچه وب") },
      text = { Text("تنظیمات صفحه اسکن و آخرین نتایج ذخیره‌شده در WebView پاک شده و صفحه دوباره بارگذاری می‌شود. خزانه منتخب شما دست‌نخورده می‌ماند.") },
      confirmButton = {
        Button(
          onClick = {
            showClearDialog = false
            onClearWebDataConfirmed()
          }
        ) {
          Text("پاکسازی")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearDialog = false }) { Text("انصراف") }
      },
    )
  }
}

@Composable
private fun ControlSwitchRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shape = RoundedCornerShape(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(8.dp))
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier.testTag(testTag),
      )
    }
  }
}

@Composable
private fun ProtocolFilterRow(selected: String, onSelected: (String) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PROTOCOLS.forEach { proto ->
      val label = if (proto == "ALL") "همه" else proto
      FilterChip(
        selected = selected == proto,
        onClick = { onSelected(proto) },
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
          selectedLabelColor = MaterialTheme.colorScheme.primary,
        ),
      )
    }
  }
}

@Composable
private fun EmptySheetState(title: String, subtitle: String) {
  Box(
    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(6.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
