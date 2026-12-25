package com.philipasuncion.templeglow

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val fileRequestCode = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.addJavascriptInterface(ExportBridge(), "TempleExport")
        // Serve local app assets from a secure HTTPS origin so FFmpeg's Web Workers
        // and WebAssembly can load in Android WebView (file:// blocks worker loading).
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): android.webkit.WebResourceResponse? {
                val url = request?.url ?: return super.shouldInterceptRequest(view, request)
                return assetLoader.shouldInterceptRequest(url)
                    ?: super.shouldInterceptRequest(view, request)
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*", "text/*", "application/octet-stream", "*/*"))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                return try {
                    startActivityForResult(intent, fileRequestCode)
                    true
                } catch (_: Exception) {
                    fileCallback?.onReceiveValue(null)
                    fileCallback = null
                    false
                }
            }
        }
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    inner class ExportBridge {
        private var output: OutputStream? = null
        private var pendingUri: Uri? = null
        private var pendingValues: ContentValues? = null
        private var targetFile: File? = null
        private var outputName: String? = null

        @JavascriptInterface
        @Synchronized
        fun beginMp4(): String {
            return try {
                abortInternal()
                val name = "TempleGlowPlayer-${System.currentTimeMillis()}.mp4"
                outputName = name
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Cannot create Downloads file")
                    pendingUri = uri
                    pendingValues = values
                    output = contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Cannot open MP4 output")
                } else {
                    val dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                        ?: throw IllegalStateException("Movies folder unavailable")
                    val file = File(dir, name)
                    targetFile = file
                    output = FileOutputStream(file)
                }
                "READY"
            } catch (e: Exception) {
                abortInternal()
                "ERROR:${e.message ?: "Cannot start MP4 save"}"
            }
        }

        @JavascriptInterface
        @Synchronized
        fun appendMp4Chunk(chunk: String): String {
            return try {
                val stream = output ?: throw IllegalStateException("MP4 save was not started")
                // WebView bridge strings can contain whitespace or URL-safe Base64.
                // Decode each chunk independently and tolerate missing final padding.
                val clean = chunk
                    .substringAfter("base64,", chunk)
                    .filterNot { it.isWhitespace() }
                    .replace('-', '+')
                    .replace('_', '/')
                if (clean.isEmpty() || clean.any { !(it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=') }) {
                    throw IllegalArgumentException("Invalid MP4 Base64 characters")
                }
                val unpadded = clean.trimEnd('=')
                if (unpadded.length % 4 == 1) throw IllegalArgumentException("Incomplete MP4 Base64 chunk")
                val padded = unpadded + "=".repeat((4 - unpadded.length % 4) % 4)
                val bytes = Base64.decode(padded, Base64.NO_WRAP)
                stream.write(bytes)
                "OK"
            } catch (e: Exception) {
                abortInternal()
                "ERROR:${e.message ?: "Cannot write MP4 data"}"
            }
        }

        @JavascriptInterface
        @Synchronized
        fun appendMp4Hex(hex: String): String {
            return try {
                val stream = output ?: throw IllegalStateException("MP4 save was not started")
                if (hex.isEmpty() || hex.length % 2 != 0 || hex.any { it.digitToIntOrNull(16) == null }) {
                    throw IllegalArgumentException("Invalid MP4 binary chunk")
                }
                val bytes = ByteArray(hex.length / 2) { index ->
                    ((hex[index * 2].digitToInt(16) shl 4) or hex[index * 2 + 1].digitToInt(16)).toByte()
                }
                stream.write(bytes)
                "OK"
            } catch (e: Exception) {
                abortInternal()
                "ERROR:" + (e.message ?: "Cannot write MP4 binary data")
            }
        }

        @JavascriptInterface
        @Synchronized
        fun finishMp4(): String {
            return try {
                val stream = output ?: throw IllegalStateException("No MP4 data to finish")
                stream.flush()
                stream.close()
                output = null
                val uri = pendingUri
                if (uri != null) {
                    val values = pendingValues ?: ContentValues()
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                }
                val name = outputName ?: "TempleGlowPlayer.mp4"
                pendingUri = null
                pendingValues = null
                targetFile = null
                outputName = null
                "SAVED:$name"
            } catch (e: Exception) {
                abortInternal()
                "ERROR:${e.message ?: "Cannot finish MP4 save"}"
            }
        }

        @Synchronized
        private fun abortInternal() {
            try { output?.close() } catch (_: Exception) {}
            output = null
            pendingUri?.let { try { contentResolver.delete(it, null, null) } catch (_: Exception) {} }
            pendingUri = null
            pendingValues = null
            targetFile?.let { try { it.delete() } catch (_: Exception) {} }
            targetFile = null
            outputName = null
        }

        @JavascriptInterface
        @Synchronized
        fun abortMp4(): String {
            abortInternal()
            return "ABORTED"
        }

        @JavascriptInterface
        fun saveMp4(base64Data: String): String {
            return try {
                val payload = base64Data.substringAfter("base64,", base64Data)
                    .filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
                if (payload.isEmpty() || payload.length % 4 == 1) throw IllegalArgumentException("Invalid or incomplete MP4 Base64 data")
                val padded = payload + "=".repeat((4 - payload.length % 4) % 4)
                val bytes = Base64.decode(padded, Base64.DEFAULT)
                val start = beginMp4()
                if (start != "READY") return start
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val chunkSize = 48 * 1024
                var offset = 0
                while (offset < encoded.length) {
                    val end = minOf(offset + chunkSize, encoded.length)
                    val result = appendMp4Chunk(encoded.substring(offset, end))
                    if (result != "OK") return result
                    offset = end
                }
                finishMp4()
            } catch (e: Exception) {
                abortInternal()
                "ERROR:${e.message ?: "Cannot save MP4"}"
            }
        }
    }

    @Deprecated("Deprecated for Android API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == fileRequestCode) {
            val result = if (resultCode == Activity.RESULT_OK) {
                WebChromeClient.FileChooserParams.parseResult(resultCode, data) ?: data?.data?.let { arrayOf(it) }
            } else null
            fileCallback?.onReceiveValue(result)
            fileCallback = null
        }
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        fileCallback?.onReceiveValue(null)
        fileCallback = null
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
