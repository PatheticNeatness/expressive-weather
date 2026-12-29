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
internal val secondary: ColorProvider
    @Composable get() = ColorProvider(if (LocalWidgetSettings.current.widgetDarkInk) Color(0xE8172336) else Color(0xEFFFFFFF))

abstract class MinimalWidget(size: DpSize) : WeatherWidget(size)

internal fun glassAlpha(alpha: Int, transparency: Int): Int {
    val value = transparency.coerceIn(0, 100)
    return if (value >= DEFAULT_TRANSPARENCY)
        (alpha * (100 - value) / (100 - DEFAULT_TRANSPARENCY).toFloat()).roundToInt()
    else (255 - (255 - alpha) * value / DEFAULT_TRANSPARENCY.toFloat()).roundToInt()
}

// Render only the translucent material. The launcher composites it over the actual wallpaper.
private fun glassPane(width: Int, height: Int, radius: Int, light: Boolean, transparency: Int): Bitmap {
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
    fun tintAlpha(color: Int): Int {
        val alpha = glassAlpha(color ushr 24, transparency)
        return (alpha shl 24) or (color and 0xFFFFFF)
    }
    val tint = if (light) intArrayOf(0x82FFFFFF.toInt(), 0x4BDDEEFF, 0x62F6FAFF)
        else intArrayOf(0x485C748B, 0x5C0E1828, 0x46324458)
    paint.shader = LinearGradient(0f, 0f, w * .28f, h.toFloat(), tint.map(::tintAlpha).toIntArray(), null, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(rect, r, r, paint)
    // A soft top-left reflection keeps the wallpaper visible through the centre.
    paint.shader = android.graphics.RadialGradient(w * .24f, -h * .18f,
        minOf(w, h) * .78f, (glassAlpha(90, transparency) * .55f).roundToInt().shl(24) or 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(rect, r, r, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
        intArrayOf(0xBFFFFFFF.toInt(), 0x30FFFFFF, 0x16D7EDFF, 0x88FFFFFF.toInt()).map(::tintAlpha).toIntArray(),
        floatArrayOf(0f, .29f, .66f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRoundRect(rect, r, r, paint)
    return bitmap
}

@Composable
internal fun Surface(action: Action, pill: Boolean, content: @Composable () -> Unit) {
    val size = LocalSize.current
    val radius = if (pill) min(size.width, size.height) / 2 else 32.dp
    val settings = LocalWidgetSettings.current
    val transparency = LocalTransparency.current
    Box(
        GlanceModifier.fillMaxSize().cornerRadius(radius).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        if (transparency < 100) {
            val width = dp2px(size.width).coerceAtLeast(1)
            val height = dp2px(size.height).coerceAtLeast(1)
            val curve = dp2px(radius)
            val pane = remember(width, height, curve, settings.widgetDarkInk, transparency) {
                glassPane(width, height, curve, settings.widgetDarkInk, transparency)
            }
            Image(ImageProvider(pane), null, GlanceModifier.fillMaxSize(), ContentScale.FillBounds)
        }
        content()
    }
}

/** Single-cell weather lens. A wide slot becomes a compact two-part capsule. */
class DewWidget : MinimalWidget(DpSize(84.dp, 84.dp)) {
    @Composable
    override fun Content(d: WData) {
        val w = LocalSize.current.width
        val h = LocalSize.current.height
        val side = min(w, h)
        val wide = w >= h * 1.55f && w >= 78.dp
        val expanded = h >= 126.dp && w >= 112.dp
        val temp = d.fmt.temp(d.temp)
        Surface(openApp(d), pill = !expanded) {
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WIcon(d.code, d.isDay, min(side * .56f, 48.dp), d.s, monoTint = ink, wind = d.wind)
                    Spacer(GlanceModifier.width(4.dp))
                    Num(temp, min(side * .48f, 40.dp), ink, w * .46f)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (side >= 46.dp) {
                        WIcon(d.code, d.isDay, min(side * .39f, 60.dp), d.s, monoTint = ink, wind = d.wind)
                        Spacer(GlanceModifier.height(2.dp))
                    }
                    Num(temp, min(side * .36f, 56.dp), ink, w * .71f)
                    if (expanded) {
                        Spacer(GlanceModifier.height(4.dp))
                        Txt(d.desc, 12.sp, secondary, modifier = GlanceModifier.width(w - 24.dp),
                            align = androidx.glance.text.TextAlign.Center)
                    }
                }
            }
        }
    }
}

class RibbonWidget : MinimalWidget(DpSize(320.dp, 64.dp)) {
    @Composable
    override fun Content(d: WData) = Capsule(d)
}

@Composable
private fun Capsule(d: WData) {
    val w = LocalSize.current.width
    val h = LocalSize.current.height
    val icon = min(min(h * 0.65f, w * 0.29f), 44.dp)
    val color = ink
    val details = w >= 210.dp
    val numberWidth = if (w < 70.dp) (w - 8.dp).coerceAtLeast(1.dp) else min(w * 0.46f, 84.dp)
    Surface(openApp(d), true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (w >= 70.dp) {
                WIcon(d.code, d.isDay, icon, d.s, monoTint = color, wind = d.wind)
                Spacer(GlanceModifier.width(5.dp))
            }
            Num(d.fmt.temp(d.temp), min(h * 0.58f, 38.dp), color, numberWidth)
            if (details) {
                Spacer(GlanceModifier.width(12.dp))
                Column(GlanceModifier.width(w - 156.dp)) {
                    Txt(if (d.s.widgetCity) d.model.place.name else d.desc, 14.sp, color)
                    if (h >= 54.dp) Txt(if (d.s.widgetCity) d.desc else d.hiLo, 12.sp, secondary)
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
                    if (d.s.widgetCity) Txt(d.model.place.name, 13.sp, ink, modifier = GlanceModifier.defaultWeight()) else Spacer(GlanceModifier.defaultWeight())
                    WIcon(d.code, d.isDay, min(h * 0.24f, 46.dp), d.s, monoTint = ink, wind = d.wind)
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
                        if (d.s.widgetCity) Txt(d.model.place.name, 14.sp, ink, modifier = GlanceModifier.defaultWeight()) else Spacer(GlanceModifier.defaultWeight())
                        Txt(d.hiLo, 13.sp, secondary)
                    }
                    Spacer(GlanceModifier.height(12.dp))
                }
                Row(GlanceModifier.fillMaxWidth()) {
                    upcoming.forEach { hour ->
                        Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(d.fmt.hour(hour.time), 11.sp, secondary)
                            WIcon(hour.code, hour.isDay, min(h * 0.3f, 38.dp), d.s, monoTint = ink, wind = hour.windSpeed)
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
class DewWidgetReceiver : WeatherWidgetReceiver() { override val glanceAppWidget = DewWidget() }
