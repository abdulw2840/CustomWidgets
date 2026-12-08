package com.customwidgets.app.widgets.designerclock

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.customwidgets.app.R
import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.WidgetCanvasUtils
import com.customwidgets.app.widgets.WidgetMaterialYouPalette
import com.customwidgets.app.widgets.WidgetSizeUtils
import com.customwidgets.app.widgets.WidgetThemeStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders the unified Designer Clock widget:
 * - Digital & World Clock render 100% via in-process Canvas Bitmaps so all 10 Designer Fonts
 *   render pixel-accurately on Home Screen launchers regardless of RemoteViews @font limits.
 * - Analog renders outer Circle / Scallop / Square card, ticks, Designer Font numerals,
 *   and right/inner metadata on Canvas, overlaid on API 31+ with native animated Vector Hands
 *   (including a toggleable live sweeping Second Hand).
 * - MATERIAL_YOU strictly enforces opaque pure Material You 3 Expressive tonal containers.
 */
object DesignerClockRenderer {

    private data class TimeStrings(
        val hourMin: String,
        val hourPart: String,
        val sepMinPart: String,
        val amPm: String?,
        val dateLine: String?,
        val cityLabel: String?,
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
        val typeface = DesignerClockCatalog.loadTypeface(context, font)
        val timeFormat = WidgetPrefs.getDesignerClockTimeFormat(context, widgetId)
        val showAmPm = WidgetPrefs.isDesignerClockShowAmPm(context, widgetId)
        val showDay = WidgetPrefs.isDesignerClockShowDay(context, widgetId)
        val showMonth = WidgetPrefs.isDesignerClockShowMonth(context, widgetId)
        val showSeconds = WidgetPrefs.isDesignerClockShowSeconds(context, widgetId)
        val showCity = WidgetPrefs.isDesignerClockShowCity(context, widgetId)
        val contentPadDp = WidgetPrefs.getDesignerClockContentPaddingDp(context, widgetId).toFloat()
        val worldCities = WidgetPrefs.getDesignerClockWorldCities(context, widgetId)
        val circleZone = WidgetPrefs.getDesignerClockCircleZone(context, widgetId)

        // Material You variant strictly uses pure solid M3 Expressive tokens (100% opaque).
        val effectiveOpacity = if (themeStyle == WidgetThemeStyle.MATERIAL_YOU) {
            100
        } else {
            WidgetPrefs.getDesignerClockBgOpacityPct(context, widgetId)
        }

        val (boxW, boxH) = WidgetSizeUtils.resolveBoxDp(context, options, 180f, 180f)
        val isHorizontalDigital = !isCircle && (
            layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT ||
                (layoutStyle == WidgetPrefs.DC_LAYOUT_AUTO && (boxH < 88f || boxW >= boxH * 1.48f))
            )
        val isWideAnalog = !isCircle && (
            layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT ||
                (layoutStyle == WidgetPrefs.DC_LAYOUT_AUTO && (boxH < 88f || boxW >= boxH * 1.38f))
            )
        val isWideWorld = !isCircle && (
            layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT ||
                (layoutStyle == WidgetPrefs.DC_LAYOUT_AUTO && (boxH < 96f || boxW >= boxH * 1.50f))
            )

        val maxPixels = if (mode == WidgetPrefs.DC_MODE_ANALOG) 260_000 else 360_000
        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxW,
            boxHeightDp = boxH,
            minWidthDp = 56f,
            minHeightDp = 44f,
            maxDimPx = 960,
            maxPixels = maxPixels,
        )

        val surface = WidgetCanvasUtils.resolveSurfaceColors(
            context = context,
            themeStyle = themeStyle,
            widgetId = widgetId,
            allowLiquidGlass = false,
            explicitOpacityPct = effectiveOpacity,
        )
        val accent = resolvePrimaryAccent(themeStyle, surface)
        val d = bounds.density
        val padPx = (contentPadDp * d).coerceAtMost(min(bounds.widthPx, bounds.heightPx) * 0.24f)

        if (mode == WidgetPrefs.DC_MODE_ANALOG) {
            return renderAnalogWidget(
                context = context,
                bounds = bounds,
                boxH = boxH,
                isCircle = isCircle,
                isWideAnalog = isWideAnalog,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                font = font,
                timeFormat = timeFormat,
                showAmPm = showAmPm,
                showDay = showDay,
                showMonth = showMonth,
                showSeconds = showSeconds,
                showCity = showCity,
            )
        }

        val bitmap = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = WidgetCanvasUtils.scratch()

        if (mode == WidgetPrefs.DC_MODE_WORLD) {
            drawWorldClock(
                context = context,
                canvas = canvas,
                w = bounds.widthPx.toFloat(),
                h = bounds.heightPx.toFloat(),
                boxH = boxH,
                d = d,
                padPx = padPx,
                isCircle = isCircle,
                isWideWorld = isWideWorld,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                timeFormat = timeFormat,
                showAmPm = showAmPm,
                showDay = showDay,
                showMonth = showMonth,
                showCity = showCity,
                worldCities = worldCities,
                circleZone = circleZone,
                scratch = scratch,
            )
        } else {
            drawDigitalClock(
                context = context,
                canvas = canvas,
                w = bounds.widthPx.toFloat(),
                h = bounds.heightPx.toFloat(),
                boxH = boxH,
                d = d,
                padPx = padPx,
                isCircle = isCircle,
                isHorizontal = isHorizontalDigital,
                layoutStyle = layoutStyle,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                timeFormat = timeFormat,
                showAmPm = showAmPm,
                showDay = showDay,
                showMonth = showMonth,
                showCity = showCity,
                scratch = scratch,
            )
        }

