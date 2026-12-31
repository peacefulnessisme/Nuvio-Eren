package eu.kanade.tachiyomi.network.interceptor

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import eu.kanade.tachiyomi.network.AndroidCookieJar
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

// Extensions look this class up by name, so it must stay "CloudflareInterceptor".
class CloudflareInterceptor(
    private val context: Context,
    private val cookieJar: AndroidCookieJar,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val blocked = response.code in listOf(403, 503) &&
            response.header("Server") in listOf("cloudflare", "cloudflare-nginx")
        if (!blocked) return response
        response.close()

        cookieJar.remove(request.url, listOf("cf_clearance"), 0)
        if (!solve(request.url, request.header("User-Agent"))) {
            throw IOException("Cloudflare check failed for ${request.url.host}")
        }
        return chain.proceed(request)
    }

    /** Loads the page in a hidden WebView until Cloudflare sets its clearance cookie. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun solve(url: HttpUrl, userAgent: String?): Boolean {
        val latch = CountDownLatch(1)
        val handler = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        var solved = false
        val check = object : Runnable {
            override fun run() {
                if (cookieJar.get(url).any { it.name == "cf_clearance" }) {
                    solved = true
                    latch.countDown()
                } else {
                    handler.postDelayed(this, 500)
                }
            }
        }
        handler.post {
            try {
                webView = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    userAgent?.let { settings.userAgentString = it }
                    webViewClient = WebViewClient()
                    loadUrl(url.toString())
                }
                handler.postDelayed(check, 500)
            } catch (e: Exception) {
                latch.countDown()
            }
        }
        latch.await(30, TimeUnit.SECONDS)
        handler.post {
            handler.removeCallbacks(check)
            webView?.destroy()
        }
        return solved
    }
}
