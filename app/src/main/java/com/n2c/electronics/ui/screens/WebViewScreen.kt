package com.n2c.electronics.ui.screens

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack

import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.n2c.electronics.ui.theme.N2CBorder
import com.n2c.electronics.ui.theme.N2CDark
import com.n2c.electronics.ui.theme.N2COrange
import com.n2c.electronics.ui.theme.N2CSurface
import com.n2c.electronics.ui.theme.N2CTextSecondary
import com.n2c.electronics.viewmodel.WifiViewModel

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    viewModel: WifiViewModel,
    connectedSsid: String,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    val deviceUrl = viewModel.deviceUrl

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }
    var hasError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var canGoBack by remember { mutableStateOf(false) }
    // Count back presses while history exists — on second press, exit the screen
    var backPressCount by remember { mutableIntStateOf(0) }

    val webView = remember {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }

            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    isLoading = true
                    hasError = false
                    canGoBack = view?.canGoBack() ?: false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    canGoBack = view?.canGoBack() ?: false
                }

                @Suppress("DEPRECATION")
                override fun onReceivedError(
                    view: WebView?,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String?
                ) {
                    isLoading = false
                    hasError = true
                    errorMessage = description ?: "Could not load device interface"
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        isLoading = false
                        hasError = true
                        errorMessage = error?.description?.toString()
                            ?: "Could not load device interface"
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: android.net.http.SslError?
                ) {
                    // Device APs often use self-signed certificates — proceed anyway
                    handler?.proceed()
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                    if (newProgress == 100) isLoading = false
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    title?.let { if (it.isNotBlank()) pageTitle = it }
                }
            }

            setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    addRequestHeader("User-Agent", userAgent)
                    setDescription("Downloading log file…")
                    setTitle(
                        contentDisposition
                            .substringAfter("filename=")
                            .trim('"')
                            .ifBlank { "n2c_log_${System.currentTimeMillis()}.csv" }
                    )
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "N2C")
                }
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(context, "Downloading to Downloads/N2C…", Toast.LENGTH_SHORT).show()
            })

            loadUrl(deviceUrl)
        }
    }

    // System back gesture handling:
    // - First press while history exists → go back in WebView
    // - Second consecutive press (or no more history) → exit to device list
    // This prevents getting trapped when the WebView back stack is full of redirects.
    BackHandler(enabled = true) {
        if (canGoBack && backPressCount == 0) {
            backPressCount++
            webView.goBack()
            Toast.makeText(context, "Press back again to disconnect", Toast.LENGTH_SHORT).show()
        } else {
            viewModel.disconnectAndRescan()
            onDisconnect()
        }
    }

    // Reset the double-back counter whenever a new page finishes loading
    LaunchedEffect(pageTitle) {
        backPressCount = 0
    }

    // Safety net: if the WebView hasn't finished loading after 12 s, dismiss
    // the spinner so content (or error) is visible regardless of callback state.
    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(12_000L)
            isLoading = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(N2CDark)
            .statusBarsPadding()
    ) {
        // Top navigation bar
        WebViewTopBar(
            ssid = connectedSsid,
            title = pageTitle,
            isLoading = isLoading,
            loadProgress = loadProgress,
            canGoBack = canGoBack,
            onBack = { if (canGoBack) webView.goBack() },
            onRefresh = { webView.reload() },
            onDisconnect = {
                viewModel.disconnectAndRescan()
                onDisconnect()
            },
            onGoToDevices = {
                viewModel.disconnectAndRescan()
                onDisconnect()
            }
        )

        Box(modifier = Modifier.fillMaxSize()) {
            if (hasError) {
                WebViewErrorContent(
                    message = errorMessage,
                    onRetry = {
                        hasError = false
                        webView.reload()
                    }
                )
            } else {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Loading overlay — use plain if/Box to avoid ColumnScope.AnimatedVisibility
            // being resolved incorrectly due to the outer Column scope
            if (isLoading && !hasError) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .background(N2CSurface, RoundedCornerShape(16.dp))
                            .padding(32.dp)
                    ) {
                        CircularProgressIndicator(color = N2COrange, modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = "Loading device interface…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebViewTopBar(
    ssid: String,
    title: String,
    isLoading: Boolean,
    loadProgress: Int,
    canGoBack: Boolean = false,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onGoToDevices: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(N2CSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = canGoBack
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (canGoBack) N2CTextSecondary else N2CTextSecondary.copy(alpha = 0.3f)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { if (isLoading) "Loading…" else "Device Interface" },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ssid,
                    style = MaterialTheme.typography.labelSmall,
                    color = N2COrange,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onRefresh) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    tint = if (isLoading) N2COrange else N2CTextSecondary
                )
            }

            // "Devices" home button — clearly labelled so the user knows it returns
            // them to the device list to pick a different device.
            androidx.compose.material3.TextButton(
                onClick = onGoToDevices,
                shape = RoundedCornerShape(8.dp),
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    contentColor = N2COrange
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 8.dp, vertical = 4.dp
                )
            ) {
                Icon(
                    Icons.Rounded.Home,
                    contentDescription = "Go to devices",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "Devices",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // Loading progress bar
        AnimatedVisibility(visible = isLoading) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = N2COrange,
                trackColor = N2CBorder
            )
        }
    }
}

@Composable
private fun WebViewErrorContent(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.SignalWifiOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.size(20.dp))
        Text(
            text = "Device Unreachable",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.size(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = N2CTextSecondary
        )
        Spacer(modifier = Modifier.size(40.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = N2COrange)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Retry")
        }
    }
}
