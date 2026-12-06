package com.kerama.launcher

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class SettingsSheet(
    private val activity: Activity,
    private val prefs: Prefs,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onStyleChanged()
        fun onBackdropChanged()
        fun onPickWallpaper()
        fun onAddWidget()
    }

    val view: ScrollView = ScrollView(activity)
    private val content: LinearLayout = LinearLayout(activity)
    private val panelHeight: Int = (activity.resources.displayMetrics.heightPixels * 0.72f).toInt()
    var isShown: Boolean = false
        private set

    init {
        val r = activity.dp(28).toFloat()
        val bg = GradientDrawable()
        bg.setColor(0xF2101010.toInt())
        bg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        view.background = bg
        view.elevation = activity.dp(12).toFloat()
        view.isVerticalScrollBarEnabled = false
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(activity.dp(20), activity.dp(22), activity.dp(20), activity.dp(48))
        view.addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        view.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, panelHeight, Gravity.BOTTOM)
        view.translationY = panelHeight.toFloat()
        view.visibility = View.GONE
    }

    fun show() {
        refresh()
        view.visibility = View.VISIBLE
        view.animate().translationY(0f).setDuration(300).setInterpolator(DecelerateInterpolator()).start()
        isShown = true
    }

    fun hide() {
        if (!isShown) return
        isShown = false
        view.animate().translationY(panelHeight.toFloat()).setDuration(240).withEndAction {
            if (!isShown) view.visibility = View.GONE
        }.start()
    }

    fun refresh() {
        content.removeAllViews()
        val title = TextView(activity)
        title.text = "Оформление"
        title.textSize = 30f
        title.setTextColor(0xFFF2F2F2.toInt())
        content.addView(title)

        section("Форма иконок")
        row(listOf(
            chip("Круг", prefs.shape == "circle") { prefs.shape = "circle"; changed() },
            chip("Мягкий", prefs.shape == "squircle") { prefs.shape = "squircle"; changed() },
            chip("Квадрат", prefs.shape == "square") { prefs.shape = "square"; changed() }
        ))

        section("Подложка иконок")
        row(listOf(
            chip("Есть", prefs.plate) { prefs.plate = true; changed() },
            chip("Нет", !prefs.plate) { prefs.plate = false; changed() }
        ))
        if (prefs.plate) {
            section("Цвет подложки")
            val swatches = ArrayList<View>()
            for (c in Palette.plateColors) {
                swatches.add(swatch(c, c == prefs.plateColor) { prefs.plateColor = c; changed() })
            }
            row(swatches)
        }

        section("Размер иконок")
        content.addView(seek(40, prefs.iconSize - 40, { p -> prefs.iconSize = p + 40 }, { callbacks.onStyleChanged() }))

        section("Колонок в сетке")
        val colChips = ArrayList<View>()
        for (n in 3..6) {
            colChips.add(chip(n.toString(), prefs.cols == n) { prefs.cols = n; changed() })
        }
        row(colChips)

        section("Подписи")
        row(listOf(
            chip("Показать", prefs.labels) { prefs.labels = true; changed() },
            chip("Скрыть", !prefs.labels) { prefs.labels = false; changed() }
        ))

        section("Обои")
        val walls = ArrayList<View>()
        for (i in Palette.walls.indices) {
            walls.add(wallTile(i, !prefs.hasWallImage && prefs.wall == i) {
                prefs.wall = i
                prefs.hasWallImage = false
                changed()
            })
        }
        walls.add(chip("Своё фото", prefs.hasWallImage) { callbacks.onPickWallpaper() })
        row(walls)

        if (prefs.hasWallImage) {
            section("Размытие фото")
            content.addView(seek(25, prefs.blur, { p -> prefs.blur = p; callbacks.onBackdropChanged() }, { }))
        }
        section("Затемнение обоев")
        content.addView(seek(80, prefs.dim, { p -> prefs.dim = p; callbacks.onBackdropChanged() }, { }))

        section("Виджеты")
        row(listOf(chip("Добавить виджет", false) { callbacks.onAddWidget() }))
        hint("Чтобы убрать виджет, удерживайте его на экране.")

        val done = chip("Готово", true) { hide() }
        done.gravity = Gravity.CENTER
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = activity.dp(26)
        content.addView(done, lp)
    }

    private fun changed() {
        callbacks.onStyleChanged()
        refresh()
    }

    private fun section(text: String) {
        val tv = TextView(activity)
        tv.text = text
        tv.textSize = 12f
        tv.setTextColor(0xFF8A8A8A.toInt())
        tv.setPadding(0, activity.dp(20), 0, activity.dp(8))
        content.addView(tv)
    }

    private fun hint(text: String) {
        val tv = TextView(activity)
        tv.text = text
        tv.textSize = 12f
        tv.setTextColor(0xFF6B6B6B.toInt())
        tv.setPadding(0, activity.dp(8), 0, 0)
        content.addView(tv)
    }

    private fun row(items: List<View>) {
        val scroller = HorizontalScrollView(activity)
        scroller.isHorizontalScrollBarEnabled = false
        val line = LinearLayout(activity)
        line.orientation = LinearLayout.HORIZONTAL
        line.gravity = Gravity.CENTER_VERTICAL
        for (item in items) {
            val existing = item.layoutParams
            val lp = if (existing != null) {
                LinearLayout.LayoutParams(existing.width, existing.height)
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            lp.rightMargin = activity.dp(8)
            line.addView(item, lp)
        }
        scroller.addView(line)
        content.addView(scroller)
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(activity)
        tv.text = text
        tv.textSize = 13f
        tv.setPadding(activity.dp(14), activity.dp(10), activity.dp(14), activity.dp(10))
        tv.setTextColor(if (selected) Color.BLACK else 0xFFC9C9C9.toInt())
        val fill = if (selected) 0xFFF2F2F2.toInt() else 0xFF161616.toInt()
        val line = if (selected) 0xFFF2F2F2.toInt() else 0xFF2A2A2A.toInt()
        tv.background = roundedBg(activity, fill, 14, line)
        tv.setOnClickListener { onClick() }
        tv.addPressEffect()
        return tv
    }

    private fun swatch(color: Int, selected: Boolean, onClick: () -> Unit): View {
        val v = View(activity)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        g.setStroke(activity.dp(2), if (selected) Color.WHITE else 0xFF333333.toInt())
        v.background = g
        v.layoutParams = LinearLayout.LayoutParams(activity.dp(34), activity.dp(34))
        v.setOnClickListener { onClick() }
        v.addPressEffect()
        return v
    }

    private fun wallTile(index: Int, selected: Boolean, onClick: () -> Unit): View {
        val v = View(activity)
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, Palette.walls[index])
        g.cornerRadius = activity.dp(12).toFloat()
        g.setStroke(activity.dp(2), if (selected) Color.WHITE else 0xFF333333.toInt())
        v.background = g
        v.layoutParams = LinearLayout.LayoutParams(activity.dp(44), activity.dp(58))
        v.setOnClickListener { onClick() }
        v.addPressEffect()
        return v
    }

    private fun seek(max: Int, value: Int, onChange: (Int) -> Unit, onStop: () -> Unit): SeekBar {
        val s = SeekBar(activity)
        s.max = max
        s.progress = value.coerceIn(0, max)
        s.progressTintList = ColorStateList.valueOf(Color.WHITE)
        s.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) onChange(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) { onStop() }
        })
        return s
    }
}
