package com.monolith

import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class ClothFlagEngineWebViewTest {

    @Test
    fun everyBundledCountrySvgLoadsFromItsExactPathThroughOneRenderer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val codes = (context.assets.list("flags/4x3") ?: emptyArray())
            .filter { it.matches(Regex("^[a-z]{2}\\.svg$")) }
            .map { it.removeSuffix(".svg") }
            .sorted()

        assertEquals("The bundled ISO flag inventory changed unexpectedly.", 249, codes.size)
        assertTrue("The Morocco SVG must remain in the source inventory.", codes.contains("ma"))

        val harness = createHarness(instrumentation, "monolith_flag_engine_test.html")
        try {
            assertTrue("The local renderer verification page did not load.", harness.pageLoaded.await(20, TimeUnit.SECONDS))

            evaluate(
                instrumentation,
                harness.webView,
                "window.runFlagAssetTest(${JSONArray(codes).toString()}); 'STARTED';"
            )

            val deadline = System.currentTimeMillis() + 30_000
            var report = ""
            while (System.currentTimeMillis() < deadline) {
                report = evaluate(
                    instrumentation,
                    harness.webView,
                    "document.getElementById('summary').textContent"
                )
                if (report.contains("PASS") || report.contains("FAIL")) break
                Thread.sleep(200)
            }

            assertTrue("All-country offline SVG verification failed: $report", report.contains("PASS — 249/249"))
        } finally {
            destroyHarness(instrumentation, harness)
        }
    }

    @Test
    fun socialChatActivityFeedUsesTheSameRendererForItsCountryCards() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val harness = createHarness(instrumentation, "social_chat.html")
        try {
            assertTrue("The social chat page did not load.", harness.pageLoaded.await(20, TimeUnit.SECONDS))

            val deadline = System.currentTimeMillis() + 30_000
            var report = ""
            while (System.currentTimeMillis() < deadline) {
                report = evaluate(
                    instrumentation,
                    harness.webView,
                    """
                    (function () {
                      var frame = document.getElementById('monolithActivityFeedFrame');
                      var doc = frame && frame.contentDocument;
                      if (!doc || !doc.querySelectorAll) return 'WAIT';
                      var slots = Array.from(doc.querySelectorAll('.card-flag'));
                      if (slots.length !== 6) return 'WAIT cards=' + slots.length;
                      if (slots.some(function (slot) { return slot.dataset.renderError; })) return 'FAIL renderer mount error';
                      var flags = slots.map(function (slot) { return slot.querySelector('svg.mufe-flag'); });
                      if (flags.some(function (flag) { return !flag; })) return 'FAIL renderer did not mount every card';
                      if (flags.some(function (flag) { return flag.dataset.error; })) return 'FAIL local SVG asset failed';
                      if (flags.every(function (flag) { return flag.dataset.loaded === 'true'; })) return 'PASS activity cards=6';
                      return 'WAIT assets loading';
                    })()
                    """.trimIndent()
                )
                if (report.contains("PASS") || report.contains("FAIL")) break
                Thread.sleep(200)
            }

            assertTrue("The real social-chat iframe did not render its country cards: $report", report.contains("PASS activity cards=6"))
        } finally {
            destroyHarness(instrumentation, harness)
        }
    }

    private data class Harness(
        val activity: android.app.Activity,
        val webView: WebView,
        val pageLoaded: CountDownLatch
    )

    private fun createHarness(
        instrumentation: androidx.test.platform.app.InstrumentationRegistry,
        assetPage: String
    ): Harness {
        val context = instrumentation.targetContext
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        val pageLoaded = CountDownLatch(1)
        lateinit var webView: WebView

        instrumentation.runOnMainSync {
            val root = activity.findViewById<ViewGroup>(android.R.id.content)
            webView = WebView(activity).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = true
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                webViewClient = object : WebViewClientCompat() {
                    override fun onPageFinished(view: WebView, url: String) {
                        pageLoaded.countDown()
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: android.webkit.WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                            ?: WebResourceResponse(
                                "text/plain",
                                "UTF-8",
                                ByteArrayInputStream(ByteArray(0))
                            )
                    }
                }
            }
            root.addView(
                webView,
                android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            webView.bringToFront()
            webView.loadUrl("https://appassets.androidplatform.net/assets/$assetPage")
        }
        return Harness(activity, webView, pageLoaded)
    }

    private fun evaluate(
        instrumentation: androidx.test.platform.app.InstrumentationRegistry,
        webView: WebView,
        script: String
    ): String {
        val result = AtomicReference("")
        val finished = CountDownLatch(1)
        instrumentation.runOnMainSync {
            webView.evaluateJavascript(script) { value ->
                result.set(value ?: "")
                finished.countDown()
            }
        }
        assertTrue("JavaScript evaluation timed out.", finished.await(5, TimeUnit.SECONDS))
        return result.get()
    }

    private fun destroyHarness(
        instrumentation: androidx.test.platform.app.InstrumentationRegistry,
        harness: Harness
    ) {
        instrumentation.runOnMainSync {
            harness.webView.stopLoading()
            (harness.webView.parent as? ViewGroup)?.removeView(harness.webView)
            harness.webView.destroy()
            harness.activity.finish()
        }
    }
}
