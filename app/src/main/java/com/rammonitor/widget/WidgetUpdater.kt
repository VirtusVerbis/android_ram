package com.rammonitor.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.rammonitor.R
import com.rammonitor.RamMonitorApp
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.data.ram.RamSnapshot
import com.rammonitor.format.RamFormatter
import kotlinx.coroutines.runBlocking

object WidgetUpdater {

    fun updateAll(context: Context, snapshot: RamSnapshot) {
        val prefs = prefs(context)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, RamWidgetProvider::class.java))
        if (ids.isEmpty()) return
        ids.forEach { id -> updateWidget(context, manager, id, snapshot, prefs) }
    }

    fun updateAllWithLastSnapshot(context: Context) {
        val snapshot = com.rammonitor.data.RamSnapshotHolder.snapshot.value
        updateWidgets(context, snapshot)
    }

    fun updateWidgets(context: Context, snapshot: RamSnapshot?) {
        val prefs = prefs(context)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, RamWidgetProvider::class.java))
        ids.forEach { id -> updateWidget(context, manager, id, snapshot, prefs) }
    }

    fun updateWidget(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: RamSnapshot?,
        prefs: UserPrefs = prefs(context),
    ) {
        val options = manager.getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 40)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 40)
        val layout = when {
            minW >= 140 || minH >= 100 -> R.layout.widget_ram_breakdown
            minW >= 90 -> R.layout.widget_ram_wide
            else -> R.layout.widget_ram_compact
        }
        val views = RemoteViews(context.packageName, layout)
        val textColor = WidgetAppearance.textColor(context, prefs)

        if (snapshot == null) {
            views.setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_value, "—")
            views.setTextViewText(R.id.widget_physical, "—")
            views.setTextViewText(R.id.widget_extended, "—")
        } else {
            views.setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_value, RamFormatter.formatConsolidatedFull(snapshot))
            val phys = snapshot.physicalAvailableBytes?.let {
                "${RamFormatter.formatBytes(it)} / ${RamFormatter.formatBytes(snapshot.physicalTotalBytes)}"
            } ?: "N/A"
            val ext = snapshot.extendedFreeBytes?.let { free ->
                val total = snapshot.extendedTotalBytes
                if (total != null) {
                    "${RamFormatter.formatBytes(free)} / ${RamFormatter.formatBytes(total)}"
                } else {
                    RamFormatter.formatBytes(free)
                }
            } ?: "N/A"
            views.setTextViewText(R.id.widget_physical, "Physical: $phys")
            views.setTextViewText(R.id.widget_extended, "Extended: $ext")
        }

        listOf(
            R.id.widget_title,
            R.id.widget_value,
            R.id.widget_physical,
            R.id.widget_extended,
        ).forEach { id ->
            views.setTextColorCompat(id, textColor)
        }

        val open = Intent(context, com.rammonitor.ui.MainActivity::class.java)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            android.app.PendingIntent.getActivity(
                context,
                appWidgetId,
                open,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        manager.updateAppWidget(appWidgetId, views)
    }

    private fun prefs(context: Context): UserPrefs = runBlocking {
        RamMonitorApp.from(context.applicationContext as android.app.Application).userPrefs.getSnapshot()
    }

    private fun RemoteViews.setTextColorCompat(viewId: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setTextColor(viewId, color)
        } else {
            setInt(viewId, "setTextColor", color)
        }
    }
}