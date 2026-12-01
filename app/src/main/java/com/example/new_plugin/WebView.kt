package com.example.new_plugin

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WebView(
    checkoutUrl: String,
    successUrl: String?,
    failureUrl: String?,
    onClose: () -> Unit,
    onSuccess: () -> Unit,
    onFailure: () -> Unit,
) {
    val context = LocalContext.current
    val checkoutUri = Uri.parse(checkoutUrl)
    require(
        checkoutUri.scheme.equals("https", ignoreCase = true) ||
                checkoutUri.scheme.equals("http", ignoreCase = true)
    ) {
        "Payment redirect URL must be a valid HTTP or HTTPS link."
    }

    var webView by remember { mutableStateOf<WebView?>(null) }
    var completed by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val paymentWebViews = remember { mutableListOf<WebView>() }

    fun openInBrowser() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl))
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun handleNavigation(uri: Uri): Boolean {
        val destination = when {
            successUrl.matchesRedirect(uri) -> onSuccess
            failureUrl.matchesRedirect(uri) -> onFailure
            else -> return false
        }
        if (!completed) {
            completed = true
            destination()
        }
        return true
    }

    BackHandler {
        val current = webView
        if (current?.canGoBack() == true) current.goBack() else onClose()
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    "3D Secure Payment",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            navigationIcon = {
                TextButton(onClick = onClose) {
                    Text("Close")
                }
            },
            actions = {
                TextButton(onClick = { openInBrowser() }) {
                    Text("Open in Browser")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    fun configurePaymentWebView(view: WebView, container: FrameLayout) {
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(view, true)
                        }
                        view.apply {
                            settings.javaScriptEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(true)
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean = handleNavigation(request.url)

                                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                                    handleNavigation(Uri.parse(url))

                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    isLoading = true
                                    loadError = null
                                    handleNavigation(Uri.parse(url))
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    isLoading = false
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (request.isForMainFrame) {
                                        isLoading = false
                                        loadError = error.description.toString()
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    errorResponse: WebResourceResponse,
                                ) {
                                    if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                                        isLoading = false
                                        loadError = "HTTP ${errorResponse.statusCode}"
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onCreateWindow(
                                    view: WebView,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: android.os.Message,
                                ): Boolean {
                                    val child = WebView(view.context)
                                    configurePaymentWebView(child, container)
                                    container.addView(
                                        child,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                    paymentWebViews.add(child)
                                    webView = child
                                    val transport = resultMsg.obj as WebView.WebViewTransport
                                    transport.webView = child
                                    resultMsg.sendToTarget()
                                    return true
                                }
                            }
                        }
                    }
                    FrameLayout(ctx).apply {
                        val paymentWebView = WebView(ctx)
                        configurePaymentWebView(paymentWebView, this)
                        addView(
                            paymentWebView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                        paymentWebViews.add(paymentWebView)
                        webView = paymentWebView
                        paymentWebView.loadUrl(checkoutUrl)
                    }
                },
            )

            if (isLoading && loadError == null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.padding(8.dp))
                        Text("Loading secure payment page…")
                    }
                }
            }

            loadError?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "Unable to load payment page: $message",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.padding(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    loadError = null
                                    isLoading = true
                                    webView?.reload()
                                },
                            ) {
                                Text("Retry")
                            }
                            Button(
                                onClick = { openInBrowser() },
                            ) {
                                Text("Open in Browser")
                            }
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            paymentWebViews.forEach { paymentWebView ->
                paymentWebView.stopLoading()
                paymentWebView.destroy()
            }
            paymentWebViews.clear()
            webView = null
        }
    }
}

private fun String?.matchesRedirect(uri: Uri): Boolean {
    if (this.isNullOrBlank()) return false
    val expected = Uri.parse(this)
    return uri.scheme.equals(expected.scheme, ignoreCase = true) &&
            uri.host.equals(expected.host, ignoreCase = true) &&
            uri.port == expected.port &&
            uri.path == expected.path
}
