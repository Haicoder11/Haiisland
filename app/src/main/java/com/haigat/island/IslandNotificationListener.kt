package com.haigat.island

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.io.ByteArrayOutputStream

class IslandNotificationListener : NotificationListenerService() {

    private val targetApps = mapOf(
        "com.facebook.orca" to Pair("Messenger", 0xFF00B2FF.toInt()),
        "com.facebook.katana" to Pair("Facebook", 0xFF1877F2.toInt()),
        "com.ss.android.ugc.trill" to Pair("TikTok", 0xFFFF2D55.toInt()),
        "com.zhiliaoapp.musically" to Pair("TikTok", 0xFFFF2D55.toInt()),
        "com.zing.zalo" to Pair("Zalo", 0xFF0A84FF.toInt())
    )

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(ComponentName(this, IslandNotificationListener::class.java))
        }
    }

    private fun extractIconBytes(sbn: StatusBarNotification): ByteArray? {
        try {
            val icon: Icon = sbn.notification.getLargeIcon() ?: sbn.notification.smallIcon ?: return null
            val drawable = icon.loadDrawable(this) ?: return null
            val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(96)
                val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(96)
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(b)
                drawable.setBounds(0, 0, w, h)
                drawable.draw(c)
                b
            }
            val scaled = Bitmap.createScaledBitmap(bmp, 72, 72, true)
            val stream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 90, stream)
            return stream.toByteArray()
        } catch (_: Exception) {
            return null
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val extras = sbn.notification?.extras ?: return

        val title = (extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: "").toString().trim()

        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            ?: "").toString().trim()

        val template = extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
        if (template.contains("MediaStyle") || pkg.contains("spotify") || pkg.contains("music") || pkg.contains("youtube")) {
            if (title.isNotEmpty()) {
                sendBroadcast(Intent("com.haigat.island.EVENT").apply {
                    setPackage(packageName)
                    putExtra("type", "MUSIC")
                    putExtra("title", title)
                    putExtra("body", body)
                    putExtra("art", extractIconBytes(sbn))
                })
            }
            return
        }

        val appInfo = targetApps[pkg] ?: return
        if (title.isEmpty() && body.isEmpty()) return

        sendBroadcast(Intent("com.haigat.island.EVENT").apply {
            setPackage(packageName)
            putExtra("type", "NOTIF")
            putExtra("app", appInfo.first)
            putExtra("pkg", pkg)
            putExtra("color", appInfo.second)
            putExtra("title", title)
            putExtra("body", body)
            putExtra("art", extractIconBytes(sbn))
        })
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val template = sbn.notification?.extras?.getString(Notification.EXTRA_TEMPLATE) ?: ""
        if (template.contains("MediaStyle") || pkg.contains("spotify") || pkg.contains("music") || pkg.contains("youtube")) {
            sendBroadcast(Intent("com.haigat.island.EVENT").apply {
                setPackage(packageName)
                putExtra("type", "MUSIC_STOP")
            })
        }
    }
}
