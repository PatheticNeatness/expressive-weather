package dev.vis.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.LruCache
import dev.vis.weather.data.Sky
import dev.vis.weather.data.WeatherInfo

private val lines = LruCache<String, Bitmap>(36)

internal fun lineIcon(code: Int, day: Boolean, px: Int, wind: Double): Bitmap {
    val sky = WeatherInfo.sky(code)
    val breezy = wind >= 35 && sky in listOf(Sky.CLEAR, Sky.PARTLY, Sky.CLOUDY)
    val key = "$sky/$day/$px/$breezy"
    lines.get(key)?.let { return it }
    val image = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(image)
    c.scale(px / 32f, px / 32f)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.15f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    fun path(block: Path.() -> Unit) = c.drawPath(Path().apply(block), p)
    fun line(x: Float, y: Float, u: Float, v: Float) = c.drawLine(x, y, u, v, p)
    fun flake(x: Float, y: Float, r: Float) {
        c.save()
        repeat(3) {
            line(x, y - r, x, y + r)
            c.rotate(60f, x, y)
        }
        c.restore()
    }
    fun cloud() = path {
        moveTo(9f, 21f)
        cubicTo(1f, 21f, 1f, 10f, 8f, 10f)
        cubicTo(11f, 1f, 23f, 3f, 24f, 11f)
        cubicTo(31f, 11f, 31f, 21f, 24f, 21f)
        close()
    }
    when {
        breezy -> path {
            moveTo(5f, 11f); lineTo(15f, 11f); cubicTo(22f, 11f, 18f, 1f, 14f, 6f)
            moveTo(3f, 16f); lineTo(25f, 16f); cubicTo(32f, 16f, 29f, 6f, 24f, 10f)
            moveTo(7f, 21f); lineTo(19f, 21f); cubicTo(26f, 21f, 22f, 31f, 17f, 26f)
        }
        sky == Sky.CLEAR && day -> {
            c.drawCircle(16f, 16f, 7f, p)
            repeat(8) { line(16f, 2f, 16f, 5f); c.rotate(45f, 16f, 16f) }
        }
        sky == Sky.CLEAR -> path {
            moveTo(14f, 4f)
            cubicTo(-4f, 8f, 6f, 38f, 28f, 22f)
            cubicTo(18f, 24f, 10f, 14f, 14f, 4f)
        }
        sky == Sky.SNOW -> {
            flake(16f, 16f, 13f)
            repeat(6) {
                line(12.5f, 5f, 16f, 8.5f); line(19.5f, 5f, 16f, 8.5f)
                c.rotate(60f, 16f, 16f)
            }
        }
        sky == Sky.PARTLY -> {
            if (day) {
                c.drawArc(14f, 3f, 27f, 16f, 196f, 205f, false, p)
                line(29f, 5f, 30f, 4f); line(20f, 2f, 20f, 1f)
            } else path {
                moveTo(14f, 9f); quadTo(14f, 4f, 20f, 3f)
                quadTo(18f, 10f, 27f, 11f); lineTo(25f, 15f)
            }
            c.translate(-.5f, 7f); c.scale(.9f, .9f); cloud()
        }
        else -> {
            if (sky == Sky.CLOUDY) c.translate(0f, 3f)
            cloud()
            when (sky) {
                Sky.FOG -> { line(5f, 25f, 22f, 25f); line(11f, 29f, 26f, 29f) }
                Sky.THUNDER -> path {
                    moveTo(16f, 22f); lineTo(13f, 26f); lineTo(18f, 26f); lineTo(15f, 30f)
                }
                Sky.DRIZZLE, Sky.RAIN, Sky.FREEZING -> {
                    for (x in listOf(10f, 16f, 22f)) line(x, 25f, x - 1f, if (sky == Sky.DRIZZLE) 26f else 29f)
                }
                else -> Unit
            }
        }
    }
    lines.put(key, image)
    return image
}
