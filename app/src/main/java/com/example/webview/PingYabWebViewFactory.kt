package com.example.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.PingYabPreferences
import com.example.data.ScannedConfigItem
import org.json.JSONArray
import org.json.JSONObject

object PingYabWebViewFactory {

  const val ASSET_URL = "file:///android_asset/pingyab.html"
  private const val COSMIC_BG_COLOR = 0xFF0E1033.toInt()

  private val ANDROID_BRIDGE_SHIM_JS =
    """
    (function() {
      if (window.__pingYabAndroidPatched) return;
      window.__pingYabAndroidPatched = true;
      window.__pingYabSilentCapture = false;
      window.__pingYabCapturedLines = '';

      if (window.AndroidPingYab) {
        var copyImpl = function(text) {
          var str = String(text == null ? '' : text);
          if (window.__pingYabSilentCapture) {
            window.__pingYabCapturedLines = str;
            return Promise.resolve();
          }
          return new Promise(function(resolve, reject) {
            try {
              var ok = window.AndroidPingYab.copyText(str);
              if (ok) resolve(); else reject(new Error('Clipboard write failed'));
            } catch (err) {
              reject(err);
            }
          });
        };
        try {
          Object.defineProperty(navigator, 'clipboard', {
            configurable: true,
            value: { writeText: copyImpl }
          });
        } catch (e) {
          if (navigator.clipboard) {
            navigator.clipboard.writeText = copyImpl;
          }
        }
      }

      var origCreateObjectURL = URL.createObjectURL.bind(URL);
      var origRevokeObjectURL = URL.revokeObjectURL.bind(URL);
      var blobMap = new Map();

      URL.createObjectURL = function(obj) {
        var url = origCreateObjectURL(obj);
        if (typeof Blob !== 'undefined' && obj instanceof Blob) {
          blobMap.set(url, obj);
        }
        return url;
      };

      URL.revokeObjectURL = function(url) {
        setTimeout(function() {
          blobMap.delete(url);
          try { origRevokeObjectURL(url); } catch (_) {}
        }, 1500);
      };

      var origAnchorClick = HTMLAnchorElement.prototype.click;
      HTMLAnchorElement.prototype.click = function() {
        try {
          var href = this.getAttribute('href') || this.href || '';
          var dl = this.getAttribute('download');
          if (window.AndroidPingYab && dl !== null && href.indexOf('blob:') === 0) {
            var fileName = dl || 'configs.txt';
            var blob = blobMap.get(href);
            if (blob) {
              if (typeof blob.text === 'function') {
                blob.text().then(function(txt) {
                  window.AndroidPingYab.saveTxtFile(fileName, txt);
                });
                return;
              }
              var reader = new FileReader();
              reader.onload = function() {
                window.AndroidPingYab.saveTxtFile(fileName, String(reader.result || ''));
              };
              reader.readAsText(blob);
              return;
            }
            fetch(href).then(function(r) { return r.text(); }).then(function(txt) {
              window.AndroidPingYab.saveTxtFile(fileName, txt);
            });
            return;
          }
        } catch (_) {}
        return origAnchorClick.apply(this, arguments);
      };

      window.__pingYabExtractConfigs = function() {
        try {
          var allBtn = document.getElementById('all');
          var stEl = document.getElementById('st');
          if (!allBtn || allBtn.disabled) return '[]';
          var prevSt = stEl ? stEl.textContent : '';
          window.__pingYabCapturedLines = '';
          window.__pingYabSilentCapture = true;
          allBtn.click();
          var rawText = window.__pingYabCapturedLines || '';
          setTimeout(function() {
            window.__pingYabSilentCapture = false;
            if (stEl && prevSt) stEl.textContent = prevSt;
          }, 30);

          var lines = rawText.split(/\r?\n/).filter(function(l) { return l.trim().length > 0; });
          window.__pingYabLastExtracted = lines;
          var rows = Array.prototype.slice.call(document.querySelectorAll('#grid .rw'));
          var out = lines.map(function(rawUri, idx) {
            var row = rows[idx];
            var card = row ? row.closest('.cd') : null;
            var country = card && card.querySelector('.hd b') ? card.querySelector('.hd b').textContent.trim() : '';
            var proto = row && row.querySelector('.pb') ? row.querySelector('.pb').textContent.trim() : '';
            var msText = row && row.querySelector('.ms') ? row.querySelector('.ms').textContent.trim() : '';
            var hostPort = row && row.querySelector('code') ? row.querySelector('code').textContent.trim() : '';
            return {
              rawUri: rawUri,
              country: country,
              proto: proto,
              msText: msText,
              hostPort: hostPort
            };
          });
          return JSON.stringify(out);
        } catch (e) {
          window.__pingYabSilentCapture = false;
          return '[]';
        }
      };

      window.__pingYabVerifiedLines = null;
      var toFa = function(n) {
        try { return (+n || 0).toLocaleString('fa-IR'); } catch (_) { return String(n); }
      };

      var goBtnEl = document.getElementById('go');
      if (goBtnEl) {
        goBtnEl.addEventListener('click', function() {
          window.__pingYabVerifiedLines = null;
        }, true);
      }

      var allBtnEl = document.getElementById('all');
      if (allBtnEl) {
        allBtnEl.addEventListener('click', function(e) {
          if (window.__pingYabVerifiedLines && !window.__pingYabSilentCapture && window.AndroidPingYab) {
            e.stopImmediatePropagation();
            e.preventDefault();
            var txt = window.__pingYabVerifiedLines.join('\n');
            var ok = window.AndroidPingYab.copyText(txt);
            var stEl = document.getElementById('st');
            if (stEl) stEl.textContent = ok ? '✓ همهٔ کانفیگ‌های تأییدشده کپی شد' : 'کپی نشد';
          }
        }, true);
      }

      var dlBtnEl = document.getElementById('dl');
      if (dlBtnEl) {
        dlBtnEl.addEventListener('click', function(e) {
          if (window.__pingYabVerifiedLines && window.AndroidPingYab) {
            e.stopImmediatePropagation();
            e.preventDefault();
            window.AndroidPingYab.saveTxtFile('configs.txt', window.__pingYabVerifiedLines.join('\n'));
          }
        }, true);
      }

      var gridRootEl = document.getElementById('grid');
      if (gridRootEl) {
        gridRootEl.addEventListener('click', function(e) {
          if (!window.__pingYabVerifiedLines || !window.AndroidPingYab) return;
          var btn = e.target && e.target.closest ? e.target.closest('button') : null;
          if (!btn) return;
          if (btn.dataset && btn.dataset.verifiedUri) {
            e.stopImmediatePropagation();
            e.preventDefault();
            var ok = window.AndroidPingYab.copyText(btn.dataset.verifiedUri);
            var stEl = document.getElementById('st');
            if (stEl) stEl.textContent = ok ? '✓ کپی شد — در v2rayNG: + ← Import config from clipboard' : 'کپی نشد';
          } else if (btn.dataset && btn.dataset.c) {
            var card = btn.closest('.cd');
            var uris = card ? Array.prototype.slice.call(card.querySelectorAll('.rw button[data-verified-uri]')).map(function(b) { return b.dataset.verifiedUri; }) : [];
            if (uris.length) {
              e.stopImmediatePropagation();
              e.preventDefault();
              var ok2 = window.AndroidPingYab.copyText(uris.join('\n'));
              var stEl2 = document.getElementById('st');
              if (stEl2) stEl2.textContent = ok2 ? '✓ کپی شد — در v2rayNG: + ← Import config from clipboard' : 'کپی نشد';
            }
          }
        }, true);
      }

      window.__pingYabPruneFailed = function(passingMap) {
        try {
          var extracted = window.__pingYabLastExtracted || [];
          var rows = Array.prototype.slice.call(document.querySelectorAll('#grid .rw'));
          var kept = [];
          rows.forEach(function(row, idx) {
            var rawUri = extracted[idx];
            if (rawUri && Object.prototype.hasOwnProperty.call(passingMap, rawUri)) {
              var ms = passingMap[rawUri];
              var msEl = row.querySelector('.ms');
              if (msEl) {
                msEl.textContent = toFa(ms) + 'ms';
                msEl.className = 'ms ' + (ms < 200 ? 't1' : (ms < 400 ? 't2' : 't3'));
              }
              var cpBtn = row.querySelector('button');
              if (cpBtn) cpBtn.dataset.verifiedUri = rawUri;
              kept.push(rawUri);
            } else {
              row.remove();
            }
          });

          var cards = Array.prototype.slice.call(document.querySelectorAll('#grid .cd'));
          cards.forEach(function(card) {
            var remRows = card.querySelectorAll('.rw');
            if (!remRows.length) {
              card.remove();
            } else {
              var span = card.querySelector('.hd span');
              if (span) span.textContent = toFa(remRows.length) + '/' + toFa(remRows.length);
              var em = card.querySelector('.em');
              if (em) em.remove();
            }
          });

          window.__pingYabVerifiedLines = kept;
          var allBtn = document.getElementById('all');
          var dlBtn = document.getElementById('dl');
          if (allBtn) allBtn.disabled = kept.length === 0;
          if (dlBtn) dlBtn.disabled = kept.length === 0;

          var stEl = document.getElementById('st');
          if (stEl) {
            stEl.textContent = kept.length
              ? 'تست ۱۰ کیلوبایتی تمام شد • ' + toFa(kept.length) + ' کانفیگ تأییدشده نگه داشته شد'
              : 'هیچ کانفیگی تست ۱۰ کیلوبایتی را با موفقیت رد نکرد';
          }

          try {
            var saved = JSON.parse(localStorage.py3 || '0');
            if (saved && Array.isArray(saved.a)) {
              var keptSet = new Set(kept.map(function(u) { return u.split('#')[0]; }));
              saved.a = saved.a.filter(function(entry) {
                var base = String(entry[0] || '').split('#')[0];
                return keptSet.has(base) || kept.some(function(k) { return k.indexOf(base) === 0; });
              });
              localStorage.py3 = JSON.stringify(saved);
            }
          } catch (_) {}
        } catch (_) {}
      };

      var wasScanning = false;
      var pushTelemetry = function() {
        if (!window.AndroidPingYab) return;
        var goEl = document.getElementById('go');
        var stEl = document.getElementById('st');
        var rows = document.querySelectorAll('#grid .rw');
        var isScanning = !!(goEl && goEl.textContent.trim() === 'توقف');
        var statusText = stEl ? stEl.textContent.trim() : '';
        var readyCount = rows ? rows.length : 0;
        window.AndroidPingYab.onTelemetry(isScanning, statusText, readyCount);
        if (wasScanning && !isScanning) {
          window.AndroidPingYab.onScanCompleted(statusText, readyCount);
        }
        wasScanning = isScanning;
      };

      var obs = new MutationObserver(pushTelemetry);
      var goEl = document.getElementById('go');
      var stEl = document.getElementById('st');
      var gridEl = document.getElementById('grid');
      if (goEl) obs.observe(goEl, { childList: true, characterData: true, subtree: true });
      if (stEl) obs.observe(stEl, { childList: true, characterData: true, subtree: true });
      if (gridEl) obs.observe(gridEl, { childList: true });
      pushTelemetry();
    })();
    """
      .trimIndent()

