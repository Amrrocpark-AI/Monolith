package com.monolith

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Vibrator
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingService : Service() {


    private lateinit var windowManager: WindowManager
    private lateinit var floatingBubbleView: View
    private var floatingHubView: View? = null
    private var floatingOrbHost: FloatingOrbHost? = null
    private var floatingVortexHost: FloatingVortexHost? = null
    private lateinit var bubbleLayoutParams: WindowManager.LayoutParams
    private var hubLayoutParams: WindowManager.LayoutParams? = null 

    private var volumePanelView: View? = null
    private var resizePanelView: View? = null
    private var streamSelectorView: View? = null 
    
    private lateinit var audioManager: AudioManager
    private var currentStream = AudioManager.STREAM_MUSIC
    private lateinit var vibrator: Vibrator

    private var bubbleScale = 1.0f
    private lateinit var prefs: android.content.SharedPreferences

    private var agentChatView: View? = null
    private var agentChatParams: WindowManager.LayoutParams? = null

    // --- إضافات جديدة للدردشة العائمة ---
    private lateinit var modelManager: ModelManager
    private lateinit var agentBrain: AgentBrain
    private lateinit var appDatabase: AppDatabase
    private val serviceScope = CoroutineScope(Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        try {
            prefs = getSharedPreferences("Settings", MODE_PRIVATE)
            val savedScale = prefs.getInt("bubble_scale_int", 100)
            val safeSavedScale = if (savedScale < 50) 50 else if (savedScale > 150) 150 else savedScale
            bubbleScale = safeSavedScale / 100f

            // تهيئة العقل المدبر وقاعدة البيانات
            modelManager = ModelManager(applicationContext)
            agentBrain = AgentBrain(modelManager, applicationContext)
            appDatabase = AppDatabase(applicationContext)

            startForegroundService()
            setupFloatingBubble()

            floatingVortexHost = FloatingVortexHost(this).also {
                it.show()
            }

            audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

                        floatingOrbHost = FloatingOrbHost(
                context = this,
                onVolumePanelRequested = {
                    toggleVolumePanel()
                },
                onVolumeStateRequested = { stream, requestId ->
                    publishVolumeState(stream, requestId)
                },
                onVolumeLevelChanged = { stream, percent ->
                    updateVolumeLevel(stream, percent)
                },
                getVortexCenterOnScreen = {
                    floatingVortexHost?.getCenterOnScreen()
                },
                onVortexUpdate = { x, y, shown, dragging, absorbing, mode ->
                    floatingVortexHost?.updateOrbState(
                        x,
                        y,
                        shown,
                        dragging,
                        absorbing,
                        mode
                    )
                },
                onCameraRequested = {
                    startActivity(
                        Intent(
                            this@FloatingService,
                            com.monolith.camera.MonolithCameraActivity::class.java
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            ).also {
                it.show()
            }

            prefs.edit().putBoolean("bubble_enabled", true).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startForegroundService() {
        val channelId = "floating_bubble_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Monolith Floating Hub", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Monolith يعمل في الخلفية")
            .setContentText("مركز التحكم العائم نشط")
            .setSmallIcon(R.drawable.ic_monolith_new)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    private fun setupFloatingBubble() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        floatingBubbleView = LayoutInflater.from(this).inflate(R.layout.layout_floating_bubble, null)

        applySafeScaleToBubble()

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        bubbleLayoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        bubbleLayoutParams.gravity = Gravity.TOP or Gravity.START
        bubbleLayoutParams.x = 100
        bubbleLayoutParams.y = 300

        val imgBubble = floatingBubbleView.findViewById<ImageView>(R.id.imgBubble)
        imgBubble.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false
            private var longPressTriggered = false

            private val touchHandler = Handler(Looper.getMainLooper())

            private val longPressAction = Runnable {
                if (!isDragging && floatingHubView != null) {
                    longPressTriggered = true
                    hideHub()
                    floatingOrbHost?.compact()
                }
            }

            override fun onTouch(v: View?, event: MotionEvent?): Boolean {
                when (event?.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = bubbleLayoutParams.x
                        initialY = bubbleLayoutParams.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        longPressTriggered = false

                        touchHandler.postDelayed(longPressAction, 500)
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = event.rawX - initialTouchX
                        val deltaY = event.rawY - initialTouchY

                        if (abs(deltaX) > 10 || abs(deltaY) > 10) {
                            touchHandler.removeCallbacks(longPressAction)
                            isDragging = true

                            bubbleLayoutParams.x = initialX + deltaX.toInt()
                            bubbleLayoutParams.y = initialY + deltaY.toInt()

                            windowManager.updateViewLayout(
                                floatingBubbleView,
                                bubbleLayoutParams
                            )
                            updatePanelsPosition()
                            hideHub()
                        }
                        return true
                    }

                    MotionEvent.ACTION_UP -> {
                        touchHandler.removeCallbacks(longPressAction)

                        if (!isDragging && !longPressTriggered) {
                            if (floatingHubView != null) {
                                hideHub()
                            } else {
                                showHub()
                            }
                        }
                        return true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        touchHandler.removeCallbacks(longPressAction)
                        return true
                    }
                }
                return false
            }
        })
        windowManager.addView(floatingBubbleView, bubbleLayoutParams)
    }

    private fun applySafeScaleToBubble() {
        floatingBubbleView.scaleX = bubbleScale
        floatingBubbleView.scaleY = bubbleScale
        floatingBubbleView.post {
            floatingBubbleView.pivotX = floatingBubbleView.width / 2f
            floatingBubbleView.pivotY = floatingBubbleView.height / 2f
        }
    }

    private fun showHub() {
        try {
            floatingHubView = LayoutInflater.from(this).inflate(R.layout.floating_hub, null)

            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            }

            hubLayoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )

            hubLayoutParams?.gravity = Gravity.TOP or Gravity.START
            hubLayoutParams?.x = bubbleLayoutParams.x
            hubLayoutParams?.y = bubbleLayoutParams.y - (120).toInt()

            floatingHubView?.findViewById<LinearLayout>(R.id.btnVolume)?.setOnClickListener { toggleVolumePanel() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnResize)?.setOnClickListener { toggleResizePanel() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnWallpapers)?.setOnClickListener {
                hideHub()

                val intent = Intent(
                    this,
                    WallpaperGalleryActivity::class.java
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

                startActivity(intent)
                        }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnCustomize)?.setOnClickListener { Toast.makeText(this, "شاشة التخصيص (قريباً)", Toast.LENGTH_SHORT).show() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnHome)?.setOnClickListener { Toast.makeText(this, "الرئيسية", Toast.LENGTH_SHORT).show() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnCode)?.setOnClickListener { Toast.makeText(this, "الأكواد", Toast.LENGTH_SHORT).show() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnSchedule)?.setOnClickListener { Toast.makeText(this, "الجدولة", Toast.LENGTH_SHORT).show() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnMessages)?.setOnClickListener { Toast.makeText(this, "الرسائل", Toast.LENGTH_SHORT).show() }
            floatingHubView?.findViewById<LinearLayout>(R.id.btnAgentChat)?.setOnClickListener { showAgentChatWindow() }

            floatingHubView?.setOnTouchListener(object : View.OnTouchListener {
                private var initialX = 0
                private var initialY = 0
                private var initialTouchX = 0f
                private var initialTouchY = 0f
                private var isDraggingHub = false

                override fun onTouch(v: View?, event: MotionEvent?): Boolean {
                    when (event?.action) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = hubLayoutParams?.x ?: 0
                            initialY = hubLayoutParams?.y ?: 0
                            initialTouchX = event.rawX
                            initialTouchY = event.rawY
                            isDraggingHub = false
                            return false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val deltaX = event.rawX - initialTouchX
                            val deltaY = event.rawY - initialTouchY
                            if (abs(deltaX) > 15 || abs(deltaY) > 15) {
                                isDraggingHub = true
                                hubLayoutParams?.x = initialX + deltaX.toInt()
                                hubLayoutParams?.y = initialY + deltaY.toInt()
                                hubLayoutParams?.let { params ->
                                    floatingHubView?.let { view -> windowManager.updateViewLayout(view, params) }
                                }
                                updatePanelsPosition()
                                return true
                            }
                            return false
                        }
                        MotionEvent.ACTION_UP -> { return isDraggingHub }
                    }
                    return false
                }
            })

            windowManager.addView(floatingHubView, hubLayoutParams)
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun hideHub() {
        if (floatingHubView != null) {
            windowManager.removeView(floatingHubView)
            floatingHubView = null
            hubLayoutParams = null
        }
    }

    private fun toggleVolumePanel() {
        if (volumePanelView != null) {
            windowManager.removeView(volumePanelView)
            volumePanelView = null
        } else {
            showVolumePanel()
        }
    }

    private fun showVolumePanel() {
        try {
            volumePanelView = LayoutInflater.from(this).inflate(R.layout.floating_volume_panel, null)
            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.START
            volumePanelView?.let { updatePanelCoordinates(params, it) }

            val seekBar = volumePanelView?.findViewById<SeekBar>(R.id.seekBarVolume)
            val tvPercentage = volumePanelView?.findViewById<TextView>(R.id.tvVolumePercentage)
            val btnClose = volumePanelView?.findViewById<ImageView>(R.id.btnCloseVolumePanel)

            val maxVolume = audioManager.getStreamMaxVolume(currentStream)
            val currentVolume = audioManager.getStreamVolume(currentStream)
            seekBar?.max = 100
            seekBar?.progress = (currentVolume * 100) / maxVolume
            tvPercentage?.text = "${seekBar?.progress}%"

            btnClose?.setOnClickListener { toggleVolumePanel() }
            seekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        tvPercentage?.text = "$progress%"
                        audioManager.setStreamVolume(currentStream, (progress * maxVolume) / 100, 0)
                        vibratePhone(20)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })

            volumePanelView?.findViewById<ImageView>(R.id.imgStreamSwitch)?.setOnClickListener { toggleStreamSelector() }
            volumePanelView?.let { windowManager.addView(it, params) }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun toggleStreamSelector() {
        if (streamSelectorView != null) {
            windowManager.removeView(streamSelectorView)
            streamSelectorView = null
        } else {
            showStreamSelector()
        }
    }

    private fun showStreamSelector() {
        try {
            streamSelectorView = LayoutInflater.from(this).inflate(R.layout.stream_selector, null)
            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.START
            params.x = bubbleLayoutParams.x
            params.y = bubbleLayoutParams.y - 240 

            val seekBar = volumePanelView?.findViewById<SeekBar>(R.id.seekBarVolume)
            val tvPercentage = volumePanelView?.findViewById<TextView>(R.id.tvVolumePercentage)
            val imgIcon = volumePanelView?.findViewById<ImageView>(R.id.imgVolumeIcon)

            val updateStream = { stream: Int ->
                currentStream = stream
                val maxVol = audioManager.getStreamMaxVolume(stream)
                val curVol = audioManager.getStreamVolume(stream)
                seekBar?.progress = (curVol * 100) / maxVol
                tvPercentage?.text = "${seekBar?.progress}%"
                when (stream) {
                    AudioManager.STREAM_RING -> imgIcon?.setImageResource(R.drawable.ic_stream_ring)
                    AudioManager.STREAM_ALARM -> imgIcon?.setImageResource(R.drawable.ic_stream_alarm)
                    else -> imgIcon?.setImageResource(R.drawable.ic_stream_media)
                }
                toggleStreamSelector()
            }

            streamSelectorView?.findViewById<LinearLayout>(R.id.streamMedia)?.setOnClickListener { updateStream(AudioManager.STREAM_MUSIC) }
            streamSelectorView?.findViewById<LinearLayout>(R.id.streamRing)?.setOnClickListener { updateStream(AudioManager.STREAM_RING) }
            streamSelectorView?.findViewById<LinearLayout>(R.id.streamAlarm)?.setOnClickListener { updateStream(AudioManager.STREAM_ALARM) }

            streamSelectorView?.let { windowManager.addView(it, params) }
        } catch (e: Exception) { e.printStackTrace() }
    }
    private fun resolveAudioStream(stream: String): Int? {
        return when (stream) {
            "media" -> AudioManager.STREAM_MUSIC
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            else -> null
        }
    }

    private fun publishVolumeState(streamKey: String, requestId: String) {
        val stream = resolveAudioStream(streamKey) ?: return
        val maxVolume = audioManager.getStreamMaxVolume(stream)
        val currentVolume = audioManager.getStreamVolume(stream)
        val percent = if (maxVolume > 0) {
            (currentVolume * 100) / maxVolume
        } else {
            0
        }

        floatingOrbHost?.sendVolumeState(
            requestId,
            streamKey,
            percent,
            maxVolume,
            currentVolume
        )
    }

    private fun updateVolumeLevel(streamKey: String, percent: Int) {
        val stream = resolveAudioStream(streamKey) ?: return
        val maxVolume = audioManager.getStreamMaxVolume(stream)
        if (maxVolume <= 0) return

        val targetVolume = (percent.coerceIn(0, 100) * maxVolume) / 100
        audioManager.setStreamVolume(stream, targetVolume, 0)
        publishVolumeState(streamKey, "")
    }

    private fun toggleResizePanel() {
        if (resizePanelView != null) {
            windowManager.removeView(resizePanelView)
            resizePanelView = null
        } else {
            showResizePanel()
        }
    }

    private fun showResizePanel() {
        try {
            resizePanelView = LayoutInflater.from(this).inflate(R.layout.floating_resize_panel, null)
            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.START
            resizePanelView?.let { updatePanelCoordinates(params, it) }

            val seekBar = resizePanelView?.findViewById<SeekBar>(R.id.seekBarResize)
            val tvPercentage = resizePanelView?.findViewById<TextView>(R.id.tvResizePercentage)
            val btnClose = resizePanelView?.findViewById<ImageView>(R.id.btnCloseResizePanel)

            val currentScaleInt = (bubbleScale * 100).toInt()
            seekBar?.progress = currentScaleInt
            tvPercentage?.text = "$currentScaleInt%"

            btnClose?.setOnClickListener { toggleResizePanel() }
            seekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val actualSize = if (progress < 50) 50 else if (progress > 150) 150 else progress
                        tvPercentage?.text = "$actualSize%"
                        bubbleScale = actualSize / 100f
                        applySafeScaleToBubble()
                        updatePanelsPosition()
                        vibratePhone(10)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    prefs.edit().putInt("bubble_scale_int", (bubbleScale * 100).toInt()).apply()
                }
            })
            resizePanelView?.let { windowManager.addView(it, params) }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun updatePanelCoordinates(params: WindowManager.LayoutParams, panelView: View) {
        val baseX = if (floatingHubView != null && hubLayoutParams != null) hubLayoutParams?.x ?: bubbleLayoutParams.x else bubbleLayoutParams.x
        val baseY = if (floatingHubView != null && hubLayoutParams != null) hubLayoutParams?.y ?: bubbleLayoutParams.y else bubbleLayoutParams.y
        params.x = baseX
        params.y = baseY - 120 
    }

    private fun updatePanelsPosition() {
        volumePanelView?.let { val params = it.layoutParams as WindowManager.LayoutParams; updatePanelCoordinates(params, it); windowManager.updateViewLayout(it, params) }
        resizePanelView?.let { val params = it.layoutParams as WindowManager.LayoutParams; updatePanelCoordinates(params, it); windowManager.updateViewLayout(it, params) }
        streamSelectorView?.let { val params = it.layoutParams as WindowManager.LayoutParams; params.x = bubbleLayoutParams.x; params.y = bubbleLayoutParams.y - 240; windowManager.updateViewLayout(it, params) }
        floatingHubView?.let { hubLayoutParams?.let { params -> params.y = bubbleLayoutParams.y - 120; windowManager.updateViewLayout(it, params) } }
    }

    private fun vibratePhone(duration: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(duration, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(duration)
            }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun showAgentChatWindow() {
        if (agentChatView != null) {
            windowManager.removeView(agentChatView)
            agentChatView = null
            agentChatParams = null
            return
        }

        try {
            agentChatView = LayoutInflater.from(this).inflate(R.layout.floating_chat_window, null)
            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            }

            agentChatParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )

            agentChatParams?.gravity = Gravity.TOP or Gravity.START
            agentChatParams?.x = 100
            agentChatParams?.y = 200

            val btnClose = agentChatView?.findViewById<ImageButton>(R.id.btnCloseAgentChat)
            btnClose?.setOnClickListener {
                agentChatView?.let { windowManager.removeView(it) }
                agentChatView = null
                agentChatParams = null
            }

            val btnSend = agentChatView?.findViewById<ImageButton>(R.id.btnSendAgent)
            val etMessage = agentChatView?.findViewById<EditText>(R.id.etAgentMessage)
            val chatContainer = agentChatView?.findViewById<LinearLayout>(R.id.chatContainerAgent)
            val scrollView = agentChatView?.findViewById<ScrollView>(R.id.scrollViewAgentChat)

            // تحميل الرسائل السابقة
            loadFloatingMessages(chatContainer, scrollView)

            btnSend?.setOnClickListener {
                val message = etMessage?.text.toString().trim()
                if (message.isNotEmpty()) {
                    addAgentMessage(chatContainer, scrollView, "أنت: $message", true)
                    etMessage?.text?.clear()

                    // --- إرسال الرسالة إلى العقل المدبر ---
                    serviceScope.launch {
                        Handler(Looper.getMainLooper()).post {
                            addAgentMessage(chatContainer, scrollView, "Monolith: جاري التفكير...", false)
                        }

                        // تنفيذ المهمة
                        val result = agentBrain.executeTask(message)

                        Handler(Looper.getMainLooper()).post {
                            addAgentMessage(chatContainer, scrollView, "Monolith: $result", false)
                        }
                    }
                }
            }

            agentChatView?.let { windowManager.addView(it, agentChatParams) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadFloatingMessages(container: LinearLayout?, scrollView: ScrollView?) {
        if (container == null) return
        container.removeAllViews()
        val messages = appDatabase.getMessagesForConversation("floating_chat")
        for (msg in messages) {
            val isUser = msg.role == "USER"
            val displayText = if (isUser) "أنت: ${msg.content}" else "Monolith: ${msg.content}"
            val textView = TextView(this).apply {
                text = displayText
                setTextColor(if (isUser) 0xFF00FF00.toInt() else 0xFFFFFFFF.toInt())
                textSize = 14f
                setPadding(8, 8, 8, 8)
            }
            container.addView(textView)
        }
        scrollView?.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun addAgentMessage(container: LinearLayout?, scrollView: ScrollView?, text: String, isUser: Boolean, saveToDb: Boolean = true) {
        if (container == null) return
        val textView = TextView(this).apply {
            this.text = text
            setTextColor(if (isUser) 0xFF00FF00.toInt() else 0xFFFFFFFF.toInt())
            textSize = 14f
            setPadding(8, 8, 8, 8)
        }
        container.addView(textView)
        scrollView?.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
        
        if (saveToDb) {
            val cleanText = text.replace("أنت: ", "").replace("Monolith: ", "")
            val role = if (isUser) "USER" else "AI"
            val msgEntity = MessageEntity(conversationId = "floating_chat", senderId = if (isUser) "me" else "ai", role = role, content = cleanText, timestamp = System.currentTimeMillis())
            appDatabase.insertMessage(msgEntity)
        }
    }

    override fun onDestroy() {
        floatingOrbHost?.let {
            runCatching { it.destroy() }
        }
        floatingOrbHost = null

        floatingVortexHost?.let {
            runCatching { it.destroy() }
        }
        floatingVortexHost = null

        super.onDestroy()
        FloatingWallpaperWindow.close()

        if (::floatingBubbleView.isInitialized) {
            windowManager.removeView(floatingBubbleView)
        }
        hideHub()
        volumePanelView?.let { windowManager.removeView(it) }
        resizePanelView?.let { windowManager.removeView(it) }
        streamSelectorView?.let { windowManager.removeView(it) }
        agentChatView?.let { windowManager.removeView(it) }
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
