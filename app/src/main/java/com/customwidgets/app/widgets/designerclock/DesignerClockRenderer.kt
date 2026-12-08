package com.customwidgets.app.widgets.designerclock

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.customwidgets.app.R
import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.WidgetCanvasUtils
import com.customwidgets.app.widgets.WidgetSizeUtils
import com.customwidgets.app.widgets.WidgetThemeStyle
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders the unified Designer Clock widget across Digital, Analog, and World Clock modes,
 * Circular and Square shapes, dynamic size variations (1x1/2x1/4x1/2x2/4x2/4x3),
 * 10 typography styles, toggleable metadata, and Color / Monochrome / pure Material You 3
 * Expressive styling with adjustable background opacity.
 */
object DesignerClockRenderer {

    private data class FormatPatterns(
        val time12: String,
        val time24: String,
        val showAmPm: Boolean,
        val amPm12: String,
        val amPm24: String,
        val datePattern: String?,
        val combined12: String?,
        val combined24: String?,
    )

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        widgetId: Int,
        options: Bundle?,
    ): RemoteViews {
        val mode = WidgetPrefs.getDesignerClockMode(context, widgetId)
        val isCircle = WidgetPrefs.getDesignerClockShape(context, widgetId) == WidgetPrefs.SHAPE_CIRCLE
        val layoutStyle = WidgetPrefs.getDesignerClockLayoutStyle(context, widgetId)
        val font = DesignerClockCatalog.DesignerClockFont.fromId(
            WidgetPrefs.getDesignerClockFont(context, widgetId),
        )
        val timeFormat = WidgetPrefs.getDesignerClockTimeFormat(context, widgetId)
        val showAmPm = WidgetPrefs.isDesignerClockShowAmPm(context, widgetId)
        val showDay = WidgetPrefs.isDesignerClockShowDay(context, widgetId)
        val showMonth = WidgetPrefs.isDesignerClockShowMonth(context, widgetId)
        val showSeconds = WidgetPrefs.isDesignerClockShowSeconds(context, widgetId)
        val showCity = WidgetPrefs.isDesignerClockShowCity(context, widgetId)
        val bgOpacityPct = WidgetPrefs.getDesignerClockBgOpacityPct(context, widgetId)
        val worldCities = WidgetPrefs.getDesignerClockWorldCities(context, widgetId)
        val circleZone = WidgetPrefs.getDesignerClockCircleZone(context, widgetId)

        val (boxW, boxH) = WidgetSizeUtils.resolveBoxDp(context, options, 180f, 180f)
        val isHorizontalDigital = !isCircle && (
            layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT ||
                (layoutStyle == WidgetPrefs.DC_LAYOUT_AUTO && (boxH < 88f || boxW >= boxH * 1.55f))
            )
        val isWideAnalog = !isCircle && (
            layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT ||
                (layoutStyle == WidgetPrefs.DC_LAYOUT_AUTO && (boxH < 88f || boxW >= boxH * 1.38f))
            )
        val isWideWorld = !isCircle && (
            layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT ||
                (layoutStyle == WidgetPrefs.DC_LAYOUT_AUTO && (boxH < 96f || boxW >= boxH * 1.55f))
            )

        val maxPixels = if (mode == WidgetPrefs.DC_MODE_ANALOG) 210_000 else 280_000
        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxW,
            boxHeightDp = boxH,
            minWidthDp = 56f,
            minHeightDp = 44f,
            maxDimPx = 900,
            maxPixels = maxPixels,
        )

        val surface = WidgetCanvasUtils.resolveSurfaceColors(
            context = context,
            themeStyle = themeStyle,
            widgetId = widgetId,
            allowLiquidGlass = false,
            explicitOpacityPct = bgOpacityPct,
        )
        val accent = resolvePrimaryAccent(themeStyle, surface)

        val backdropBmp = renderBackdropBitmap(
            context = context,
            widthPx = bounds.widthPx,
            heightPx = bounds.heightPx,
            boxH = boxH,
            d = bounds.density,
            mode = mode,
            isCircle = isCircle,
            isWideWorld = isWideWorld,
            themeStyle = themeStyle,
            surface = surface,
            accent = accent,
            worldCount = worldCities.size.coerceIn(1, 4),
            fallbackAnalog = mode == WidgetPrefs.DC_MODE_ANALOG && Build.VERSION.SDK_INT < Build.VERSION_CODES.S,
            font = font,
            circleZone = circleZone,
        )

        val patterns = resolvePatterns(timeFormat, showAmPm, showDay, showMonth)
        val rv = when (mode) {
            WidgetPrefs.DC_MODE_ANALOG -> renderAnalogLayout(
                context = context,
                font = font,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                isWideAnalog = isWideAnalog,
                boxW = boxW,
                boxH = boxH,
                showSeconds = showSeconds,
                showCity = showCity,
                patterns = patterns,
            )

            WidgetPrefs.DC_MODE_WORLD -> renderWorldLayout(
                context = context,
                font = font,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                isCircle = isCircle,
                isWideWorld = isWideWorld,
                boxW = boxW,
                boxH = boxH,
                showSeconds = showSeconds,
                showCity = showCity,
                worldCities = worldCities,
                circleZone = circleZone,
                patterns = patterns,
            )

            else -> renderDigitalLayout(
                context = context,
                font = font,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                isCircle = isCircle,
                isHorizontal = isHorizontalDigital,
                boxW = boxW,
                boxH = boxH,
                showSeconds = showSeconds,
                showCity = showCity,
                patterns = patterns,
            )
        }

        rv.setImageViewBitmap(R.id.dc_backdrop_image, backdropBmp)
        rv.setOnClickPendingIntent(R.id.dc_root, createClockPendingIntent(context))
        return rv
    }

    private fun resolvePatterns(
        timeFormat: Int,
        showAmPm: Boolean,
        showDay: Boolean,
        showMonth: Boolean,
    ): FormatPatterns {
        val (t12, t24) = when (timeFormat) {
            WidgetPrefs.DC_TIME_FORMAT_12H -> "h:mm" to "h:mm"
            WidgetPrefs.DC_TIME_FORMAT_24H -> "HH:mm" to "HH:mm"
            else -> "h:mm" to "HH:mm"
        }
        val activeAmPm = showAmPm && timeFormat != WidgetPrefs.DC_TIME_FORMAT_24H
        val (ap12, ap24) = when {
            !activeAmPm -> "" to ""
            timeFormat == WidgetPrefs.DC_TIME_FORMAT_12H -> "a" to "a"
            else -> "a" to ""
        }
        val dateCore = when {
            showDay && showMonth -> "EEE, d MMM"
            showDay -> "EEEE"
            showMonth -> "d MMM"
            else -> null
        }
        val compactDateCore = when {
            showDay && showMonth -> "EEE d MMM"
            showDay -> "EEEE"
            showMonth -> "d MMM"
            else -> null
        }
        val comb12 = when {
            compactDateCore != null && ap12.isNotEmpty() -> "$compactDateCore • a"
            compactDateCore != null -> compactDateCore
            ap12.isNotEmpty() -> "a"
            else -> null
        }
        val comb24 = when {
            compactDateCore != null && ap24.isNotEmpty() -> "$compactDateCore • a"
            compactDateCore != null -> compactDateCore
            else -> null
        }
        return FormatPatterns(
            time12 = t12,
            time24 = t24,
            showAmPm = activeAmPm,
            amPm12 = ap12,
            amPm24 = ap24,
            datePattern = dateCore,
            combined12 = comb12,
            combined24 = comb24,
        )
    }

    private fun renderBackdropBitmap(
        context: Context,
        widthPx: Int,
        heightPx: Int,
        boxH: Float,
        d: Float,
        mode: Int,
        isCircle: Boolean,
        isWideWorld: Boolean,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        worldCount: Int,
        fallbackAnalog: Boolean,
        font: DesignerClockCatalog.DesignerClockFont,
        circleZone: String,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val scratch = WidgetCanvasUtils.scratch()
        val w = widthPx.toFloat()
        val h = heightPx.toFloat()
        val pad = 4f * d
        val hasVisibleSurface = Color.alpha(surface.surface) > 2

        if (isCircle) {
            val minSide = min(w, h)
            val cx = w / 2f
            val cy = h / 2f
            val r = (minSide / 2f - pad).coerceAtLeast(10f * d)
            val palette = surface.palette
            val m3Base = if (palette != null && hasVisibleSurface) {
                ColorUtils.setAlphaComponent(palette.surfaceContainer, Color.alpha(surface.surface))
            } else {
                surface.surface
            }

            if (palette != null && mode == WidgetPrefs.DC_MODE_ANALOG) {
                if (hasVisibleSurface) {
                    WidgetCanvasUtils.drawExpressiveScallop(
                        canvas = canvas,
                        cx = cx,
                        cy = cy,
                        baseRadius = r * 0.94f,
                        fillColor = m3Base,
                        lobes = 12,
                        amplitudeRatio = 0.044f,
                        rotationDeg = -15f,
                        scratch = scratch,
                    )
                    if (Color.alpha(surface.outline) > 0) {
                        scratch.strokePaint.strokeWidth = 1f * d
                        scratch.strokePaint.color = surface.outline
                        canvas.drawCircle(cx, cy, r * 0.82f, scratch.strokePaint)
                    }
                }
            } else {
                val circleColors = if (palette != null) surface.copy(surface = m3Base) else surface
                WidgetCanvasUtils.drawCircleSurface(canvas, cx, cy, r, circleColors, d, scratch)
                if (hasVisibleSurface && palette != null && mode == WidgetPrefs.DC_MODE_DIGITAL) {
                    scratch.strokePaint.shader = null
                    scratch.strokePaint.strokeWidth = 1.5f * d
                    scratch.strokePaint.color = ColorUtils.setAlphaComponent(
                        palette.primaryContainer,
                        (Color.alpha(m3Base) * 0.72f).roundToInt(),
                    )
                    canvas.drawCircle(cx, cy, r * 0.88f, scratch.strokePaint)
                } else if (hasVisibleSurface && mode == WidgetPrefs.DC_MODE_WORLD) {
                    scratch.strokePaint.shader = null
                    scratch.strokePaint.strokeWidth = 1.2f * d
                    scratch.strokePaint.color = ColorUtils.setAlphaComponent(
                        accent,
                        (Color.alpha(m3Base) * 0.45f).roundToInt(),
                    )
                    canvas.drawCircle(cx, cy, r * 0.89f, scratch.strokePaint)
                }
            }

            if (fallbackAnalog) {
                drawDialToCanvas(context, canvas, cx, cy, r * 0.84f, d, themeStyle, surface, accent, font, scratch)
                drawStaticAnalogHands(canvas, cx, cy, r * 0.80f, d, accent, surface, circleZone, scratch)
            }
            return bmp
        }

        // Square / Capsule / Strip / Hero Card
        val cardRect = RectF(pad, pad, w - pad, h - pad)
        val palette = surface.palette
        val effectiveSurface = if (palette != null && hasVisibleSurface) {
            surface.copy(surface = ColorUtils.setAlphaComponent(palette.surfaceContainer, Color.alpha(surface.surface)))
        } else {
            surface
        }
        val isStrip = boxH < 78f
        val corner = if (isStrip) {
            min(cardRect.width(), cardRect.height()) * 0.44f
        } else {
            min(cardRect.width(), cardRect.height()) * 0.16f
        }
        WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, corner, effectiveSurface, d, scratch)

        if (mode == WidgetPrefs.DC_MODE_WORLD && hasVisibleSurface && surface.surfaceAlphaRatio > 0.08f) {
            val contentPad = if (isWideWorld) 10f * d else 12f * d
            val innerLeft = contentPad
            val innerRight = w - contentPad
            val innerTop = contentPad
            val innerBottom = h - contentPad
            val gap = 2.5f * d
            val cardAlphaScale = surface.surfaceAlphaRatio

            if (isWideWorld) {
                val colW = (innerRight - innerLeft) / worldCount.toFloat()
                val colCorner = min(14f * d, min(colW, innerBottom - innerTop) * 0.24f)
                for (i in 0 until worldCount) {
                    val cLeft = innerLeft + i * colW + gap
                    val cRight = innerLeft + (i + 1) * colW - gap
                    if (cRight > cLeft + 4f * d) {
                        scratch.fillPaint.shader = null
                        scratch.fillPaint.color = resolveWorldSlotColor(i, palette, surface, cardAlphaScale)
                        val pill = scratch.rectA.apply { set(cLeft, innerTop, cRight, innerBottom) }
                        canvas.drawRoundRect(pill, colCorner, colCorner, scratch.fillPaint)
                    }
                }
            } else {
                val rowH = (innerBottom - innerTop) / worldCount.toFloat()
                val rowCorner = min(14f * d, rowH * 0.34f)
                for (i in 0 until worldCount) {
                    val rTop = innerTop + i * rowH + gap
                    val rBot = innerTop + (i + 1) * rowH - gap
                    if (rBot > rTop + 4f * d) {
                        scratch.fillPaint.shader = null
                        scratch.fillPaint.color = resolveWorldSlotColor(i, palette, surface, cardAlphaScale)
                        val pill = scratch.rectA.apply { set(innerLeft, rTop, innerRight, rBot) }
                        canvas.drawRoundRect(pill, rowCorner, rowCorner, scratch.fillPaint)
                    }
                }
            }
        }

        if (fallbackAnalog) {
            val side = min(cardRect.width(), cardRect.height()) * 0.42f
            drawDialToCanvas(context, canvas, cardRect.centerX(), cardRect.centerY(), side, d, themeStyle, surface, accent, font, scratch)
            drawStaticAnalogHands(canvas, cardRect.centerX(), cardRect.centerY(), side * 0.94f, d, accent, surface, circleZone, scratch)
        }
        return bmp
    }

    private fun resolveWorldSlotColor(
        index: Int,
        palette: com.customwidgets.app.widgets.WidgetMaterialYouPalette?,
        surface: WidgetCanvasUtils.SurfaceColors,
        alphaScale: Float,
    ): Int {
        if (palette == null) return surface.surfaceVariant
        val baseToken = when (index) {
            0 -> palette.primaryContainer
            1 -> palette.surfaceVariant
            2 -> palette.secondaryContainer
            else -> palette.tertiaryContainer
        }
        return ColorUtils.setAlphaComponent(
            baseToken,
            (235f * alphaScale).roundToInt().coerceIn(22, 245),
        )
    }

    private fun renderDigitalLayout(
        context: Context,
        font: DesignerClockCatalog.DesignerClockFont,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        isCircle: Boolean,
        isHorizontal: Boolean,
        boxW: Float,
        boxH: Float,
        showSeconds: Boolean,
        showCity: Boolean,
        patterns: FormatPatterns,
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, font.digitalLayoutRes)
        val badgeColor = resolveBadgeColor(themeStyle, surface, accent)
        val minBox = min(boxW, boxH)
        val cityText = DesignerClockCatalog.resolveCityLabel(DesignerClockCatalog.LOCAL_ZONE_KEY).uppercase()

        if (isHorizontal) {
            rv.setViewVisibility(R.id.dc_dig_stacked, View.GONE)
            rv.setViewVisibility(R.id.dc_dig_horizontal, View.VISIBLE)

            val padH = dpToPx(context, (minBox * 0.14f).coerceIn(10f, 18f))
            val padV = dpToPx(context, (minBox * 0.08f).coerceIn(4f, 12f))
            rv.setViewPadding(R.id.dc_dig_horizontal, padH, padV, padH, padV)

            val hasRightInfo = showCity || patterns.datePattern != null
            val maxTimeFromH = (minBox * (if (boxH < 72f) 0.44f else 0.38f)).coerceIn(22f, 52f)
            val maxTimeFromW = if (hasRightInfo) boxW * 0.155f else boxW * 0.24f
            val baseTimeSp = min(maxTimeFromH, maxTimeFromW).coerceIn(20f, 52f) * font.digitalScale
            val secSp = (baseTimeSp * 0.34f).coerceIn(9.5f, 17f)
            val amPmSp = (baseTimeSp * 0.24f).coerceIn(8.5f, 13f)
            val citySp = (minBox * 0.105f).coerceIn(9f, 12.5f)
            val dateSp = (minBox * 0.125f).coerceIn(10f, 15f)

            rv.setTextViewTextSize(R.id.dc_h_time, TypedValue.COMPLEX_UNIT_SP, baseTimeSp)
            rv.setTextViewTextSize(R.id.dc_h_seconds, TypedValue.COMPLEX_UNIT_SP, secSp)
            rv.setTextViewTextSize(R.id.dc_h_ampm, TypedValue.COMPLEX_UNIT_SP, amPmSp)
            rv.setTextViewTextSize(R.id.dc_h_city, TypedValue.COMPLEX_UNIT_SP, citySp)
            rv.setTextViewTextSize(R.id.dc_h_date, TypedValue.COMPLEX_UNIT_SP, dateSp)

            rv.setCharSequence(R.id.dc_h_time, "setFormat12Hour", patterns.time12)
            rv.setCharSequence(R.id.dc_h_time, "setFormat24Hour", patterns.time24)
            rv.setTextColor(R.id.dc_h_time, surface.primaryText)

            val showSuffix = showSeconds || patterns.showAmPm
            rv.setViewVisibility(R.id.dc_h_suffix_col, if (showSuffix) View.VISIBLE else View.GONE)
            if (showSeconds) {
                rv.setViewVisibility(R.id.dc_h_seconds, View.VISIBLE)
                rv.setCharSequence(R.id.dc_h_seconds, "setFormat12Hour", ":ss")
                rv.setCharSequence(R.id.dc_h_seconds, "setFormat24Hour", ":ss")
                rv.setTextColor(R.id.dc_h_seconds, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_h_seconds, View.GONE)
            }
            if (patterns.showAmPm) {
                rv.setViewVisibility(R.id.dc_h_ampm, View.VISIBLE)
                rv.setCharSequence(R.id.dc_h_ampm, "setFormat12Hour", patterns.amPm12)
                rv.setCharSequence(R.id.dc_h_ampm, "setFormat24Hour", patterns.amPm24)
                rv.setTextColor(R.id.dc_h_ampm, badgeColor)
            } else {
                rv.setViewVisibility(R.id.dc_h_ampm, View.GONE)
            }

            rv.setViewVisibility(R.id.dc_h_meta_col, if (hasRightInfo) View.VISIBLE else View.GONE)
            if (showCity) {
                rv.setViewVisibility(R.id.dc_h_city, View.VISIBLE)
                rv.setTextViewText(R.id.dc_h_city, cityText)
                rv.setTextColor(R.id.dc_h_city, badgeColor)
            } else {
                rv.setViewVisibility(R.id.dc_h_city, View.GONE)
            }
            if (patterns.datePattern != null) {
                rv.setViewVisibility(R.id.dc_h_date, View.VISIBLE)
                rv.setCharSequence(R.id.dc_h_date, "setFormat12Hour", patterns.datePattern)
                rv.setCharSequence(R.id.dc_h_date, "setFormat24Hour", patterns.datePattern)
                rv.setTextColor(R.id.dc_h_date, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_h_date, View.GONE)
            }
            return rv
        }

        // Stacked Centered / Hero Square or Circle Digital
        rv.setViewVisibility(R.id.dc_dig_horizontal, View.GONE)
        rv.setViewVisibility(R.id.dc_dig_stacked, View.VISIBLE)

        val padDp = if (isCircle) {
            (minBox * 0.15f).coerceIn(10f, 34f)
        } else {
            (minBox * 0.08f).coerceIn(8f, 20f)
        }
        val padPx = dpToPx(context, padDp)
        rv.setViewPadding(R.id.dc_dig_stacked, padPx, padPx, padPx, padPx)

        val baseTimeSp = when {
            isCircle && showSeconds -> (minBox * 0.21f).coerceIn(16f, 46f)
            isCircle -> (minBox * 0.255f).coerceIn(18f, 54f)
            showSeconds -> (minBox * 0.225f).coerceIn(18f, 52f)
            else -> (minBox * 0.275f).coerceIn(22f, 64f)
        } * font.digitalScale
        val secSp = (baseTimeSp * 0.34f).coerceIn(9.5f, 18f)
        val amPmSp = (baseTimeSp * 0.24f).coerceIn(8.5f, 14f)
        val dateSp = (minBox * 0.075f).coerceIn(9.5f, 16f)
        val citySp = (minBox * 0.064f).coerceIn(8.5f, 13.5f)

        rv.setTextViewTextSize(R.id.dc_time, TypedValue.COMPLEX_UNIT_SP, baseTimeSp)
        rv.setTextViewTextSize(R.id.dc_seconds, TypedValue.COMPLEX_UNIT_SP, secSp)
        rv.setTextViewTextSize(R.id.dc_ampm, TypedValue.COMPLEX_UNIT_SP, amPmSp)
        rv.setTextViewTextSize(R.id.dc_date, TypedValue.COMPLEX_UNIT_SP, dateSp)
        rv.setTextViewTextSize(R.id.dc_city_badge, TypedValue.COMPLEX_UNIT_SP, citySp)

        rv.setCharSequence(R.id.dc_time, "setFormat12Hour", patterns.time12)
        rv.setCharSequence(R.id.dc_time, "setFormat24Hour", patterns.time24)
        rv.setTextColor(R.id.dc_time, surface.primaryText)

        if (showCity && minBox >= 74f) {
            rv.setViewVisibility(R.id.dc_city_badge, View.VISIBLE)
            rv.setTextViewText(R.id.dc_city_badge, cityText)
            rv.setTextColor(R.id.dc_city_badge, badgeColor)
        } else {
            rv.setViewVisibility(R.id.dc_city_badge, View.GONE)
        }

        val showSuffix = showSeconds || patterns.showAmPm
        rv.setViewVisibility(R.id.dc_time_suffix_col, if (showSuffix) View.VISIBLE else View.GONE)
        if (showSeconds) {
            rv.setViewVisibility(R.id.dc_seconds, View.VISIBLE)
            rv.setCharSequence(R.id.dc_seconds, "setFormat12Hour", ":ss")
            rv.setCharSequence(R.id.dc_seconds, "setFormat24Hour", ":ss")
            rv.setTextColor(R.id.dc_seconds, surface.secondaryText)
        } else {
            rv.setViewVisibility(R.id.dc_seconds, View.GONE)
        }
        if (patterns.showAmPm) {
            rv.setViewVisibility(R.id.dc_ampm, View.VISIBLE)
            rv.setCharSequence(R.id.dc_ampm, "setFormat12Hour", patterns.amPm12)
            rv.setCharSequence(R.id.dc_ampm, "setFormat24Hour", patterns.amPm24)
            rv.setTextColor(R.id.dc_ampm, badgeColor)
        } else {
            rv.setViewVisibility(R.id.dc_ampm, View.GONE)
        }

        if (patterns.datePattern != null && minBox >= 70f) {
            rv.setViewVisibility(R.id.dc_date, View.VISIBLE)
            rv.setCharSequence(R.id.dc_date, "setFormat12Hour", patterns.datePattern)
            rv.setCharSequence(R.id.dc_date, "setFormat24Hour", patterns.datePattern)
            rv.setTextColor(R.id.dc_date, surface.secondaryText)
        } else {
            rv.setViewVisibility(R.id.dc_date, View.GONE)
        }
        return rv
    }

    private fun renderAnalogLayout(
        context: Context,
        font: DesignerClockCatalog.DesignerClockFont,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        isWideAnalog: Boolean,
        boxW: Float,
        boxH: Float,
        showSeconds: Boolean,
        showCity: Boolean,
        patterns: FormatPatterns,
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, font.analogLayoutRes)
        val badgeColor = resolveBadgeColor(themeStyle, surface, accent)
        val cityText = DesignerClockCatalog.resolveCityLabel(DesignerClockCatalog.LOCAL_ZONE_KEY).uppercase()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dialBitmap = renderDialBitmap(context, themeStyle, surface, accent, font)
            val dialIcon = Icon.createWithBitmap(dialBitmap)
            val isM3 = themeStyle == WidgetThemeStyle.MATERIAL_YOU
            val hourRes = if (isM3) R.drawable.dc_hand_hour_m3 else R.drawable.dc_hand_hour_designer
            val minRes = if (isM3) R.drawable.dc_hand_minute_m3 else R.drawable.dc_hand_minute_designer
            val secRes = if (showSeconds) {
                if (isM3) R.drawable.dc_hand_second_m3 else R.drawable.dc_hand_second_designer
            } else {
                R.drawable.dc_empty_hand
            }

            val hourColor = if (isM3 && !surface.isTranslucent) surface.palette!!.primary else surface.primaryText
            val minColor = if (isM3 && !surface.isTranslucent) surface.palette!!.secondary else surface.secondaryText
            val secColor = if (isM3 && !surface.isTranslucent) surface.palette!!.tertiary else accent

            val hourIcon = Icon.createWithResource(context, hourRes).apply { setTint(hourColor) }
            val minIcon = Icon.createWithResource(context, minRes).apply { setTint(minColor) }
            val secIcon = Icon.createWithResource(context, secRes).apply {
                if (showSeconds) setTint(secColor)
            }

            val targetClockId = if (isWideAnalog) R.id.dc_analog_clock_wide else R.id.dc_analog_clock_compact
            rv.setViewVisibility(targetClockId, View.VISIBLE)
            rv.setIcon(targetClockId, "setDial", dialIcon)
            rv.setIcon(targetClockId, "setHourHand", hourIcon)
            rv.setIcon(targetClockId, "setMinuteHand", minIcon)
            rv.setIcon(targetClockId, "setSecondHand", secIcon)
        } else {
            rv.setViewVisibility(R.id.dc_analog_clock_compact, View.GONE)
            rv.setViewVisibility(R.id.dc_analog_clock_wide, View.GONE)
        }

        if (isWideAnalog) {
            rv.setViewVisibility(R.id.dc_analog_compact_box, View.GONE)
            rv.setViewVisibility(R.id.dc_analog_wide_box, View.VISIBLE)

            if (showCity) {
                rv.setViewVisibility(R.id.dc_analog_wide_city, View.VISIBLE)
                rv.setTextViewText(R.id.dc_analog_wide_city, cityText)
                rv.setTextColor(R.id.dc_analog_wide_city, badgeColor)
                rv.setTextViewTextSize(R.id.dc_analog_wide_city, TypedValue.COMPLEX_UNIT_SP, (min(boxW, boxH) * 0.095f).coerceIn(9.5f, 12.5f))
            } else {
                rv.setViewVisibility(R.id.dc_analog_wide_city, View.GONE)
            }

            val dayShown = patterns.datePattern != null && patterns.datePattern.contains("EEE")
            if (dayShown) {
                rv.setViewVisibility(R.id.dc_analog_wide_day, View.VISIBLE)
                rv.setCharSequence(R.id.dc_analog_wide_day, "setFormat12Hour", "EEEE")
                rv.setCharSequence(R.id.dc_analog_wide_day, "setFormat24Hour", "EEEE")
                rv.setTextColor(R.id.dc_analog_wide_day, surface.primaryText)
                rv.setTextViewTextSize(R.id.dc_analog_wide_day, TypedValue.COMPLEX_UNIT_SP, (min(boxW, boxH) * 0.135f).coerceIn(12f, 20f))
            } else {
                rv.setViewVisibility(R.id.dc_analog_wide_day, View.GONE)
            }

            val dateSubPattern12 = when {
                patterns.datePattern?.contains("MMM") == true && patterns.amPm12.isNotEmpty() -> "d MMM • a"
                patterns.datePattern?.contains("MMM") == true -> "d MMM"
                patterns.amPm12.isNotEmpty() -> "a"
                else -> null
            }
            val dateSubPattern24 = when {
                patterns.datePattern?.contains("MMM") == true && patterns.amPm24.isNotEmpty() -> "d MMM • a"
                patterns.datePattern?.contains("MMM") == true -> "d MMM"
                patterns.amPm24.isNotEmpty() -> "a"
                else -> null
            }
            if (dateSubPattern12 != null) {
                rv.setViewVisibility(R.id.dc_analog_wide_date, View.VISIBLE)
                rv.setCharSequence(R.id.dc_analog_wide_date, "setFormat12Hour", dateSubPattern12)
                rv.setCharSequence(R.id.dc_analog_wide_date, "setFormat24Hour", dateSubPattern24 ?: "")
                rv.setTextColor(R.id.dc_analog_wide_date, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_analog_wide_date, View.GONE)
            }
        } else {
            rv.setViewVisibility(R.id.dc_analog_compact_box, View.VISIBLE)
            rv.setViewVisibility(R.id.dc_analog_wide_box, View.GONE)

            val minBox = min(boxW, boxH)
            if (showCity && minBox >= 100f) {
                rv.setViewVisibility(R.id.dc_analog_city_top, View.VISIBLE)
                rv.setTextViewText(R.id.dc_analog_city_top, cityText)
                rv.setTextColor(R.id.dc_analog_city_top, badgeColor)
            } else {
                rv.setViewVisibility(R.id.dc_analog_city_top, View.GONE)
            }

            if (patterns.combined12 != null && minBox >= 92f) {
                rv.setViewVisibility(R.id.dc_analog_meta_bottom, View.VISIBLE)
                rv.setCharSequence(R.id.dc_analog_meta_bottom, "setFormat12Hour", patterns.combined12)
                rv.setCharSequence(R.id.dc_analog_meta_bottom, "setFormat24Hour", patterns.combined24 ?: "")
                rv.setTextColor(R.id.dc_analog_meta_bottom, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_analog_meta_bottom, View.GONE)
            }
        }
        return rv
    }

    private fun renderWorldLayout(
        context: Context,
        font: DesignerClockCatalog.DesignerClockFont,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        isCircle: Boolean,
        isWideWorld: Boolean,
        boxW: Float,
        boxH: Float,
        showSeconds: Boolean,
        showCity: Boolean,
        worldCities: List<String>,
        circleZone: String,
        patterns: FormatPatterns,
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, font.worldLayoutRes)
        val badgeColor = resolveBadgeColor(themeStyle, surface, accent)

        if (isCircle) {
            rv.setViewVisibility(R.id.dc_world_circle_box, View.VISIBLE)
            rv.setViewVisibility(R.id.dc_world_square_box, View.GONE)
            rv.setViewVisibility(R.id.dc_world_grid_box, View.GONE)

            val tzId = DesignerClockCatalog.resolveTimeZone(circleZone).id
            val minBox = min(boxW, boxH)
            val baseTimeSp = (if (showSeconds) minBox * 0.19f else minBox * 0.23f).coerceIn(17f, 44f) * font.worldScale
            rv.setTextViewTextSize(R.id.dc_wc_time, TypedValue.COMPLEX_UNIT_SP, baseTimeSp)
            rv.setTextViewTextSize(R.id.dc_wc_seconds, TypedValue.COMPLEX_UNIT_SP, (baseTimeSp * 0.34f).coerceIn(9f, 15f))
            rv.setTextViewTextSize(R.id.dc_wc_ampm, TypedValue.COMPLEX_UNIT_SP, (baseTimeSp * 0.26f).coerceIn(8f, 13f))

            if (showCity) {
                rv.setViewVisibility(R.id.dc_wc_city, View.VISIBLE)
                rv.setViewVisibility(R.id.dc_wc_diff, if (minBox >= 88f) View.VISIBLE else View.GONE)
                rv.setTextViewText(R.id.dc_wc_city, DesignerClockCatalog.resolveCityLabel(circleZone).uppercase())
                rv.setTextViewText(R.id.dc_wc_diff, DesignerClockCatalog.formatRelativeDiff(circleZone))
                rv.setTextColor(R.id.dc_wc_city, badgeColor)
                rv.setTextColor(R.id.dc_wc_diff, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_wc_city, View.GONE)
                rv.setViewVisibility(R.id.dc_wc_diff, View.GONE)
            }

            rv.setString(R.id.dc_wc_time, "setTimeZone", tzId)
            rv.setCharSequence(R.id.dc_wc_time, "setFormat12Hour", patterns.time12)
            rv.setCharSequence(R.id.dc_wc_time, "setFormat24Hour", patterns.time24)
            rv.setTextColor(R.id.dc_wc_time, surface.primaryText)

            val showSuffix = showSeconds || patterns.showAmPm
            rv.setViewVisibility(R.id.dc_wc_suffix_col, if (showSuffix) View.VISIBLE else View.GONE)
            if (showSeconds) {
                rv.setViewVisibility(R.id.dc_wc_seconds, View.VISIBLE)
                rv.setString(R.id.dc_wc_seconds, "setTimeZone", tzId)
                rv.setCharSequence(R.id.dc_wc_seconds, "setFormat12Hour", ":ss")
                rv.setCharSequence(R.id.dc_wc_seconds, "setFormat24Hour", ":ss")
                rv.setTextColor(R.id.dc_wc_seconds, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_wc_seconds, View.GONE)
            }
            if (patterns.showAmPm) {
                rv.setViewVisibility(R.id.dc_wc_ampm, View.VISIBLE)
                rv.setString(R.id.dc_wc_ampm, "setTimeZone", tzId)
                rv.setCharSequence(R.id.dc_wc_ampm, "setFormat12Hour", patterns.amPm12)
                rv.setCharSequence(R.id.dc_wc_ampm, "setFormat24Hour", patterns.amPm24)
                rv.setTextColor(R.id.dc_wc_ampm, badgeColor)
            } else {
                rv.setViewVisibility(R.id.dc_wc_ampm, View.GONE)
            }
            if (patterns.datePattern != null && minBox >= 80f) {
                rv.setViewVisibility(R.id.dc_wc_date, View.VISIBLE)
                rv.setString(R.id.dc_wc_date, "setTimeZone", tzId)
                rv.setCharSequence(R.id.dc_wc_date, "setFormat12Hour", patterns.datePattern)
                rv.setCharSequence(R.id.dc_wc_date, "setFormat24Hour", patterns.datePattern)
                rv.setTextColor(R.id.dc_wc_date, surface.secondaryText)
            } else {
                rv.setViewVisibility(R.id.dc_wc_date, View.GONE)
            }
            return rv
        }

        val count = worldCities.size.coerceIn(1, 4)
        val palette = surface.palette

        if (isWideWorld) {
            rv.setViewVisibility(R.id.dc_world_circle_box, View.GONE)
            rv.setViewVisibility(R.id.dc_world_square_box, View.GONE)
            rv.setViewVisibility(R.id.dc_world_grid_box, View.VISIBLE)

            val colIds = intArrayOf(R.id.dc_wg_col_0, R.id.dc_wg_col_1, R.id.dc_wg_col_2, R.id.dc_wg_col_3)
            val cityIds = intArrayOf(R.id.dc_wg_city_0, R.id.dc_wg_city_1, R.id.dc_wg_city_2, R.id.dc_wg_city_3)
            val timeIds = intArrayOf(R.id.dc_wg_time_0, R.id.dc_wg_time_1, R.id.dc_wg_time_2, R.id.dc_wg_time_3)
            val secIds = intArrayOf(R.id.dc_wg_sec_0, R.id.dc_wg_sec_1, R.id.dc_wg_sec_2, R.id.dc_wg_sec_3)
            val ampmIds = intArrayOf(R.id.dc_wg_ampm_0, R.id.dc_wg_ampm_1, R.id.dc_wg_ampm_2, R.id.dc_wg_ampm_3)
            val diffIds = intArrayOf(R.id.dc_wg_diff_0, R.id.dc_wg_diff_1, R.id.dc_wg_diff_2, R.id.dc_wg_diff_3)
            val dateIds = intArrayOf(R.id.dc_wg_date_0, R.id.dc_wg_date_1, R.id.dc_wg_date_2, R.id.dc_wg_date_3)

            val colW = (boxW - 20f) / count.toFloat()
            val maxByH = (boxH * 0.25f).coerceIn(14f, 28f)
            val maxByW = (colW * 0.25f).coerceIn(13f, 26f)
            val timeSp = min(maxByH, maxByW) * font.worldScale
            val citySp = (colW * 0.145f).coerceIn(9.5f, 13.5f)
            val metaSp = (colW * 0.115f).coerceIn(8f, 11f)

            for (i in 0 until 4) {
                if (i >= count) {
                    rv.setViewVisibility(colIds[i], View.GONE)
                    continue
                }
                rv.setViewVisibility(colIds[i], View.VISIBLE)
                val zoneKey = worldCities[i]
                val tzId = DesignerClockCatalog.resolveTimeZone(zoneKey).id
                val useContainerInk = palette != null && !surface.isTranslucent && i != 1
                val rowPrimary = when {
                    useContainerInk && i == 0 -> palette!!.onPrimaryContainer
                    useContainerInk && i == 2 -> palette!!.onSecondaryContainer
                    useContainerInk && i == 3 -> palette!!.onTertiaryContainer
                    else -> surface.primaryText
                }
                val rowSecondary = if (useContainerInk) {
                    ColorUtils.setAlphaComponent(rowPrimary, 200)
                } else {
                    surface.secondaryText
                }

                if (showCity) {
                    rv.setViewVisibility(cityIds[i], View.VISIBLE)
                    rv.setTextViewText(cityIds[i], DesignerClockCatalog.resolveCityLabel(zoneKey))
                    rv.setTextViewTextSize(cityIds[i], TypedValue.COMPLEX_UNIT_SP, citySp)
                    rv.setTextColor(cityIds[i], rowPrimary)

                    rv.setViewVisibility(diffIds[i], if (boxH >= 64f) View.VISIBLE else View.GONE)
                    rv.setTextViewText(diffIds[i], DesignerClockCatalog.formatRelativeDiff(zoneKey))
                    rv.setTextViewTextSize(diffIds[i], TypedValue.COMPLEX_UNIT_SP, metaSp)
                    rv.setTextColor(diffIds[i], rowSecondary)
                } else {
                    rv.setViewVisibility(cityIds[i], View.GONE)
                    rv.setViewVisibility(diffIds[i], View.GONE)
                }

                rv.setString(timeIds[i], "setTimeZone", tzId)
                rv.setCharSequence(timeIds[i], "setFormat12Hour", patterns.time12)
                rv.setCharSequence(timeIds[i], "setFormat24Hour", patterns.time24)
                rv.setTextViewTextSize(timeIds[i], TypedValue.COMPLEX_UNIT_SP, timeSp)
                rv.setTextColor(timeIds[i], rowPrimary)

                if (showSeconds && count <= 3) {
                    rv.setViewVisibility(secIds[i], View.VISIBLE)
                    rv.setString(secIds[i], "setTimeZone", tzId)
                    rv.setCharSequence(secIds[i], "setFormat12Hour", ":ss")
                    rv.setCharSequence(secIds[i], "setFormat24Hour", ":ss")
                    rv.setTextViewTextSize(secIds[i], TypedValue.COMPLEX_UNIT_SP, (timeSp * 0.56f).coerceIn(8.5f, 13f))
                    rv.setTextColor(secIds[i], rowSecondary)
                } else {
                    rv.setViewVisibility(secIds[i], View.GONE)
                }

                if (patterns.showAmPm) {
                    rv.setViewVisibility(ampmIds[i], View.VISIBLE)
                    rv.setString(ampmIds[i], "setTimeZone", tzId)
                    rv.setCharSequence(ampmIds[i], "setFormat12Hour", patterns.amPm12)
                    rv.setCharSequence(ampmIds[i], "setFormat24Hour", patterns.amPm24)
                    rv.setTextViewTextSize(ampmIds[i], TypedValue.COMPLEX_UNIT_SP, (timeSp * 0.46f).coerceIn(8f, 11.5f))
                    rv.setTextColor(ampmIds[i], if (useContainerInk) rowPrimary else badgeColor)
                } else {
                    rv.setViewVisibility(ampmIds[i], View.GONE)
                }

                if (patterns.datePattern != null && boxH >= 86f) {
                    rv.setViewVisibility(dateIds[i], View.VISIBLE)
                    rv.setString(dateIds[i], "setTimeZone", tzId)
                    rv.setCharSequence(dateIds[i], "setFormat12Hour", patterns.datePattern)
                    rv.setCharSequence(dateIds[i], "setFormat24Hour", patterns.datePattern)
                    rv.setTextViewTextSize(dateIds[i], TypedValue.COMPLEX_UNIT_SP, metaSp)
                    rv.setTextColor(dateIds[i], rowSecondary)
                } else {
                    rv.setViewVisibility(dateIds[i], View.GONE)
                }
            }
            return rv
        }

        // Square / Vertical World Clock List
        rv.setViewVisibility(R.id.dc_world_circle_box, View.GONE)
        rv.setViewVisibility(R.id.dc_world_grid_box, View.GONE)
        rv.setViewVisibility(R.id.dc_world_square_box, View.VISIBLE)

        val rowIds = intArrayOf(R.id.dc_w_row_0, R.id.dc_w_row_1, R.id.dc_w_row_2, R.id.dc_w_row_3)
        val cityIds = intArrayOf(R.id.dc_w_city_0, R.id.dc_w_city_1, R.id.dc_w_city_2, R.id.dc_w_city_3)
        val diffIds = intArrayOf(R.id.dc_w_diff_0, R.id.dc_w_diff_1, R.id.dc_w_diff_2, R.id.dc_w_diff_3)
        val dateIds = intArrayOf(R.id.dc_w_date_0, R.id.dc_w_date_1, R.id.dc_w_date_2, R.id.dc_w_date_3)
        val timeIds = intArrayOf(R.id.dc_w_time_0, R.id.dc_w_time_1, R.id.dc_w_time_2, R.id.dc_w_time_3)
        val secIds = intArrayOf(R.id.dc_w_sec_0, R.id.dc_w_sec_1, R.id.dc_w_sec_2, R.id.dc_w_sec_3)
        val ampmIds = intArrayOf(R.id.dc_w_ampm_0, R.id.dc_w_ampm_1, R.id.dc_w_ampm_2, R.id.dc_w_ampm_3)

        val rowHeightApprox = (boxH - 24f) / count.toFloat()
        val timeSp = (rowHeightApprox * 0.42f).coerceIn(13.5f, 26f) * font.worldScale
        val citySp = (rowHeightApprox * 0.25f).coerceIn(10f, 15f)
        val metaSp = (rowHeightApprox * 0.19f).coerceIn(8.5f, 11.5f)

        for (i in 0 until 4) {
            if (i >= count) {
                rv.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            rv.setViewVisibility(rowIds[i], View.VISIBLE)
            val zoneKey = worldCities[i]
            val tzId = DesignerClockCatalog.resolveTimeZone(zoneKey).id

            val useContainerInk = palette != null && !surface.isTranslucent && i != 1
            val rowPrimary = when {
                useContainerInk && i == 0 -> palette!!.onPrimaryContainer
                useContainerInk && i == 2 -> palette!!.onSecondaryContainer
                useContainerInk && i == 3 -> palette!!.onTertiaryContainer
                else -> surface.primaryText
            }
            val rowSecondary = if (useContainerInk) {
                ColorUtils.setAlphaComponent(rowPrimary, 200)
            } else {
                surface.secondaryText
            }

            if (showCity) {
                rv.setViewVisibility(cityIds[i], View.VISIBLE)
                rv.setViewVisibility(diffIds[i], View.VISIBLE)
                rv.setTextViewText(cityIds[i], DesignerClockCatalog.resolveCityLabel(zoneKey))
                rv.setTextViewText(diffIds[i], DesignerClockCatalog.formatRelativeDiff(zoneKey))
                rv.setTextViewTextSize(cityIds[i], TypedValue.COMPLEX_UNIT_SP, citySp)
                rv.setTextViewTextSize(diffIds[i], TypedValue.COMPLEX_UNIT_SP, metaSp)
                rv.setTextColor(cityIds[i], rowPrimary)
                rv.setTextColor(diffIds[i], rowSecondary)
            } else {
                rv.setViewVisibility(cityIds[i], View.GONE)
                rv.setViewVisibility(diffIds[i], View.GONE)
            }

            if (patterns.datePattern != null) {
                rv.setViewVisibility(dateIds[i], View.VISIBLE)
                val prefix = if (showCity) " • " else ""
                val p = prefix + patterns.datePattern
                rv.setString(dateIds[i], "setTimeZone", tzId)
                rv.setCharSequence(dateIds[i], "setFormat12Hour", p)
                rv.setCharSequence(dateIds[i], "setFormat24Hour", p)
                rv.setTextViewTextSize(dateIds[i], TypedValue.COMPLEX_UNIT_SP, metaSp)
                rv.setTextColor(dateIds[i], rowSecondary)
            } else {
                rv.setViewVisibility(dateIds[i], View.GONE)
            }

            rv.setString(timeIds[i], "setTimeZone", tzId)
            rv.setCharSequence(timeIds[i], "setFormat12Hour", patterns.time12)
            rv.setCharSequence(timeIds[i], "setFormat24Hour", patterns.time24)
            rv.setTextViewTextSize(timeIds[i], TypedValue.COMPLEX_UNIT_SP, timeSp)
            rv.setTextColor(timeIds[i], rowPrimary)

            if (showSeconds) {
                rv.setViewVisibility(secIds[i], View.VISIBLE)
                rv.setString(secIds[i], "setTimeZone", tzId)
                rv.setCharSequence(secIds[i], "setFormat12Hour", ":ss")
                rv.setCharSequence(secIds[i], "setFormat24Hour", ":ss")
                rv.setTextViewTextSize(secIds[i], TypedValue.COMPLEX_UNIT_SP, (timeSp * 0.62f).coerceIn(9f, 14f))
                rv.setTextColor(secIds[i], rowSecondary)
            } else {
                rv.setViewVisibility(secIds[i], View.GONE)
            }

            if (patterns.showAmPm) {
                rv.setViewVisibility(ampmIds[i], View.VISIBLE)
                rv.setString(ampmIds[i], "setTimeZone", tzId)
                rv.setCharSequence(ampmIds[i], "setFormat12Hour", patterns.amPm12)
                rv.setCharSequence(ampmIds[i], "setFormat24Hour", patterns.amPm24)
                rv.setTextViewTextSize(ampmIds[i], TypedValue.COMPLEX_UNIT_SP, (timeSp * 0.52f).coerceIn(8.5f, 12f))
                rv.setTextColor(ampmIds[i], if (useContainerInk) rowPrimary else badgeColor)
            } else {
                rv.setViewVisibility(ampmIds[i], View.GONE)
            }
        }
        return rv
    }

    private fun renderDialBitmap(
        context: Context,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        font: DesignerClockCatalog.DesignerClockFont,
    ): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val d = size / 140f
        drawDialToCanvas(
            context = context,
            canvas = canvas,
            cx = size / 2f,
            cy = size / 2f,
            r = size * 0.45f,
            d = d,
            themeStyle = themeStyle,
            surface = surface,
            accent = accent,
            font = font,
            scratch = WidgetCanvasUtils.scratch(),
        )
        return bmp
    }

    private fun drawDialToCanvas(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        d: Float,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        font: DesignerClockCatalog.DesignerClockFont,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val tickPaint = scratch.strokePaint
        tickPaint.shader = null
        tickPaint.pathEffect = null

        val majorColor = if (themeStyle == WidgetThemeStyle.MATERIAL_YOU && !surface.isTranslucent) {
            surface.palette!!.primary
        } else {
            surface.primaryText
        }
        val minorColor = ColorUtils.setAlphaComponent(surface.secondaryText, if (surface.isTranslucent) 170 else 115)

        for (i in 0 until 60) {
            val deg = i * 6.0 - 90.0
            val rad = Math.toRadians(deg)
            val isHour = i % 5 == 0
            val isCardinal = i % 15 == 0
            val outerR = r * 0.96f
            val innerR = when {
                isCardinal -> r * 0.85f
                isHour -> r * 0.88f
                else -> r * 0.935f
            }
            tickPaint.strokeWidth = when {
                isCardinal -> 2.3f * d
                isHour -> 1.55f * d
                else -> 0.9f * d
            }
            tickPaint.color = when {
                isCardinal -> accent
                isHour -> majorColor
                else -> minorColor
            }
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            canvas.drawLine(
                cx + innerR * cosA,
                cy + innerR * sinA,
                cx + outerR * cosA,
                cy + outerR * sinA,
                tickPaint,
            )
        }

        val numPaint = scratch.textPaint
        numPaint.typeface = DesignerClockCatalog.loadTypeface(context, font)
        numPaint.textAlign = Paint.Align.CENTER
        numPaint.textSize = (r * 0.24f * font.dialScale).coerceIn(10f * d, 20f * d)
        numPaint.color = surface.primaryText
        WidgetCanvasUtils.applyReadableTextStyle(numPaint, surface, d)
        val fm = numPaint.fontMetrics
        val baselineMidOffset = -(fm.ascent + fm.descent) / 2f
        val numR = r * 0.69f

        val cardinals = arrayOf("12" to -90.0, "3" to 0.0, "6" to 90.0, "9" to 180.0)
        for ((label, angleDeg) in cardinals) {
            val rad = Math.toRadians(angleDeg)
            val nx = cx + (numR * cos(rad)).toFloat()
            val ny = cy + (numR * sin(rad)).toFloat() + baselineMidOffset
            canvas.drawText(label, nx, ny, numPaint)
        }
    }

    private fun drawStaticAnalogHands(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        d: Float,
        accent: Int,
        surface: WidgetCanvasUtils.SurfaceColors,
        circleZone: String,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val cal = Calendar.getInstance(DesignerClockCatalog.resolveTimeZone(circleZone))
        val hour = cal.get(Calendar.HOUR)
        val minute = cal.get(Calendar.MINUTE)
        val hourRad = Math.toRadians((hour + minute / 60f) * 30.0 - 90.0)
        val minRad = Math.toRadians(minute * 6.0 - 90.0)

        val p = scratch.strokePaint
        p.shader = null
        p.pathEffect = null
        p.strokeWidth = 3.2f * d
        p.color = surface.primaryText
        canvas.drawLine(
            cx,
            cy,
            cx + (r * 0.52f * cos(hourRad)).toFloat(),
            cy + (r * 0.52f * sin(hourRad)).toFloat(),
            p,
        )

        p.strokeWidth = 2.2f * d
        p.color = surface.secondaryText
        canvas.drawLine(
            cx,
            cy,
            cx + (r * 0.76f * cos(minRad)).toFloat(),
            cy + (r * 0.76f * sin(minRad)).toFloat(),
            p,
        )

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = accent
        canvas.drawCircle(cx, cy, 3.2f * d, scratch.fillPaint)
    }

    private fun resolvePrimaryAccent(
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (surface.textOnLight) Color.rgb(24, 26, 30) else Color.WHITE
        }
        surface.palette?.let { return it.primary }
        return Color.rgb(215, 25, 33)
    }

    private fun resolveBadgeColor(
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
    ): Int {
        if (surface.isTranslucent) {
            return if (surface.textOnLight) Color.rgb(18, 22, 30) else Color.WHITE
        }
        if (themeStyle == WidgetThemeStyle.MONOCHROME) return surface.secondaryText
        return accent
    }

    private fun dpToPx(context: Context, dp: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics,
        ).roundToInt()

    private fun createClockPendingIntent(context: Context): PendingIntent {
        val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchIntent = if (alarmIntent.resolveActivity(context.packageManager) != null) {
            alarmIntent
        } else {
            Intent(AlarmClock.ACTION_SET_ALARM).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        return PendingIntent.getActivity(
            context,
            2042,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
