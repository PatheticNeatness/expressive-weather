@file:OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)

package dev.vis.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceRemoteViews
import dev.vis.weather.R
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-xxhdpi")
class ClockLayoutTest {
    @Test fun clockFacesFit() {
        val time = ZonedDateTime.of(2026, 12, 29, 17, 37, 0, 0, ZoneId.systemDefault())
        SystemClock.setCurrentTimeMillis(time.toInstant().toEpochMilli())
        val ctx = RuntimeEnvironment.getApplication()
        val density = ctx.resources.displayMetrics.density
        fun render(face: WeatherWidget, width: Int, height: Int, font: Int) {
            val sample = WidgetPreview.model()
            val s = sample.settings.copy(clockFont = font, widgetCity = false, widgetDarkInk = true,
                clockRed = true, use24h = true, clockDate = true)
            val model = WidgetModel(sample.key, sample.place, sample.forecast, s, false)
            val rv = runBlocking {
                GlanceRemoteViews().compose(ctx, DpSize(width.dp, height.dp)) {
                    CompositionLocalProvider(LocalWidgetSettings provides s) {
                        face.Content(WData(model, model.forecast!!, false, 0, 0))
                    }
                }.remoteViews
            }
            val host = FrameLayout(ctx)
            val v = rv.apply(ctx, host)
            host.addView(v, FrameLayout.LayoutParams(-1, -1))
            val w = (width * density).toInt()
            val h = (height * density).toInt()
            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            host.layout(0, 0, w, h)
            val name = "${face.javaClass.simpleName}-$width-$height-$font"
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            image.eraseColor(0xFFB5C5D5.toInt())
            host.draw(Canvas(image))
            val dir = File("build/clock-previews").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val clocks = mutableListOf<TextClock>()
            fun inspect(view: View) {
                if (view.visibility != View.VISIBLE) return
                if (view is TextClock) clocks.add(view)
                if (view is ViewGroup) repeat(view.childCount) { inspect(view.getChildAt(it)) }
            }
            inspect(host)
            val times = clocks.filter { it.id == R.id.dial_time }.map { it.text.toString() }
            val expected = if (face is AxisWidget) listOf("17", "37") else listOf("17:37")
            check(times == expected) { "$name displayed $times" }
            check(clocks.single { it.id == R.id.dial_first }.text.toString() == "1")
            for (clock in clocks) {
                val visible = Rect()
                check(clock.getLocalVisibleRect(visible)) { name }
                val fm = clock.paint.fontMetricsInt
                val top = clock.baseline + fm.ascent
                val bottom = clock.baseline + fm.descent
                check(top >= visible.top - 2 && bottom <= visible.bottom + 2) {
                    "$name clipped ${clock.text} at $visible (font needs $top..$bottom)"
                }
                check(clock.paint.measureText(clock.text.toString()) <= visible.width() + 1) {
                    "$name too narrow for ${clock.text} at $visible"
                }
            }
        }
        for (f in 0..2) {
            render(VistaWidget(), 330, 155, f)
            render(PulseWidget(), 300, 58, f)
            render(AxisWidget(), 150, 150, f)
            render(VistaWidget(), 246, 132, f)
            render(PulseWidget(), 210, 48, f)
            render(AxisWidget(), 128, 124, f)
            render(VistaWidget(), 350, 200, f)
            render(PulseWidget(), 330, 110, f)
            render(AxisWidget(), 222, 186, f)
        }
    }
}
