package com.abdulw2840.customwidgets.widgets.weather

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.widgets.WidgetMaterialYouPalette
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import kotlin.math.min

/**
 * Renders the 2x1 Weather Pill widget onto an ARGB_8888 Bitmap matching Lawnchair experimental's
 * WeatherPillView across Color, Monochrome, and Material You variants with refresh motion.
 */
object WeatherPillRenderer {

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        boxWidthDp: Float,
        boxHeightDp: Float,
        isRefreshing: Boolean = false,
        animT: Float = 1f,
        refreshSweep: Float = 0f,
        pressScale: Float = 1f,
        maxDimPx: Int = 1100,
    ): Bitmap {
        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            maxDimPx = maxDimPx,
        )
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val padH = 3f * d
        val maxPillH = min(h - 4f * d, 58f * d)
        val maxPillW = (w - padH * 2f).coerceAtLeast(32f * d)
        val pillH = min(maxPillH, maxPillW / 2.65f).coerceAtLeast(30f * d)
        val pillW = min(maxPillW, pillH * 3.22f).coerceAtLeast(pillH * 2.55f)
        val left = (w - pillW) / 2f
        val top = (h - pillH) / 2f
        val pillRect = RectF(left, top, left + pillW, top + pillH)

        val isDark = WidgetMaterialYouPalette.isNightMode(context)
        val palette = if (themeStyle == WidgetThemeStyle.MATERIAL_YOU) {
            WidgetMaterialYouPalette.resolve(context, isDark)
        } else {
            null
        }

        canvas.save()
        canvas.scale(pressScale, pressScale, pillRect.centerX(), pillRect.centerY())

        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                palette != null -> palette.surface
                isDark -> Color.rgb(24, 25, 29)
                else -> Color.rgb(244, 245, 247)
            }
        }
        val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = when {
                palette != null ->
                    ColorUtils.setAlphaComponent(palette.outline, if (isDark) 96 else 110)
                isDark -> Color.argb(46, 255, 255, 255)
                else -> Color.argb(30, 0, 0, 0)
            }
        }

        val cornerRadius = pillH / 2f
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillBgPaint)
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillStrokePaint)

        val city = WidgetPrefs.getWeatherCity(context)
        val hasCity = city.isNotEmpty()
        val tempText = if (hasCity) WidgetPrefs.getCachedTemp(context).ifEmpty { "--°" } else "--°"
        val wmoCode = WidgetPrefs.getCachedCode(context)
        val isDay = WidgetPrefs.getCachedIsDay(context)
        val conditionText = when {
            isRefreshing -> context.getString(R.string.weather_widget_updating)
            !hasCity -> context.getString(R.string.weather_widget_tap_to_set)
            else -> WidgetPrefs.getCachedCondition(context)
                .ifBlank { WeatherFormatter.wmoToConditionLabel(wmoCode, isDay) }
        }

        val iconSize = pillH * 0.44f
        val innerPad = 14f * d
        val iconTextGap = 12f * d
        val cy = pillRect.centerY()

        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.30f
            color = when {
                palette != null -> palette.onSurface
                isDark -> Color.rgb(240, 242, 246)
                else -> Color.rgb(24, 26, 30)
            }
        }
        val conditionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.21f
            color = when {
                palette != null -> palette.onSurfaceVariant
                isDark -> Color.rgb(174, 180, 192)
                else -> Color.rgb(92, 99, 112)
            }
        }

        val maxContentWidth = (pillRect.width() - innerPad * 2f)
            .coerceAtLeast(iconSize + iconTextGap + 24f * d)
        val textMaxWidth = (maxContentWidth - iconSize - iconTextGap).coerceAtLeast(24f * d)
        val fittedCondition = fitTextWithEllipsis(conditionText, conditionPaint, textMaxWidth)
        val textBlockWidth = min(
            textMaxWidth,
            maxOf(tempPaint.measureText(tempText), conditionPaint.measureText(fittedCondition)),
        )
        val contentWidth = iconSize + iconTextGap + textBlockWidth
        val contentLeft = pillRect.centerX() - contentWidth / 2f
        val iconCx = contentLeft + iconSize / 2f
        val textStart = contentLeft + iconSize + iconTextGap

        val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        WeatherCanvasRenderer.drawWeatherGlyph(
            canvas = canvas,
            cx = iconCx,
            cy = cy,
            r = iconSize * 0.48f,
            wmoCode = wmoCode,
            isDay = isDay,
            themeStyle = themeStyle,
            isDark = isDark,
            palette = palette,
            animT = animT,
            density = d,
            iconFillPaint = iconFillPaint,
            iconStrokePaint = iconStrokePaint,
            arcRect = RectF(),
            shapePath = Path(),
        )

        val tempFm = tempPaint.fontMetrics
        val condFm = conditionPaint.fontMetrics
        val tempH = tempFm.descent - tempFm.ascent
        val condH = condFm.descent - condFm.ascent
        val lineGap = 1f * d
        val totalTextH = tempH + condH + lineGap
        val textTop = cy - totalTextH / 2f

        canvas.drawText(tempText, textStart, textTop - tempFm.ascent, tempPaint)
        canvas.drawText(fittedCondition, textStart, textTop + tempH + lineGap - condFm.ascent, conditionPaint)

        if (isRefreshing) {
            val spinR = 4.5f * d
            val spinCx = pillRect.right - innerPad * 0.72f
            val spinCy = pillRect.top + pillH * 0.32f
            val spinnerRect = RectF(spinCx - spinR, spinCy - spinR, spinCx + spinR, spinCy + spinR)
            iconStrokePaint.strokeWidth = 1.6f * d
            iconStrokePaint.color =
                palette?.primary ?: if (isDark) Color.WHITE else Color.rgb(36, 98, 224)
            canvas.drawArc(spinnerRect, refreshSweep, 240f, false, iconStrokePaint)
        }

        canvas.restore()
        return bitmap
    }

    private fun fitTextWithEllipsis(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "..."
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end <= 1) text.take(1) + ellipsis else text.substring(0, end) + ellipsis
    }
}
