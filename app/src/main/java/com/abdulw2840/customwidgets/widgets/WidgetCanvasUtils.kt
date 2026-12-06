package com.abdulw2840.customwidgets.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import kotlin.math.min
import kotlin.math.roundToInt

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
}
