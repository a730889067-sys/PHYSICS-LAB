package com.splitspace

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class FloatingService : Service() {
    private lateinit var windowManager: WindowManager
    private var floatingRoot: LinearLayout? = null
    private var toolsPanel: LinearLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private val channelId = "splitspace_floating_tools"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(1001, createNotification())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showFloatingBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        floatingRoot?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        floatingRoot = null
        toolsPanel = null
        super.onDestroy()
    }

    private fun showFloatingBubble() {
        if (floatingRoot != null) return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.rgb(20, 29, 48), dp(18))
            visibility = View.GONE
        }
        toolsPanel = panel

        val panelTitle = TextView(this).apply {
            text = "أدوات سريعة"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        panel.addView(panelTitle, matchWrap())
        addPanelButton(panel, "فتح التطبيق الأول") { launchSavedApp("app_one") }
        addPanelButton(panel, "فتح التطبيق الثاني") { launchSavedApp("app_two") }
        addPanelButton(panel, "العودة للتطبيق") { openMainApp() }
        addPanelButton(panel, "إغلاق الفقاعة") { stopSelf() }

        val bubble = TextView(this).apply {
            text = "＋"
            textSize = 29f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(55, 124, 255), dp(30))
            elevation = dp(9).toFloat()
            contentDescription = "فتح أدوات مساحة متعددة"
        }

        root.addView(panel, LinearLayout.LayoutParams(dp(205), LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(
            bubble,
            LinearLayout.LayoutParams(dp(58), dp(58)).apply { topMargin = dp(8) }
        )

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(190)
        }

        windowParams = params
        floatingRoot = root
        try {
            windowManager.addView(root, params)
        } catch (_: Exception) {
            floatingRoot = null
            stopSelf()
            return
        }

        bubble.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(view: View, event: MotionEvent): Boolean {
                val currentParams = windowParams ?: return false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = currentParams.x
                        startY = currentParams.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = (touchX - event.rawX).toInt()
                        val deltaY = (event.rawY - touchY).toInt()
                        if (kotlin.math.abs(deltaX) > dp(4) || kotlin.math.abs(deltaY) > dp(4)) {
                            moved = true
                        }
                        currentParams.x = (startX + deltaX).coerceAtLeast(0)
                        currentParams.y = (startY + deltaY).coerceAtLeast(0)
                        try {
                            windowManager.updateViewLayout(root, currentParams)
                        } catch (_: Exception) {
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) togglePanel()
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun togglePanel() {
        val panel = toolsPanel ?: return
        val params = windowParams ?: return
        panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        floatingRoot?.let {
            try {
                it.requestLayout()
                windowManager.updateViewLayout(it, params)
            } catch (_: Exception) {
            }
        }
    }

    private fun addPanelButton(parent: LinearLayout, label: String, action: () -> Unit) {
        val button = TextView(this).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(43, 58, 86), dp(10))
            setPadding(dp(7), dp(10), dp(7), dp(10))
            setOnClickListener { action() }
        }
        parent.addView(
            button,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        )
    }

    private fun launchSavedApp(key: String) {
        val savedPackage = getSharedPreferences("splitspace", Context.MODE_PRIVATE)
            .getString(key, null)
        if (savedPackage.isNullOrBlank()) {
            openMainApp()
            return
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(savedPackage)
        if (launchIntent == null) {
            openMainApp()
            return
        }
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        )
        try {
            startActivity(launchIntent)
        } catch (_: Exception) {
            openMainApp()
        }
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "الأدوات العائمة",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إشعار دائم عند تشغيل الفقاعة العائمة"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("مساحة متعددة")
                .setContentText("الفقاعة العائمة قيد التشغيل")
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("مساحة متعددة")
                .setContentText("الفقاعة العائمة قيد التشغيل")
                .setOngoing(true)
                .build()
        }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
