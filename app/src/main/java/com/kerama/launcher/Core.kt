package com.kerama.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View

data class PlanItem(val done: Boolean, val text: String)

object Palette {
    val plateColors: IntArray = intArrayOf(
        0xFF111111.toInt(), 0xFFF2F2F2.toInt(), 0xFFFF7A3D.toInt(),
        0xFFFF4FA3.toInt(), 0xFF8B5CF6.toInt(), 0xFF22D3EE.toInt(), 0xFF4ADE80.toInt()
    )
    val walls: List<IntArray> = listOf(
        intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt()),
        intArrayOf(0xFF0F2027.toInt(), 0xFF2C5364.toInt()),
        intArrayOf(0xFF1B1B1B.toInt(), 0xFF3A1C4A.toInt()),
        intArrayOf(0xFF111111.toInt(), 0xFF1F3A2F.toInt())
    )
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("launcher_v2", Context.MODE_PRIVATE)

    var shape: String
        get() = sp.getString("shape", "squircle") ?: "squircle"
        set(value) { sp.edit().putString("shape", value).apply() }
    var plate: Boolean
        get() = sp.getBoolean("plate", true)
        set(value) { sp.edit().putBoolean("plate", value).apply() }
    var plateColor: Int
        get() = sp.getInt("plateColor", Palette.plateColors[0])
        set(value) { sp.edit().putInt("plateColor", value).apply() }
    var iconSize: Int
        get() = sp.getInt("iconSize", 56)
        set(value) { sp.edit().putInt("iconSize", value).apply() }
    var cols: Int
        get() = sp.getInt("cols", 4)
        set(value) { sp.edit().putInt("cols", value).apply() }
    var labels: Boolean
        get() = sp.getBoolean("labels", true)
        set(value) { sp.edit().putBoolean("labels", value).apply() }
    var wall: Int
        get() = sp.getInt("wall", 0)
        set(value) { sp.edit().putInt("wall", value).apply() }
    var hasWallImage: Boolean
        get() = sp.getBoolean("wallImage", false)
        set(value) { sp.edit().putBoolean("wallImage", value).apply() }
    var blur: Int
        get() = sp.getInt("blur", 0)
        set(value) { sp.edit().putInt("blur", value).apply() }
    var dim: Int
        get() = sp.getInt("dim", 25)
        set(value) { sp.edit().putInt("dim", value).apply() }
    var widgetIds: List<Int>
        get() = (sp.getString("widgets", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        set(value) { sp.edit().putString("widgets", value.joinToString(",")).apply() }

    fun planItems(): List<PlanItem> {
        val raw = sp.getString("plan2", null) ?: DEFAULT_PLAN
        return raw.split("\n").filter { it.length > 2 }.map { PlanItem(it.startsWith("1|"), it.substring(2)) }
    }

    fun savePlan(items: List<PlanItem>) {
        val raw = items.joinToString("\n") { (if (it.done) "1|" else "0|") + it.text }
        sp.edit().putString("plan2", raw).apply()
    }

    companion object {
        const val DEFAULT_PLAN = "1|Зарядка\n0|Созвон с командой\n0|Тренировка"
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun roundedBg(context: Context, color: Int, radiusDp: Int, stroke: Int = 0): GradientDrawable {
    val g = GradientDrawable()
    g.setColor(color)
    g.cornerRadius = context.dp(radiusDp).toFloat()
    if (stroke != 0) g.setStroke(context.dp(1), stroke)
    return g
}

fun plateDrawable(context: Context, prefs: Prefs): GradientDrawable? {
    if (!prefs.plate) return null
    val g = GradientDrawable()
    g.setColor(prefs.plateColor)
    g.setStroke(context.dp(1), 0x33FFFFFF.toInt())
    when (prefs.shape) {
        "circle" -> g.shape = GradientDrawable.OVAL
        "square" -> g.cornerRadius = context.dp(prefs.iconSize / 6).toFloat()
        else -> g.cornerRadius = context.dp(prefs.iconSize / 3).toFloat()
    }
    return g
}

@SuppressLint("ClickableViewAccessibility")
fun View.addPressEffect() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
        }
        false
    }
}
