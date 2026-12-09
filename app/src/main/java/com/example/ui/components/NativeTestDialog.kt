package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.network.NativeTestProgress
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber

@Composable
fun Native10KbTestDialog(
  progress: NativeTestProgress,
  onCopyPassing: () -> Unit,
  onDismiss: () -> Unit,
) {
  val fraction =
    if (progress.total > 0) (progress.completed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
    else 0f

  AlertDialog(
    onDismissRequest = { if (!progress.isRunning) onDismiss() },
    containerColor = MaterialTheme.colorScheme.surface,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Rounded.Speed,
          contentDescription = null,
          tint = ElectricMint,
          modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "تست بومی ۱۰ کیلوبایتی سرورها",
          style = MaterialTheme.typography.titleMedium,
        )
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            if (progress.isRunning) {
              "در حال تست TCP + هندشیک TLS/SNI + آپلود و دانلود ۱۰KB (${progress.completed}/${progress.total})…"
            } else {
              "تست کامل شد • فقط کانفیگ‌های سالم نگه داشته شدند و بقیه حذف شدند."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LinearProgressIndicator(
          progress = { fraction },
          modifier = Modifier.fillMaxWidth().height(6.dp),
          color = ElectricMint,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StatPill(label = "سالم: ${progress.passedCount}", color = ElectricMint, modifier = Modifier.weight(1f))
          StatPill(label = "حذف‌شده: ${progress.failedCount}", color = CoralError, modifier = Modifier.weight(1f))
        }

        if (progress.results.isNotEmpty()) {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(progress.results, key = { it.item.rawUri }) { res ->
              val border = if (res.passed) ElectricMint.copy(alpha = 0.4f) else CoralError.copy(alpha = 0.35f)
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, border),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = if (res.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                    contentDescription = null,
                    tint = if (res.passed) ElectricMint else CoralError,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${res.item.countryLabel} • ${res.item.protocol}",
                      style = MaterialTheme.typography.labelLarge,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = res.detail,
                      style = MaterialTheme.typography.bodyMedium,
                      color = if (res.passed) ElectricMint else WarmAmber,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }

        Text(
          text = "نکته: این تست اتصال واقعی TCP، TLS/SNI و انتقال ۱۰ کیلوبایت داده روی سرور را می‌سنجد؛ برای تست نهایی UUID همچنان در v2rayNG تست بگیرید.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      if (!progress.isRunning && progress.passedCount > 0) {
        Button(
          onClick = onCopyPassing,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("native_test_copy_passing"),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("کپی سالم‌ها (${progress.passedCount})")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("native_test_dismiss"),
      ) {
        Text(if (progress.isRunning) "توقف تست" else "بستن")
      }
    },
  )
}

@Composable
private fun StatPill(label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
  Surface(
    color = color.copy(alpha = 0.14f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    modifier = modifier,
  ) {
    Text(
      text = label,
      color = color,
      style = MaterialTheme.typography.labelLarge,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}
