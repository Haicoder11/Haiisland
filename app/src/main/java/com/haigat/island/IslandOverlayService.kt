package com.haigat.island

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.transition.TransitionManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class IslandOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var displayManager: DisplayManager
    private lateinit var container: LinearLayout
    private lateinit var pillView: LinearLayout
    private lateinit var tvTitle: TextView
    private lateinit var tvBody: TextView
    private lateinit var mediaControls: LinearLayout
    private lateinit var layoutParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var isExpanded = false
    private var currentMusicTitle: String? = null

    private val collapseRunnable = Runnable {
        if (currentMusicTitle != null) {
            showCompactMusic(currentMusicTitle!!)
        } else {
            collapseToIdle()
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            updatePhysicalCameraAnchor()
        }
    }

    private val eventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.haigat.island.UPDATE_POS" -> updatePhysicalCameraAnchor()
                "com.haigat.island.EVENT" -> {
                    val type = intent.getStringExtra("type") ?: return
                    val title = intent.getStringExtra("title") ?: ""
                    val body = intent.getStringExtra("body") ?: ""
                    val color = intent.getIntExtra("color", 0xFF10B981.toInt())

                    when (type) {
                        "NOTIF" -> expandNotification(title, body, color)
                        "MUSIC" -> {
                            currentMusicTitle = title
                            if (!isExpanded) showCompactMusic(title)
                        }
                        "MUSIC_STOP" -> {
                            currentMusicTitle = null
                            if (!isExpanded) collapseToIdle()
                        }
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
                    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    expandNotification("⚡ Đang sạc pin", "Dung lượng hiện tại: $pct%", 0xFF22C55E.toInt())
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        displayManager = getSystemService(DISPLAY_SERVICE) as DisplayManager
        displayManager.registerDisplayListener(displayListener, handler)

        setupIslandView()

        val filter = IntentFilter().apply {
            addAction("com.haigat.island.EVENT")
            addAction("com.haigat.island.UPDATE_POS")
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(eventReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(eventReceiver, filter)
        }
    }

    private fun startForegroundNotification() {
        val channelId = "haigat_island_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "HaiGat Island Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("HaiGat Dynamic Island đang chạy")
            .setContentText("Chạm để mở cài đặt căn chỉnh")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(101, notification)
    }

    private fun sendMediaKey(keyCode: Int) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        handler.removeCallbacks(collapseRunnable)
        handler.postDelayed(collapseRunnable, 4000)
    }

    private fun createControlButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                setColor(0xFF1E293B.toInt())
                cornerRadius = 32f
            }
            setPadding(24, 6, 24, 6)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setOnClickListener { onClick() }
        }
    }

    private fun setupIslandView() {
        container = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val bg = GradientDrawable().apply {
            setColor(0xFF000000.toInt())
            cornerRadius = 60f
            setStroke(2, 0xFF1E293B.toInt())
        }

        pillView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(36, 14, 36, 14)
            gravity = Gravity.CENTER
            setOnClickListener {
                if (isExpanded) {
                    if (currentMusicTitle != null) showCompactMusic(currentMusicTitle!!) else collapseToIdle()
                } else if (currentMusicTitle != null) {
                    expandMusicPlayer(currentMusicTitle!!)
                }
            }
        }

        tvTitle = TextView(this).apply {
            text = "●"
            textSize = 12f
            setTextColor(0xFF10B981.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        tvBody = TextView(this).apply {
            text = ""
            textSize = 12f
            setTextColor(0xFFE2E8F0.toInt())
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }

        mediaControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 4)
            visibility = View.GONE

            val btnPrev = createControlButton("⏮") { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            val btnPlayPause = createControlButton("⏯") { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            val btnNext = createControlButton("⏭") { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

            val space1 = View(this@IslandOverlayService).apply { layoutParams = LinearLayout.LayoutParams(16, 1) }
            val space2 = View(this@IslandOverlayService).apply { layoutParams = LinearLayout.LayoutParams(16, 1) }

            addView(btnPrev)
            addView(space1)
            addView(btnPlayPause)
            addView(space2)
            addView(btnNext)
        }

        pillView.addView(tvTitle)
        pillView.addView(tvBody)
        pillView.addView(mediaControls)
        container.addView(pillView)

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )

        updatePhysicalCameraAnchor()
        windowManager.addView(container, layoutParams)
        collapseToIdle()
    }

    private fun updatePhysicalCameraAnchor() {
        val prefs = getSharedPreferences("island_prefs", Context.MODE_PRIVATE)
        val offsetY = prefs.getInt("offset_y", 28)
        val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }

        when (rotation) {
            Surface.ROTATION_0 -> {
                layoutParams.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                layoutParams.x = 0
                layoutParams.y = offsetY
                pillView.rotation = 0f
            }
            Surface.ROTATION_90 -> {
                layoutParams.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                layoutParams.x = offsetY
                layoutParams.y = 0
                pillView.rotation = 90f
            }
            Surface.ROTATION_270 -> {
                layoutParams.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                layoutParams.x = offsetY
                layoutParams.y = 0
                pillView.rotation = -90f
            }
            else -> {
                layoutParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams.x = 0
                layoutParams.y = offsetY
                pillView.rotation = 180f
            }
        }

        if (::container.isInitialized && container.isAttachedToWindow) {
            windowManager.updateViewLayout(container, layoutParams)
        }
    }

    private fun collapseToIdle() {
        isExpanded = false
        TransitionManager.beginDelayedTransition(container)
        tvTitle.text = "●"
        tvTitle.textSize = 10f
        tvTitle.setTextColor(0xFF10B981.toInt())
        tvBody.visibility = View.GONE
        mediaControls.visibility = View.GONE
        pillView.setPadding(34, 8, 34, 8)
    }

    private fun showCompactMusic(song: String) {
        isExpanded = false
        TransitionManager.beginDelayedTransition(container)
        tvTitle.text = "🎵 $song"
        tvTitle.textSize = 11f
        tvTitle.setTextColor(0xFF1DB954.toInt())
        tvBody.visibility = View.GONE
        mediaControls.visibility = View.GONE
        pillView.setPadding(32, 10, 32, 10)
    }

    private fun expandMusicPlayer(song: String) {
        isExpanded = true
        handler.removeCallbacks(collapseRunnable)
        TransitionManager.beginDelayedTransition(container)

        tvTitle.text = "🎵 Đang phát"
        tvTitle.textSize = 12f
        tvTitle.setTextColor(0xFF1DB954.toInt())

        tvBody.text = song
        tvBody.visibility = View.VISIBLE
        mediaControls.visibility = View.VISIBLE
        pillView.setPadding(48, 20, 48, 20)

        handler.postDelayed(collapseRunnable, 5000)
    }

    private fun expandNotification(title: String, body: String, accentColor: Int) {
        isExpanded = true
        handler.removeCallbacks(collapseRunnable)
        TransitionManager.beginDelayedTransition(container)

        tvTitle.text = title
        tvTitle.textSize = 13f
        tvTitle.setTextColor(accentColor)

        tvBody.text = body
        tvBody.visibility = View.VISIBLE
        mediaControls.visibility = View.GONE
        pillView.setPadding(44, 20, 44, 20)

        handler.postDelayed(collapseRunnable, 4000)
    }

    override fun onDestroy() {
        super.onDestroy()
        displayManager.unregisterDisplayListener(displayListener)
        unregisterReceiver(eventReceiver)
        if (::container.isInitialized) windowManager.removeView(container)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
