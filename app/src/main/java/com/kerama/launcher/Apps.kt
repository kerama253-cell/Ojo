package com.kerama.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppInfo(val label: String, val packageName: String, val icon: Drawable, val intent: Intent)

class AppRepository(private val context: Context) {

    fun load(): List<AppInfo> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN)
        query.addCategory(Intent.CATEGORY_LAUNCHER)
        val result = ArrayList<AppInfo>()
        for (ri in pm.queryIntentActivities(query, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg == context.packageName) continue
            val launch = Intent(Intent.ACTION_MAIN)
            launch.addCategory(Intent.CATEGORY_LAUNCHER)
            launch.component = ComponentName(pkg, ri.activityInfo.name)
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            result.add(AppInfo(ri.loadLabel(pm).toString(), pkg, ri.loadIcon(pm), launch))
        }
        result.sortBy { it.label.lowercase() }
        return result
    }
}
