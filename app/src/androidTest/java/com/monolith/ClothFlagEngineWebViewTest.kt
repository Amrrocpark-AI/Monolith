package com.monolith

import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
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

            instrumentation.runOnMainSync {
                val root = activity.findViewById<ViewGroup>(android.R.id.content)
                val webView = WebView(activity).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            pageLoaded.countDown()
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
                    "file:///android_asset/monolith_cloth_flag_engine_test.html"
                )
            }

            assertTrue(
                "The local flag-engine diagnostic page did not finish loading.",
                pageLoaded.await(20, TimeUnit.SECONDS)
            )

            val deadline = System.currentTimeMillis() + 20_000
            val report = AtomicReference("")
            while (System.currentTimeMillis() < deadline) {
                val evaluated = CountDownLatch(1)
                instrumentation.runOnMainSync {
                    testWebView?.evaluateJavascript(
                        "JSON.stringify(Array.from(document.querySelectorAll('.status')).map(function(node){return node.textContent;}))"
                    ) { value ->
                        report.set(value ?: "")
                        evaluated.countDown()
                    }
                }
                evaluated.await(3, TimeUnit.SECONDS)

                val current = report.get()
                val passCount = current.split("PASS").size - 1
                if (passCount == 5 || current.contains("ERROR") || current.contains("FAIL")) {
                    break
                }
                Thread.sleep(250)
            }

            val finalReport = report.get()
            assertTrue(
                "Expected Morocco, Algeria, Tunisia, Japan and France to render non-empty Canvas pixels. WebView report: $finalReport",
                finalReport.split("PASS").size - 1 == 5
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
