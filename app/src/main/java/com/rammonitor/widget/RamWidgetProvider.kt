package com.rammonitor.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import com.rammonitor.data.RamSnapshotHolder
import com.rammonitor.data.SystemMetricsHolder

class RamWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val snapshot = RamSnapshotHolder.snapshot.value
        val system = SystemMetricsHolder.snapshot.value
        appWidgetIds.forEach { id ->
            WidgetUpdater.updateWidget(context, appWidgetManager, id, snapshot, system)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        WidgetUpdater.updateWidget(
            context,
            appWidgetManager,
            appWidgetId,
            RamSnapshotHolder.snapshot.value,
            SystemMetricsHolder.snapshot.value,
        )
    }
}