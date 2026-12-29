package dev.vis.weather.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetReceiver

abstract class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshWorker.schedule(context)
        WidgetRefreshWorker.runNow(context)
    }
}

val widgetReceivers = listOf(
    MistWidgetReceiver::class, RibbonWidgetReceiver::class, DriftWidgetReceiver::class, LockWidgetReceiver::class,
)
