
package com.monolith

import android.content.Context
import android.graphics.Color
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

class MessageCardBridge(
    context: Context,
    private val actionHandler: (
        action: String,
        messageId: String,
        payload: String
    ) -> Unit
) {

    private var pageReady = false
    private var pendingMessages: List<ChatMessage> = emptyList()
    private var pendingConversationId: String = ""

    // يمنع نتائج العرض القديمة من التأثير على المحادثة الحالية.
    private var displayGeneration = 0

    // يمنع إعادة إرسال بيانات العرض بعد إلغاء صلاحيتها.
    private var hasValidPendingDisplay = false

    // يحتفظ بطلبات حذف تخصيصات المحادثات حتى تصبح الصفحة جاهزة.
    private val pendingConversationStateDeletions =
        LinkedHashSet<String>()

    val webView: WebView = WebView(context)

    init {
        webView.apply {
            setBackgroundColor(Color.TRANSPARENT)

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true

            addJavascriptInterface(
                AndroidCallbacks(),
                "MonolithAndroid"
            )

            webViewClient = object : WebViewClient() {

                override fun onPageFinished(
                    view: WebView?,
                    url: String?
                ) {
                    super.onPageFinished(view, url)

                    if (url?.endsWith("monolith_canvas.html") == true) {
                        pageReady = true
                        flushPendingConversationStateDeletions()
                        sendPendingMessages()
                    }
                }
            }

            loadUrl(
                "file:///android_asset/monolith_canvas.html"
            )
        }
    }

    fun submitMessages(
        messages: List<ChatMessage>,
        conversationId: String = ""
    ) {
        displayGeneration++

        pendingMessages = messages.toList()
        pendingConversationId = conversationId
        hasValidPendingDisplay = true

                val generation = displayGeneration

        webView.post {
            if (generation != displayGeneration) return@post

            webView.visibility = View.VISIBLE

            if (pageReady) {
                flushPendingConversationStateDeletions()
            }

            sendPendingMessages(generation)
        }
    }

    fun searchAllThreadRecords(
        query: String,
        limit: Int = 100,
        onResult: ((String?) -> Unit)? = null
    ) {
        val safeQuery = query.trim()
        val safeLimit = limit.coerceIn(1, 100)

        if (
            safeQuery.isBlank() ||
            safeQuery.length > 500
        ) {
            onResult?.invoke(null)
            return
        }

        webView.post {
            if (!pageReady) {
                onResult?.invoke(null)
                return@post
            }

            val javascript =
                "JSON.stringify(" +
                "window.MonolithCards && " +
                "typeof window.MonolithCards.searchAllThreadRecords === 'function' " +
                "? window.MonolithCards.searchAllThreadRecords(" +
                "${JSONObject.quote(safeQuery)}," +
                "$safeLimit) : null" +
                ");"

            webView.evaluateJavascript(javascript) { rawResult ->
                try {
                    val decoded = org.json.JSONTokener(
                        rawResult ?: "null"
                    ).nextValue()

                    val results = decoded as? String
                        ?: run {
                            onResult?.invoke(null)
                            return@evaluateJavascript
                        }

                    JSONArray(results)

                    onResult?.invoke(results)

                } catch (_: Exception) {
                    onResult?.invoke(null)
                }
            }
        }
    }

    fun deliverGlobalSearchResults(
        requestId: String,
        resultsJson: String
    ) {
        val safeRequestId = requestId.trim()
        if (safeRequestId.isBlank()) return

        val safeResultsJson = try {
            val parsed = org.json.JSONTokener(
                resultsJson
            ).nextValue()

            if (
                parsed !is JSONObject &&
                parsed !is JSONArray
            ) {
                return
            }

            parsed.toString()

        } catch (_: Exception) {
            return
        }

        webView.post {
            if (!pageReady) return@post

            val javascript =
                "window.MonolithCards && " +
                "typeof window.MonolithCards.receiveGlobalSearchResults === 'function' " +
                "? window.MonolithCards.receiveGlobalSearchResults(" +
                "${JSONObject.quote(safeRequestId)}," +
                "$safeResultsJson) : false;"

            webView.evaluateJavascript(javascript, null)
        }
    }

    fun scrollToMessage(messageId: String) {
        val safeMessageId = messageId.trim()

        if (safeMessageId.isBlank()) return

        webView.post {
            if (!pageReady || !hasValidPendingDisplay) return@post

            val cardId = "message-$safeMessageId"

            val javascript =
                "window.MonolithCards && " +
                "typeof window.MonolithCards.scrollToMessage === 'function' " +
                "? window.MonolithCards.scrollToMessage(" +
                "${JSONObject.quote(cardId)}) : false;"

            webView.evaluateJavascript(javascript, null)
        }
    }

    fun openThreadSearchResult(
        conversationId: String,
        cableId: String,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        val safeConversationId = conversationId.trim()
        val safeCableId = cableId.trim()

        if (
            safeConversationId.isBlank() ||
            safeCableId.isBlank() ||
            safeConversationId.length > 256 ||
            safeCableId.length > 256
        ) {
            onResult?.invoke(false)
            return
        }

        val posted = webView.post {
            if (
                !pageReady ||
                !hasValidPendingDisplay ||
                pendingConversationId != safeConversationId
            ) {
                onResult?.invoke(false)
                return@post
            }

            val javascript =
                "window.MonolithCards && " +
                "typeof window.MonolithCards.openThreadSearchResult === 'function' " +
                "? window.MonolithCards.openThreadSearchResult(" +
                "${JSONObject.quote(safeCableId)}) : false;"

            webView.evaluateJavascript(javascript) { result ->
                onResult?.invoke(result?.trim('"') == "true")
            }
        }

        if (!posted) {
            onResult?.invoke(false)
        }
    }

    fun playDeleteAnimation(
        messageId: String,
        requestId: String,
        conversationId: String
    ) {
        val safeMessageId = messageId.trim()
        val safeRequestId = requestId.trim()
        val safeConversationId = conversationId.trim()

        if (
            safeMessageId.isBlank() ||
            safeRequestId.isBlank() ||
            safeConversationId.isBlank()
        ) return

        webView.post {
            var completed = false

            val finishWithoutAnimation = {
                if (!completed) {
                    completed = true

                    val payload = JSONObject().apply {
                        put("requestId", safeRequestId)
                        put("conversationId", safeConversationId)
                    }.toString()

                    actionHandler(
                        "delete_animation_finished",
                        safeMessageId,
                        payload
                    )
                }
            }

            fun attemptAnimation(attempt: Int) {
                if (completed) return

                val displayReady =
                    pageReady &&
                    hasValidPendingDisplay &&
                    pendingConversationId == safeConversationId

                if (!displayReady) {
                    if (attempt >= 12) {
                        finishWithoutAnimation()
                    } else {
                        webView.postDelayed(
                            { attemptAnimation(attempt + 1) },
                            50
                        )
                    }
                    return
                }

                val javascript =
                    "window.MonolithCards && " +
                    "typeof window.MonolithCards.playDeleteAnimation === 'function' " +
                    "? window.MonolithCards.playDeleteAnimation(" +
                    "${JSONObject.quote(safeMessageId)}," +
                    "${JSONObject.quote(safeRequestId)}," +
                    "${JSONObject.quote(safeConversationId)}) : false;"

                webView.evaluateJavascript(javascript) { result ->
                    if (completed) return@evaluateJavascript

                    if (result?.trim('"') == "true") {
                        completed = true
                    } else if (attempt >= 12) {
                        finishWithoutAnimation()
                    } else {
                        webView.postDelayed(
                            { attemptAnimation(attempt + 1) },
                            50
                        )
                    }
                }
            }

            attemptAnimation(0)
        }
    }
    fun deleteConversationState(conversationId: String) {
        val safeConversationId = conversationId.trim()

        if (safeConversationId.isBlank()) return

        webView.post {
            pendingConversationStateDeletions.add(safeConversationId)

            if (pageReady) {
                flushPendingConversationStateDeletions()
            }
        }
    }
    private fun flushPendingConversationStateDeletions() {
        if (!pageReady || pendingConversationStateDeletions.isEmpty()) {
            return
        }

        val conversationIds =
            pendingConversationStateDeletions.toList()

        conversationIds.forEach { conversationId ->
            val javascript =
                "window.MonolithCards && " +
                "typeof window.MonolithCards.deleteConversationState === 'function' " +
                "? window.MonolithCards.deleteConversationState(" +
                "${JSONObject.quote(conversationId)}) : false;"

            webView.evaluateJavascript(javascript) { result ->
                if (result == "true") {
                    pendingConversationStateDeletions.remove(conversationId)
                }
            }
        }
    }

    // إلغاء صلاحية العرض السابق عند الانتقال بين المحادثات.
    fun invalidatePendingDisplay() {
        displayGeneration++
        hasValidPendingDisplay = false
        webView.visibility = View.INVISIBLE
    }

    private fun sendPendingMessages(
        generation: Int = displayGeneration
    ) {
        if (!pageReady || !hasValidPendingDisplay) return

        // تجاهل أي عملية أصبحت قديمة قبل تنفيذ JavaScript.
        if (generation != displayGeneration) return

        // استخدام نسخة ثابتة من بيانات العملية الحالية.
        val messages = pendingMessages.toList()
        val conversationId = pendingConversationId

        val cards = JSONArray()

        messages.forEachIndexed { index, message ->

            val senderType = message.senderType

            val entityType = when (senderType) {
                MessageSenderType.SELF -> "self"
                MessageSenderType.PEER -> "peer"
                MessageSenderType.AI -> "ai"
            }

            val owner = when (senderType) {
                MessageSenderType.SELF -> "mine"
                MessageSenderType.PEER -> "peer"
                MessageSenderType.AI -> "ai"
            }

            val title = when (senderType) {
                MessageSenderType.SELF -> "أنت"
                MessageSenderType.PEER -> "PEER"
                MessageSenderType.AI -> message.modelName ?: "MONOLITH"
            }

            val card = JSONObject().apply {
                put("id", "message-${message.id}")
                put("messageId", message.id)
                put("entityType", entityType)
                put("owner", owner)
                put("title", title)

                put("text", message.content)

                put("x", 20)
                put("y", 20 + (index * 175))

                put("bgPreset", "default")
                put("dynState", "off")
                put("dynLockedActive", false)
                put("dynPattern", "pulse")
                put("dynSpeed", 8)
                put("dynIntensity", 20)
                put("hasCustomDyn", false)

                put("role", message.role.name)
                put("timestamp", message.timestamp)
                put("isPinned", message.isPinned)
                put(
                    "reactionType",
                    message.reactionType ?: JSONObject.NULL
                )
                put("isThinking", message.isThinking)
                put("isStreaming", message.isStreaming)
                put("status", message.status.name)

                                put(
                    "attachments",
                    JSONArray(
                        message.attachmentUris ?: emptyList<String>()
                    )
                )

                // بيانات التعديل وسجل الرسالة
                put("colorHex", message.colorHex)
                put("isEdited", message.isEdited)
                put("originalContent", message.originalContent ?: JSONObject.NULL)
                put("editReason", message.editReason ?: JSONObject.NULL)
                put("editedTimestamp", message.editedTimestamp ?: JSONObject.NULL)

                // بيانات المحادثات والفروع
                put("threadId", message.threadId ?: JSONObject.NULL)
                put("parentMessageId", message.parentMessageId ?: JSONObject.NULL)
                put("replyToMessageId", message.replyToMessageId ?: JSONObject.NULL)
                put("branchId", message.branchId ?: JSONObject.NULL)
                put("branchIndex", message.branchIndex)

                // هوية المرسل
                put("senderId", message.senderId)
                put("senderType", message.senderType.name)

                // بيانات النموذج والرموز
                put("modelId", message.modelId ?: JSONObject.NULL)
                put("modelProvider", message.modelProvider ?: JSONObject.NULL)
                put("modelName", message.modelName ?: JSONObject.NULL)
                put("inputTokenCount", message.inputTokenCount ?: JSONObject.NULL)
                put("outputTokenCount", message.outputTokenCount ?: JSONObject.NULL)
                put("totalTokenCount", message.totalTokenCount ?: JSONObject.NULL)

                // دورة التوليد والأخطاء
                put("generationStartedAt", message.generationStartedAt ?: JSONObject.NULL)
                put("generationCompletedAt", message.generationCompletedAt ?: JSONObject.NULL)
                put("generationDurationMs", message.generationDurationMs ?: JSONObject.NULL)
                put("errorMessage", message.errorMessage ?: JSONObject.NULL)

                // علاقات الرسالة
                put("relations", JSONArray().apply {
                    message.relationRefs.forEach { relation ->
                        put(JSONObject().apply {
                            put("id", relation.id)
                            put("sourceMessageId", relation.sourceMessageId)
                            put("targetMessageId", relation.targetMessageId)
                            put("kind", relation.kind.name)
                            put("label", relation.label ?: JSONObject.NULL)
                            put("isDirected", relation.isDirected)
                            put("createdAt", relation.createdAt)
                        })
                    }
                })

                // تنفيذ الأدوات المرتبطة بالرسالة
                put("toolExecutions", JSONArray().apply {
                    message.toolExecutions.forEach { tool ->
                        put(JSONObject().apply {
                            put("id", tool.id)
                            put("toolName", tool.toolName)
                            put("description", tool.description ?: JSONObject.NULL)
                            put("state", tool.state.name)
                            put("result", tool.result ?: JSONObject.NULL)
                            put("error", tool.error ?: JSONObject.NULL)
                            put("startedAt", tool.startedAt ?: JSONObject.NULL)
                            put("completedAt", tool.completedAt ?: JSONObject.NULL)
                            put("durationMs", tool.durationMs ?: JSONObject.NULL)
                        })
                    }
                })

                put("isToolMessage", message.isToolMessage)

                // بيانات إضافية
                put("metadata", JSONObject(message.metadata))
            }

            cards.put(card)
        }

        val json = cards.toString()

        val javascript =
            "(function() {" +
            "if (window.MonolithCards && " +
            "typeof window.MonolithCards.setMessages === 'function') {" +
            "window.MonolithCards.setMessages(" +
            "JSON.parse(${JSONObject.quote(json)})," +
            "${JSONObject.quote(conversationId)}" +
            ");" +
            "return true;" +
            "}" +
            "return false;" +
            "})();"

        webView.evaluateJavascript(javascript) { result ->

            // إظهار HTML فقط بعد نجاح استقبال الرسائل الحالية.
            if (
                result == "true" &&
                generation == displayGeneration &&
                hasValidPendingDisplay
            ) {
                webView.visibility = View.VISIBLE
            }
        }
    }

    private inner class AndroidCallbacks {

        @JavascriptInterface
        fun onCardAction(
            action: String?,
            messageId: String?,
            payload: String?
        ) {
            val safeAction = action ?: return
            val safeMessageId = messageId ?: return
            val safePayload = payload ?: ""

            webView.post {
                actionHandler(
                    safeAction,
                    safeMessageId,
                    safePayload
                )
            }
        }

        @JavascriptInterface
        fun onGlobalSearchRequested(
            requestId: String?,
            query: String?
        ) {
            val safeRequestId = requestId
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 128 }
                ?: return

            val safeQuery = query
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 500 }
                ?: return

            webView.post {
                actionHandler(
                    "global_search",
                    safeRequestId,
                    safeQuery
                )
            }
        }

                @JavascriptInterface
        fun onGlobalSearchResultSelected(
            conversationId: String?,
            messageId: String?
        ) {
            val safeConversationId = conversationId
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 256 }
                ?: return

            val safeMessageId = messageId
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 256 }
                ?: return

            webView.post {
                actionHandler(
                    "global_search_result_selected",
                    safeMessageId,
                    safeConversationId
                )
            }
        }

        @JavascriptInterface
        fun onGlobalThreadResultSelected(
            conversationId: String?,
            cableId: String?
        ) {
            val safeConversationId = conversationId
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 256 }
                ?: return

            val safeCableId = cableId
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 256 }
                ?: return

            webView.post {
                actionHandler(
                    "global_thread_result_selected",
                    safeCableId,
                    safeConversationId
                )
            }
        }

        @JavascriptInterface
        fun onDeleteAnimationFinished(
            requestId: String?,
            conversationId: String?,
            messageId: String?
        ) {
            val safeRequestId = requestId
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return

            val safeConversationId = conversationId
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return

            val safeMessageId = messageId
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return

            val payload = JSONObject().apply {
                put("requestId", safeRequestId)
                put("conversationId", safeConversationId)
            }.toString()

            webView.post {
                actionHandler(
                    "delete_animation_finished",
                    safeMessageId,
                    payload
                )
            }
        }
    }

    fun release() {
        displayGeneration++
        hasValidPendingDisplay = false
        pageReady = false

        webView.stopLoading()
        webView.removeJavascriptInterface("MonolithAndroid")
        webView.loadUrl("about:blank")
        webView.destroy()
    }
}
