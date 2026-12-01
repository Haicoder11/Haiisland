package com.haigat.island

import android.app.Notification
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class IslandNotificationListener : NotificationListenerService() {

    private val targetApps = mapOf(
        "com.facebook.orca" to Pair("Messenger", 0xFF00B2FF.toInt()),
        "com.facebook.katana" to Pair("Facebook", 0xFF1877F2.toInt()),
        "com.ss.android.ugc.trill" to Pair("TikTok", 0xFFFF0050.toInt()),
        "com.zhiliaoapp.musically" to Pair("TikTok", 0xFFFF0050.toInt()),
        "com.zing.zalo" to Pair("Zalo", 0xFF0068FF.toInt())
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""

        val template = extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
        if (template.contains("MediaStyle") || pkg.contains("spotify") || pkg.contains("music")) {
            if (title.isNotEmpty()) {
                sendBroadcast(Intent("com.haigat.island.EVENT").apply {
                    putExtra("type", "MUSIC")
                    putExtra("title", title)
                })
            }
            return
        }

        val appInfo = targetApps[pkg] ?: return
        if (title.isEmpty() && text.isEmpty()) return

        sendBroadcast(Intent("com.haigat.island.EVENT").apply {
            putExtra("type", "NOTIF")
            putExtra("app", appInfo.first)
            putExtra("color", appInfo.second)
            putExtra("title", "${appInfo.first} • $title")
            putExtra("body", text)
        })
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val template = sbn.notification?.extras?.getString(Notification.EXTRA_TEMPLATE) ?: ""
        if (template.contains("MediaStyle") || pkg.contains("spotify") || pkg.contains("music")) {
            sendBroadcast(Intent("com.haigat.island.EVENT").apply {
                putExtra("type", "MUSIC_STOP")
            })
        }
    }
}
