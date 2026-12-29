package dev.vis.weather.widget

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.vis.weather.L
import dev.vis.weather.R
import dev.vis.weather.data.Day
import dev.vis.weather.data.Forecast
import dev.vis.weather.data.Hour
import dev.vis.weather.data.Prefs
import dev.vis.weather.data.Settings
import dev.vis.weather.data.WeatherInfo
import dev.vis.weather.ui.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Forecast data prepared for drawing, with "now" taken from the clock rather than the fetch time. */
class WData(
    val model: WidgetModel,
    val f: Forecast,
    val busy: Boolean,
    val tab: Int,
    val page: Int,
    /** This widget's own Glance state (null in picker previews). */
    val state: Preferences? = null,
) {
    val fmt: Fmt = model.fmt!!
    val s: Settings = model.settings
    val key get() = model.key
    val nowSec = System.currentTimeMillis() / 1000
    val today: LocalDate = LocalDate.now(f.zone)
    val hours: List<Hour> = f.hourlyAll.filter { it.time > nowSec - 3600 }.take(48)
    val days: List<Day> = f.daily.filter { !it.date.isBefore(today) }
    val day: Day? = days.firstOrNull()

    /** The cached "current" block goes stale; after an hour fall back to the hourly forecast. */
    private val live = nowSec - f.current.time < 3600 || hours.isEmpty()
    val wind = if (live) f.current.windSpeed else hours.first().windSpeed
    val temp = if (live) f.current.temp else hours.first().temp
    val feels = if (live) f.current.feelsLike else hours.first().feelsLike
    val code = if (live) f.current.code else hours.first().code
    val isDay = if (live) f.current.isDay else hours.first().isDay
    val desc get() = WeatherInfo.describe(code, isDay)
    val hiLo get() = day?.let { "↑${fmt.temp(it.max)}  ↓${fmt.temp(it.min)}" } ?: ""
    val updated get() = fmt.time(f.fetchedAt / 1000)
    val stale get() = nowSec - f.fetchedAt / 1000 > 3 * 3600

    /** The place's time zone when its clock differs from the phone's (e.g. a widget pinned to a city abroad). */
    val otherZone: ZoneId? = f.zone.takeIf { z ->
        val now = Instant.now()
        z.rules.getOffset(now) != ZoneId.systemDefault().rules.getOffset(now)
    }
}

abstract class WeatherWidget(private val previewSize: DpSize) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    /** Previews render at one representative size (the default would be the provider's minimum). */
    override val previewSizeMode: PreviewSizeMode get() = SizeMode.Responsive(setOf(previewSize))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetRepo.pinIfNew(context, id)
        if (WidgetRepo.model(context, null)?.forecast == null) WidgetRefreshWorker.runNow(context)
        provideContent {
            val st = currentState<Preferences>()
            val pinned = st[WidgetKeys.PLACE]
            val stamp = st[WidgetKeys.STAMP] ?: 0L
            val model = remember(pinned, stamp) { WidgetRepo.model(context, pinned) }
            val busy = st[WidgetKeys.BUSY] == true
            val settings = model?.settings ?: Prefs(context).settings.value
            val transparency = st[WidgetKeys.TRANSPARENCY] ?: if (settings.widgetGlass) DEFAULT_TRANSPARENCY else 100
            CompositionLocalProvider(LocalWidgetSettings provides settings, LocalTransparency provides transparency) {
                val f = model?.forecast
                when {
                    model == null -> Empty(context.getString(R.string.w_pick_location), actionStartActivity(WidgetLinks.open(context, null)))
                    f == null && !settings.widgetCity -> Empty("—°", actionRunCallback<RefreshAction>(), busy)
                    f == null -> Empty(context.getString(if (busy) R.string.w_loading_place else R.string.w_tap_to_load_place, model.place.name), actionRunCallback<RefreshAction>(), busy)
                    else -> Body { Content(WData(model, f, busy, st[WidgetKeys.TAB] ?: 0, st[WidgetKeys.PAGE] ?: 0, st)) }
                }
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            val model = WidgetPreview.model()
            CompositionLocalProvider(LocalWidgetSettings provides model.settings) { Body { Content(WData(model, model.forecast!!, false, 0, 0)) } }
        }
    }

    @Composable
    private fun Body(content: @Composable () -> Unit) =
        Box(GlanceModifier.fillMaxSize().appWidgetBackground()) { content() }

    @Composable
    abstract fun Content(d: WData)
}

@Composable
private fun Empty(text: String, action: Action, busy: Boolean = false) {
    Surface(action, pill = LocalSize.current.height < 90.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (busy && LocalSize.current.height >= 90.dp) {
                CircularProgressIndicator(GlanceModifier.size(20.dp), color = ink)
            }
            Txt(text, 12.sp, ink, align = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
fun Txt(
    text: String,
    size: TextUnit = 13.sp,
    color: ColorProvider = ink,
    weight: FontWeight = FontWeight.Normal,
    modifier: GlanceModifier = GlanceModifier,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
) = Text(text, modifier, TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = align), maxLines)

/** A string resource resolved with the widget's Glance context. */
@Composable
fun wStr(@StringRes id: Int, vararg args: Any): String = LocalContext.current.getString(id, *args)

@Composable
fun dp2px(dp: Dp): Int = (dp.value * LocalContext.current.resources.displayMetrics.density).toInt()

/**
 * A number in the app's chunky Google Sans Flex, drawn as a bitmap ([ChunkyText]) at the screen's
 * density so it stays crisp. [size] is the font size; the image is cropped to the glyphs, so its
 * height is about 0.75 × size. Shrinks to fit [maxWidth] when given.
 */
@Composable
fun Num(
    text: String,
    size: Dp,
    color: ColorProvider = ink,
    maxWidth: Dp = 0.dp,
    modifier: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val opsz = if (size >= 40.dp) 120 else size.value.toInt().coerceIn(9, 120)
    val g = ChunkyText.render(context, text, size.value * density, maxWidth.value * density, opsz)
    Image(
        ImageProvider(g.bitmap), text,
        modifier.width((g.widthPx / density).dp).height((g.heightPx / density).dp),
        ContentScale.Fit, ColorFilter.tint(color),
    )
}

@Composable
fun WIcon(
    code: Int, isDay: Boolean, size: Dp, s: Settings,
    modifier: GlanceModifier = GlanceModifier,
    monoTint: ColorProvider = ink,
    wind: Double = Double.NaN,
) {
    val outline = s.widgetIconStyle == 2
    val mono = outline || s.widgetIconStyle == 1 || (s.widgetIconStyle == 0 && s.monoIcons)
    val actual = size * when (s.widgetIconSize) { 0 -> .72f; 2 -> 1.12f; else -> .93f }
    val pixels = dp2px(actual).coerceIn(20, 256)
    val bmp = if (outline) lineIcon(code, isDay, pixels, wind)
        else WidgetArt.weather(LocalContext.current, s.iconPack, code, isDay, pixels, mono)
    Box(modifier.size(if (actual > size) actual else size), contentAlignment = Alignment.Center) {
        Image(ImageProvider(bmp), WeatherInfo.describe(code, isDay), GlanceModifier.size(actual),
            colorFilter = if (mono) ColorFilter.tint(monoTint) else null)
    }
}

@Composable
fun openApp(d: WData): Action = actionStartActivity(WidgetLinks.open(LocalContext.current, d.key))

@Composable
fun androidx.glance.layout.ColumnScope.Fill() = Spacer(GlanceModifier.defaultWeight())
