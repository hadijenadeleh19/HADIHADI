package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.downloads.SaveTxtResult
import com.example.downloads.TxtDownloadSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingTxtExport(val fileName: String, val content: String)

data class PingYabUiState(
  val loadProgress: Int = 0,
  val isLoading: Boolean = true,
  val canGoBack: Boolean = false,
)

sealed interface PingYabEvent {
  data class ShowMessage(val message: String, val savedUri: Uri? = null) : PingYabEvent

  data object RequestLegacyWritePermission : PingYabEvent
}

class PingYabViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(PingYabUiState())
  val uiState: StateFlow<PingYabUiState> = _uiState.asStateFlow()

  private val _events = Channel<PingYabEvent>(Channel.BUFFERED)
  val events = _events.receiveAsFlow()

  private var pendingExport: PendingTxtExport? = null

  fun onProgressChanged(progress: Int) {
    _uiState.update { it.copy(loadProgress = progress.coerceIn(0, 100)) }
  }

  fun onLoadingChanged(isLoading: Boolean) {
    _uiState.update { it.copy(isLoading = isLoading) }
  }

  fun onCanGoBackChanged(canGoBack: Boolean) {
    _uiState.update { it.copy(canGoBack = canGoBack) }
  }

  fun saveTxtFile(context: Context, fileName: String, content: String) {
    val appContext = context.applicationContext
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          TxtDownloadSaver.saveToDownloads(appContext, fileName, content)
        }
      when (result) {
        is SaveTxtResult.Success -> {
          pendingExport = null
          _events.send(
            PingYabEvent.ShowMessage(
              message = appContext.getString(R.string.msg_saved_downloads, result.displayName),
              savedUri = result.uri,
            )
          )
        }
        SaveTxtResult.NeedsLegacyStoragePermission -> {
          pendingExport = PendingTxtExport(fileName, content)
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
      saveTxtFile(context, pending.fileName, pending.content)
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
}
