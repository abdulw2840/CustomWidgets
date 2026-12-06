package com.abdulw2840.customwidgets.widgets.boost

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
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
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Adaptive Nothing OS / Monochrome / Material You Canvas renderer for the Boost & Clean widget.
 * Draws a sleek 2x1 pill by default and expands smoothly into a detailed 2x2 RAM & Cache card
 * when resized vertically.
 */
object BoostRenderer {

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        boxWidthDp: Float,
        boxHeightDp: Float,
        displayPct: Int? = null,
        isCleaning: Boolean = false,
        sweepAngle: Float = 0f,
        haloProgress: Float = 1f,
        pressScale: Float = 1f,
        headlineOverride: String? = null,
        maxDimPx: Int = 1100,
    ): Bitmap {
        val mem = BoostController.readMemory(context)
        val pct = (displayPct ?: mem.usedPct).coerceIn(1, 99)
        val isSquare = boxHeightDp >= 96f

        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = 110f,
            minHeightDp = if (isSquare) 96f else 44f,
            maxDimPx = maxDimPx,
        )
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val isDark = WidgetMaterialYouPalette.isNightMode(context)
        val palette = if (themeStyle == WidgetThemeStyle.MATERIAL_YOU) {
            WidgetMaterialYouPalette.resolve(context, isDark)
        } else {
            null
        }

        val lastSaved = WidgetPrefs.getBoostLastStatus(context)
        val recentClean = System.currentTimeMillis() - WidgetPrefs.getBoostLastTimestamp(context) < 60_000L
        val titleText = headlineOverride
            ?: if (recentClean && lastSaved.isNotEmpty()) lastSaved else context.getString(R.string.boost_widget_label)
        val subtitleText = "${BoostController.formatSizeShort(mem.availBytes)} free"

        val accentColor = resolveAccent(pct, themeStyle, isDark, palette)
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
        val orbGlyphColor = when {
            palette != null -> palette.onPrimary
            themeStyle == WidgetThemeStyle.MONOCHROME && isDark -> Color.rgb(20, 22, 26)
            else -> Color.WHITE
        }

        if (isSquare) {
            renderSquareCard(
                context = context,
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                mem = mem,
                titleText = titleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                haloProgress = haloProgress,
                pressScale = pressScale,
                themeStyle = themeStyle,
                isDark = isDark,
                palette = palette,
                accentColor = accentColor,
                primaryText = primaryText,
                secondaryText = secondaryText,
                orbGlyphColor = orbGlyphColor,
            )
        } else {
            renderPill(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                titleText = titleText,
                subtitleText = subtitleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                haloProgress = haloProgress,
                pressScale = pressScale,
                isDark = isDark,
                palette = palette,
                accentColor = accentColor,
                primaryText = primaryText,
                secondaryText = secondaryText,
                orbGlyphColor = orbGlyphColor,
            )
        }

        return bitmap
    }

    private fun renderPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        titleText: String,
        subtitleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        haloProgress: Float,
        pressScale: Float,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        accentColor: Int,
        primaryText: Int,
        secondaryText: Int,
        orbGlyphColor: Int,
    ) {
        val padH = 3f * d
        val maxPillH = min(h - 4f * d, 58f * d)
        val maxPillW = (w - padH * 2f).coerceAtLeast(32f * d)
        val pillH = min(maxPillH, maxPillW / 2.65f).coerceAtLeast(30f * d)
        val pillW = min(maxPillW, pillH * 3.35f).coerceAtLeast(pillH * 2.55f)
        val left = (w - pillW) / 2f
        val top = (h - pillH) / 2f
        val pillRect = RectF(left, top, left + pillW, top + pillH)

        canvas.save()
        canvas.scale(pressScale, pressScale, pillRect.centerX(), pillRect.centerY())

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                palette != null -> palette.surface
                isDark -> Color.rgb(24, 25, 29)
                else -> Color.rgb(244, 245, 247)
            }
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = when {
                palette != null ->
                    ColorUtils.setAlphaComponent(palette.outline, if (isDark) 96 else 110)
                isDark -> Color.argb(46, 255, 255, 255)
                else -> Color.argb(30, 0, 0, 0)
            }
        }
        val radius = pillH / 2f
        canvas.drawRoundRect(pillRect, radius, radius, bgPaint)
        canvas.drawRoundRect(pillRect, radius, radius, strokePaint)

        val slotPad = 5f * d
        val orbDiameter = (pillH - slotPad * 2f).coerceAtLeast(18f * d)
        val orbRadius = orbDiameter / 2f
        val cy = pillRect.centerY()

        // Left: RAM ring gauge
        val gaugeCx = pillRect.left + slotPad + orbRadius
        drawRamRingGauge(
            canvas = canvas,
            cx = gaugeCx,
            cy = cy,
            radius = orbRadius - 2f * d,
            pct = pct,
            isCleaning = isCleaning,
            sweepAngle = sweepAngle,
            haloProgress = haloProgress,
            d = d,
            isDark = isDark,
            palette = palette,
            accentColor = accentColor,
            textColor = primaryText,
        )

        // Right: Accent Boost Orb with bolt
        val boostOrbCx = pillRect.right - slotPad - orbRadius
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        canvas.drawCircle(boostOrbCx, cy, orbRadius - 1f * d, orbPaint)
        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 190).roundToInt().coerceIn(0, 255)
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 1.6f * d
                color = ColorUtils.setAlphaComponent(accentColor, haloAlpha)
                pathEffect = DashPathEffect(floatArrayOf(2f * d, 3.2f * d), 0f)
            }
            canvas.drawCircle(boostOrbCx, cy, orbRadius + haloProgress * 3.4f * d, haloPaint)
        }
        drawBoltGlyph(canvas, boostOrbCx, cy, orbRadius * 0.44f, orbGlyphColor)

        // Center text stack
        val textLeft = gaugeCx + orbRadius + 8f * d
        val textRight = boostOrbCx - orbRadius - 6f * d
        val textMaxW = (textRight - textLeft).coerceAtLeast(24f * d)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.24f
            color = primaryText
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.19f
            color = secondaryText
        }
        val fittedTitle = fitText(titleText, titlePaint, textMaxW)
        val fittedSub = fitText(subtitleText, subPaint, textMaxW)
        val tFm = titlePaint.fontMetrics
        val sFm = subPaint.fontMetrics
        val tH = tFm.descent - tFm.ascent
        val sH = sFm.descent - sFm.ascent
        val gap = 1f * d
        val textTop = cy - (tH + sH + gap) / 2f

        canvas.drawText(fittedTitle, textLeft, textTop - tFm.ascent, titlePaint)
        canvas.drawText(fittedSub, textLeft, textTop + tH + gap - sFm.ascent, subPaint)

        canvas.restore()
    }

    private fun renderSquareCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        mem: BoostController.MemorySnapshot,
        titleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        haloProgress: Float,
        pressScale: Float,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        accentColor: Int,
        primaryText: Int,
        secondaryText: Int,
        orbGlyphColor: Int,
    ) {
        val pad = 4f * d
        val cardRect = RectF(pad, pad, w - pad, h - pad)
        val cw = cardRect.width()
        val ch = cardRect.height()

        canvas.save()
        canvas.scale(pressScale, pressScale, cardRect.centerX(), cardRect.centerY())

        val cornerRadius = min(cw, ch) * 0.16f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                palette != null -> palette.surface
                isDark -> Color.rgb(24, 25, 29)
                else -> Color.rgb(244, 245, 247)
            }
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, bgPaint)

        val orbR = min(cw, ch) * 0.42f
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cardRect.centerX(),
                cardRect.top + ch * 0.40f,
                orbR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(accentColor, if (isDark) 52 else 36),
                    Color.TRANSPARENT,
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cardRect.centerX(), cardRect.top + ch * 0.40f, orbR, glowPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = when {
                palette != null -> ColorUtils.setAlphaComponent(palette.outline, if (isDark) 96 else 110)
                isDark -> Color.argb(46, 255, 255, 255)
                else -> Color.argb(30, 0, 0, 0)
            }
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, strokePaint)

        val innerPad = (min(cw, ch) * 0.09f).coerceIn(10f * d, 16f * d)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = (ch * 0.085f).coerceIn(11f * d, 14f * d)
            color = secondaryText
            textAlign = Paint.Align.LEFT
        }
        val hFm = headerPaint.fontMetrics
        val headerY = cardRect.top + innerPad - hFm.ascent
        canvas.drawText(context.getString(R.string.boost_card_header), cardRect.left + innerPad, headerY, headerPaint)

        val badgeText = if (WidgetPrefs.wasRootKnownGranted(context)) "ROOT" else "STD"
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = (ch * 0.068f).coerceIn(9f * d, 11f * d)
            color = accentColor
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(badgeText, cardRect.right - innerPad, headerY, badgePaint)

        // Hero RAM gauge
        val btnH = (ch * 0.24f).coerceIn(30f * d, 42f * d)
        val btnRect = RectF(
            cardRect.left + innerPad,
            cardRect.bottom - innerPad - btnH,
            cardRect.right - innerPad,
            cardRect.bottom - innerPad,
        )
        val heroTop = cardRect.top + innerPad + (hFm.descent - hFm.ascent) + 4f * d
        val heroBottom = btnRect.top - 6f * d
        val heroH = (heroBottom - heroTop).coerceAtLeast(36f * d)
        val gaugeR = (min(cw * 0.28f, heroH * 0.42f)).coerceIn(18f * d, 34f * d)
        val gaugeCx = cardRect.left + innerPad + gaugeR + 2f * d
        val gaugeCy = (heroTop + heroBottom) / 2f

        drawRamRingGauge(
            canvas = canvas,
            cx = gaugeCx,
            cy = gaugeCy,
            radius = gaugeR,
            pct = pct,
            isCleaning = isCleaning,
            sweepAngle = sweepAngle,
            haloProgress = haloProgress,
            d = d,
            isDark = isDark,
            palette = palette,
            accentColor = accentColor,
            textColor = primaryText,
        )

        val textX = gaugeCx + gaugeR + 10f * d
        val maxTextW = (cardRect.right - innerPad - textX).coerceAtLeast(36f * d)
        val usedStr = BoostController.formatSizeShort(mem.totalBytes - mem.availBytes)
        val totalStr = BoostController.formatSizeShort(mem.totalBytes)
        val mainStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = (heroH * 0.24f).coerceIn(12f * d, 16f * d)
            color = primaryText
        }
        val subStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textSize = (heroH * 0.18f).coerceIn(10f * d, 12.5f * d)
            color = secondaryText
        }
        val mFm = mainStatPaint.fontMetrics
        val sFm = subStatPaint.fontMetrics
        val stackH = (mFm.descent - mFm.ascent) + (sFm.descent - sFm.ascent) + 2f * d
        val stackTop = gaugeCy - stackH / 2f
        canvas.drawText(fitText(titleText, mainStatPaint, maxTextW), textX, stackTop - mFm.ascent, mainStatPaint)
        canvas.drawText(
            fitText("$usedStr / $totalStr", subStatPaint, maxTextW),
            textX,
            stackTop + (mFm.descent - mFm.ascent) + 2f * d - sFm.ascent,
            subStatPaint,
        )

        // Bottom pill action button
        val pillBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        canvas.drawRoundRect(btnRect, btnH / 2f, btnH / 2f, pillBtnPaint)

        val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = (btnH * 0.36f).coerceIn(11f * d, 13.5f * d)
            color = orbGlyphColor
            textAlign = Paint.Align.CENTER
        }
        val bFm = btnTextPaint.fontMetrics
        val btnLabel = if (isCleaning) {
            context.getString(R.string.boost_cleaning)
        } else {
            context.getString(R.string.boost_action_label)
        }
        canvas.drawText(
            btnLabel,
            btnRect.centerX(),
            btnRect.centerY() - (bFm.ascent + bFm.descent) / 2f,
            btnTextPaint,
        )

        canvas.restore()
    }

    private fun drawRamRingGauge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pct: Int,
        isCleaning: Boolean,
        sweepAngle: Float,
        haloProgress: Float,
        d: Float,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        accentColor: Int,
        textColor: Int,
    ) {
        val strokeW = (radius * 0.22f).coerceIn(2.6f * d, 5.2f * d)
        val arcRect = RectF(cx - radius + strokeW / 2f, cy - radius + strokeW / 2f, cx + radius - strokeW / 2f, cy + radius - strokeW / 2f)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = when {
                palette != null -> palette.surfaceVariant
                isDark -> Color.rgb(42, 45, 52)
                else -> Color.rgb(224, 227, 232)
            }
        }
        canvas.drawArc(arcRect, 135f, 270f, false, trackPaint)

        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = accentColor
        }
        if (isCleaning) {
            canvas.drawArc(arcRect, sweepAngle, 150f, false, progressPaint)
        } else {
            val sweep = 270f * (pct / 100f)
            canvas.drawArc(arcRect, 135f, sweep, false, progressPaint)
        }

        if (haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 160).roundToInt().coerceIn(0, 255)
            val dotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 1.4f * d
                color = ColorUtils.setAlphaComponent(accentColor, haloAlpha)
                pathEffect = DashPathEffect(floatArrayOf(2f * d, 3f * d), 0f)
            }
            canvas.drawCircle(cx, cy, radius + haloProgress * 3f * d, dotHalo)
        }

        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = (radius * 0.56f).coerceAtLeast(8.5f * d)
            color = textColor
        }
        val fm = pctPaint.fontMetrics
        canvas.drawText("$pct%", cx, cy - (fm.ascent + fm.descent) / 2f, pctPaint)
    }

    private fun drawBoltGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
    ) {
        val path = Path().apply {
            moveTo(cx + r * 0.18f, cy - r * 0.95f)
            lineTo(cx - r * 0.65f, cy + r * 0.12f)
            lineTo(cx - r * 0.05f, cy + r * 0.12f)
            lineTo(cx - r * 0.22f, cy + r * 0.95f)
            lineTo(cx + r * 0.65f, cy - r * 0.12f)
            lineTo(cx + r * 0.05f, cy - r * 0.12f)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        canvas.drawPath(path, paint)
    }

    private fun resolveAccent(
        pct: Int,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (isDark) Color.rgb(242, 243, 246) else Color.rgb(24, 25, 29)
        }
        if (palette != null) {
            return if (pct >= 80) palette.tertiary else palette.primary
        }
        return when {
            pct >= 80 -> Color.rgb(215, 25, 33)
            pct >= 62 -> Color.rgb(235, 146, 32)
            else -> Color.rgb(46, 158, 91)
        }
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
