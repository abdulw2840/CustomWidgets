package com.abdulw2840.customwidgets.widgets.weather

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.widgets.WidgetMaterialYouPalette
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders the 2x2+ square Weather card widget onto an ARGB_8888 Bitmap matching Lawnchair
 * experimental's WeatherSquareView across Color, Monochrome, and Material You variants.
 */
object WeatherSquareRenderer {

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        boxWidthDp: Float,
        boxHeightDp: Float,
        isRefreshing: Boolean = false,
        animT: Float = 1f,
        refreshAngle: Float = 0f,
        pressScale: Float = 1f,
        maxDimPx: Int = 1100,
    ): Bitmap {
        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = 110f,
            minHeightDp = 110f,
            maxDimPx = maxDimPx,
        )
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val pad = 4f * d
        val cardRect = RectF(pad, pad, w - pad, h - pad)
        val cw = cardRect.width()
        val ch = cardRect.height()

        val city = WidgetPrefs.getWeatherCity(context)
        val hasCity = city.isNotEmpty()
        val resolvedCity = if (hasCity) {
            WidgetPrefs.getCachedResolvedCity(context).ifBlank { city }
        } else {
            context.getString(R.string.weather_widget_tap_to_set_city)
        }
        val tempText = if (hasCity) WidgetPrefs.getCachedTemp(context).ifEmpty { "--°" } else "--°"
        val wmoCode = WidgetPrefs.getCachedCode(context)
        val isDay = WidgetPrefs.getCachedIsDay(context)
        val conditionLabel = if (!hasCity) {
            context.getString(R.string.weather_widget_tap_to_set)
        } else {
            WidgetPrefs.getCachedCondition(context)
                .ifBlank { WeatherFormatter.wmoToConditionLabel(wmoCode, isDay) }
        }
        val highTemp = WidgetPrefs.getCachedHighTemp(context)
        val lowTemp = WidgetPrefs.getCachedLowTemp(context)
        val feelsLike = WidgetPrefs.getCachedFeelsLike(context)
        val humidity = WidgetPrefs.getCachedHumidity(context)
        val forecast = WeatherFormatter.decodeForecast(WidgetPrefs.getCachedForecast(context))

        val isDark = WidgetMaterialYouPalette.isNightMode(context)
        val palette = if (themeStyle == WidgetThemeStyle.MATERIAL_YOU) {
            WidgetMaterialYouPalette.resolve(context, isDark)
        } else {
            null
        }
        val forceLightOnDarkBg = themeStyle == WidgetThemeStyle.COLOR

        canvas.save()
        canvas.scale(pressScale, pressScale, cardRect.centerX(), cardRect.centerY())

        val cornerRadius = min(cw, ch) * 0.16f
        val (bgTop, bgBottom, orbColor) =
            resolveBackgroundColors(themeStyle, isDark, palette, wmoCode, isDay)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                bgTop, bgBottom, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, bgPaint)

        val orbCx = cardRect.right - cw * 0.22f
        val orbCy = cardRect.top + ch * 0.34f
        val orbR = min(cw, ch) * 0.42f
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                orbCx, orbCy, orbR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(
                        orbColor,
                        if (themeStyle == WidgetThemeStyle.MATERIAL_YOU) 80 else 95,
                    ),
                    Color.TRANSPARENT,
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(orbCx, orbCy, orbR, glowPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = when {
                palette != null ->
                    ColorUtils.setAlphaComponent(palette.outline, if (isDark) 96 else 110)
                themeStyle == WidgetThemeStyle.COLOR -> Color.argb(56, 255, 255, 255)
                isDark -> Color.argb(46, 255, 255, 255)
                else -> Color.argb(30, 0, 0, 0)
            }
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, strokePaint)

        val primaryTextColor = when {
            forceLightOnDarkBg -> Color.WHITE
            palette != null -> palette.onSurface
            isDark -> Color.rgb(242, 244, 248)
            else -> Color.rgb(22, 24, 28)
        }
        val secondaryTextColor = when {
            forceLightOnDarkBg -> Color.argb(215, 232, 238, 248)
            palette != null -> palette.onSurfaceVariant
            isDark -> Color.rgb(174, 180, 192)
            else -> Color.rgb(92, 99, 112)
        }
        val innerPad = (min(cw, ch) * 0.09f).coerceIn(10f * d, 16f * d)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val arcRect = RectF()
        val shapePath = Path()

        // 1. Header
        val headerTop = cardRect.top + innerPad
        val headerH = 22f * d
        val headerCy = headerTop + headerH / 2f
        val pinCx = cardRect.left + innerPad + 5f * d
        drawLocationPin(canvas, pinCx, headerCy, 5.2f * d, secondaryTextColor, iconFillPaint, shapePath)

        val refreshSize = 24f * d
        val refreshBtnRect = RectF(
            cardRect.right - innerPad - refreshSize,
            headerCy - refreshSize / 2f,
            cardRect.right - innerPad,
            headerCy + refreshSize / 2f,
        )
        pillPaint.color = when {
            forceLightOnDarkBg -> Color.argb(42, 255, 255, 255)
            palette != null -> palette.primaryContainer
            isDark -> Color.argb(42, 255, 255, 255)
            else -> Color.argb(26, 0, 0, 0)
        }
        canvas.drawCircle(refreshBtnRect.centerX(), refreshBtnRect.centerY(), refreshSize / 2f, pillPaint)
        drawRefreshGlyph(
            canvas = canvas,
            cx = refreshBtnRect.centerX(),
            cy = refreshBtnRect.centerY(),
            r = refreshSize * 0.27f,
            color = palette?.onPrimaryContainer ?: primaryTextColor,
            angleDeg = refreshAngle,
            density = d,
            iconFillPaint = iconFillPaint,
            iconStrokePaint = iconStrokePaint,
            arcRect = arcRect,
            shapePath = shapePath,
        )

        val cityStart = pinCx + 9f * d
        val cityMaxW = (refreshBtnRect.left - 8f * d - cityStart).coerceAtLeast(30f * d)
        val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = (ch * 0.088f).coerceIn(11f * d, 15f * d)
            color = primaryTextColor
        }
        val fittedCity = fitText(resolvedCity, cityPaint, cityMaxW)
        val cityFm = cityPaint.fontMetrics
        canvas.drawText(fittedCity, cityStart, headerCy - (cityFm.ascent + cityFm.descent) / 2f, cityPaint)

        // 2. Bottom forecast tray
        val forecastH = (ch * 0.30f).coerceIn(42f * d, 68f * d)
        val forecastCardRect = RectF(
            cardRect.left + innerPad,
            cardRect.bottom - innerPad - forecastH,
            cardRect.right - innerPad,
            cardRect.bottom - innerPad,
        )
        pillPaint.color = when {
            forceLightOnDarkBg -> Color.argb(38, 12, 18, 32)
            palette != null -> ColorUtils.setAlphaComponent(palette.surfaceVariant, 220)
            isDark -> Color.rgb(34, 36, 42)
            else -> Color.rgb(232, 235, 240)
        }
        canvas.drawRoundRect(forecastCardRect, forecastH * 0.28f, forecastH * 0.28f, pillPaint)

        // 3. Hero current temp + condition + weather glyph
        val heroTop = headerTop + headerH + 4f * d
        val heroBottom = forecastCardRect.top - 6f * d
        val heroH = (heroBottom - heroTop).coerceAtLeast(36f * d)
        val heroCy = (heroTop + heroBottom) / 2f

        val heroIconSize = min(cw * 0.30f, heroH * 0.78f).coerceIn(28f * d, 54f * d)
        val heroIconCx = cardRect.right - innerPad - heroIconSize * 0.54f
        WeatherCanvasRenderer.drawWeatherGlyph(
            canvas = canvas,
            cx = heroIconCx,
            cy = heroCy,
            r = heroIconSize * 0.52f,
            wmoCode = wmoCode,
            isDay = isDay,
            themeStyle = themeStyle,
            isDark = isDark,
            palette = palette,
            animT = animT,
            density = d,
            iconFillPaint = iconFillPaint,
            iconStrokePaint = iconStrokePaint,
            arcRect = arcRect,
            shapePath = shapePath,
            forceLightOnDarkBg = forceLightOnDarkBg,
        )

        val heroTextMaxW =
            (heroIconCx - heroIconSize * 0.58f - (cardRect.left + innerPad)).coerceAtLeast(40f * d)
        val cleanTemp = tempText.removeSuffix("C").removeSuffix("F")
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = (heroH * 0.44f).coerceIn(22f * d, 38f * d)
            color = primaryTextColor
        }
        val condPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
            textSize = (heroH * 0.20f).coerceIn(11f * d, 15f * d)
            color = primaryTextColor
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
            textSize = (heroH * 0.17f).coerceIn(10f * d, 12.5f * d)
            color = secondaryTextColor
        }

        val metaString = buildMetaSummary(hasCity, highTemp, lowTemp, humidity, feelsLike)
        val tempFm = tempPaint.fontMetrics
        val condFm = condPaint.fontMetrics
        val metaFm = metaPaint.fontMetrics
        val tempLineH = tempFm.descent - tempFm.ascent
        val condLineH = condFm.descent - condFm.ascent
        val metaLineH = if (metaString.isNotEmpty()) metaFm.descent - metaFm.ascent else 0f
        val blockH = tempLineH + condLineH + metaLineH
        val blockTop = (heroCy - blockH / 2f).coerceAtLeast(heroTop)

        canvas.drawText(cleanTemp, cardRect.left + innerPad, blockTop - tempFm.ascent, tempPaint)
        val fittedCond = fitText(
            if (isRefreshing) context.getString(R.string.weather_widget_updating) else conditionLabel,
            condPaint,
            heroTextMaxW,
        )
        canvas.drawText(fittedCond, cardRect.left + innerPad, blockTop + tempLineH - condFm.ascent, condPaint)
        if (metaString.isNotEmpty()) {
            val fittedMeta = fitText(metaString, metaPaint, heroTextMaxW)
            canvas.drawText(
                fittedMeta,
                cardRect.left + innerPad,
                blockTop + tempLineH + condLineH - metaFm.ascent,
                metaPaint,
            )
        }

        // 4. Forecast columns
        drawForecastStrip(
            canvas = canvas,
            rect = forecastCardRect,
            forecast = forecast,
            wmoCode = wmoCode,
            highTemp = highTemp,
            lowTemp = lowTemp,
            themeStyle = themeStyle,
            isDark = isDark,
            palette = palette,
            primaryText = primaryTextColor,
            secondaryText = secondaryTextColor,
            forceLightOnDarkBg = forceLightOnDarkBg,
            density = d,
            iconFillPaint = iconFillPaint,
            iconStrokePaint = iconStrokePaint,
            arcRect = arcRect,
            shapePath = shapePath,
        )

        canvas.restore()
        return bitmap
    }

    private fun buildMetaSummary(
        hasCity: Boolean,
        highTemp: String,
        lowTemp: String,
        humidity: String,
        feelsLike: String,
    ): String {
        if (!hasCity) return ""
        val parts = ArrayList<String>(2)
        if (highTemp.isNotEmpty() && lowTemp.isNotEmpty()) {
            parts.add("H:$highTemp L:$lowTemp")
        }
        if (humidity.isNotEmpty()) {
            parts.add(humidity)
        } else if (feelsLike.isNotEmpty()) {
            parts.add("Feels $feelsLike")
        }
        return parts.joinToString(" • ")
    }

    private fun drawForecastStrip(
        canvas: Canvas,
        rect: RectF,
        forecast: List<WeatherFormatter.ForecastDay>,
        wmoCode: Int,
        highTemp: String,
        lowTemp: String,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        primaryText: Int,
        secondaryText: Int,
        forceLightOnDarkBg: Boolean,
        density: Float,
        iconFillPaint: Paint,
        iconStrokePaint: Paint,
        arcRect: RectF,
        shapePath: Path,
    ) {
        val days = if (forecast.isNotEmpty()) {
            forecast
        } else {
            listOf(
                WeatherFormatter.ForecastDay("Today", wmoCode, highTemp.ifEmpty { "--°" }, lowTemp.ifEmpty { "--°" }),
                WeatherFormatter.ForecastDay("--", 0, "--°", "--°"),
                WeatherFormatter.ForecastDay("--", 2, "--°", "--°"),
            )
        }
        val maxCols = if (rect.width() >= 195f * density) 4 else 3
        val cols = min(days.size, maxCols)
        val colW = rect.width() / cols

        val forecastDayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            textSize = (rect.height() * 0.21f).coerceIn(9f * density, 11.5f * density)
            color = secondaryText
        }
        val forecastTempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = (rect.height() * 0.23f).coerceIn(9.5f * density, 12.5f * density)
            color = primaryText
        }

        val dayFm = forecastDayPaint.fontMetrics
        val tempFm = forecastTempPaint.fontMetrics

        for (i in 0 until cols) {
            val day = days[i]
            val cx = rect.left + colW * (i + 0.5f)
            val topY = rect.top + 4f * density
            canvas.drawText(day.dayLabel, cx, topY - dayFm.ascent, forecastDayPaint)

            val iconCy = rect.centerY() + 1f * density
            val iconR = (rect.height() * 0.145f).coerceIn(5.5f * density, 8.5f * density)
            WeatherCanvasRenderer.drawWeatherGlyph(
                canvas = canvas,
                cx = cx,
                cy = iconCy,
                r = iconR,
                wmoCode = day.wmoCode,
                isDay = true,
                themeStyle = themeStyle,
                isDark = isDark,
                palette = palette,
                animT = 1f,
                density = density,
                iconFillPaint = iconFillPaint,
                iconStrokePaint = iconStrokePaint,
                arcRect = arcRect,
                shapePath = shapePath,
                forceLightOnDarkBg = forceLightOnDarkBg,
            )

            val tempLine = "${day.highTemp}/${day.lowTemp}"
            val tempBaseY = rect.bottom - 4f * density - tempFm.descent
            canvas.drawText(tempLine, cx, tempBaseY, forecastTempPaint)
        }
    }

    private fun resolveBackgroundColors(
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        wmoCode: Int,
        isDay: Boolean,
    ): Triple<Int, Int, Int> {
        if (palette != null) {
            val top = ColorUtils.blendARGB(palette.surface, palette.primaryContainer, if (isDark) 0.38f else 0.45f)
            return Triple(top, palette.surface, palette.primary)
        }
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (isDark) {
                Triple(Color.rgb(28, 30, 36), Color.rgb(20, 21, 25), Color.rgb(180, 188, 204))
            } else {
                Triple(Color.rgb(246, 247, 249), Color.rgb(235, 237, 242), Color.rgb(120, 130, 148))
            }
        }
        return when (wmoCode) {
            0, 1 -> if (isDay) {
                Triple(Color.rgb(24, 96, 198), Color.rgb(45, 134, 224), Color.rgb(255, 210, 92))
            } else {
                Triple(Color.rgb(16, 25, 58), Color.rgb(30, 44, 92), Color.rgb(138, 180, 255))
            }
            2, 3, 45, 48 -> if (isDay) {
                Triple(Color.rgb(68, 92, 126), Color.rgb(92, 118, 152), Color.rgb(222, 232, 246))
            } else {
                Triple(Color.rgb(26, 34, 52), Color.rgb(42, 54, 78), Color.rgb(152, 174, 210))
            }
            95, 96, 99 -> Triple(Color.rgb(32, 34, 62), Color.rgb(52, 46, 86), Color.rgb(255, 213, 92))
            else -> Triple(Color.rgb(24, 56, 108), Color.rgb(38, 80, 140), Color.rgb(112, 192, 255))
        }
    }

    private fun drawLocationPin(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        iconFillPaint: Paint,
        pinPath: Path,
    ) {
        iconFillPaint.color = color
        pinPath.reset()
        pinPath.moveTo(cx, cy + r)
        pinPath.quadTo(cx - r * 0.9f, cy + r * 0.1f, cx - r * 0.72f, cy - r * 0.35f)
        pinPath.cubicTo(
            cx - r * 0.55f, cy - r * 1.05f,
            cx + r * 0.55f, cy - r * 1.05f,
            cx + r * 0.72f, cy - r * 0.35f,
        )
        pinPath.quadTo(cx + r * 0.9f, cy + r * 0.1f, cx, cy + r)
        pinPath.close()
        canvas.drawPath(pinPath, iconFillPaint)
    }

    private fun drawRefreshGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        angleDeg: Float,
        density: Float,
        iconFillPaint: Paint,
        iconStrokePaint: Paint,
        arcRect: RectF,
        shapePath: Path,
    ) {
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        iconStrokePaint.color = color
        iconStrokePaint.strokeWidth = 1.6f * density
        arcRect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(arcRect, 45f, 270f, false, iconStrokePaint)

        val rad = Math.toRadians(-45.0)
        val rx = cos(rad).toFloat()
        val ry = sin(rad).toFloat()
        val tx = -ry
        val ty = rx
        val ax = cx + r * rx
        val ay = cy + r * ry
        val tipLen = r * 0.34f
        val backLen = r * 0.22f
        val wing = r * 0.34f
        shapePath.reset()
        shapePath.moveTo(ax + tx * tipLen, ay + ty * tipLen)
        shapePath.lineTo(ax - tx * backLen + rx * wing, ay - ty * backLen + ry * wing)
        shapePath.lineTo(ax - tx * backLen - rx * wing, ay - ty * backLen - ry * wing)
        shapePath.close()
        iconFillPaint.color = color
        canvas.drawPath(shapePath, iconFillPaint)
        canvas.restore()
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "..."
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end <= 1) text.take(1) + ellipsis else text.substring(0, end) + ellipsis
    }
}
