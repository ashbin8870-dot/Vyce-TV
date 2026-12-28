package com.cinedrop.app.ui.player

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cinedrop.app.ui.theme.AmoledBlack
import com.cinedrop.app.ui.theme.AmoledCardBorder
import com.cinedrop.app.ui.theme.AmoledElevated
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlStreamPlayerScreen(
    title: String,
    htmlOrUrl: String,
    httpHeaders: Map<String, String> = emptyMap(),
    onClose: () -> Unit,
    onSwitchToNativePlayer: (detectedStreamUrl: String) -> Unit
) {
    val context = LocalContext.current
    val isTv = rememberIsTvDevice()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var detectedVideoUrl by remember { mutableStateOf<String?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val youtubeVideoId = remember(htmlOrUrl) { extractYoutubeVideoId(htmlOrUrl) }
    val isRawHtml = remember(htmlOrUrl) {
        val trimmed = htmlOrUrl.trim()
        trimmed.startsWith("<") || trimmed.contains("<video", ignoreCase = true) || trimmed.contains("<iframe", ignoreCase = true)
    }

    BackHandler {
        val fullscreenCallback = customFullscreenCallback
        val view = webViewRef
        when {
            customFullscreenView != null -> fullscreenCallback?.onCustomViewHidden()
            view != null && view.canGoBack() -> view.goBack()
            else -> onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .let {
                    if (isTv) it.padding(horizontal = 24.dp, vertical = 14.dp)
                    else it.statusBarsPadding().navigationBarsPadding()
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledSurface, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .tvFocusRing(CircleShape)
                        .testTag("html_player_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close HTML player", tint = Color.White)
                }

                Icon(Icons.Default.Language, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            youtubeVideoId != null -> "YouTube Stream ($youtubeVideoId)"
                            isRawHtml -> "HTML5 Embed Player"
                            else -> htmlOrUrl
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val extracted = detectedVideoUrl
                if (!extracted.isNullOrBlank()) {
                    Button(
                        onClick = { onSwitchToNativePlayer(extracted) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .tvFocusRing(RoundedCornerShape(10.dp))
                            .testTag("html_extract_native_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open in Media3", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                if (!isRawHtml) {
                    IconButton(
                        onClick = {
                            val targetUri = if (youtubeVideoId != null) {
                                Uri.parse("https://www.youtube.com/watch?v=$youtubeVideoId")
                            } else {
                                Uri.parse(htmlOrUrl)
                            }
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, targetUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.tvFocusRing(CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open externally", tint = SoftViolet)
                    }
                }

                IconButton(
                    onClick = { webViewRef?.reload() },
                    modifier = Modifier.tvFocusRing(CircleShape)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload page", tint = Color.White)
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = ElectricViolet,
                    trackColor = AmoledElevated,
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }

            Surface(
                color = Color.Black,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, AmoledCardBorder)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.allowFileAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.userAgentString = settings.userAgentString.replace("; wv", "")

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    customFullscreenView = view
                                    customFullscreenCallback = callback
                                }

                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customFullscreenCallback = null
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                                        return false
                                    }
                                    runCatching {
                                        val intent = if (url.startsWith("intent://", true)) {
                                            Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                                        } else {
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        }
                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        ctx.startActivity(intent)
                                    }
                                    return true
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val urlStr = request?.url?.toString().orEmpty()
                                    if (isDetectableStreamUrl(urlStr) && detectedVideoUrl == null) {
                                        detectedVideoUrl = urlStr
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }
                            }

                            when {
                                youtubeVideoId != null -> {
                                    val ytHtml = """
                                        <!DOCTYPE html>
                                        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                                        <style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}
                                        iframe{width:100%;height:100%;border:0;}</style></head>
                                        <body>
                                        <iframe src="https://www.youtube.com/embed/$youtubeVideoId?autoplay=1&playsinline=1&rel=0"
                                            allow="autoplay; encrypted-media; fullscreen; picture-in-picture" allowfullscreen></iframe>
                                        </body></html>
                                    """.trimIndent()
                                    loadDataWithBaseURL("https://www.youtube.com", ytHtml, "text/html", "UTF-8", null)
                                }
                                isRawHtml -> {
                                    val wrappedHtml = if (htmlOrUrl.contains("<html", ignoreCase = true)) {
                                        htmlOrUrl
                                    } else {
                                        """
                                        <!DOCTYPE html>
                                        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                                        <style>body{margin:0;background:#000000;display:flex;align-items:center;justify-content:center;height:100vh;overflow:hidden;}
                                        iframe,video{width:100%;height:100%;border:0;}</style></head>
                                        <body>$htmlOrUrl</body></html>
                                        """.trimIndent()
                                    }
                                    loadDataWithBaseURL("https://localhost/", wrappedHtml, "text/html", "UTF-8", null)
                                }
                                else -> {
                                    val normalized = if (htmlOrUrl.startsWith("http://", ignoreCase = true) ||
                                        htmlOrUrl.startsWith("https://", ignoreCase = true)
                                    ) htmlOrUrl else "https://$htmlOrUrl"
                                    if (httpHeaders.isNotEmpty()) {
                                        loadUrl(normalized, httpHeaders)
                                    } else {
                                        loadUrl(normalized)
                                    }
                                }
                            }
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val fsView = customFullscreenView
        if (fsView != null) {
            AndroidView(
                factory = { fsView },
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }
    }
}

private fun extractYoutubeVideoId(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.startsWith("<")) return null
    Regex("youtube(?:-nocookie)?\\.com/embed/([a-zA-Z0-9_-]{6,})").find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    Regex("youtube\\.com/watch\\?(?:[^#]*&)?v=([a-zA-Z0-9_-]{6,})").find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    Regex("youtu\\.be/([a-zA-Z0-9_-]{6,})").find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    return null
}

private fun isDetectableStreamUrl(url: String): Boolean {
    if (!url.startsWith("http", ignoreCase = true)) return false
    val lower = url.substringBefore("?").lowercase()
    return lower.endsWith(".m3u8") ||
        lower.endsWith(".mpd") ||
        lower.endsWith(".mp4") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".webm")
}
