package com.kerama.launcher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.widget.LinearLayout

class WidgetController(
    private val activity: Activity,
    private val prefs: Prefs,
    private val container: LinearLayout
) {
    companion object {
        const val HOST_ID = 1024
        const val REQ_BIND = 501
        const val REQ_CONFIG = 502
    }

    private val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)
    private val host: AppWidgetHost = AppWidgetHost(activity, HOST_ID)
    private var pendingId: Int = -1

    fun start() {
        try { host.startListening() } catch (e: Exception) { }
    }

    fun stop() {
        try { host.stopListening() } catch (e: Exception) { }
    }

    fun restore() {
        container.removeAllViews()
        for (id in prefs.widgetIds) {
            val info = manager.getAppWidgetInfo(id)
            if (info == null) {
                forget(id)
                continue
            }
            try { addHostView(id, info) } catch (e: Exception) { forget(id) }
        }
    }

    fun showPicker() {
        val pm = activity.packageManager
        val providers: List<AppWidgetProviderInfo> = manager.installedProviders
        if (providers.isEmpty()) return
        val sorted = providers.sortedBy { "${it.loadLabel(pm)}".lowercase() }
        val names = Array(sorted.size) { i -> "${sorted[i].loadLabel(pm)}  ·  ${sorted[i].provider.packageName}" }
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Виджеты")
            .setItems(names) { _, which -> startBind(sorted[which]) }
            .show()
    }

    fun onResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQ_BIND && requestCode != REQ_CONFIG) return false
        val id = pendingId
        if (id == -1) return true
        if (resultCode == Activity.RESULT_OK) {
            if (requestCode == REQ_BIND) {
                val info = manager.getAppWidgetInfo(id)
                if (info != null) configureOrCommit(id, info) else forget(id)
            } else {
                pendingId = -1
                commit(id)
            }
        } else {
            pendingId = -1
            host.deleteAppWidgetId(id)
        }
        return true
    }

    private fun startBind(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureOrCommit(id, info)
        } else {
            pendingId = id
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            try {
                activity.startActivityForResult(intent, REQ_BIND)
            } catch (e: Exception) {
                pendingId = -1
                host.deleteAppWidgetId(id)
            }
        }
    }

    private fun configureOrCommit(id: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            pendingId = id
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            intent.component = info.configure
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            try {
                activity.startActivityForResult(intent, REQ_CONFIG)
            } catch (e: Exception) {
                pendingId = -1
                commit(id)
            }
        } else {
            pendingId = -1
            commit(id)
        }
    }

    private fun commit(id: Int) {
        prefs.widgetIds = prefs.widgetIds + id
        restore()
    }

    private fun forget(id: Int) {
        host.deleteAppWidgetId(id)
        prefs.widgetIds = prefs.widgetIds.filter { it != id }
    }

    private fun addHostView(id: Int, info: AppWidgetProviderInfo) {
        val view = host.createView(activity, id, info)
        val height = maxOf(info.minHeight, activity.dp(72))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height)
        lp.bottomMargin = activity.dp(12)
        view.setOnLongClickListener {
            confirmRemove(id)
            true
        }
        container.addView(view, lp)
    }

    private fun confirmRemove(id: Int) {
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Убрать виджет?")
            .setPositiveButton("Убрать") { _, _ ->
                forget(id)
                restore()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }
}
