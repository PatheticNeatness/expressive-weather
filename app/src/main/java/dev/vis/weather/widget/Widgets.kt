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

val widgetProviders = listOf(
    PulseWidgetReceiver(), AxisWidgetReceiver(), VistaWidgetReceiver(),
    MistWidgetReceiver(), RibbonWidgetReceiver(), DriftWidgetReceiver(), DewWidgetReceiver(),
)
val widgetReceivers = widgetProviders.map { it::class }
