package com.abdulw2840.customwidgets.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared drawing primitives, cached Typefaces, reusable scratch objects, and surface tokens
 * across all CustomWidgets Canvas renderers. Eliminates duplicated Paint/text boilerplate
 * and avoids per-frame allocations during 25fps+ RemoteViews animations.
 */
object WidgetCanvasUtils {

    val SANS_MEDIUM_BOLD: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    val SANS_MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val SANS_REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    data class SurfaceColors(
        val isDark: Boolean,
        val palette: WidgetMaterialYouPalette?,
        val surface: Int,
        val surfaceVariant: Int,
        val outline: Int,
        val primaryText: Int,
        val secondaryText: Int,
    )

    class RenderScratch {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val rectA = RectF()
        val rectB = RectF()
        val rectC = RectF()
        val path = Path()
        val workPath = Path()
        val matrix = Matrix()
    }

    val PATH_BOLT: Path = parseEvenOdd(
        "M11,21h-1l1,-7H7.5c-0.88,0 -0.33,-0.75 -0.31,-0.78C8.48,10.94 10.42,7.54 13,3h1l-1,7h3.5c0.49,0 0.56,0.33 0.47,0.51l-0.07,0.15C12.96,17.55 11,21 11,21z",
    )
    val PATH_CPU_CHIP: Path = parseEvenOdd(
        "M9,3v2H7C5.9,5 5,5.9 5,7v2H3v2h2v2H3v2h2v2c0,1.1 0.9,2 2,2h2v2h2v-2h2v2h2v-2h2c1.1,0 2,-0.9 2,-2v-2h2v-2h-2v-2h2V9h-2V7c0,-1.1 -0.9,-2 -2,-2h-2V3h-2v2h-2V3H9zM15,9v6H9V9H15z",
    )
    val PATH_STORAGE: Path = parseEvenOdd(
        "M4,6c0,-1.1 0.9,-2 2,-2h12c1.1,0 2,0.9 2,2v12c0,1.1 -0.9,2 -2,2H6c-1.1,0 -2,-0.9 -2,-2V6zM7,8v2h10V8H7zM7,14v2h6v-2H7z",
    )
    val PATH_TORCH_BODY: Path = parseEvenOdd(
        "M7,5v2.2L9.2,10v9.5c0,1.38 1.12,2.5 2.5,2.5h0.6c1.38,0 2.5,-1.12 2.5,-2.5V10L17,7.2V5H7zM12,15.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z",
    )
    val PATH_CAFFEINE_CUP: Path = parseEvenOdd(
        "M18.5,8H6c-1.1,0 -2,0.9 -2,2v4.5c0,3.04 2.46,5.5 5.5,5.5h3c2.55,0 4.69,-1.74 5.31,-4.1H18.5c1.93,0 3.5,-1.57 3.5,-3.5S20.43,8 18.5,8zM18.5,14h-0.5v-4h0.5c1.1,0 2,0.9 2,2s-0.9,2 -2,2z",
    )
    val PATH_LOCK_CLOSED: Path = parseEvenOdd(
        "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM9,6c0,-1.66 1.34,-3 3,-3s3,1.34 3,3v2H9V6zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z",
    )
    val PATH_PLAY_ROUNDED: Path = parseEvenOdd(
        "M8.5,6.82v10.36c0,0.79 0.87,1.27 1.54,0.84l8.14,-5.18c0.62,-0.39 0.62,-1.29 0,-1.69L10.04,5.98C9.37,5.55 8.5,6.03 8.5,6.82z",
    )
    val PATH_RESET_ARROWS: Path = parseEvenOdd(
        "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z",
    )

    val PATH_THERMOSTAT: Path = parseEvenOdd(
        "M15,13V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v8c-1.21,0.91 -2,2.37 -2,4c0,2.76 2.24,5 5,5s5,-2.24 5,-5C17,15.37 16.21,13.91 15,13zM12,4c0.55,0 1,0.45 1,1v4h-2V5C11,4.45 11.45,4 12,4z",
    )