  @SuppressLint("SetJavaScriptEnabled")
  fun create(
    context: Context,
    initialTextZoom: Int,
    onProgressChanged: (Int) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onCanGoBackChanged: (Boolean) -> Unit,
    onSaveTxtRequested: (fileName: String, content: String) -> Unit,
    onTextCopied: (text: String) -> Unit,
    onTelemetryUpdate: (isScanning: Boolean, statusText: String, readyCount: Int) -> Unit,
    onScanFinished: (statusText: String, readyCount: Int) -> Unit,
    onFindResultCount: (activeMatchOrdinal: Int, numberOfMatches: Int) -> Unit,
  ): WebView {
    val webView =
      WebView(context).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        setBackgroundColor(COSMIC_BG_COLOR)
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = false
      }

    with(webView.settings) {
      javaScriptEnabled = true
      domStorageEnabled = true
      databaseEnabled = true
      allowFileAccess = true
      mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
      useWideViewPort = true
      loadWithOverviewMode = true
      builtInZoomControls = false
      displayZoomControls = false
      mediaPlaybackRequiresUserGesture = false
      textZoom = initialTextZoom.coerceIn(80, 140)
    }

    val bridge =
      PingYabJsBridge(
        context = context.applicationContext,
        onSaveTxtRequested = onSaveTxtRequested,
        onTextCopied = onTextCopied,
        onTelemetryUpdate = onTelemetryUpdate,
        onScanFinished = onScanFinished,
      )
    webView.addJavascriptInterface(bridge, PingYabJsBridge.JS_BRIDGE_NAME)

