package com.monolith

import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class ClothFlagEngineWebViewTest {

    @Test
    fun fiveDifferentCountryFlagsRenderThroughTheSameLocalWebViewEngine() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        var testWebView: WebView? = null
        try {
            val pageLoaded = CountDownLatch(1)
            val visualStateReady = CountDownLatch(1)
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                .build()

            instrumentation.runOnMainSync {
                val root = activity.findViewById<ViewGroup>(android.R.id.content)
                val webView = WebView(activity).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: android.webkit.WebResourceRequest
                        ): android.webkit.WebResourceResponse? {
                            return assetLoader.shouldInterceptRequest(request.url)
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            pageLoaded.countDown()
                            view.postVisualStateCallback(
                                1L,
                                object : WebView.VisualStateCallback() {
                                    override fun onComplete(requestId: Long) {
                                        visualStateReady.countDown()
                                    }
                                }
                            )
                        }
                    }
                }
                testWebView = webView

                root.addView(
                    webView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                webView.bringToFront()
                webView.loadUrl(
                    "https://appassets.androidplatform.net/assets/monolith_cloth_flag_engine_test.html"
                )
            }

            assertTrue(
                "The local flag-engine diagnostic page did not finish loading.",
                pageLoaded.await(20, TimeUnit.SECONDS)
            )

            assertTrue(
                "The WebView did not commit its first visual state.",
                visualStateReady.await(10, TimeUnit.SECONDS)
            )

            val deadline = System.currentTimeMillis() + 30_000
            val report = AtomicReference("")
            while (System.currentTimeMillis() < deadline) {
                val evaluated = CountDownLatch(1)
                instrumentation.runOnMainSync {
                    testWebView?.evaluateJavascript(
                        "JSON.stringify({statuses:Array.from(document.querySelectorAll('.status')).map(function(node){return node.textContent;}),summary:document.getElementById('summary').textContent})"
                    ) { value ->
                        report.set(value ?: "")
                        evaluated.countDown()
                    }
                }
                evaluated.await(3, TimeUnit.SECONDS)

                val current = report.get()
                if (current.contains("all five countries have distinct source SVGs") ||
                    current.contains("FAIL") || current.contains("ERROR")) {
                    break
                }
                Thread.sleep(250)
            }

            val finalReport = report.get()
            assertTrue(
                "Expected five distinct country SVGs with visible Canvas pixels and independently verified cloth-mesh movement. WebView report: $finalReport",
                finalReport.contains("all five countries have distinct source SVGs")
            )
        } finally {
            instrumentation.runOnMainSync {
                testWebView?.stopLoading()
                (testWebView?.parent as? ViewGroup)?.removeView(testWebView)
                testWebView?.destroy()
                activity.finish()
            }
        }
    }
}
