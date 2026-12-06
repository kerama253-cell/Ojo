package com.kerama.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity(), SettingsSheet.Callbacks {

    companion object {
        const val REQ_WALL = 601
    }

    private lateinit var prefs: Prefs
    private lateinit var repo: AppRepository
    private lateinit var widgets: WidgetController
    private lateinit var sheet: SettingsSheet
    private lateinit var root: FrameLayout
    private lateinit var bg: ImageView
    private lateinit var scrim: View
    private lateinit var scroll: ScrollView
    private lateinit var column: LinearLayout
    private lateinit var planCard: LinearLayout
    private lateinit var widgetBox: LinearLayout
    private lateinit var gridBox: FrameLayout
    private lateinit var dock: LinearLayout
    private lateinit var pill: TextView

    private var apps: List<AppInfo> = emptyList()
    private var topInset = 0
    private var bottomInset = 0
    private var animateIcons = true
    private var receiverRegistered = false

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            reloadApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        repo = AppRepository(this)

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (Build.VERSION.SDK_INT >= 28) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }

        buildLayout()
        setContentView(root)

        widgets = WidgetController(this, prefs, widgetBox)
        sheet = SettingsSheet(this, prefs, this)
        root.addView(sheet.view)

        root.setOnApplyWindowInsetsListener { _, insets ->
            topInset = insets.systemWindowInsetTop
            bottomInset = insets.systemWindowInsetBottom
            applyInsets()
            insets
        }

        applyInsets()
        applyWallpaperLayer()
        buildPlan()
        widgets.restore()
        reloadApps()
        registerPackageReceiver()

        column.alpha = 0f
        column.animate().alpha(1f).setDuration(380).start()
    }

    override fun onStart() {
        super.onStart()
        widgets.start()
    }

    override fun onStop() {
        widgets.stop()
        super.onStop()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(packageReceiver) } catch (e: Exception) { }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (sheet.isShown) sheet.hide()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (widgets.onResult(requestCode, resultCode)) return
        if (requestCode == REQ_WALL && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) saveWallpaper(uri)
        }
    }

    // ---------- Callbacks из настроек ----------

    override fun onStyleChanged() {
        applyWallpaperLayer()
        buildGrid()
        buildDock()
    }

    override fun onBackdropChanged() {
        applyEffects()
    }

    override fun onPickWallpaper() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "image/*"
        try {
            startActivityForResult(intent, REQ_WALL)
        } catch (e: Exception) { }
    }

    override fun onAddWidget() {
        widgets.showPicker()
    }

    // ---------- Построение экрана ----------

    private fun buildLayout() {
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        bg = ImageView(this)
        bg.scaleType = ImageView.ScaleType.CENTER_CROP
        root.addView(bg, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        scrim = View(this)
        root.addView(scrim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(dp(20), dp(28), dp(20), dp(170))

        val clock = TextClock(this)
        clock.format12Hour = "h:mm"
        clock.format24Hour = "H:mm"
        clock.textSize = 88f
        clock.setTextColor(0xFFF2F2F2.toInt())
        clock.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        clock.letterSpacing = -0.03f
        clock.includeFontPadding = false
        column.addView(clock)

        val date = TextClock(this)
        date.format12Hour = "EEEE, d MMMM"
        date.format24Hour = "EEEE, d MMMM"
        date.textSize = 15f
        date.setTextColor(0xFF9A9A9A.toInt())
        date.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        column.addView(date)

        planCard = LinearLayout(this)
        planCard.orientation = LinearLayout.VERTICAL
        planCard.background = roundedBg(this, 0xCC121212.toInt(), 28, 0xFF1F1F1F.toInt())
        planCard.setPadding(dp(18), dp(16), dp(18), dp(10))
        val planLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        planLp.topMargin = dp(18)
        column.addView(planCard, planLp)

        widgetBox = LinearLayout(this)
        widgetBox.orientation = LinearLayout.VERTICAL
        val widgetLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        widgetLp.topMargin = dp(14)
        column.addView(widgetBox, widgetLp)

        gridBox = FrameLayout(this)
        val gridLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        gridLp.topMargin = dp(10)
        column.addView(gridBox, gridLp)

        scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.clipToPadding = false
        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        dock = LinearLayout(this)
        dock.orientation = LinearLayout.HORIZONTAL
        dock.gravity = Gravity.CENTER
        dock.setPadding(dp(8), dp(6), dp(8), dp(6))
        dock.background = roundedBg(this, 0xCC121212.toInt(), 30, 0xFF1F1F1F.toInt())
        val dockLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        dockLp.leftMargin = dp(16)
        dockLp.rightMargin = dp(16)
        dockLp.bottomMargin = dp(14)
        root.addView(dock, dockLp)

        pill = TextView(this)
        pill.text = "Настроить"
        pill.textSize = 13f
        pill.setTextColor(0xFFF2F2F2.toInt())
        pill.setPadding(dp(14), dp(9), dp(14), dp(9))
        pill.background = roundedBg(this, 0xCC121212.toInt(), 16, 0xFF2A2A2A.toInt())
        pill.setOnClickListener { sheet.show() }
        pill.addPressEffect()
        val pillLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
        pillLp.rightMargin = dp(20)
        pillLp.topMargin = dp(24)
        root.addView(pill, pillLp)
    }

    private fun applyInsets() {
        column.setPadding(dp(20), topInset + dp(28), dp(20), bottomInset + dp(170))
        val dockLp = dock.layoutParams as FrameLayout.LayoutParams
        dockLp.bottomMargin = bottomInset + dp(14)
        dock.layoutParams = dockLp
        val pillLp = pill.layoutParams as FrameLayout.LayoutParams
        pillLp.topMargin = topInset + dp(22)
        pill.layoutParams = pillLp
    }

    // ---------- План дня ----------

    private fun buildPlan() {
        planCard.removeAllViews()
        val title = TextView(this)
        title.text = "План на сегодня  ·  изменить"
        title.textSize = 12f
        title.setTextColor(0xFF8A8A8A.toInt())
        title.setPadding(0, 0, 0, dp(6))
        title.setOnClickListener { editPlan() }
        planCard.addView(title)

        val items = prefs.planItems()
        for ((index, item) in items.withIndex()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(8), 0, dp(8))

            val dot = View(this)
            val d = GradientDrawable()
            d.shape = GradientDrawable.OVAL
            d.setColor(if (item.done) 0xFFF2F2F2.toInt() else Color.TRANSPARENT)
            d.setStroke(dp(2), if (item.done) 0xFFF2F2F2.toInt() else 0xFF555555.toInt())
            dot.background = d
            row.addView(dot, LinearLayout.LayoutParams(dp(18), dp(18)))

            val tv = TextView(this)
            tv.text = item.text
            tv.textSize = 15f
            tv.setPadding(dp(12), 0, 0, 0)
            if (item.done) {
                tv.setTextColor(0xFF6B6B6B.toInt())
                tv.paintFlags = tv.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                tv.setTextColor(0xFFE8E8E8.toInt())
            }
            row.addView(tv)

            row.setOnClickListener { toggleTask(index) }
            row.addPressEffect()
            planCard.addView(row)
        }
    }

    private fun toggleTask(index: Int) {
        val items = prefs.planItems().toMutableList()
        if (index < 0 || index >= items.size) return
        val old = items[index]
        items[index] = PlanItem(!old.done, old.text)
        prefs.savePlan(items)
        buildPlan()
    }

    private fun editPlan() {
        val old = prefs.planItems()
        val input = EditText(this)
        input.setText(old.joinToString("\n") { it.text })
        input.minLines = 5
        input.setPadding(dp(20), dp(16), dp(20), dp(16))
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Каждое дело с новой строки")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                val lines = input.text.toString().split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                val updated = lines.map { t -> PlanItem(old.any { it.text == t && it.done }, t) }
                prefs.savePlan(updated)
                buildPlan()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    // ---------- Приложения ----------

    private fun reloadApps() {
        apps = repo.load()
        buildGrid()
        buildDock()
    }

    private fun registerPackageReceiver() {
        val filter = IntentFilter()
        filter.addAction(Intent.ACTION_PACKAGE_ADDED)
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED)
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED)
        filter.addDataScheme("package")
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(packageReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(packageReceiver, filter)
            }
            receiverRegistered = true
        } catch (e: Exception) { }
    }

    private fun buildGrid() {
        gridBox.removeAllViews()
        val cols = prefs.cols
        val grid = GridLayout(this)
        grid.columnCount = cols
        val cellW = (resources.displayMetrics.widthPixels - dp(40)) / cols
        for ((index, app) in apps.withIndex()) {
            val cell = makeCell(app, cellW, prefs.labels)
            val lp = GridLayout.LayoutParams()
            lp.width = cellW
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            grid.addView(cell, lp)
            if (animateIcons) {
                cell.alpha = 0f
                cell.translationY = dp(14).toFloat()
                cell.animate().alpha(1f).translationY(0f)
                    .setStartDelay(minOf(index * 14L, 420L)).setDuration(280).start()
            }
        }
        animateIcons = false
        gridBox.addView(grid)
    }

    private fun dockApps(): List<AppInfo> {
        val pm = packageManager
        val probes = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_VIEW, Uri.parse("sms:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        val packages = ArrayList<String>()
        for (probe in probes) {
            val ri = pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
            val pkg = ri?.activityInfo?.packageName
            if (pkg != null && !packages.contains(pkg)) packages.add(pkg)
        }
        val result = ArrayList<AppInfo>()
        for (pkg in packages) {
            val app = apps.firstOrNull { it.packageName == pkg }
            if (app != null) result.add(app)
        }
        return result
    }

    private fun buildDock() {
        dock.removeAllViews()
        val list = dockApps()
        if (list.isEmpty()) {
            dock.visibility = View.GONE
            return
        }
        dock.visibility = View.VISIBLE
        val cellW = (resources.displayMetrics.widthPixels - dp(32) - dp(16)) / list.size
        for (app in list) {
            dock.addView(makeCell(app, cellW, false), LinearLayout.LayoutParams(cellW, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun makeCell(app: AppInfo, cellW: Int, showLabel: Boolean): LinearLayout {
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.setPadding(0, dp(8), 0, dp(8))

        val size = dp(prefs.iconSize)
        val plate = FrameLayout(this)
        val plateBg = plateDrawable(this, prefs)
        if (plateBg != null) plate.background = plateBg

        val icon = ImageView(this)
        val drawable = app.icon.constantState?.newDrawable() ?: app.icon
        icon.setImageDrawable(drawable)
        val inner = if (prefs.plate) (size * 0.64f).toInt() else size
        plate.addView(icon, FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
        cell.addView(plate, LinearLayout.LayoutParams(size, size))

        if (showLabel) {
            val tv = TextView(this)
            tv.text = app.label
            tv.textSize = 11f
            tv.setTextColor(0xFFB5B5B5.toInt())
            tv.maxLines = 1
            tv.ellipsize = TextUtils.TruncateAt.END
            tv.gravity = Gravity.CENTER
            tv.setPadding(dp(2), dp(7), dp(2), 0)
            cell.addView(tv, LinearLayout.LayoutParams(cellW - dp(8), LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        cell.setOnClickListener { launchApp(app) }
        cell.setOnLongClickListener {
            openAppInfo(app)
            true
        }
        cell.addPressEffect()
        return cell
    }

    private fun launchApp(app: AppInfo) {
        try { startActivity(app.intent) } catch (e: Exception) { }
    }

    private fun openAppInfo(app: AppInfo) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName)))
        } catch (e: Exception) { }
    }

    // ---------- Обои ----------

    private fun applyWallpaperLayer() {
        val file = File(filesDir, "wall.jpg")
        if (prefs.hasWallImage && file.exists()) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) {
                bg.background = null
                bg.setImageBitmap(bmp)
            } else {
                prefs.hasWallImage = false
            }
        }
        if (!prefs.hasWallImage) {
            bg.setImageDrawable(null)
            val colors = Palette.walls[prefs.wall.coerceIn(0, Palette.walls.size - 1)]
            bg.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
        }
        applyEffects()
    }

    private fun applyEffects() {
        scrim.setBackgroundColor(Color.argb(prefs.dim * 255 / 100, 0, 0, 0))
        if (Build.VERSION.SDK_INT >= 31) {
            val radius = prefs.blur.toFloat()
            if (prefs.hasWallImage && radius > 0f) {
                bg.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
            } else {
                bg.setRenderEffect(null)
            }
        }
    }

    private fun saveWallpaper(uri: Uri) {
        Thread {
            try {
                val metrics = resources.displayMetrics
                val bounds = BitmapFactory.Options()
                bounds.inJustDecodeBounds = true
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth > 0 && bounds.outWidth / sample > metrics.widthPixels * 2) sample *= 2
                val real = BitmapFactory.Options()
                real.inSampleSize = sample
                val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, real) }
                if (bmp != null) {
                    FileOutputStream(File(filesDir, "wall.jpg")).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    prefs.hasWallImage = true
                    runOnUiThread {
                        applyWallpaperLayer()
                        sheet.refresh()
                    }
                }
            } catch (e: Exception) { }
        }.start()
    }
}