    private fun parseEvenOdd(data: String): Path {
        return PathParser.createPathFromPathData(data).apply {
            fillType = Path.FillType.EVEN_ODD
        }
    }

    private val threadScratch = object : ThreadLocal<RenderScratch>() {
        override fun initialValue(): RenderScratch = RenderScratch()
    }

    fun scratch(): RenderScratch = threadScratch.get()!!

    fun resolveSurfaceColors(context: Context, themeStyle: WidgetThemeStyle): SurfaceColors {
        val isDark = WidgetMaterialYouPalette.isNightMode(context)
        val palette = if (themeStyle == WidgetThemeStyle.MATERIAL_YOU) {
            WidgetMaterialYouPalette.resolve(context, isDark)
        } else {
            null
        }
        val surface = when {
            palette != null -> palette.surface
            isDark -> Color.rgb(24, 25, 29)
            else -> Color.rgb(244, 245, 247)
        }
        val surfaceVariant = when {
            palette != null -> palette.surfaceVariant
            isDark -> Color.rgb(34, 36, 41)
            else -> Color.rgb(233, 235, 239)
        }
        val outline = when {
            palette != null ->
                ColorUtils.setAlphaComponent(palette.outline, if (isDark) 96 else 110)
            isDark -> Color.argb(46, 255, 255, 255)
            else -> Color.argb(30, 0, 0, 0)
        }
        val primaryText = when {
            palette != null -> palette.onSurface
            isDark -> Color.rgb(240, 242, 246)
            else -> Color.rgb(24, 26, 30)
        }
        val secondaryText = when {
            palette != null -> palette.onSurfaceVariant
            isDark -> Color.rgb(174, 180, 192)
            else -> Color.rgb(92, 99, 112)
        }
        return SurfaceColors(
            isDark = isDark,
            palette = palette,
            surface = surface,
            surfaceVariant = surfaceVariant,
            outline = outline,
            primaryText = primaryText,
            secondaryText = secondaryText,
        )
    }

    fun computePillRect(
        w: Float,
        h: Float,
        d: Float,
        padH: Float = 3f * d,
        maxPillHDp: Float = 58f,
        maxWidthRatio: Float = 3.22f,
        minWidthRatio: Float = 2.55f,
        outRect: RectF = RectF(),
    ): RectF {
        val maxPillH = min(h - 4f * d, maxPillHDp * d)
        val maxPillW = (w - padH * 2f).coerceAtLeast(32f * d)
        val pillH = min(maxPillH, maxPillW / 2.65f).coerceAtLeast(28f * d)
        val pillW = min(maxPillW, pillH * maxWidthRatio).coerceAtLeast(pillH * minWidthRatio)
        val left = (w - pillW) / 2f
        val top = (h - pillH) / 2f
        outRect.set(left, top, left + pillW, top + pillH)
        return outRect
    }

