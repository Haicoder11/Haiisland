package com.haigat.island

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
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
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.sin

class IslandOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var displayManager: DisplayManager
    private lateinit var rootFrame: FrameLayout
    private lateinit var pillContainer: LinearLayout
    private lateinit var layoutParams: WindowManager.LayoutParams

    // Các thành phần UI chuẩn iOS
    private lateinit var compactRow: LinearLayout
    private lateinit var ivCompactIcon: ImageView
    private lateinit var tvCompactRight: TextView
    private lateinit var waveView: MusicWaveView

    private lateinit var expandedBox: LinearLayout
    private lateinit var ivExpandedArt: ImageView
    private lateinit var tvExpTitle: TextView
    private lateinit var tvExpSubtitle: TextView
    private lateinit var tvExpBadge: TextView
    private lateinit var mediaControlsRow: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private var isExpanded = false
    private var currentMusicTitle: String? = null
    private var currentMusicArtist: String? = null
    private var currentMusicArt: Bitmap? = null
    private var currentTargetPkg: String? = null

    private fun dp(value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics
        ).toInt()
    }

    private val collapseRunnable = Runnable {
        if (currentMusicTitle != null) {
            showCompactMusic()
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
                    val appName = intent.getStringExtra("app") ?: ""
                    val pkg = intent.getStringExtra("pkg")
                    val color = intent.getIntExtra("color", 0xFF34C759.toInt())
                    val artBytes = intent.getByteArrayExtra("art")
                    val bmp = artBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }

                    when (type) {
                        "NOTIF" -> {
                            currentTargetPkg = pkg
                            expandNotification(appName, title, body, color, bmp)
                        }
                        "MUSIC" -> {
                            currentMusicTitle = title
                            currentMusicArtist = body
                            if (bmp != null) currentMusicArt = bmp
                            if (!isExpanded) {
                                showCompactMusic()
                            } else if (mediaControlsRow.visibility == View.VISIBLE) {
                                tvExpTitle.text = title
                                tvExpSubtitle.text = body.ifEmpty { "Đang phát nhạc" }
                                if (currentMusicArt != null) ivExpandedArt.setImageBitmap(currentMusicArt)
                            }
                        }
                        "MUSIC_STOP" -> {
                            currentMusicTitle = null
                            currentMusicArtist = null
                            currentMusicArt = null
                            if (!isExpanded) collapseToIdle()
                        }
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
                    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    currentTargetPkg = null
                    expandNotification("Pin & Sạc", "Đang sạc • $pct%", "Đã kết nối nguồn điện", 0xFF30D158.toInt(), null)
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

        setupIosIslandView()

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
        val channelId = "haigat_island_ios"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "HaiGat Island iOS", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Dynamic Island đang hoạt động")
            .setContentText("Chạm vào viên thuốc để tương tác")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(101, notification)
    }

    private fun sendMediaKey(keyCode: Int) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        animateSpringPop(1.04f)
        handler.removeCallbacks(collapseRunnable)
        handler.postDelayed(collapseRunnable, 5000)
    }

    private fun createIosMediaBtn(symbol: String, isPrimary: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = if (isPrimary) 20f else 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            val size = if (isPrimary) dp(42f) else dp(36f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                setMargins(dp(10f), 0, dp(10f), 0)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isPrimary) 0x33FFFFFF else 0x1AFFFFFF)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun setupIosIslandView() {
        rootFrame = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        // Nền đen OLED #000000 + viền bóng siêu mảnh giống kính iOS
        val pillBg = GradientDrawable().apply {
            setColor(0xFF000000.toInt())
            cornerRadius = dp(28f).toFloat()
            setStroke(dp(0.8f), 0x33FFFFFF)
        }

        pillContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg
            elevation = dp(12f).toFloat()
            gravity = Gravity.CENTER
            setOnClickListener {
                if (isExpanded) {
                    if (currentTargetPkg != null) {
                        packageManager.getLaunchIntentForPackage(currentTargetPkg!!)?.let { launchIntent ->
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launchIntent)
                        }
                    }
                    if (currentMusicTitle != null) showCompactMusic() else collapseToIdle()
                } else if (currentMusicTitle != null) {
                    expandMusicPlayer()
                } else {
                    animateSpringPop(1.08f)
                }
            }
        }

        // --- HÀNG 1: TRẠNG THÁI THU GỌN (COMPACT PILL) ---
        compactRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        ivCompactIcon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20f), dp(20f))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                cornerRadius = dp(6f).toFloat()
                setColor(0xFF1C1C1E.toInt())
            }
            clipToOutline = true
            visibility = View.GONE
        }

        // Khoảng trống ở giữa dành riêng cho cụm Camera đục lỗ của Redmi Note 15 4G
        val cameraCutoutSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(38f), dp(24f))
        }

        waveView = MusicWaveView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(16f))
            visibility = View.GONE
        }

        tvCompactRight = TextView(this).apply {
            text = ""
            textSize = 11f
            setTextColor(0xFF30D158.toInt())
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }

        compactRow.addView(ivCompactIcon)
        compactRow.addView(cameraCutoutSpacer)
        compactRow.addView(waveView)
        compactRow.addView(tvCompactRight)

        // --- HÀNG 2: THẺ MỞ RỘNG (EXPANDED CARD CHUẨN iOS) ---
        expandedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(310f), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val topInfoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        ivExpandedArt = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(0xFF1C1C1E.toInt())
            }
            clipToOutline = true
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(12f), 0, dp(8f), 0)
            }
        }

        tvExpBadge = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF8E8E93.toInt())
        }

        tvExpTitle = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        tvExpSubtitle = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFD1D1D6.toInt())
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }

        textCol.addView(tvExpBadge)
        textCol.addView(tvExpTitle)
        textCol.addView(tvExpSubtitle)

        topInfoRow.addView(ivExpandedArt)
        topInfoRow.addView(textCol)

        mediaControlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14f), 0, dp(2f))
            visibility = View.GONE

            addView(createIosMediaBtn("⏮", false) { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) })
            addView(createIosMediaBtn("⏯", true) { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) })
            addView(createIosMediaBtn("⏭", false) { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) })
        }

        expandedBox.addView(topInfoRow)
        expandedBox.addView(mediaControlsRow)

        pillContainer.addView(compactRow)
        pillContainer.addView(expandedBox)

        val frameLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            setMargins(dp(16f), dp(8f), dp(16f), dp(16f))
        }
        rootFrame.addView(pillContainer, frameLp)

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
        windowManager.addView(rootFrame, layoutParams)
        collapseToIdle()
    }

    /** Hiệu ứng nảy lò xo đặc trưng của Dynamic Island trên iOS */
    private fun animateSpringPop(startScale: Float = 0.88f) {
        pillContainer.scaleX = startScale
        pillContainer.scaleY = startScale

        SpringAnimation(pillContainer, DynamicAnimation.SCALE_X, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_LOW_BOUNCY
            start()
        }
        SpringAnimation(pillContainer, DynamicAnimation.SCALE_Y, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_LOW_BOUNCY
            start()
        }
    }

    private fun updatePhysicalCameraAnchor() {
        val prefs = getSharedPreferences("island_prefs", Context.MODE_PRIVATE)
        val offsetY = prefs.getInt("offset_y", 24)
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
                pillContainer.rotation = 0f
            }
            Surface.ROTATION_90 -> {
                layoutParams.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                layoutParams.x = offsetY
                layoutParams.y = 0
                pillContainer.rotation = 90f
            }
            Surface.ROTATION_270 -> {
                layoutParams.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                layoutParams.x = offsetY
                layoutParams.y = 0
                pillContainer.rotation = -90f
            }
            else -> {
                layoutParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams.x = 0
                layoutParams.y = offsetY
                pillContainer.rotation = 180f
            }
        }

        if (::rootFrame.isInitialized && rootFrame.isAttachedToWindow) {
            windowManager.updateViewLayout(rootFrame, layoutParams)
        }
    }

    private fun collapseToIdle() {
        isExpanded = false
        currentTargetPkg = null
        waveView.stopWave()

        compactRow.visibility = View.VISIBLE
        expandedBox.visibility = View.GONE
        ivCompactIcon.visibility = View.GONE
        waveView.visibility = View.GONE
        tvCompactRight.visibility = View.GONE

        (pillContainer.background as GradientDrawable).cornerRadius = dp(20f).toFloat()
        pillContainer.setPadding(dp(26f), dp(3f), dp(26f), dp(3f))
        animateSpringPop(0.92f)
    }

    private fun showCompactMusic() {
        isExpanded = false
        currentTargetPkg = null

        compactRow.visibility = View.VISIBLE
        expandedBox.visibility = View.GONE

        ivCompactIcon.visibility = View.VISIBLE
        if (currentMusicArt != null) {
            ivCompactIcon.setImageBitmap(currentMusicArt)
        } else {
            ivCompactIcon.setImageResource(android.R.drawable.ic_media_play)
        }

        waveView.visibility = View.VISIBLE
        waveView.startWave()
        tvCompactRight.visibility = View.GONE

        (pillContainer.background as GradientDrawable).cornerRadius = dp(22f).toFloat()
        pillContainer.setPadding(dp(10f), dp(5f), dp(12f), dp(5f))
        animateSpringPop(0.90f)
    }

    private fun expandMusicPlayer() {
        isExpanded = true
        handler.removeCallbacks(collapseRunnable)

        compactRow.visibility = View.GONE
        expandedBox.visibility = View.VISIBLE
        mediaControlsRow.visibility = View.VISIBLE

        tvExpBadge.text = "ĐANG PHÁT NHẠC"
        tvExpBadge.setTextColor(0xFF30D158.toInt())
        tvExpTitle.text = currentMusicTitle ?: "Nhạc"
        tvExpSubtitle.text = currentMusicArtist?.ifEmpty { "Chạm để thu gọn" } ?: "Chạm để thu gọn"

        if (currentMusicArt != null) {
            ivExpandedArt.setImageBitmap(currentMusicArt)
        } else {
            ivExpandedArt.setImageResource(android.R.drawable.ic_media_play)
        }

        (pillContainer.background as GradientDrawable).cornerRadius = dp(34f).toFloat()
        pillContainer.setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
        animateSpringPop(0.85f)

        handler.postDelayed(collapseRunnable, 5500)
    }

    private fun expandNotification(appName: String, title: String, body: String, accentColor: Int, iconBmp: Bitmap?) {
        isExpanded = true
        handler.removeCallbacks(collapseRunnable)

        compactRow.visibility = View.GONE
        expandedBox.visibility = View.VISIBLE
        mediaControlsRow.visibility = View.GONE

        tvExpBadge.text = appName.uppercase()
        tvExpBadge.setTextColor(accentColor)
        tvExpTitle.text = title.ifEmpty { appName }
        tvExpSubtitle.text = body.ifEmpty { "Bạn có thông báo mới" }

        if (iconBmp != null) {
            ivExpandedArt.setImageBitmap(iconBmp)
        } else {
            ivExpandedArt.setImageResource(android.R.drawable.ic_dialog_email)
        }

        (pillContainer.background as GradientDrawable).cornerRadius = dp(32f).toFloat()
        pillContainer.setPadding(dp(18f), dp(14f), dp(18f), dp(14f))
        animateSpringPop(0.84f)

        handler.postDelayed(collapseRunnable, 4200)
    }

    override fun onDestroy() {
        super.onDestroy()
        waveView.stopWave()
        displayManager.unregisterDisplayListener(displayListener)
        unregisterReceiver(eventReceiver)
        if (::rootFrame.isInitialized) windowManager.removeView(rootFrame)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Thanh sóng nhạc 4 cột nhảy theo nhịp giống hệt Apple Music trên Dynamic Island */
    inner class MusicWaveView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF30D158.toInt()
            style = Paint.Style.FILL
        }
        private var phase = 0f
        private val animator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
        }

        fun startWave() {
            if (!animator.isStarted) animator.start()
        }

        fun stopWave() {
            animator.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val barCount = 4
            val gap = width * 0.12f
            val barWidth = (width - gap * (barCount - 1)) / barCount
            for (i in 0 until barCount) {
                val factor = 0.35f + 0.65f * ((sin(phase + i * 1.4f) + 1f) / 2f)
                val barHeight = height * factor
                val left = i * (barWidth + gap)
                val top = (height - barHeight) / 2f
                canvas.drawRoundRect(
                    RectF(left, top, left + barWidth, top + barHeight),
                    barWidth / 2f, barWidth / 2f, paint
                )
            }
        }
    }
}
