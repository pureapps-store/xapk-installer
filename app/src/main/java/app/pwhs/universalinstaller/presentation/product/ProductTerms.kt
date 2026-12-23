package app.pwhs.universalinstaller.presentation.product

import android.content.Context
import android.net.Uri
import android.view.KeyEvent
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductLegalPage(
    uri: Uri,
    @StringRes title: Int,
    @StringRes loadFailedMessage: Int,
    modifier: Modifier,
    onBack: () -> Unit,
    @StringRes backDescription: Int = R.string.product_back,
    onExternalLink: (Uri) -> Unit,
) {
    val tv = LocalConfiguration.current.isTvMode()
    val backFocus = remember { FocusRequester() }
    ProductFrame(title, modifier, onBack, backDescription = backDescription,
        backModifier = if (tv) Modifier.focusRequester(backFocus) else Modifier) {
        ProductLegalDocument(uri, loadFailedMessage,
            onReturnToHeader = if (tv) ({ backFocus.requestFocus() }) else null,
            onExternalLink = onExternalLink)
    }
}

@Composable
private fun ProductLegalDocument(
    uri: Uri,
    @StringRes loadFailedMessage: Int,
    onReturnToHeader: (() -> Unit)? = null,
    onExternalLink: (Uri) -> Unit,
) {
    var loading by remember(uri) { mutableStateOf(true) }
    var failed by remember(uri) { mutableStateOf(false) }
    val openExternalLink by rememberUpdatedState(onExternalLink)
    val returnToHeader by rememberUpdatedState(onReturnToHeader)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (failed) {
            Column(
                Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(loadFailedMessage), textAlign = TextAlign.Center)
                ProductButton(R.string.product_retry) {
                    loading = true
                    failed = false
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    val document = if (onReturnToHeader != null) TvLegalWebView(context) { returnToHeader?.invoke() }
                    else WebView(context)
                    document.apply {
                        settings.apply {
                            javaScriptEnabled = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        webViewClient = LegalDocumentClient(
                            uri, { openExternalLink(it) }, { loading = false }, { failed = true },
                        )
                        loadUrl(uri.toString())
                    }
                },
                onRelease = { it.destroy() },
            )
            if (loading) CircularProgressIndicator()
        }
    }
}

private class TvLegalWebView(context: Context, private val returnToHeader: () -> Unit) : WebView(context) {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> -1
            KeyEvent.KEYCODE_DPAD_DOWN -> 1
            else -> return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (canScrollVertically(direction)) {
                // Move nearly half a viewport per press, including held remote keys.
                scrollBy(0, direction * (height * .45f).toInt().coerceAtLeast(1))
            } else if (direction < 0) {
                returnToHeader()
            }
        }
        return true
    }
}

/** Keep the same document boundary on pre-N WebViews, which receive the String callback. */
internal class LegalDocumentClient(
    private val document: Uri,
    private val external: (Uri) -> Unit,
    private val finished: () -> Unit,
    private val failed: () -> Unit,
) : WebViewClient() {
    private fun intercept(target: Uri, userAction: Boolean): Boolean {
        if (target.buildUpon().fragment(null).build() == document) return false
        if (userAction && target.scheme in setOf("https", "mailto")) external(target)
        return true
    }

    @Deprecated("Required by Android 5 and 6")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
        val hit = view.hitTestResult
        val link = hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE && hit.extra == url
        return intercept(Uri.parse(url), link)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        !request.isForMainFrame || intercept(request.url, request.hasGesture())

    override fun onPageFinished(view: WebView, url: String) = finished()

    @Deprecated("Required by Android 5")
    override fun onReceivedError(view: WebView, errorCode: Int, description: String?, failingUrl: String?) = failed()

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) failed()
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, error: WebResourceResponse) {
        if (request.isForMainFrame) failed()
    }
}
