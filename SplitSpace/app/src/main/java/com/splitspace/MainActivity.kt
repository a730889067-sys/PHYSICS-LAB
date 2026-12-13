package com.splitspace

import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

private data class LaunchableApp(val label: String, val packageName: String) {
    override fun toString(): String = label
}

class MainActivity : Activity() {
    private val background = Color.rgb(10, 15, 28)
    private val cardColor = Color.rgb(20, 28, 46)
    private val accent = Color.rgb(68, 133, 255)
    private lateinit var firstSpinner: Spinner
    private lateinit var secondSpinner: Spinner
    private lateinit var installedApps: List<LaunchableApp>
    private var waitingForOverlayPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background
        buildInterface()
    }

    override fun onResume() {
        super.onResume()
        if (waitingForOverlayPermission && Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = false
            startFloatingTools()
        }
    }

    private fun buildInterface() {
        installedApps = loadLaunchableApps()
        val scroll = ScrollView(this).apply {
            setBackgroundColor(this@MainActivity.background)
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(30))
        }
        scroll.addView(content)
        setContentView(scroll)

        val heading = TextView(this).apply {
            text = "مساحة متعددة"
            textSize = 29f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.RIGHT
        }
        content.addView(heading)
        addText(content, "شغّل تطبيقين جنباً إلى جنب، واستخدم لوحة أدوات عائمة فوق التطبيقات.", 14f, 0xFFB7C4DA.toInt(), dp(8))

        val splitCard = card(content, "تقسيم الشاشة", "اختر تطبيقين ثم جرّب فتحهما في وضع النوافذ المتجاورة.")
        addText(splitCard, "التطبيق الأول", 13f, Color.LTGRAY, dp(10))
        firstSpinner = createSpinner(splitCard)
        addText(splitCard, "التطبيق الثاني", 13f, Color.LTGRAY, dp(14))
        secondSpinner = createSpinner(splitCard)
        populateSpinners()
        addButton(splitCard, "ابدأ تقسيم الشاشة", accent) { launchSelectedPair() }
        addButton(splitCard, "افتح التطبيق الأول فقط", Color.rgb(44, 57, 83)) {
            launchSelected(firstSpinner.selectedItem as? LaunchableApp)
        }
        addButton(splitCard, "جرّب فتح التطبيق الأول كإطار منبثق", Color.rgb(90, 89, 177)) {
            launchSelectedPopup(firstSpinner.selectedItem as? LaunchableApp)
        }

        val floatingCard = card(content, "الإطار المنبثق", "فقاعة عائمة قابلة للسحب تبقى فوق التطبيقات بعد منح إذن الظهور فوق التطبيقات الأخرى.")
        addButton(floatingCard, "تفعيل الفقاعة العائمة", Color.rgb(28, 157, 127)) {
            enableFloatingTools()
        }
        addButton(floatingCard, "إيقاف الفقاعة", Color.rgb(65, 74, 95)) {
            stopService(Intent(this, FloatingService::class.java))
            toast("تم إيقاف اللوحة العائمة")
        }

        val infoCard = card(content, "ملاحظات التوافق", "بعض الشركات تقيد النوافذ المتعددة أو تمنع نقل تطبيقات الطرف الثالث إلى وضع الشاشة المنقسمة.")
        addText(
            infoCard,
            "• تقسيم التطبيقات الخارجية يعتمد على دعم النظام والتطبيق نفسه.\n" +
                "• الفقاعة العائمة تخص أدوات هذا التطبيق، وليست نسخة كاملة من نوافذ سامسونج.\n" +
                "• قد يتجاهل الهاتف طلب وضع التطبيقين جنباً إلى جنب؛ عندها استخدم ميزة تقسيم الشاشة من قائمة التطبيقات الأخيرة.",
            13f, 0xFFD6DEEC.toInt(), dp(8)
        )
        addButton(infoCard, "طريقة التقسيم اليدوي", Color.rgb(44, 57, 83)) {
            showSplitHelp()
        }

        val footer = TextView(this).apply {
            text = "SplitSpace  •  الإصدار 1.0.0"
            textSize = 11f
            setTextColor(0xFF77859F.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        }
        content.addView(footer)
    }

    private fun populateSpinners() {
        if (installedApps.isEmpty()) {
            toast("لم يتم العثور على تطبيقات قابلة للتشغيل")
            return
        }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, installedApps).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        firstSpinner.adapter = adapter
        secondSpinner.adapter = adapter

        val prefs = getSharedPreferences("splitspace", Context.MODE_PRIVATE)
        val firstIndex = installedApps.indexOfFirst { it.packageName == prefs.getString("app_one", null) }
        val secondIndex = installedApps.indexOfFirst { it.packageName == prefs.getString("app_two", null) }
        firstSpinner.setSelection(if (firstIndex >= 0) firstIndex else 0)
        secondSpinner.setSelection(if (secondIndex >= 0) secondIndex else minOf(1, installedApps.lastIndex))

        val saveSelection = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                saveChosenApps()
            }
        }
        firstSpinner.onItemSelectedListener = saveSelection
        secondSpinner.onItemSelectedListener = saveSelection
    }

    private fun saveChosenApps() {
        val first = firstSpinner.selectedItem as? LaunchableApp
        val second = secondSpinner.selectedItem as? LaunchableApp
        getSharedPreferences("splitspace", Context.MODE_PRIVATE).edit()
            .putString("app_one", first?.packageName)
            .putString("app_two", second?.packageName)
            .apply()
    }

    private fun loadLaunchableApps(): List<LaunchableApp> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                if (activityInfo.packageName == packageName) return@mapNotNull null
                LaunchableApp(
                    label = info.loadLabel(packageManager)?.toString() ?: activityInfo.packageName,
                    packageName = activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun enableFloatingTools() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = true
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName))
            )
            return
        }
        startFloatingTools()
    }

    private fun startFloatingTools() {
        val serviceIntent = Intent(this, FloatingService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            toast("تم تشغيل اللوحة العائمة")
        } catch (_: Exception) {
            toast("تعذر تشغيل الفقاعة. تحقق من أذونات الجهاز.")
        }
    }

    private fun launchSelectedPair() {
        if (installedApps.size < 2) {
            toast("لم يتم العثور على تطبيقين قابلين للتشغيل")
            return
        }
        val first = firstSpinner.selectedItem as? LaunchableApp ?: return
        val second = secondSpinner.selectedItem as? LaunchableApp ?: return
        if (first.packageName == second.packageName) {
            toast("اختر تطبيقين مختلفين")
            return
        }
        saveChosenApps()

        val width = resources.displayMetrics.widthPixels
        val height = resources.displayMetrics.heightPixels
        val firstBounds: Rect
        val secondBounds: Rect
        if (width >= height) {
            firstBounds = Rect(0, 0, width / 2, height)
            secondBounds = Rect(width / 2, 0, width, height)
        } else {
            firstBounds = Rect(0, 0, width, height / 2)
            secondBounds = Rect(0, height / 2, width, height)
        }

        val firstIntent = packageManager.getLaunchIntentForPackage(first.packageName)
        val secondIntent = packageManager.getLaunchIntentForPackage(second.packageName)
        if (firstIntent == null || secondIntent == null) {
            toast("تعذر فتح أحد التطبيقين")
            return
        }
        val taskFlags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        firstIntent.addFlags(taskFlags)
        secondIntent.addFlags(taskFlags)

        try {
            startActivity(firstIntent, ActivityOptions.makeBasic().setLaunchBounds(firstBounds).toBundle())
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    startActivity(secondIntent, ActivityOptions.makeBasic().setLaunchBounds(secondBounds).toBundle())
                } catch (_: Exception) {
                    toast("تعذر فتح التطبيق الثاني. استخدم التقسيم اليدوي من التطبيقات الأخيرة.")
                }
            }, 500)
        } catch (_: Exception) {
            toast("هذا الجهاز لا يسمح بفتح التطبيقين تلقائياً. جرّب طريقة التقسيم اليدوي.")
        }
    }

    private fun launchSelected(app: LaunchableApp?) {
        if (app == null) {
            toast("اختر تطبيقاً أولاً")
            return
        }
        val intent = packageManager.getLaunchIntentForPackage(app.packageName)
        if (intent == null) {
            toast("تعذر فتح التطبيق المحدد")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            toast("تعذر فتح التطبيق")
        }
    }

    private fun launchSelectedPopup(app: LaunchableApp?) {
        if (app == null) {
            toast("اختر تطبيقاً أولاً")
            return
        }
        val intent = packageManager.getLaunchIntentForPackage(app.packageName)
        if (intent == null) {
            toast("تعذر فتح التطبيق المحدد")
            return
        }
        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        val popupWidth = (screenWidth * 0.84f).toInt()
        val popupHeight = (screenHeight * 0.68f).toInt()
        val left = (screenWidth - popupWidth) / 2
        val top = (screenHeight - popupHeight) / 4
        val bounds = Rect(left, top, left + popupWidth, top + popupHeight)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        try {
            startActivity(intent, ActivityOptions.makeBasic().setLaunchBounds(bounds).toBundle())
        } catch (_: Exception) {
            toast("هذا الجهاز لا يدعم فتح التطبيق بإطار منبثق. استخدم ميزة النوافذ في النظام.")
        }
    }

    private fun showSplitHelp() {
        AlertDialog.Builder(this)
            .setTitle("تقسيم الشاشة يدوياً")
            .setMessage(
                "1. افتح التطبيق الأول من قائمة التطبيقات الأخيرة.\n\n" +
                    "2. اضغط على أيقونة التطبيق أو قائمة الخيارات أعلى بطاقته.\n\n" +
                    "3. اختر «فتح في عرض الشاشة المنقسمة» إن كان الخيار متاحاً.\n\n" +
                    "4. اختر التطبيق الثاني من القائمة.\n\n" +
                    "قد تختلف أسماء الخيارات ومكانها بين أجهزة أندرويد وسامسونج."
            )
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun card(parent: LinearLayout, title: String, subtitle: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(cardColor, dp(18))
        }
        parent.addView(
            box,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(18) }
        )
        addText(box, title, 18f, Color.WHITE, 0)
        addText(box, subtitle, 12f, 0xFFAFBCD2.toInt(), dp(5))
        return box
    }

    private fun createSpinner(parent: LinearLayout): Spinner =
        Spinner(this).also { spinner ->
            spinner.setPadding(dp(8), dp(8), dp(8), dp(8))
            parent.addView(
                spinner,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(52)
                ).apply { topMargin = dp(5) }
            )
        }

    private fun addText(parent: LinearLayout, value: String, size: Float, color: Int, topMargin: Int) {
        val text = TextView(this).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.RIGHT
            textDirection = View.TEXT_DIRECTION_RTL
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        parent.addView(
            text,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (topMargin > 0) this.topMargin = topMargin }
        )
    }

    private fun addButton(parent: LinearLayout, label: String, color: Int, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            background = rounded(color, dp(12))
            setOnClickListener { action() }
        }
        parent.addView(
            button,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply { topMargin = dp(10) }
        )
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
