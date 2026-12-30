package dev.vis.weather.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.*
import androidx.glance.text.TextAlign
import dev.vis.weather.R
import dev.vis.weather.alerts.AlertScheduler
import dev.vis.weather.data.Prefs
import dev.vis.weather.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

internal fun hourAccents(hour: Int, use24h: Boolean): Pair<Boolean, Boolean> {
    val n = if (use24h) hour else (hour + 11) % 12 + 1
    return (n / 10 == 1) to (n % 10 == 1)
}

private fun Settings.clockInk() = if (widgetDarkInk) 0xFF101A29.toInt() else android.graphics.Color.WHITE

// Keep the separator on the same baseline as the digits. Reserve enough space
// for the host's font ascent and descent before it inflates the live TextClock.
@Composable
private fun LiveTime(size: Dp, part: ClockPart = ClockPart.FULL) {
    val context = LocalContext.current
    val s = LocalWidgetSettings.current
    val layout = when (s.clockFont) {
        1 -> R.layout.dial_thin
        2 -> R.layout.dial_mono
        else -> R.layout.dial_bold
    }
    val hours = if (s.use24h) "HH" else "hh"
    val pattern = when (part) {
        ClockPart.FULL -> "$hours:mm"
        ClockPart.HOURS -> hours
        ClockPart.MINUTES -> "mm"
    }
    val now = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(ZoneId.systemDefault())
    val (first, last) = hourAccents(now.hour, s.use24h)
    val red = if (s.widgetDarkInk) 0xFFC4062A.toInt() else 0xFFFF3049.toInt()
    val accent = part != ClockPart.MINUTES && s.clockRed
    val rv = RemoteViews(context.packageName, layout)
    for (id in listOf(R.id.dial_time, R.id.dial_hours, R.id.dial_first)) {
        rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size.value)
        rv.setCharSequence(id, "setFormat12Hour", pattern)
        rv.setCharSequence(id, "setFormat24Hour", pattern)
    }
    // Only the two optional colour overlays truncate their copy of the live time.
    rv.setTextColor(R.id.dial_time, s.clockInk())
    rv.setTextColor(R.id.dial_hours, red)
    rv.setTextColor(R.id.dial_first, if (first) red else s.clockInk())
    rv.setViewVisibility(R.id.dial_hours, if (accent && last) View.VISIBLE else View.GONE)
    rv.setViewVisibility(R.id.dial_first, if (accent && first != last) View.VISIBLE else View.GONE)
    val width = size * (if (part == ClockPart.FULL) 3.14f else 1.32f)
    AndroidRemoteViews(rv, modifier = GlanceModifier.width(width).height(size * 1.44f))
}

private enum class ClockPart { FULL, HOURS, MINUTES }

@Composable
private fun DateLine() {
    val context = LocalContext.current
    val rv = RemoteViews(context.packageName, R.layout.dial_date)
    val pattern = dev.vis.weather.ui.datePattern("EEE, d MMM")
    rv.setCharSequence(R.id.dial_date, "setFormat12Hour", pattern)
    rv.setCharSequence(R.id.dial_date, "setFormat24Hour", pattern)
    rv.setTextColor(R.id.dial_date, LocalWidgetSettings.current.clockInk())
    AndroidRemoteViews(rv)
}

internal fun detailText(d: WData): String {
    val h = d.hours.firstOrNull()
    return when (d.s.widgetDetail) {
        0 -> "≋  " + d.fmt.wind(d.wind)
        1 -> "☂  " + d.fmt.pct(h?.precipProb ?: d.day?.precipProbMax ?: Double.NaN)
        2 -> {
            val snow = d.day?.snowfallSum ?: Double.NaN
            "❄  " + if (snow.isFinite()) dev.vis.weather.L.s(R.string.glass_snow_value,
                String.format(Locale.getDefault(), "%.1f", snow)) else "–"
        }
        3 -> "◉  " + d.fmt.pct(h?.humidity ?: d.f.current.humidity)
        else -> ""
    }
}

@Composable
private fun Conditions(d: WData, size: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WIcon(d.code, d.isDay, size, d.s, wind = d.wind)
        Spacer(GlanceModifier.width(5.dp))
        Num(d.fmt.temp(d.temp), size * .84f, maxWidth = size * 1.65f)
    }
}

class PulseWidget : MinimalWidget(DpSize(330.dp, 72.dp)) {
    @Composable
    override fun Content(d: WData) {
        val w = LocalSize.current.width
        val h = LocalSize.current.height
        val size = min(min(w * .136f, h * .56f), 68.dp)
        Surface(openApp(d), true) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = min(w * .065f, 26.dp)),
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    LiveTime(size)
                    if (d.s.clockDate && h >= 110.dp) DateLine()
                }
                Spacer(GlanceModifier.defaultWeight())
                Column(GlanceModifier.width(w * .42f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Conditions(d, min(size * .65f, 42.dp))
                    if (h >= 58.dp) Txt(if (d.s.widgetCity) d.model.place.name else d.desc, 12.sp, secondary)
                    if (h >= 90.dp && d.s.widgetDetail != 4) Txt(detailText(d), 12.sp, ink)
                }
            }
        }
    }
}

