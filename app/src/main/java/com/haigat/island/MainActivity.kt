package com.haigat.island

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("island_prefs", Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
            setBackgroundColor(0xFF0F172A.toInt())
        }

        val title = TextView(this).apply {
            text = "HaiGat Dynamic Island"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, 16)
        }

        val subtitle = TextView(this).apply {
            text = "Redmi Note 15 4G • Cố định camera vật lý • Mess, FB, TikTok, Zalo, Nhạc & Sạc"
            textSize = 13f
            setTextColor(0xFF94A3B8.toInt())
            setPadding(0, 0, 0, 48)
        }

        val btnOverlay = Button(this).apply {
            text = "1. Cấp quyền Hiển thị trên ứng dụng khác"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } else {
                    Toast.makeText(this@MainActivity, "Đã có quyền Overlay!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val btnNotif = Button(this).apply {
            text = "2. Cấp quyền Đọc thông báo (Mess/FB/TikTok/Zalo)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        val tvY = TextView(this).apply {
            text = "Căn chỉnh độ cao theo lỗ camera (Y): ${prefs.getInt("offset_y", 28)} px"
            setTextColor(0xFFE2E8F0.toInt())
            setPadding(0, 40, 0, 8)
        }

        val seekY = SeekBar(this).apply {
            max = 150
            progress = prefs.getInt("offset_y", 28)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    tvY.text = "Căn chỉnh độ cao theo lỗ camera (Y): $p px"
                    prefs.edit().putInt("offset_y", p).apply()
                    sendBroadcast(Intent("com.haigat.island.UPDATE_POS"))
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val btnStart = Button(this).apply {
            text = "3. BẬT DYNAMIC ISLAND"
            setBackgroundColor(0xFF10B981.toInt())
            setTextColor(0xFF000000.toInt())
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Vui lòng bật Bước 1 trước!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val serviceIntent = Intent(this@MainActivity, IslandOverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
                Toast.makeText(this@MainActivity, "Đã bật Dynamic Island!", Toast.LENGTH_SHORT).show()
            }
        }

        val btnTest = Button(this).apply {
            text = "Chạy thử thông báo Zalo"
            setOnClickListener {
                val testIntent = Intent("com.haigat.island.EVENT").apply {
                    putExtra("type", "NOTIF")
                    putExtra("app", "Zalo")
                    putExtra("color", 0xFF0068FF.toInt())
                    putExtra("title", "Zalo • Tin nhắn mới")
                    putExtra("body", "Tối nay đi đánh cầu lông không bạn ơi?")
                }
                sendBroadcast(testIntent)
            }
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(btnOverlay)
        root.addView(btnNotif)
        root.addView(tvY)
        root.addView(seekY)
        root.addView(btnStart)
        root.addView(btnTest)

        setContentView(root)
    }
}
