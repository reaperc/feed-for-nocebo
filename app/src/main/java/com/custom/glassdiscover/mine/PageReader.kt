package com.custom.glassdiscover.mine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import com.custom.glassdiscover.web.DiscoverWebViewController
import org.json.JSONTokener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Opens a YouTube page out of sight, the way a browser does, for when it gives a plain request
 * nothing useful. Used only while the person adds a channel, never for looking for news.
 */
class PageReader(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())

    /** Not from the main thread. Gives the channel's data as a small page, or null after the time is up. */
    @SuppressLint("SetJavaScriptEnabled")
    fun read(address: String): String? {
        var found: String? = null
        val done = CountDownLatch(1)
        var web: WebView? = null
        main.post {
            web = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }.apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.blockNetworkImage = true
                settings.userAgentString = DiscoverWebViewController.buildMobileChromeUserAgent(context)
                webViewClient = WebViewClient()
                loadUrl(address)
                val look = object : Runnable {
                    override fun run() {
                        val view = web ?: return
                        view.evaluateJavascript(LOOK) { answer ->
                            val text = runCatching { JSONTokener(answer).nextValue() as? String }.getOrNull()
                            if (!text.isNullOrEmpty()) {
                                found = text
                                done.countDown()
                            } else if (done.count > 0) main.postDelayed(this, 400)
                        }
                    }
                }
                main.postDelayed(look, 800)
            }
        }
        try {
            done.await(TIMEOUT_S, TimeUnit.SECONDS)
        } finally { // also when the feed is closed while it waits
            main.post {
                done.countDown()
                web?.let { it.stopLoading(); it.destroy() }
                web = null
            }
        }
        return found
    }

    private companion object {
        const val TIMEOUT_S = 14L
        const val LOOK = """(() => {
  let d = window.ytInitialData;
  if (typeof d === 'string') { try { d = JSON.parse(d); } catch (_) { d = null; } }
  const id = d && d.metadata && d.metadata.channelMetadataRenderer;
  const link = document.querySelector('link[rel="canonical"][href*="/channel/UC"]');
  if (!id && !link) return '';
  return (link ? '<link rel="canonical" href="' + link.href + '">' : '') + (d ? '<script>var ytInitialData = ' + JSON.stringify(d) + ';</script>' : '');
})()"""
    }
}