    webView.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
      if (isDoneCounting) {
        onFindResultCount(activeMatchOrdinal, numberOfMatches)
      }
    }

    webView.webChromeClient =
      object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
          onProgressChanged(newProgress)
        }
      }

    webView.webViewClient =
      object : WebViewClient() {
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
          onLoadingChanged(true)
          onCanGoBackChanged(view?.canGoBack() == true)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
          view?.evaluateJavascript(ANDROID_BRIDGE_SHIM_JS, null)
          onLoadingChanged(false)
          onCanGoBackChanged(view?.canGoBack() == true)
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
          val uri = request?.url ?: return false
          val urlString = uri.toString()
          if (urlString.startsWith("file:///android_asset/")) {
            return false
          }
          if (uri.scheme == "http" || uri.scheme == "https") {
            runCatching {
              val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              context.startActivity(intent)
            }
            return true
          }
          return false
        }
      }

    webView.setDownloadListener(
      DownloadListener { url, _, contentDisposition, mimeType, _ ->
        if (url.isNullOrBlank()) return@DownloadListener
        val guessedName =
          URLUtil.guessFileName(url, contentDisposition, mimeType ?: "text/plain").let {
            if (it.endsWith(".txt", ignoreCase = true)) it else "configs.txt"
          }
        when {
          url.startsWith("blob:") -> {
            val quotedUrl = JSONObject.quote(url)
            val quotedName = JSONObject.quote(guessedName)
            val fetchBlobJs =
              """
              (function() {
                fetch($quotedUrl)
                  .then(function(r) { return r.text(); })
                  .then(function(txt) {
                    if (window.AndroidPingYab) {
                      window.AndroidPingYab.saveTxtFile($quotedName, txt);
                    }
                  });
              })();
              """
                .trimIndent()
            webView.evaluateJavascript(fetchBlobJs, null)
          }
          url.startsWith("data:") -> {
            val commaIdx = url.indexOf(',')
            if (commaIdx >= 0) {
              val header = url.substring(0, commaIdx)
              val payload = url.substring(commaIdx + 1)
              val decoded =
                if (header.contains(";base64", ignoreCase = true)) {
                  String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
                } else {
                  Uri.decode(payload)
                }
              onSaveTxtRequested(guessedName, decoded)
            }
          }
        }
      }
    )

    webView.loadUrl(ASSET_URL)
    return webView
  }

  fun extractScannedConfigs(webView: WebView?, onResult: (List<ScannedConfigItem>) -> Unit) {
    if (webView == null) {
      onResult(emptyList())
      return
    }
    webView.evaluateJavascript("window.__pingYabExtractConfigs ? window.__pingYabExtractConfigs() : '[]'") { raw ->
      onResult(parseExtractedJson(raw))
    }
  }

  fun stopActiveScanIfRunning(webView: WebView?, onDone: () -> Unit) {
    if (webView == null) {
      onDone()
      return
    }
    val js =
      "(function(){var g=document.getElementById('go');if(g&&g.textContent.trim()==='توقف'){g.click();return true;}return false;})()"
    webView.evaluateJavascript(js) { onDone() }
  }

  fun applyNativeTestPruning(webView: WebView?, passingLatencies: Map<String, Int>) {
    if (webView == null) return
    val mapObj = JSONObject()
    passingLatencies.forEach { (uri, ms) -> mapObj.put(uri, ms) }
    webView.evaluateJavascript(
      "if(window.__pingYabPruneFailed){window.__pingYabPruneFailed($mapObj);}",
      null,
    )
  }

  fun clearAllWebData(webView: WebView?) {
    webView?.evaluateJavascript(
      "try{localStorage.removeItem('py3');localStorage.removeItem('py2o');}catch(e){}",
      null,
    )
    runCatching { WebStorage.getInstance().deleteAllData() }
    webView?.clearCache(true)
    webView?.reload()
  }

  fun parseExtractedJson(evalResult: String?): List<ScannedConfigItem> {
    if (evalResult.isNullOrBlank() || evalResult == "null") return emptyList()
    val jsonString =
      runCatching {
        if (evalResult.startsWith("\"")) JSONObject("{\"v\":$evalResult}").getString("v")
        else evalResult
      }.getOrDefault(evalResult)

    return runCatching {
      val arr = JSONArray(jsonString)
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val rawUri = obj.optString("rawUri", "").trim()
          if (rawUri.isEmpty()) continue
          val msDigits = obj.optString("msText", "").replace(Regex("[^0-9۰-۹]"), "")
          val latency = convertPersianDigits(msDigits).toIntOrNull() ?: 9999
          val proto =
            obj.optString("proto", "").ifBlank { PingYabPreferences.inferProtocol(rawUri) }
          add(
            ScannedConfigItem(
              rawUri = rawUri,
              protocol = proto,
              countryLabel = obj.optString("country", "").ifBlank { PingYabPreferences.inferLabel(rawUri) },
              latencyMs = latency,
              hostPort = obj.optString("hostPort", ""),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  internal fun convertPersianDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      val mapped =
        when (ch) {
          in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
          in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
          else -> ch
        }
      sb.append(mapped)
    }
    return sb.toString()
  }
}
