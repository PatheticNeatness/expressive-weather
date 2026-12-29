package dev.vis.weather.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.vis.weather.data.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import dev.vis.weather.R
import dev.vis.weather.data.Prefs
import dev.vis.weather.ui.theme.WeatherTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val DEFAULT_TRANSPARENCY = 65
internal val LocalTransparency = staticCompositionLocalOf { DEFAULT_TRANSPARENCY }

private data class Instance(
    val id: Int, val glance: GlanceId, val widget: GlanceAppWidget,
    val title: String, val transparency: Int?,
) {
    suspend fun apply(context: Context, percent: Int?) {
        updateAppWidgetState(context, glance) {
            if (percent == null) it.remove(WidgetKeys.TRANSPARENCY)
            else it[WidgetKeys.TRANSPARENCY] = percent.coerceIn(0, 100)
        }
        widget.update(context, glance)
    }
}

private suspend fun instances(context: Context, only: Int? = null): List<Instance> {
    val host = AppWidgetManager.getInstance(context)
    val manager = GlanceAppWidgetManager(context)
    return buildList {
        for (receiver in widgetProviders) {
            val provider = ComponentName(context, receiver.javaClass)
            for (id in host.getAppWidgetIds(provider).sorted()) {
                if (only != null && id != only) continue
                val info = host.getAppWidgetInfo(id) ?: continue
                val glance = manager.getGlanceIdBy(id)
                val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, glance)
                val widget = receiver.glanceAppWidget
                val title = info.loadLabel(context.packageManager)
                val city = WidgetRepo.resolve(context, state[WidgetKeys.PLACE])?.second?.name.orEmpty()
                add(Instance(id, glance, widget, listOf(title, city, "#$id").filter { it.isNotBlank() }.joinToString("  ·  "), state[WidgetKeys.TRANSPARENCY]))
            }
        }
    }
}

@Composable
fun PlacedWidgets(glass: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var placed by remember { mutableStateOf(emptyList<Instance>()) }
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { placed = instances(context) }
        onPauseOrDispose { job.cancel() }
    }
    if (placed.isEmpty()) {
        Text(stringResource(R.string.glass_empty), Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
    placed.forEach { entry ->
        key(entry.id) {
            GlassSlider(entry, glass) { value ->
                scope.launch { entry.apply(context, value) }
            }
        }
    }
}

@Composable
private fun GlassSlider(entry: Instance, glass: Boolean, change: (Int?) -> Unit) {
    val fallback = if (glass) DEFAULT_TRANSPARENCY else 100
    var custom by remember(entry) { mutableStateOf(entry.transparency) }
    var amount by remember(entry, fallback) { mutableFloatStateOf((custom ?: fallback).toFloat()) }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(entry.title, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                Text("${amount.roundToInt()}%", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(56.dp).background(Brush.linearGradient(
                listOf(Color(0xFF27517B), Color(0xFF9C87C8), Color(0xFFF9B186))
            ), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth(.65f).height(38.dp).background(
                    Color(0xFF122132).copy(alpha = 1f - amount / 100f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center) {
                    Text("☀   21°", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }
            Slider(value = amount, onValueChange = { amount = it }, valueRange = 0f..100f,
                onValueChangeFinished = { custom = amount.roundToInt(); change(custom) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.glass_clear), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = custom != null, onClick = {
                    custom = null
                    amount = fallback.toFloat()
                    change(null)
                }) { Text(stringResource(R.string.glass_reset)) }
            }
        }
    }
}

/** Sample the same weather assets as the launcher, including the wind and snow variants. */
@Composable
fun WidgetStylePreview(settings: Settings) {
    val context = LocalContext.current
    val dark = settings.widgetDarkInk
    val textColor = if (dark) Color(0xFF101A29) else Color.White
    val colors = if (dark) listOf(Color(0xFFC5E0F7), Color(0xFFEAD9F5), Color(0xFFFFCFAD))
        else listOf(Color(0xFF173954), Color(0xFF384775), Color(0xFFA4596F))
    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(colors), RoundedCornerShape(24.dp))
        .padding(horizontal = 16.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.headlineSmall.copy(
            fontFamily = if (settings.clockFont == 2) FontFamily.Monospace else FontFamily.SansSerif,
            fontWeight = when (settings.clockFont) {
                1 -> FontWeight.Light
                2 -> FontWeight.Normal
                else -> FontWeight.Bold
            }, fontSize = 29.sp, letterSpacing = 0.sp,
        )
        Text("1", style = style, color = if (!settings.clockRed) textColor
            else if (dark) Color(0xFFC4062A) else Color(0xFFFF3049))
        Text("0:48", style = style, color = textColor)
        Spacer(Modifier.width(10.dp))
        val mono = settings.widgetIconStyle != 0 || settings.monoIcons
        val size = when (settings.widgetIconSize) { 0 -> 22.dp; 2 -> 34.dp; else -> 28.dp }
        listOf(0, 3, 61, 71).forEach { code ->
            val image = remember(code, settings.iconPack, settings.widgetIconStyle, mono) {
                if (settings.widgetIconStyle == 2)
                    lineIcon(code, true, 108, if (code == 3) 42.0 else 0.0)
                else WidgetArt.weather(context, settings.iconPack, code, true, 108, mono)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Image(image.asImageBitmap(), null, Modifier.size(size),
                    colorFilter = if (mono) ColorFilter.tint(textColor) else null)
            }
        }
    }
}

class GlassConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val settings = Prefs(this).settings.value
        lifecycleScope.launch {
            val entry = instances(this@GlassConfigActivity, id).singleOrNull()
            if (entry == null) { finish(); return@launch }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            setContent {
                WeatherTheme(settings) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
                            Text(stringResource(R.string.glass_placed), style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(18.dp))
                            var saving by remember { mutableStateOf(false) }
                            GlassSlider(entry, settings.widgetGlass) { percent ->
                                saving = true
                                lifecycleScope.launch {
                                    try { entry.apply(applicationContext, percent) } finally { saving = false }
                                }
                            }
                            Button(onClick = { finish() }, enabled = !saving, modifier = Modifier.align(Alignment.End)) {
                                Text(stringResource(android.R.string.ok))
                            }
                        }
                    }
                }
            }
        }
    }
}
