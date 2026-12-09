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
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

object PingYabWebViewFactory {

  const val ASSET_URL = "file:///android_asset/pingyab.html"
  private const val COSMIC_BG_COLOR = 0xFF0E1033.toInt()

  private val ANDROID_BRIDGE_SHIM_JS =
    """
    (function() {
      if (window.__pingYabAndroidPatched) return;
      window.__pingYabAndroidPatched = true;

      if (window.AndroidPingYab) {
        var copyImpl = function(text) {
          return new Promise(function(resolve, reject) {
            try {
              var ok = window.AndroidPingYab.copyText(String(text == null ? '' : text));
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
    })();
    """
      .trimIndent()

  @SuppressLint("SetJavaScriptEnabled")
  fun create(
    context: Context,
    onProgressChanged: (Int) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onCanGoBackChanged: (Boolean) -> Unit,
    onSaveTxtRequested: (fileName: String, content: String) -> Unit,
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
    }

    val bridge = PingYabJsBridge(context = context.applicationContext, onSaveTxtRequested = onSaveTxtRequested)
    webView.addJavascriptInterface(bridge, PingYabJsBridge.JS_BRIDGE_NAME)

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
}
