package com.patronhubdevs.tube.playback.youtube

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.patronhubdevs.tube.core.playback.VideoId

/** Player events reported by the IFrame API (codes per https://developers.google.com/youtube/iframe_api_reference). */
sealed interface EmbedEvent {
    data object Ready : EmbedEvent
    data class State(val code: Int) : EmbedEvent
    data class Error(val code: Int) : EmbedEvent
    data object RendererCrashed : EmbedEvent
}

object YouTubeEmbed {
    /**
     * Required Minimum Functionality: embedded players in WebViews must identify the API client
     * via the HTTP Referer; for a local HTML document this is done with loadDataWithBaseURL's
     * baseUrl = https://<application id>.
     */
    const val CLIENT_IDENTITY_BASE_URL = "https://com.patronhubdevs.tube"

    fun watchUrl(videoId: VideoId): Uri = Uri.parse("https://www.youtube.com/watch?v=${videoId.value}")

    /** Opens the official YouTube app if installed (app links), otherwise the browser. */
    fun openExternally(context: Context, uri: Uri): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    fun errorMessage(code: Int): String = when (code) {
        2 -> "The player rejected this request."
        5 -> "This video can't be played in the embedded player on this device."
        100 -> "This video was removed or is private."
        101, 150 -> "The owner does not allow this video to be played outside YouTube."
        153 -> "YouTube could not verify this app (error 153). Tap Retry; if it keeps failing, update Android System WebView and Chrome from Google Play, or open the video in YouTube."
        else -> "The YouTube player reported an error ($code)."
    }

    /**
     * The video ID has been validated by rust/tube-core (exactly 11 chars of [A-Za-z0-9_-]), so it is
     * safe to place inside the JS string literal. Player parameters only use documented options;
     * YouTube's own controls, branding and ads are left untouched.
     */
    internal fun html(videoId: VideoId): String = """
<!DOCTYPE html>
<html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;padding:0;height:100%;background:#000;overflow:hidden}#player{position:absolute;inset:0;width:100%;height:100%}</style>
</head><body>
<div id="player"></div>
<script>
  function post(o){ try { if (window.TubeBridge) TubeBridge.postMessage(JSON.stringify(o)); } catch(e) {} }
  var tag = document.createElement('script');
  tag.src = "https://www.youtube.com/iframe_api";
  document.head.appendChild(tag);
  var player;
  function onYouTubeIframeAPIReady() {
    player = new YT.Player('player', {
      width: '100%', height: '100%',
      videoId: '${videoId.value}',
      playerVars: { playsinline: 1, autoplay: 1, controls: 1, fs: 1, rel: 0, origin: window.location.origin },
      events: {
        onReady: function(){ post({t:'ready'}); },
        onStateChange: function(e){ post({t:'state', c:e.data}); },
        onError: function(e){ post({t:'error', c:e.data}); }
      }
    });
  }
  function tubePause(){ try { if (player && player.pauseVideo) player.pauseVideo(); } catch(e) {} }
</script>
</body></html>
""".trimIndent()
}

/**
 * Official YouTube IFrame Player in a system WebView (the supported embedding path on Android; the
 * legacy Android Player API was retired). Compliance properties:
 * - no overlays over the player; native YouTube controls, ads and branding untouched;
 * - pauses on ON_PAUSE/ON_STOP and is destroyed on dispose -> no background playback;
 * - no PiP, no download, no stream access;
 * - links leaving the embed (YouTube logo, title) open in the YouTube app / browser.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeEmbedPlayer(
    videoId: VideoId,
    modifier: Modifier = Modifier,
    /** Change to rebuild the player (Retry). The old WebView is destroyed by the disposable effect below. */
    reloadKey: Int = 0,
    onEvent: (EmbedEvent) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val webView = remember(videoId, reloadKey) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.apply {
                javaScriptEnabled = true // required by the IFrame Player API
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false // user already tapped "Play"
                allowFileAccess = false
                allowContentAccess = false
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setGeolocationEnabled(false)
                setSupportZoom(false)
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                androidx.webkit.WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
            }
            // Event channel restricted to our own document origin (not exposed to the youtube.com iframe).
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(this, "TubeBridge", setOf(YouTubeEmbed.CLIENT_IDENTITY_BASE_URL)) { _, message, _, isMainFrame, _ ->
                    if (!isMainFrame) return@addWebMessageListener
                    parseEvent(message.data)?.let(onEvent)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false // iframe-internal navigation stays inside the embed
                    val url = request.url
                    if (url.scheme == "https" && url.host == Uri.parse(YouTubeEmbed.CLIENT_IDENTITY_BASE_URL).host) return false
                    // Any top-level navigation (YouTube logo, "Watch on YouTube", channel link) leaves the app.
                    if (url.scheme == "https") YouTubeEmbed.openExternally(view.context, url)
                    return true
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    onEvent(EmbedEvent.RendererCrashed)
                    return true // handled: don't crash the app
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    fullscreenView = view
                    fullscreenCallback = callback
                }

                override fun onHideCustomView() {
                    fullscreenView = null
                    fullscreenCallback = null
                }
            }
            loadDataWithBaseURL(YouTubeEmbed.CLIENT_IDENTITY_BASE_URL, YouTubeEmbed.html(videoId), "text/html", "utf-8", null)
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    webView.evaluateJavascript("tubePause()", null)
                    webView.onPause()
                }
                Lifecycle.Event.ON_RESUME -> webView.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            fullscreenCallback?.onCustomViewHidden()
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }

    Box(modifier) {
        AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
    }

    fullscreenView?.let { view ->
        Dialog(
            onDismissRequest = { fullscreenCallback?.onCustomViewHidden() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            AndroidView(factory = { (view.parent as? ViewGroup)?.removeView(view); view }, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun parseEvent(data: String?): EmbedEvent? {
    if (data == null || data.length > 256) return null
    return try {
        val obj = org.json.JSONObject(data)
        when (obj.optString("t")) {
            "ready" -> EmbedEvent.Ready
            "state" -> EmbedEvent.State(obj.optInt("c", Int.MIN_VALUE))
            "error" -> EmbedEvent.Error(obj.optInt("c", -1))
            else -> null
        }
    } catch (_: org.json.JSONException) {
        null
    }
}