class AxisWidget : MinimalWidget(DpSize(174.dp, 186.dp)) {
    @Composable
    override fun Content(d: WData) {
        val w = LocalSize.current.width
        val h = LocalSize.current.height
        val size = min(min(w * .32f, h * .31f), 108.dp)
        Surface(openApp(d), false) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = w * .07f),
                verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiveTime(size, ClockPart.HOURS)
                    LiveTime(size, ClockPart.MINUTES)
                }
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    WIcon(d.code, d.isDay, min(size * .69f, 64.dp), d.s, wind = d.wind)
                    Spacer(GlanceModifier.height(6.dp))
                    Num(d.fmt.temp(d.temp), size * .54f, maxWidth = w * .36f)
                    if (d.s.widgetCity && h >= 120.dp) {
                        Spacer(GlanceModifier.height(7.dp))
                        Txt(d.model.place.name, 12.sp, secondary, align = TextAlign.Center)
                    }
                    if (d.s.clockDate && w >= 222.dp && h >= 165.dp) DateLine()
                    if (d.s.widgetDetail != 4 && h >= 176.dp && w >= 162.dp)
                        Txt(detailText(d), 11.sp, secondary)
                }
            }
        }
    }
}

class VistaWidget : MinimalWidget(DpSize(350.dp, 200.dp)) {
    @Composable
    override fun Content(d: WData) {
        val w = LocalSize.current.width
        val h = LocalSize.current.height
        if (h < 106.dp || w < 208.dp) return PulseWidget().Content(d)
        val size = min(min(w * .15f, h * .29f), 85.dp)
        val future = d.hours.filter { it.time > d.nowSec }.take((w.value / 62).toInt().coerceIn(3, 6))
        Surface(openApp(d), false) {
            Column(GlanceModifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        LiveTime(size)
                        if (d.s.clockDate) DateLine()
                    }
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End) {
                        Conditions(d, min(42.dp, size * .65f))
                        Txt(if (d.s.widgetCity) d.model.place.name else d.desc, 13.sp, ink)
                        if (d.s.widgetDetail != 4 && h >= 120.dp) Txt(detailText(d), 12.sp, secondary)
                    }
                }
                if (h >= 160.dp && future.isNotEmpty()) {
                    Spacer(GlanceModifier.height(min(h * .065f, 22.dp)))
                    Row(GlanceModifier.fillMaxWidth()) {
                        future.forEach { hour ->
                            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Txt(d.fmt.hour(hour.time), 11.sp, secondary)
                                WIcon(hour.code, hour.isDay, min(h * .15f, 36.dp), d.s, wind = hour.windSpeed)
                                Num(d.fmt.temp(hour.temp), 16.dp, maxWidth = 40.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

class PulseWidgetReceiver : ClockReceiver() { override val glanceAppWidget = PulseWidget() }
class AxisWidgetReceiver : ClockReceiver() { override val glanceAppWidget = AxisWidget() }
class VistaWidgetReceiver : ClockReceiver() { override val glanceAppWidget = VistaWidget() }

abstract class ClockReceiver : WeatherWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        ClockAccentReceiver.schedule(context)
    }
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        ClockAccentReceiver.schedule(context)
    }
}

// Only the colour mask needs refreshing. Never wake the phone or fetch weather for an accent change.
class ClockAccentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        schedule(context)
        val completion = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val manager = androidx.glance.appwidget.GlanceAppWidgetManager(context)
                for (provider in widgetProviders.filterIsInstance<ClockReceiver>()) {
                    val widget = provider.glanceAppWidget
                    for (id in manager.getGlanceIds(widget.javaClass)) {
                        androidx.glance.appwidget.state.updateAppWidgetState(context, id) {
                            it[WidgetKeys.STAMP] = System.currentTimeMillis()
                        }
                        widget.update(context, id)
                    }
                }
            } catch (failure: Exception) {
                android.util.Log.w("ClockAccent", "Could not refresh the clock accent", failure)
            } finally {
                completion.finish()
            }
        }
    }

    companion object {
        fun schedule(context: Context) {
            val alarm = context.getSystemService(AlarmManager::class.java) ?: return
            val pending = PendingIntent.getBroadcast(context, 0, Intent(context, ClockAccentReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val manager = AppWidgetManager.getInstance(context)
            val settings = Prefs(context).settings.value
            if (!settings.clockRed || widgetProviders.filterIsInstance<ClockReceiver>().none {
                    manager.getAppWidgetIds(ComponentName(context, it.javaClass)).isNotEmpty()
                }) {
                alarm.cancel(pending)
                return
            }
            val now = ZonedDateTime.now()
            val mask = hourAccents(now.hour, settings.use24h)
            var next = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
            while (hourAccents(next.hour, settings.use24h) == mask) next = next.plusHours(1)
            val at = next.toInstant().toEpochMilli()
            if (AlertScheduler.canExact(context)) {
                try {
                    alarm.setExact(AlarmManager.RTC, at, pending)
                    return
                } catch (_: SecurityException) { /* Exact alarm permission was revoked. */ }
            }
            alarm.set(AlarmManager.RTC, at, pending)
        }
    }
}