        val rv = RemoteViews(context.packageName, R.layout.dc_canvas_widget)
        rv.setImageViewBitmap(R.id.dc_canvas_image, bitmap)
        rv.setOnClickPendingIntent(R.id.dc_root, createClockPendingIntent(context))
        return rv
    }

    private fun drawDigitalClock(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        boxH: Float,
        d: Float,
        padPx: Float,
        isCircle: Boolean,
        isHorizontal: Boolean,
        layoutStyle: Int,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        timeFormat: Int,
        showAmPm: Boolean,
        showDay: Boolean,
        showMonth: Boolean,
        showCity: Boolean,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val strings = formatStrings(
            context = context,
            zoneKey = DesignerClockCatalog.LOCAL_ZONE_KEY,
            timeFormat = timeFormat,
            showAmPm = showAmPm,
            showDay = showDay,
            showMonth = showMonth,
            showCity = showCity,
        )
        val palette = surface.palette
        val isM3 = palette != null && !surface.isTranslucent
        val outerPad = 3f * d

        // Draw Surface Card / Circle
        val safeW: Float
        val safeH: Float
        val contentCx = w / 2f
        val contentCy = h / 2f

        if (isCircle) {
            val r = (min(w, h) / 2f - outerPad).coerceAtLeast(10f * d)
            val circleColors = if (isM3) surface.copy(surface = palette!!.surfaceContainer) else surface
            WidgetCanvasUtils.drawCircleSurface(canvas, contentCx, contentCy, r, circleColors, d, scratch)
            if (isM3) {
                // Pure M3 concentric inner tonal ring
                scratch.strokePaint.shader = null
                scratch.strokePaint.strokeWidth = 2.2f * d
                scratch.strokePaint.color = palette!!.primaryContainer
                canvas.drawCircle(contentCx, contentCy, r * 0.90f, scratch.strokePaint)
            }
            val inset = max(padPx, r * 0.14f)
            val chord = ((r - inset) * 1.48f).coerceAtLeast(24f * d)
            safeW = chord
            safeH = chord
        } else {
            val rect = RectF(outerPad, outerPad, w - outerPad, h - outerPad)
            val effectiveSurface = if (isM3) surface.copy(surface = palette!!.surfaceContainer) else surface
            val isStrip = boxH < 78f
            val corner = if (isStrip) {
                min(rect.width(), rect.height()) * 0.44f
            } else {
                min(rect.width(), rect.height()) * 0.18f
            }
            WidgetCanvasUtils.drawRoundedSurface(canvas, rect, corner, effectiveSurface, d, scratch)
            safeW = (rect.width() - padPx * 2f).coerceAtLeast(28f * d)
            safeH = (rect.height() - padPx * 2f).coerceAtLeast(22f * d)
        }

        val left = contentCx - safeW / 2f
        val top = contentCy - safeH / 2f

        if (isHorizontal && !isCircle) {
            drawDigitalHorizontal(
                canvas = canvas,
                left = left,
                top = top,
                width = safeW,
                height = safeH,
                d = d,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                strings = strings,
                scratch = scratch,
            )
        } else {
            drawDigitalStacked(
                canvas = canvas,
                left = left,
                top = top,
                width = safeW,
                height = safeH,
                d = d,
                isCircle = isCircle,
                isSplitColor = isM3 || layoutStyle == WidgetPrefs.DC_LAYOUT_SPLIT,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                strings = strings,
                scratch = scratch,
            )
        }
    }

    private fun drawDigitalStacked(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        d: Float,
        isCircle: Boolean,
        isSplitColor: Boolean,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        strings: TimeStrings,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val cx = left + width / 2f
        val palette = surface.palette
        val isM3 = palette != null && !surface.isTranslucent
        val badgeColor = resolveBadgeColor(themeStyle, surface, accent)

        val hasTop = strings.cityLabel != null && height >= 46f * d
        val hasBottom = (strings.dateLine != null || strings.amPm != null) && height >= 44f * d
        val topFrac = if (hasTop) 0.18f else 0f
        val botFrac = if (hasBottom) 0.21f else 0f
        val timeBandH = height * (1f - topFrac - botFrac)

        val tp = scratch.textPaint
        tp.typeface = typeface
        tp.textAlign = Paint.Align.CENTER
        tp.letterSpacing = -0.02f
        WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)

        val maxTimeW = if (isCircle) width * 0.94f else width * 0.96f
        val targetSize = (timeBandH * 0.86f).coerceAtLeast(14f * d)
        val timeSize = WidgetCanvasUtils.computeFitTextSize(
            strings.hourMin,
            tp,
            maxTimeW,
            targetSize,
            11f * d,
        )
        tp.textSize = timeSize
        val tFm = tp.fontMetrics
        val timeVisualH = tFm.descent - tFm.ascent

        val topReserve = if (hasTop) (timeBandH * 0.08f + min(14f * d, height * 0.17f)) else 0f
        val botReserve = if (hasBottom) (timeBandH * 0.10f + min(18f * d, height * 0.20f)) else 0f
        val totalStackH = timeVisualH + topReserve + botReserve
        val stackTop = top + (height - totalStackH) / 2f
        val timeTop = stackTop + topReserve
        val timeBaseline = timeTop - tFm.ascent

        // Top City badge
        if (hasTop) {
            val cityText = strings.cityLabel!!.uppercase()
            tp.letterSpacing = 0.05f
            tp.textSize = (height * 0.085f).coerceIn(8f * d, 13f * d)
            val cFm = tp.fontMetrics
            val cTw = tp.measureText(cityText)
            val chipY = stackTop + (topReserve - timeBandH * 0.06f) / 2f
            if (isM3 && cTw + 14f * d <= width * 0.92f) {
                val pillH = (cFm.descent - cFm.ascent) + 5f * d
                val pillW = cTw + 14f * d
                val pillRect = scratch.rectA.apply {
                    set(cx - pillW / 2f, chipY - pillH / 2f, cx + pillW / 2f, chipY + pillH / 2f)
                }
                scratch.fillPaint.shader = null
                scratch.fillPaint.color = palette!!.secondaryContainer
                canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, scratch.fillPaint)
                tp.clearShadowLayer()
                tp.color = palette.onSecondaryContainer
                canvas.drawText(cityText, cx, chipY - (cFm.ascent + cFm.descent) / 2f, tp)
            } else {
                WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)
                tp.color = badgeColor
                canvas.drawText(cityText, cx, chipY - (cFm.ascent + cFm.descent) / 2f, tp)
            }
        }

        // Main Hero Time (with Material You / Split two-tone highlight on Hour!)
        tp.letterSpacing = -0.02f
        tp.textSize = timeSize
        WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)
        if (isSplitColor && themeStyle != WidgetThemeStyle.MONOCHROME && !surface.isTranslucent) {
            val wFull = tp.measureText(strings.hourMin)
            val wHour = tp.measureText(strings.hourPart)
            tp.textAlign = Paint.Align.LEFT
            val startX = cx - wFull / 2f
            tp.color = if (isM3) palette!!.primary else accent
            canvas.drawText(strings.hourPart, startX, timeBaseline, tp)
            tp.color = surface.primaryText
            canvas.drawText(strings.sepMinPart, startX + wHour, timeBaseline, tp)
            tp.textAlign = Paint.Align.CENTER
        } else {
            tp.color = surface.primaryText
            canvas.drawText(strings.hourMin, cx, timeBaseline, tp)
        }

        // Bottom Date + AM/PM Pill or Line
        if (hasBottom) {
            val metaText = listOfNotNull(strings.dateLine, strings.amPm).joinToString("  •  ")
            tp.letterSpacing = 0.01f
            tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                metaText,
                tp,
                width * 0.90f,
                (height * 0.105f).coerceIn(9f * d, 16f * d),
                8f * d,
            )
            val mFm = tp.fontMetrics
            val mW = tp.measureText(metaText)
            val botCy = timeTop + timeVisualH + timeBandH * 0.08f + (botReserve - timeBandH * 0.08f) / 2f

            if (isM3 && mW + 16f * d <= width * 0.95f) {
                val pillH = (mFm.descent - mFm.ascent) + 6f * d
                val pillW = mW + 16f * d
                val pillRect = scratch.rectA.apply {
                    set(cx - pillW / 2f, botCy - pillH / 2f, cx + pillW / 2f, botCy + pillH / 2f)
                }
                scratch.fillPaint.shader = null
                scratch.fillPaint.color = palette!!.tertiaryContainer
                canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, scratch.fillPaint)
                tp.clearShadowLayer()
                tp.color = palette.onTertiaryContainer
                canvas.drawText(metaText, cx, botCy - (mFm.ascent + mFm.descent) / 2f, tp)
            } else {
                WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)
                tp.color = surface.secondaryText
                canvas.drawText(metaText, cx, botCy - (mFm.ascent + mFm.descent) / 2f, tp)
            }
        }
    }

    private fun drawDigitalHorizontal(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        d: Float,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        strings: TimeStrings,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val palette = surface.palette
        val isM3 = palette != null && !surface.isTranslucent
        val hasRight = strings.cityLabel != null || strings.dateLine != null
        val cy = top + height / 2f

        val timeBlockW = if (hasRight) width * 0.56f else width * 0.96f
        val tp = scratch.textPaint
        tp.typeface = typeface
        tp.letterSpacing = -0.02f
        WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)

        val timeLabel = if (strings.amPm != null) "${strings.hourMin} ${strings.amPm}" else strings.hourMin
        val innerTimeW = if (isM3 && hasRight) timeBlockW - 14f * d else timeBlockW
        val timeSize = WidgetCanvasUtils.computeFitTextSize(
            timeLabel,
            tp,
            innerTimeW,
            (height * 0.78f).coerceAtLeast(13f * d),
            11f * d,
        )
        tp.textSize = timeSize
        val tFm = tp.fontMetrics

        if (isM3 && hasRight) {
            val blockH = min(height, (tFm.descent - tFm.ascent) + 12f * d)
            val blockW = (tp.measureText(timeLabel) + 16f * d).coerceAtMost(timeBlockW)
            val pillRect = scratch.rectA.apply {
                set(left, cy - blockH / 2f, left + blockW, cy + blockH / 2f)
            }
            scratch.fillPaint.shader = null
            scratch.fillPaint.color = palette!!.primaryContainer
            canvas.drawRoundRect(pillRect, min(18f * d, blockH * 0.36f), min(18f * d, blockH * 0.36f), scratch.fillPaint)
            tp.clearShadowLayer()
            tp.textAlign = Paint.Align.CENTER
            tp.color = palette.onPrimaryContainer
            canvas.drawText(timeLabel, pillRect.centerX(), cy - (tFm.ascent + tFm.descent) / 2f, tp)
        } else {
            tp.textAlign = if (hasRight) Paint.Align.LEFT else Paint.Align.CENTER
            val drawX = if (hasRight) left else left + width / 2f
            if (strings.amPm != null) {
                val baseW = tp.measureText(strings.hourMin)
                tp.color = surface.primaryText
                val startX = if (hasRight) drawX else drawX - tp.measureText(timeLabel) / 2f
                tp.textAlign = Paint.Align.LEFT
                canvas.drawText(strings.hourMin, startX, cy - (tFm.ascent + tFm.descent) / 2f, tp)
                tp.textSize = (timeSize * 0.36f).coerceIn(8f * d, 14f * d)
                tp.color = resolveBadgeColor(themeStyle, surface, accent)
                canvas.drawText(" ${strings.amPm}", startX + baseW, cy - (tFm.ascent + tFm.descent) / 2f, tp)
            } else {
                tp.color = surface.primaryText
                canvas.drawText(strings.hourMin, drawX, cy - (tFm.ascent + tFm.descent) / 2f, tp)
            }
        }

        if (!hasRight) return

        val rightLeft = left + timeBlockW + 6f * d
        val rightRight = left + width
        val rightW = (rightRight - rightLeft).coerceAtLeast(16f * d)
        tp.textAlign = Paint.Align.RIGHT
        tp.letterSpacing = 0.01f

        val lines = mutableListOf<Pair<String, Int>>()
        strings.cityLabel?.let {
            lines.add(it.uppercase() to resolveBadgeColor(themeStyle, surface, accent))
        }
        strings.dateLine?.let {
            lines.add(it to surface.secondaryText)
        }
        val lineCount = lines.size
        val lineH = (height / (lineCount + 0.35f)).coerceIn(11f * d, 22f * d)
        val totalRightH = lineH * lineCount
        var curTop = cy - totalRightH / 2f

        for ((idx, pair) in lines.withIndex()) {
            val (txt, col) = pair
            val prefSz = if (idx == 0 && strings.cityLabel != null) {
                (height * 0.16f).coerceIn(8.5f * d, 13f * d)
            } else {
                (height * 0.21f).coerceIn(9.5f * d, 16f * d)
            }
            tp.textSize = WidgetCanvasUtils.computeFitTextSize(txt, tp, rightW, prefSz, 8f * d)
            val lFm = tp.fontMetrics
            if (isM3 && idx == lines.lastIndex) {
                val cw = tp.measureText(txt) + 12f * d
                val ch = (lFm.descent - lFm.ascent) + 5f * d
                val chipRect = scratch.rectB.apply {
                    set((rightRight - cw).coerceAtLeast(rightLeft), curTop + (lineH - ch) / 2f, rightRight, curTop + (lineH + ch) / 2f)
                }
                scratch.fillPaint.shader = null
                scratch.fillPaint.color = palette!!.secondaryContainer
                canvas.drawRoundRect(chipRect, ch / 2f, ch / 2f, scratch.fillPaint)
                tp.clearShadowLayer()
                tp.textAlign = Paint.Align.CENTER
                tp.color = palette.onSecondaryContainer
                canvas.drawText(txt, chipRect.centerX(), chipRect.centerY() - (lFm.ascent + lFm.descent) / 2f, tp)
                tp.textAlign = Paint.Align.RIGHT
            } else {
                WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)
                tp.color = col
                canvas.drawText(txt, rightRight, curTop + lineH / 2f - (lFm.ascent + lFm.descent) / 2f, tp)
            }
            curTop += lineH
        }
    }

    private fun renderAnalogWidget(
        context: Context,
        bounds: WidgetSizeUtils.CanvasBounds,
        boxH: Float,
        isCircle: Boolean,
        isWideAnalog: Boolean,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        font: DesignerClockCatalog.DesignerClockFont,
        timeFormat: Int,
        showAmPm: Boolean,
        showDay: Boolean,
        showMonth: Boolean,
        showSeconds: Boolean,
        showCity: Boolean,
    ): RemoteViews {
        val bmp = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val scratch = WidgetCanvasUtils.scratch()
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val d = bounds.density
        val palette = surface.palette
        val isM3 = palette != null && !surface.isTranslucent
        val strings = formatStrings(
            context = context,
            zoneKey = DesignerClockCatalog.LOCAL_ZONE_KEY,
            timeFormat = timeFormat,
            showAmPm = showAmPm,
            showDay = showDay,
            showMonth = showMonth,
            showCity = showCity,
        )

        val dialCx: Float
        val dialCy: Float
        val dialR: Float

        if (isCircle) {
            // Fill almost to the outer rim so Circle Analog looks bold and edge-to-edge!
            val pad = 2f * d
            dialCx = w / 2f
            dialCy = h / 2f
            dialR = (min(w, h) / 2f - pad).coerceAtLeast(14f * d)

            if (isM3) {
                WidgetCanvasUtils.drawExpressiveScallop(
                    canvas = canvas,
                    cx = dialCx,
                    cy = dialCy,
                    baseRadius = dialR * 0.955f,
                    fillColor = palette!!.surfaceContainer,
                    lobes = 12,
                    amplitudeRatio = 0.044f,
                    rotationDeg = -15f,
                    scratch = scratch,
                )
                scratch.strokePaint.shader = null
                scratch.strokePaint.strokeWidth = 1.6f * d
                scratch.strokePaint.color = palette.primaryContainer
                canvas.drawCircle(dialCx, dialCy, dialR * 0.895f, scratch.strokePaint)
            } else {
                WidgetCanvasUtils.drawCircleSurface(canvas, dialCx, dialCy, dialR, surface, d, scratch)
            }

            drawDialTicksAndNumerals(
                canvas = canvas,
                cx = dialCx,
                cy = dialCy,
                r = dialR * 0.95f,
                d = d,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                font = font,
                scratch = scratch,
            )
            drawCompactAnalogMeta(
                canvas = canvas,
                cx = dialCx,
                cy = dialCy,
                r = dialR,
                d = d,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                strings = strings,
                scratch = scratch,
            )
        } else if (isWideAnalog) {
            val pad = 3f * d
            val cardRect = RectF(pad, pad, w - pad, h - pad)
            val cardSurface = if (isM3) surface.copy(surface = palette!!.surfaceContainer) else surface
            val corner = min(cardRect.width(), cardRect.height()) * (if (boxH < 78f) 0.44f else 0.18f)
            WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, corner, cardSurface, d, scratch)

            val boxLeft = 4f * d
            val boxWFrac = (w - 8f * d) * 0.46f
            dialCx = boxLeft + boxWFrac / 2f
            dialCy = h / 2f
            dialR = (min(boxWFrac, h - 8f * d) / 2f).coerceAtLeast(14f * d)

            if (isM3) {
                WidgetCanvasUtils.drawExpressiveScallop(
                    canvas = canvas,
                    cx = dialCx,
                    cy = dialCy,
                    baseRadius = dialR * 0.94f,
                    fillColor = palette!!.primaryContainer,
                    lobes = 10,
                    amplitudeRatio = 0.042f,
                    rotationDeg = 0f,
                    scratch = scratch,
                )
            }
            drawDialTicksAndNumerals(
                canvas = canvas,
                cx = dialCx,
                cy = dialCy,
                r = dialR * 0.92f,
                d = d,
                themeStyle = themeStyle,
                surface = if (isM3) surface.copy(primaryText = palette!!.onPrimaryContainer) else surface,
                accent = accent,
                typeface = typeface,
                font = font,
                scratch = scratch,
            )

            // Draw right editorial typography in REAL Designer Font
            val infoLeft = boxLeft + boxWFrac + 8f * d
            val infoRight = w - 12f * d
            val infoW = (infoRight - infoLeft).coerceAtLeast(20f * d)
            drawAnalogWideMeta(
                canvas = canvas,
                left = infoLeft,
                top = 10f * d,
                width = infoW,
                height = h - 20f * d,
                d = d,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                strings = strings,
                showDay = showDay,
                showMonth = showMonth,
                scratch = scratch,
            )
        } else {
            // Square Compact Analog (2x2, 3x3)
            val pad = 3f * d
            val cardRect = RectF(pad, pad, w - pad, h - pad)
            val cardSurface = if (isM3) surface.copy(surface = palette!!.surfaceContainer) else surface
            WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, min(cardRect.width(), cardRect.height()) * 0.18f, cardSurface, d, scratch)

            dialCx = w / 2f
            dialCy = h / 2f
            dialR = (min(w, h) / 2f - 5f * d).coerceAtLeast(14f * d)
            if (isM3) {
                WidgetCanvasUtils.drawExpressiveScallop(
                    canvas = canvas,
                    cx = dialCx,
                    cy = dialCy,
                    baseRadius = dialR * 0.95f,
                    fillColor = palette!!.surfaceVariant,
                    lobes = 12,
                    amplitudeRatio = 0.038f,
                    rotationDeg = -15f,
                    scratch = scratch,
                )
            }
            drawDialTicksAndNumerals(
                canvas = canvas,
                cx = dialCx,
                cy = dialCy,
                r = dialR * 0.94f,
                d = d,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                font = font,
                scratch = scratch,
            )
            drawCompactAnalogMeta(
                canvas = canvas,
                cx = dialCx,
                cy = dialCy,
                r = dialR,
                d = d,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                strings = strings,
                scratch = scratch,
            )
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            drawStaticAnalogHands(canvas, dialCx, dialCy, dialR * 0.90f, d, accent, surface, DesignerClockCatalog.LOCAL_ZONE_KEY, scratch)
            val rv = RemoteViews(context.packageName, R.layout.dc_canvas_widget)
            rv.setImageViewBitmap(R.id.dc_canvas_image, bmp)
            rv.setOnClickPendingIntent(R.id.dc_root, createClockPendingIntent(context))
            return rv
        }

        val rv = RemoteViews(context.packageName, R.layout.dc_analog_widget)
        rv.setImageViewBitmap(R.id.dc_backdrop_image, bmp)

        val hourRes = if (isM3) R.drawable.dc_hand_hour_m3 else R.drawable.dc_hand_hour_designer
        val minRes = if (isM3) R.drawable.dc_hand_minute_m3 else R.drawable.dc_hand_minute_designer
        val secRes = if (isM3) R.drawable.dc_hand_second_m3 else R.drawable.dc_hand_second_designer

        val hourColor = if (isM3) palette!!.primary else surface.primaryText
        val minColor = if (isM3) palette!!.secondary else surface.secondaryText
        val secColor = if (isM3) palette!!.tertiary else accent

        val hourIcon = Icon.createWithResource(context, hourRes).apply { setTint(hourColor) }
        val minIcon = Icon.createWithResource(context, minRes).apply { setTint(minColor) }
        val secIcon = Icon.createWithResource(context, secRes).apply { setTint(secColor) }
        val emptyIcon = Icon.createWithResource(context, R.drawable.dc_empty_hand)

        // Toggle compact vs wide container + separate sec-enabled vs sec-free AnalogClock views
        rv.setViewVisibility(R.id.dc_analog_compact_box, if (isWideAnalog) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.dc_analog_wide_box, if (isWideAnalog) View.VISIBLE else View.GONE)

        val noSecClockId = if (isWideAnalog) R.id.dc_analog_clock_wide else R.id.dc_analog_clock_compact
        val secClockId = if (isWideAnalog) R.id.dc_analog_clock_wide_sec else R.id.dc_analog_clock_compact_sec

        if (showSeconds) {
            rv.setViewVisibility(noSecClockId, View.GONE)
            rv.setViewVisibility(secClockId, View.VISIBLE)
            rv.setIcon(secClockId, "setDial", emptyIcon)
            rv.setIcon(secClockId, "setHourHand", hourIcon)
            rv.setIcon(secClockId, "setMinuteHand", minIcon)
            rv.setIcon(secClockId, "setSecondHand", secIcon)
        } else {
            rv.setViewVisibility(secClockId, View.GONE)
            rv.setViewVisibility(noSecClockId, View.VISIBLE)
            rv.setIcon(noSecClockId, "setDial", emptyIcon)
            rv.setIcon(noSecClockId, "setHourHand", hourIcon)
            rv.setIcon(noSecClockId, "setMinuteHand", minIcon)
        }

        rv.setOnClickPendingIntent(R.id.dc_root, createClockPendingIntent(context))
        return rv
    }

    private fun drawDialTicksAndNumerals(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        d: Float,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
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
            val outerR = r * 0.97f
            val innerR = when {
                isCardinal -> r * 0.855f
                isHour -> r * 0.885f
                else -> r * 0.94f
            }
            tickPaint.strokeWidth = when {
                isCardinal -> 2.3f * d
                isHour -> 1.55f * d
                else -> 0.85f * d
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
        numPaint.typeface = typeface
        numPaint.textAlign = Paint.Align.CENTER
        numPaint.letterSpacing = 0f
        numPaint.textSize = (r * 0.215f * font.dialScale).coerceIn(9f * d, 24f * d)
        numPaint.color = surface.primaryText
        WidgetCanvasUtils.applyReadableTextStyle(numPaint, surface, d)
        val fm = numPaint.fontMetrics
        val baselineMid = -(fm.ascent + fm.descent) / 2f
        val numR = r * 0.72f

        val cardinals = arrayOf("12" to -90.0, "3" to 0.0, "6" to 90.0, "9" to 180.0)
        for ((label, angleDeg) in cardinals) {
            val rad = Math.toRadians(angleDeg)
            canvas.drawText(
                label,
                cx + (numR * cos(rad)).toFloat(),
                cy + (numR * sin(rad)).toFloat() + baselineMid,
                numPaint,
            )
        }
    }

    private fun drawCompactAnalogMeta(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        d: Float,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        strings: TimeStrings,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        if (r < 34f * d) return
        val tp = scratch.textPaint
        tp.typeface = typeface
        tp.textAlign = Paint.Align.CENTER
        WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)

        strings.cityLabel?.let { city ->
            val txt = city.uppercase()
            tp.letterSpacing = 0.04f
            tp.textSize = (r * 0.14f).coerceIn(7.5f * d, 11.5f * d)
            val fm = tp.fontMetrics
            tp.color = resolveBadgeColor(themeStyle, surface, accent)
            canvas.drawText(txt, cx, cy - r * 0.34f - (fm.ascent + fm.descent) / 2f, tp)
        }

        val meta = listOfNotNull(strings.dateLine, strings.amPm).joinToString(" • ")
        if (meta.isNotEmpty()) {
            tp.letterSpacing = 0f
            tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                meta,
                tp,
                r * 0.88f,
                (r * 0.145f).coerceIn(7.5f * d, 12f * d),
                7f * d,
            )
            val fm = tp.fontMetrics
            val metaY = cy + r * 0.36f
            val palette = surface.palette
            if (palette != null && !surface.isTranslucent) {
                val pw = tp.measureText(meta) + 10f * d
                val ph = (fm.descent - fm.ascent) + 4f * d
                if (pw <= r * 0.96f) {
                    val pill = scratch.rectB.apply {
                        set(cx - pw / 2f, metaY - ph / 2f, cx + pw / 2f, metaY + ph / 2f)
                    }
                    scratch.fillPaint.shader = null
                    scratch.fillPaint.color = palette.secondaryContainer
                    canvas.drawRoundRect(pill, ph / 2f, ph / 2f, scratch.fillPaint)
                    tp.clearShadowLayer()
                    tp.color = palette.onSecondaryContainer
                    canvas.drawText(meta, cx, metaY - (fm.ascent + fm.descent) / 2f, tp)
                    return
                }
            }
            tp.color = surface.secondaryText
            canvas.drawText(meta, cx, metaY - (fm.ascent + fm.descent) / 2f, tp)
        }
    }

    private fun drawAnalogWideMeta(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        d: Float,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        strings: TimeStrings,
        showDay: Boolean,
        showMonth: Boolean,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val cal = Calendar.getInstance()
        val sdfDay = SimpleDateFormat("EEEE", Locale.getDefault())
        val dayText = if (showDay) sdfDay.format(cal.time) else null
        val monthOnly = if (showMonth) {
            SimpleDateFormat("d MMM", Locale.getDefault()).format(cal.time)
        } else {
            null
        }
        val dateRow = listOfNotNull(monthOnly, strings.amPm).joinToString(" • ").ifEmpty { null }
        val lines = listOfNotNull(
            strings.cityLabel?.let { it.uppercase() to resolveBadgeColor(themeStyle, surface, accent) },
            dayText?.let { it to surface.primaryText },
            dateRow?.let { it to surface.secondaryText },
        )
        if (lines.isEmpty()) return

        val tp = scratch.textPaint
        tp.typeface = typeface
        tp.textAlign = Paint.Align.LEFT
        val rowH = min(28f * d, height / lines.size.toFloat())
        var curY = top + (height - rowH * lines.size) / 2f
        val palette = surface.palette
        val isM3 = palette != null && !surface.isTranslucent

        for ((idx, pair) in lines.withIndex()) {
            val (txt, col) = pair
            val baseSize = when {
                txt == dayText -> (height * 0.22f).coerceIn(11f * d, 20f * d)
                idx == 0 && strings.cityLabel != null -> (height * 0.13f).coerceIn(8.5f * d, 12.5f * d)
                else -> (height * 0.16f).coerceIn(9.5f * d, 14f * d)
            }
            tp.textSize = WidgetCanvasUtils.computeFitTextSize(txt, tp, width * 0.94f, baseSize, 8f * d)
            val fm = tp.fontMetrics
            if (isM3 && txt == dateRow) {
                val pw = tp.measureText(txt) + 12f * d
                val ph = (fm.descent - fm.ascent) + 5f * d
                val pill = scratch.rectB.apply {
                    set(left, curY + (rowH - ph) / 2f, (left + pw).coerceAtMost(left + width), curY + (rowH + ph) / 2f)
                }
                scratch.fillPaint.shader = null
                scratch.fillPaint.color = palette!!.tertiaryContainer
                canvas.drawRoundRect(pill, ph / 2f, ph / 2f, scratch.fillPaint)
                tp.clearShadowLayer()
                tp.textAlign = Paint.Align.CENTER
                tp.color = palette.onTertiaryContainer
                canvas.drawText(txt, pill.centerX(), pill.centerY() - (fm.ascent + fm.descent) / 2f, tp)
                tp.textAlign = Paint.Align.LEFT
            } else {
                WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)
                tp.color = col
                canvas.drawText(txt, left, curY + rowH / 2f - (fm.ascent + fm.descent) / 2f, tp)
            }
            curY += rowH
        }
    }

    private fun drawWorldClock(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        boxH: Float,
        d: Float,
        padPx: Float,
        isCircle: Boolean,
        isWideWorld: Boolean,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        typeface: Typeface,
        timeFormat: Int,
        showAmPm: Boolean,
        showDay: Boolean,
        showMonth: Boolean,
        showCity: Boolean,
        worldCities: List<String>,
        circleZone: String,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val palette = surface.palette
        val isM3 = palette != null && !surface.isTranslucent
        val outerPad = 3f * d

        if (isCircle) {
            val r = (min(w, h) / 2f - outerPad).coerceAtLeast(10f * d)
            val cx = w / 2f
            val cy = h / 2f
            val circleColors = if (isM3) surface.copy(surface = palette!!.surfaceContainer) else surface
            WidgetCanvasUtils.drawCircleSurface(canvas, cx, cy, r, circleColors, d, scratch)
            if (isM3) {
                scratch.strokePaint.shader = null
                scratch.strokePaint.strokeWidth = 2f * d
                scratch.strokePaint.color = palette!!.secondaryContainer
                canvas.drawCircle(cx, cy, r * 0.90f, scratch.strokePaint)
            }

            val strings = formatStrings(
                context = context,
                zoneKey = circleZone,
                timeFormat = timeFormat,
                showAmPm = showAmPm,
                showDay = showDay,
                showMonth = showMonth,
                showCity = showCity,
            )
            val cityFull = if (showCity) {
                val lbl = strings.cityLabel?.uppercase().orEmpty()
                val diff = DesignerClockCatalog.formatRelativeDiff(circleZone)
                "$lbl • $diff"
            } else {
                null
            }
            val chord = ((r - max(padPx, r * 0.14f)) * 1.48f).coerceAtLeast(24f * d)
            drawDigitalStacked(
                canvas = canvas,
                left = cx - chord / 2f,
                top = cy - chord / 2f,
                width = chord,
                height = chord,
                d = d,
                isCircle = true,
                isSplitColor = isM3,
                themeStyle = themeStyle,
                surface = surface,
                accent = accent,
                typeface = typeface,
                strings = strings.copy(cityLabel = cityFull),
                scratch = scratch,
            )
            return
        }

        // Square / Wide Multi-City World Clock
        val cardRect = RectF(outerPad, outerPad, w - outerPad, h - outerPad)
        val effectiveSurface = if (isM3) surface.copy(surface = palette!!.surfaceContainer) else surface
        val corner = if (boxH < 78f) {
            min(cardRect.width(), cardRect.height()) * 0.44f
        } else {
            min(cardRect.width(), cardRect.height()) * 0.16f
        }
        WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, corner, effectiveSurface, d, scratch)

        val cities = worldCities.take(4).ifEmpty { listOf("LOCAL", "America/New_York") }
        val count = cities.size
        val inLeft = cardRect.left + padPx
        val inTop = cardRect.top + padPx
        val inRight = cardRect.right - padPx
        val inBottom = cardRect.bottom - padPx
        val inW = (inRight - inLeft).coerceAtLeast(24f * d)
        val inH = (inBottom - inTop).coerceAtLeast(24f * d)
        val gap = 2.5f * d
        val hasSlotFill = Color.alpha(surface.surface) > 4 && surface.surfaceAlphaRatio > 0.08f
        val tp = scratch.textPaint
        tp.typeface = typeface

        if (isWideWorld) {
            val colW = inW / count.toFloat()
            val colCorner = min(14f * d, min(colW, inH) * 0.24f)
            for (i in 0 until count) {
                val cLeft = inLeft + i * colW + gap
                val cRight = inLeft + (i + 1) * colW - gap
                if (cRight <= cLeft + 4f * d) continue
                val cellRect = RectF(cLeft, inTop, cRight, inBottom)
                if (hasSlotFill) {
                    scratch.fillPaint.shader = null
                    scratch.fillPaint.color = resolveWorldSlotColor(i, palette, surface)
                    canvas.drawRoundRect(cellRect, colCorner, colCorner, scratch.fillPaint)
                }

                val st = formatStrings(context, cities[i], timeFormat, showAmPm, showDay, showMonth, showCity)
                val (pText, sText) = resolveWorldSlotInk(i, isM3, palette, surface)
                val cellInnerW = (cellRect.width() - 8f * d).coerceAtLeast(14f * d)
                val cellInnerH = (cellRect.height() - 6f * d).coerceAtLeast(14f * d)
                val timeDisplay = if (st.amPm != null) "${st.hourMin} ${st.amPm}" else st.hourMin

                tp.textAlign = Paint.Align.CENTER
                WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)

                val cx = cellRect.centerX()
                val cy = cellRect.centerY()
                tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                    timeDisplay,
                    tp,
                    cellInnerW,
                    (cellInnerH * 0.34f).coerceIn(12f * d, 26f * d),
                    9f * d,
                )
                val tFm = tp.fontMetrics
                tp.color = pText
                canvas.drawText(timeDisplay, cx, cy - (tFm.ascent + tFm.descent) / 2f, tp)

                if (st.cityLabel != null) {
                    val cTxt = st.cityLabel
                    tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                        cTxt,
                        tp,
                        cellInnerW,
                        (cellInnerH * 0.17f).coerceIn(8.5f * d, 13f * d),
                        7.5f * d,
                    )
                    val cFm = tp.fontMetrics
                    tp.color = pText
                    canvas.drawText(cTxt, cx, cellRect.top + 5f * d - cFm.ascent, tp)
                }

                val subText = listOfNotNull(
                    if (showCity) DesignerClockCatalog.formatRelativeDiff(cities[i]) else null,
                    st.dateLine,
                ).joinToString(" • ")
                if (subText.isNotEmpty() && cellInnerH >= 48f * d) {
                    tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                        subText,
                        tp,
                        cellInnerW,
                        (cellInnerH * 0.135f).coerceIn(7.5f * d, 11f * d),
                        7f * d,
                    )
                    val sFm = tp.fontMetrics
                    tp.color = sText
                    canvas.drawText(subText, cx, cellRect.bottom - 5f * d - sFm.descent, tp)
                }
            }
            return
        }

        // Stacked Horizontal World Rows
        val rowH = inH / count.toFloat()
        val rowCorner = min(14f * d, rowH * 0.34f)
        for (i in 0 until count) {
            val rTop = inTop + i * rowH + gap
            val rBot = inTop + (i + 1) * rowH - gap
            if (rBot <= rTop + 4f * d) continue
            val rowRect = RectF(inLeft, rTop, inRight, rBot)
            if (hasSlotFill) {
                scratch.fillPaint.shader = null
                scratch.fillPaint.color = resolveWorldSlotColor(i, palette, surface)
                canvas.drawRoundRect(rowRect, rowCorner, rowCorner, scratch.fillPaint)
            }

            val st = formatStrings(context, cities[i], timeFormat, showAmPm, showDay, showMonth, showCity)
            val (pText, sText) = resolveWorldSlotInk(i, isM3, palette, surface)
            val rowPadH = (rowRect.width() * 0.06f).coerceIn(6f * d, 14f * d)
            val rowInnerW = (rowRect.width() - rowPadH * 2f).coerceAtLeast(20f * d)
            val cy = rowRect.centerY()

            WidgetCanvasUtils.applyReadableTextStyle(tp, surface, d)

            val timeDisplay = if (st.amPm != null) "${st.hourMin} ${st.amPm}" else st.hourMin
            tp.textAlign = Paint.Align.RIGHT
            tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                timeDisplay,
                tp,
                rowInnerW * 0.48f,
                (rowRect.height() * 0.46f).coerceIn(11f * d, 26f * d),
                9f * d,
            )
            val tFm = tp.fontMetrics
            val measuredTimeW = tp.measureText(timeDisplay)
            tp.color = pText
            canvas.drawText(timeDisplay, rowRect.right - rowPadH, cy - (tFm.ascent + tFm.descent) / 2f, tp)

            val leftMaxW = (rowInnerW - measuredTimeW - 8f * d).coerceAtLeast(16f * d)
            tp.textAlign = Paint.Align.LEFT
            val metaTxt = listOfNotNull(
                if (showCity) DesignerClockCatalog.formatRelativeDiff(cities[i]) else null,
                st.dateLine,
            ).joinToString(" • ")

            if (st.cityLabel != null && metaTxt.isNotEmpty() && rowRect.height() >= 28f * d) {
                tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                    st.cityLabel,
                    tp,
                    leftMaxW,
                    (rowRect.height() * 0.27f).coerceIn(9f * d, 15f * d),
                    8f * d,
                )
                val cFm = tp.fontMetrics
                tp.color = pText
                canvas.drawText(st.cityLabel, rowRect.left + rowPadH, cy - 1.5f * d, tp)

                tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                    metaTxt,
                    tp,
                    leftMaxW,
                    (rowRect.height() * 0.20f).coerceIn(7.5f * d, 11.5f * d),
                    7f * d,
                )
                val mFm = tp.fontMetrics
                tp.color = sText
                canvas.drawText(metaTxt, rowRect.left + rowPadH, cy + 1.5f * d - mFm.ascent, tp)
            } else {
                val single = st.cityLabel ?: metaTxt
                if (single.isNotEmpty()) {
                    tp.textSize = WidgetCanvasUtils.computeFitTextSize(
                        single,
                        tp,
                        leftMaxW,
                        (rowRect.height() * 0.30f).coerceIn(9f * d, 15f * d),
                        8f * d,
                    )
                    val sFm = tp.fontMetrics
                    tp.color = pText
                    canvas.drawText(single, rowRect.left + rowPadH, cy - (sFm.ascent + sFm.descent) / 2f, tp)
                }
            }
        }
    }

    private fun resolveWorldSlotColor(
        index: Int,
        palette: WidgetMaterialYouPalette?,
        surface: WidgetCanvasUtils.SurfaceColors,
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
            (240f * surface.surfaceAlphaRatio).roundToInt().coerceIn(24, 255),
        )
    }

    private fun resolveWorldSlotInk(
        index: Int,
        isM3: Boolean,
        palette: WidgetMaterialYouPalette?,
        surface: WidgetCanvasUtils.SurfaceColors,
    ): Pair<Int, Int> {
        if (!isM3 || palette == null || index == 1) {
            return surface.primaryText to surface.secondaryText
        }
        val prim = when (index) {
            0 -> palette.onPrimaryContainer
            2 -> palette.onSecondaryContainer
            else -> palette.onTertiaryContainer
        }
        return prim to ColorUtils.setAlphaComponent(prim, 204)
    }

    private fun formatStrings(
        context: Context,
        zoneKey: String,
        timeFormat: Int,
        showAmPm: Boolean,
        showDay: Boolean,
        showMonth: Boolean,
        showCity: Boolean,
    ): TimeStrings {
        val tz: TimeZone = DesignerClockCatalog.resolveTimeZone(zoneKey)
        val now = Date()
        val is24 = when (timeFormat) {
            WidgetPrefs.DC_TIME_FORMAT_12H -> false
            WidgetPrefs.DC_TIME_FORMAT_24H -> true
            else -> DateFormat.is24HourFormat(context)
        }
        val locale = Locale.getDefault()
        val timeFmt = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", locale).apply { timeZone = tz }
        val hourFmt = SimpleDateFormat(if (is24) "HH" else "h", locale).apply { timeZone = tz }
        val minFmt = SimpleDateFormat("mm", locale).apply { timeZone = tz }

        val fullTime = timeFmt.format(now)
        val hourPart = hourFmt.format(now)
        val sepMinPart = ":" + minFmt.format(now)

        val amPm = if (showAmPm && !is24) {
            SimpleDateFormat("a", locale).apply { timeZone = tz }.format(now).uppercase(locale)
        } else {
            null
        }

        val datePattern = when {
            showDay && showMonth -> "EEE, d MMM"
            showDay -> "EEEE"
            showMonth -> "d MMM"
            else -> null
        }
        val dateLine = datePattern?.let { pat ->
            SimpleDateFormat(pat, locale).apply { timeZone = tz }.format(now)
        }
        val city = if (showCity) DesignerClockCatalog.resolveCityLabel(zoneKey) else null
        return TimeStrings(
            hourMin = fullTime,
            hourPart = hourPart,
            sepMinPart = sepMinPart,
            amPm = amPm,
            dateLine = dateLine,
            cityLabel = city,
        )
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
        p.strokeWidth = 3.4f * d
        p.color = surface.primaryText
        canvas.drawLine(
            cx,
            cy,
            cx + (r * 0.56f * cos(hourRad)).toFloat(),
            cy + (r * 0.56f * sin(hourRad)).toFloat(),
            p,
        )

        p.strokeWidth = 2.4f * d
        p.color = surface.secondaryText
        canvas.drawLine(
            cx,
            cy,
            cx + (r * 0.80f * cos(minRad)).toFloat(),
            cy + (r * 0.80f * sin(minRad)).toFloat(),
            p,
        )

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = accent
        canvas.drawCircle(cx, cy, 3.4f * d, scratch.fillPaint)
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
