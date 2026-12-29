package dev.vis.weather.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.layout.*
import androidx.glance.unit.ColorProvider
import dev.vis.weather.R

private val ink = DayNight(day = Color(0xFF152331), night = Color(0xFFF6FAFF))
private val secondary = DayNight(day = Color(0xFF46596B), night = Color(0xFFC3D1DF))
private val frost = DayNight(day = Color(0xF2F1F7FD), night = Color(0xEB172533))
private val glass = ColorProvider(Color(0xCC101923))
private val white = ColorProvider(Color.White)

abstract class MinimalWidget(size: DpSize) : WeatherWidget(size) {
    final override val framed = false
}

@Composable
private fun Surface(action: Action, color: ColorProvider, pill: Boolean, content: @Composable () -> Unit) {
    val size = LocalSize.current
    val radius = if (pill) min(size.width, size.height) / 2 else 32.dp
    Box(
        GlanceModifier.fillMaxSize().background(color).cornerRadius(radius).clickable(action),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun LockPlaceholder(action: Action) {
    Surface(action, glass, true) {
        Txt(if (LocalSize.current.width < 105.dp) "—°" else wStr(R.string.minimal_lock), 12.sp, white)
    }
}

// No place, clock or controls. Keep the whole capsule a single normal app launch.
class LockWidget : MinimalWidget(DpSize(144.dp, 52.dp)) {
    override val hideLocation = true

    @Composable
    override fun Content(d: WData) = Capsule(d, locked = true)
}

class RibbonWidget : MinimalWidget(DpSize(320.dp, 64.dp)) {
    @Composable
    override fun Content(d: WData) = Capsule(d)
}

@Composable
private fun Capsule(d: WData, locked: Boolean = false) {
    val w = LocalSize.current.width
    val h = LocalSize.current.height
    val icon = min(min(h * 0.65f, w * 0.29f), 44.dp)
    val color = if (locked) white else ink
    val details = w >= 210.dp
    val numberWidth = if (w < 70.dp) (w - 8.dp).coerceAtLeast(1.dp) else min(w * 0.46f, 84.dp)
    Surface(openApp(d), if (locked) glass else frost, true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (w >= 70.dp) {
                WIcon(d.code, d.isDay, icon, d.s, monoTint = color)
                Spacer(GlanceModifier.width(5.dp))
            }
            Num(d.fmt.temp(d.temp), min(h * 0.58f, 38.dp), color, numberWidth)
            if (details) {
                Spacer(GlanceModifier.width(12.dp))
                Column(GlanceModifier.width(w - 156.dp)) {
                    Txt(if (locked) d.desc else d.model.place.name, 14.sp, color)
                    if (h >= 54.dp) Txt(if (locked) d.hiLo else d.desc, 12.sp, if (locked) white else secondary)
                }
            }
        }
    }
}

class MistWidget : MinimalWidget(DpSize(164.dp, 164.dp)) {
    @Composable
    override fun Content(d: WData) {
        val w = LocalSize.current.width
        val h = LocalSize.current.height
        if (h < 100.dp || w < 100.dp) return Capsule(d)
        val sky = if (d.isDay) DayNight(day = Color(0xF2D8EEFF), night = Color(0xF21A344B))
            else DayNight(day = Color(0xF2E6E3FF), night = Color(0xF2282542))
        Surface(openApp(d), sky, false) {
            Column(GlanceModifier.fillMaxSize().padding(12.dp)) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt(d.model.place.name, 13.sp, ink, modifier = GlanceModifier.defaultWeight())
                    WIcon(d.code, d.isDay, min(h * 0.24f, 46.dp), d.s, monoTint = ink)
                }
                Fill()
                Num(d.fmt.temp(d.temp), min(h * 0.36f, 80.dp), ink, w - 24.dp)
                if (h >= 158.dp) {
                    Spacer(GlanceModifier.height(6.dp))
                    Txt(d.desc, 14.sp, ink)
                }
                if (h >= 118.dp && d.day != null) Txt(d.hiLo, 12.sp, secondary)
            }
        }
    }
}

class DriftWidget : MinimalWidget(DpSize(336.dp, 148.dp)) {
    @Composable
    override fun Content(d: WData) {
        val w = LocalSize.current.width
        val h = LocalSize.current.height
        val upcoming = d.hours.filter { it.time > d.nowSec }.take((w.value / 56).toInt().coerceIn(2, 6))
        if (h < 90.dp || upcoming.isEmpty()) return Capsule(d)
        Surface(openApp(d), frost, false) {
            Column(GlanceModifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                if (h >= 136.dp) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Txt(d.model.place.name, 14.sp, ink, modifier = GlanceModifier.defaultWeight())
                        Txt(d.hiLo, 13.sp, secondary)
                    }
                    Spacer(GlanceModifier.height(12.dp))
                }
                Row(GlanceModifier.fillMaxWidth()) {
                    upcoming.forEach { hour ->
                        Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(d.fmt.hour(hour.time), 11.sp, secondary)
                            WIcon(hour.code, hour.isDay, min(h * 0.3f, 38.dp), d.s, monoTint = ink)
                            Num(d.fmt.temp(hour.temp), 18.dp, ink, (w - 24.dp) / upcoming.size - 4.dp)
                        }
                    }
                }
            }
        }
    }
}

class MistWidgetReceiver : WeatherWidgetReceiver() { override val glanceAppWidget = MistWidget() }
class RibbonWidgetReceiver : WeatherWidgetReceiver() { override val glanceAppWidget = RibbonWidget() }
class DriftWidgetReceiver : WeatherWidgetReceiver() { override val glanceAppWidget = DriftWidget() }
class LockWidgetReceiver : WeatherWidgetReceiver() { override val glanceAppWidget = LockWidget() }
