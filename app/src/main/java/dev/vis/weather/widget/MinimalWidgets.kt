package dev.vis.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.glance.Image
import androidx.glance.ImageProvider
import dev.vis.weather.data.Settings
import kotlin.math.roundToInt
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
import androidx.glance.layout.*
import androidx.glance.unit.ColorProvider
import dev.vis.weather.R

internal val LocalWidgetSettings = staticCompositionLocalOf { Settings() }
internal val ink: ColorProvider
    @Composable get() = ColorProvider(if (LocalWidgetSettings.current.widgetDarkInk) Color(0xFF101A29) else Color.White)
private val secondary: ColorProvider
    @Composable get() = ColorProvider(if (LocalWidgetSettings.current.widgetDarkInk) Color(0xE8172336) else Color(0xEFFFFFFF))

abstract class MinimalWidget(size: DpSize) : WeatherWidget(size)

// Render only the translucent material. The launcher composites it over the actual wallpaper.
private fun glassPane(width: Int, height: Int, radius: Int, light: Boolean): Bitmap {
    // Limit RemoteViews memory while preserving the aspect ratio and stroke width.
    val scale = minOf(1f, 600f / maxOf(width, height))
    val w = (width * scale).roundToInt().coerceAtLeast(1)
    val h = (height * scale).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = (minOf(w, h) * 0.011f).coerceIn(1f, 2.2f)
    val rect = RectF(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
    val r = radius * scale
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val tint = if (light) intArrayOf(0x82FFFFFF.toInt(), 0x4BDDEEFF, 0x62F6FAFF)
        else intArrayOf(0x485C748B, 0x5C0E1828, 0x46324458)
    paint.shader = LinearGradient(0f, 0f, w * .28f, h.toFloat(), tint, null, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(rect, r, r, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
        intArrayOf(0xBFFFFFFF.toInt(), 0x30FFFFFF, 0x16D7EDFF, 0x88FFFFFF.toInt()),
        floatArrayOf(0f, .29f, .66f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRoundRect(rect, r, r, paint)
    return bitmap
}

@Composable
internal fun Surface(action: Action, pill: Boolean, content: @Composable () -> Unit) {
    val size = LocalSize.current
    val radius = if (pill) min(size.width, size.height) / 2 else 32.dp
    val settings = LocalWidgetSettings.current
    Box(
        GlanceModifier.fillMaxSize().cornerRadius(radius).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        if (settings.widgetGlass) {
            val width = dp2px(size.width).coerceAtLeast(1)
            val height = dp2px(size.height).coerceAtLeast(1)
            val curve = dp2px(radius)
            val pane = remember(width, height, curve, settings.widgetDarkInk) {
                glassPane(width, height, curve, settings.widgetDarkInk)
            }
            Image(ImageProvider(pane), null, GlanceModifier.fillMaxSize(), ContentScale.FillBounds)
        }
        content()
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
    val color = ink
    val details = w >= 210.dp
    val numberWidth = if (w < 70.dp) (w - 8.dp).coerceAtLeast(1.dp) else min(w * 0.46f, 84.dp)
    Surface(openApp(d), true) {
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
                    if (h >= 54.dp) Txt(if (locked) d.hiLo else d.desc, 12.sp, secondary)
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
        Surface(openApp(d), false) {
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
        Surface(openApp(d), false) {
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
