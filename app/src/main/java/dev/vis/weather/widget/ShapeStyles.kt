package dev.vis.weather.widget

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

object ShapeGeometry {
    /** Scales [path] (any bounds) into a w×h box: centred and uniform, or filling it when [stretch]. */
    fun fit(path: Path, w: Float, h: Float, stretch: Boolean) {
        val b = RectF()
        @Suppress("DEPRECATION") path.computeBounds(b, true)
        if (b.width() <= 0f || b.height() <= 0f) return
        val m = Matrix()
        m.setRectToRect(b, RectF(0f, 0f, w, h), if (stretch) Matrix.ScaleToFit.FILL else Matrix.ScaleToFit.CENTER)
        path.transform(m)
    }

    fun path(polygon: RoundedPolygon, w: Float, h: Float, stretch: Boolean): Path =
        polygon.toPath(Path()).also { fit(it, w, h, stretch) }
}

/** Compose [Shape] for a polygon, or a morph between two at [progress]; fitted like the widget does it. */
class PolygonShape(
    private val morph: Morph,
    private val progress: Float,
    private val stretch: Boolean = false,
) : Shape {
    constructor(polygon: RoundedPolygon, stretch: Boolean = false) : this(Morph(polygon, polygon), 0f, stretch)

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        morph.toPath(progress, p)
        ShapeGeometry.fit(p, size.width, size.height, stretch)
        return Outline.Generic(p.asComposePath())
    }
}