    fun drawRoundedSurface(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        colors: SurfaceColors,
        density: Float,
        scratch: RenderScratch = scratch(),
    ) {
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = colors.surface
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, scratch.fillPaint)

        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 1f * density
        scratch.strokePaint.color = colors.outline
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, scratch.strokePaint)
    }

    fun drawDotHalo(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        accentColor: Int,
        alpha: Int,
        density: Float,
        strokeWidth: Float = 1.6f * density,
        scratch: RenderScratch = scratch(),
    ) {
        if (alpha <= 2) return
        val p = scratch.strokePaint
        val oldEffect = p.pathEffect
        p.strokeWidth = strokeWidth
        p.color = ColorUtils.setAlphaComponent(accentColor, alpha.coerceIn(0, 255))
        p.pathEffect = DashPathEffect(floatArrayOf(2f * density, 3.2f * density), 0f)
        canvas.drawCircle(cx, cy, radius, p)
        p.pathEffect = oldEffect
    }

    fun drawRootHashBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        badgeR: Float,
        accentColor: Int,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        density: Float,
        scratch: RenderScratch = scratch(),
    ) {
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = palette?.primaryContainer
            ?: ColorUtils.setAlphaComponent(accentColor, if (isDark) 46 else 32)
        canvas.drawCircle(cx, cy, badgeR, scratch.fillPaint)

        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 0.85f * density
        scratch.strokePaint.color = ColorUtils.setAlphaComponent(accentColor, 118)
        canvas.drawCircle(cx, cy, badgeR, scratch.strokePaint)

        val glyphColor = palette?.onPrimaryContainer ?: accentColor
        drawHashGlyph(canvas, cx, cy, badgeR * 0.50f, glyphColor, 1.2f * density, scratch)
    }

    fun drawHashGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
        strokeW: Float,
        scratch: RenderScratch = scratch(),
    ) {
        val paint = scratch.strokePaint
        paint.pathEffect = null
        paint.strokeWidth = strokeW
        paint.color = color
        val dx = size * 0.42f
        val skew = size * 0.16f
        val hSpan = size * 0.92f
        val vSpan = size * 0.90f
        canvas.drawLine(cx - dx + skew, cy - vSpan, cx - dx - skew, cy + vSpan, paint)
        canvas.drawLine(cx + dx + skew, cy - vSpan, cx + dx - skew, cy + vSpan, paint)
        val dy = size * 0.36f
        canvas.drawLine(cx - hSpan, cy - dy, cx + hSpan, cy - dy, paint)
        canvas.drawLine(cx - hSpan, cy + dy, cx + hSpan, cy + dy, paint)
    }

    fun computeFitTextSize(
        text: String,
        paint: Paint,
        maxWidth: Float,
        preferredSize: Float,
        minSize: Float,
    ): Float {
        if (text.isEmpty() || maxWidth <= 0f) return preferredSize
        paint.textSize = preferredSize
        val measured = paint.measureText(text)
        if (measured <= maxWidth) return preferredSize
        // Direct proportional guess followed by fine polish avoids slow linear loops.
        var size = (preferredSize * (maxWidth / measured) * 0.98f).coerceIn(minSize, preferredSize)
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size = (size - 0.6f).coerceAtLeast(minSize)
            paint.textSize = size
        }
        return size
    }

    fun fitTextWithEllipsis(text: String, paint: Paint, maxWidth: Float): String {
        if (text.isEmpty() || paint.measureText(text) <= maxWidth) return text
        val ellipsis = "..."
        var low = 1
        var high = text.length
        var best = 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val candidate = text.substring(0, mid) + ellipsis
            if (paint.measureText(candidate) <= maxWidth) {
                best = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return text.substring(0, best) + ellipsis
    }

    /** Draws a 24x24 viewport vector [srcPath] centered at ([cx], [cy]) with pixel box [sizePx]. */
    fun drawVectorIcon(
        canvas: Canvas,
        srcPath: Path,
        cx: Float,
        cy: Float,
        sizePx: Float,
        color: Int,
        rotationDeg: Float = 0f,
        scratch: RenderScratch = scratch(),
    ) {
        val scale = sizePx / 24f
        val m = scratch.matrix
        m.reset()
        m.postTranslate(-12f, -12f)
        m.postScale(scale, scale)
        if (rotationDeg != 0f) {
            m.postRotate(rotationDeg)
        }
        m.postTranslate(cx, cy)

        scratch.workPath.reset()
        srcPath.transform(m, scratch.workPath)
        scratch.workPath.fillType = srcPath.fillType

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = color
        canvas.drawPath(scratch.workPath, scratch.fillPaint)
    }

    /**
     * Draws a circular arc from [startDeg] spanning [sweepDeg] and places a tangent arrowhead
     * accurately at the *leading tip* ([startDeg] + [sweepDeg]) facing the travel direction.
     */
    fun drawArcWithArrowhead(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        startDeg: Float,
        sweepDeg: Float,
        arrowSize: Float,
        strokeWidth: Float,
        color: Int,
        scratch: RenderScratch = scratch(),
    ) {
        if (kotlin.math.abs(sweepDeg) < 4f) return
        val arc = scratch.rectB.apply {
            set(cx - radius, cy - radius, cx + radius, cy + radius)
        }
        val stroke = scratch.strokePaint
        stroke.pathEffect = null
        stroke.strokeWidth = strokeWidth
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.color = color
        canvas.drawArc(arc, startDeg, sweepDeg, false, stroke)

        val endRad = Math.toRadians((startDeg + sweepDeg).toDouble())
        val rx = cos(endRad).toFloat()
        val ry = sin(endRad).toFloat()
        val dir = if (sweepDeg >= 0f) 1f else -1f
        val tx = -ry * dir
        val ty = rx * dir

        val ax = cx + radius * rx
        val ay = cy + radius * ry
        val tipLen = arrowSize * 0.72f
        val backLen = arrowSize * 0.42f
        val wing = arrowSize * 0.54f

        val p = scratch.path
        p.reset()
        p.fillType = Path.FillType.WINDING
        p.moveTo(ax + tx * tipLen, ay + ty * tipLen)
        p.lineTo(ax - tx * backLen + rx * wing, ay - ty * backLen + ry * wing)
        p.lineTo(ax - tx * backLen - rx * wing, ay - ty * backLen - ry * wing)
        p.close()

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = color
        canvas.drawPath(p, scratch.fillPaint)
    }

    /**
     * Draws an organic Material 3 Expressive scalloped shape (smooth flower/cookie contour)
     * centered at ([cx], [cy]) with [lobes] undulations.
     */
    fun drawExpressiveScallop(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        baseRadius: Float,
        fillColor: Int,
        lobes: Int = 8,
        amplitudeRatio: Float = 0.095f,
        rotationDeg: Float = 0f,
        scratch: RenderScratch = scratch(),
    ) {
        val steps = 64
        val p = scratch.path
        p.reset()
        p.fillType = Path.FillType.WINDING
        val amp = baseRadius * amplitudeRatio
        val rotRad = Math.toRadians(rotationDeg.toDouble())
        for (i in 0 until steps) {
            val theta = (i.toDouble() / steps.toDouble()) * (2.0 * kotlin.math.PI)
            val rad = baseRadius + amp * cos(lobes * theta).toFloat()
            val x = cx + rad * cos(theta + rotRad).toFloat()
            val y = cy + rad * sin(theta + rotRad).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = fillColor
        canvas.drawPath(p, scratch.fillPaint)
    }

    /**
     * Draws a Material 3 / Android 15 Linear Progress Bar with rounded active pill,
     * signature clean track gap, rounded inactive track, and end stop dot.
     */
    fun drawM3TrackProgressBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        height: Float,
        fraction: Float,
        activeColor: Int,
        trackColor: Int,
        density: Float,
        scratch: RenderScratch = scratch(),
    ) {
        val width = (right - left).coerceAtLeast(12f * density)
        val clamped = fraction.coerceIn(0f, 1f)
        val radius = height / 2f
        val gap = (3.0f * density).coerceAtMost(width * 0.08f)
        val activeW = (width * clamped).coerceAtLeast(height)
        val activeRight = (left + activeW).coerceAtMost(right)

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = activeColor
        val actRect = scratch.rectB.apply { set(left, top, activeRight, top + height) }
        canvas.drawRoundRect(actRect, radius, radius, scratch.fillPaint)

        val trackLeft = activeRight + gap
        if (trackLeft + height * 0.8f < right) {
            scratch.fillPaint.color = trackColor
            val trkRect = scratch.rectC.apply { set(trackLeft, top, right, top + height) }
            canvas.drawRoundRect(trkRect, radius, radius, scratch.fillPaint)

            // Signature Material 3 active stop indicator dot at track end
            scratch.fillPaint.color = activeColor
            canvas.drawCircle(right - radius, top + radius, (height * 0.28f).coerceAtLeast(1.1f * density), scratch.fillPaint)
        }
    }
}
