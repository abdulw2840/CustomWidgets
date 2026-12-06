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
import com.abdulw2840.customwidgets.root.RootRingerManager
import com.abdulw2840.customwidgets.widgets.WidgetMaterialYouPalette
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Adaptive Nothing OS / Monochrome / Material You Canvas renderer for the Boost & Clean widget.
 * Supports Auto (2x1 Pill / 2x2+ Card) and Circle shapes, minimal `#` root indicator,
 * auto-shrinking text so "Freed XXX MB" never truncates, and aligned outer grid borders.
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
        val shapePref = WidgetPrefs.getBoostShape(context)
        val isCircle = shapePref == WidgetPrefs.BOOST_SHAPE_CIRCLE
        val isSquare = !isCircle && boxHeightDp >= 96f

        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = if (isCircle) 54f else 110f,
            minHeightDp = when {
                isCircle -> 54f
                isSquare -> 96f
                else -> 44f
            },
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
        val isRootActive = WidgetPrefs.wasRootKnownGranted(context) ||
            RootRingerManager.get(context).getCachedRootState() == true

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

        when {
            isCircle -> renderCircle(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                recentClean = recentClean || headlineOverride != null,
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
            )

            isSquare -> renderSquareCard(
                context = context,
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                mem = mem,
                titleText = titleText,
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

            else -> renderPill(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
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
        isRootActive: Boolean,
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
        // Slightly trimmed outer margin so pill borders align cleanly with neighbor grid widgets
        val padH = 5f * d
        val maxPillH = min(h - 6f * d, 53f * d)
        val maxPillW = (w - padH * 2f).coerceAtLeast(32f * d)
        val pillH = min(maxPillH, maxPillW / 2.65f).coerceAtLeast(28f * d)
        val pillW = min(maxPillW, pillH * 3.16f).coerceAtLeast(pillH * 2.50f)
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

        val slotPad = 4.5f * d
        val orbDiameter = (pillH - slotPad * 2f).coerceAtLeast(18f * d)
        val orbRadius = orbDiameter / 2f
        val cy = pillRect.centerY()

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

        val textLeft = gaugeCx + orbRadius + 7f * d
        val textRight = boostOrbCx - orbRadius - 5f * d
        val textMaxW = (textRight - textLeft).coerceAtLeast(24f * d)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            color = primaryText
        }
        val titleSize = computeFitTextSize(
            text = titleText,
            paint = titlePaint,
            maxWidth = textMaxW,
            preferredSize = pillH * 0.23f,
            minSize = pillH * 0.16f,
        )
        titlePaint.textSize = titleSize
        val fittedTitle = fitText(titleText, titlePaint, textMaxW)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.185f
            color = secondaryText
        }
        val fittedSub = fitText(subtitleText, subPaint, textMaxW)

        val tFm = titlePaint.fontMetrics
        val sFm = subPaint.fontMetrics
        val tH = tFm.descent - tFm.ascent
        val sH = sFm.descent - sFm.ascent
        val gap = 1f * d
        val textTop = cy - (tH + sH + gap) / 2f

        canvas.drawText(fittedTitle, textLeft, textTop - tFm.ascent, titlePaint)
        canvas.drawText(fittedSub, textLeft, textTop + tH + gap - sFm.ascent, subPaint)

        // Subtle `#` dot mark near subtitle end when root active
        if (isRootActive) {
            drawHashGlyph(
                canvas = canvas,
                cx = pillRect.centerX() + (textMaxW * 0.42f).coerceAtMost(24f * d),
                cy = pillRect.top + 8f * d,
                size = 3.2f * d,
                color = ColorUtils.setAlphaComponent(accentColor, 200),
                strokeW = 1.0f * d,
            )
        }

        canvas.restore()
    }

    private fun renderSquareCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        mem: BoostController.MemorySnapshot,
        titleText: String,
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
        // Trimmed outer padding (7dp) so borders align cleanly alongside 4 widgets in 2x2
        val pad = 7f * d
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

        val orbR = min(cw, ch) * 0.40f
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cardRect.centerX(),
                cardRect.top + ch * 0.40f,
                orbR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(accentColor, if (isDark) 48 else 32),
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

        val innerPad = (min(cw, ch) * 0.09f).coerceIn(9f * d, 14f * d)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = (ch * 0.082f).coerceIn(10f * d, 13f * d)
            color = secondaryText
            textAlign = Paint.Align.LEFT
        }
        val hFm = headerPaint.fontMetrics
        val headerTextY = cardRect.top + innerPad - hFm.ascent
        val headerMaxW = (cw - innerPad * 2f - 22f * d).coerceAtLeast(40f * d)
        canvas.drawText(
            fitText(context.getString(R.string.boost_card_header), headerPaint, headerMaxW),
            cardRect.left + innerPad,
            headerTextY,
            headerPaint,
        )

        // Minimal `#` badge in top-right when Root is active (or subtle muted dot when non-root)
        val badgeCx = cardRect.right - innerPad - 7f * d
        val badgeCy = cardRect.top + innerPad + (hFm.descent - hFm.ascent) / 2f
        if (isRootActive) {
            drawRootHashBadge(canvas, badgeCx, badgeCy, 7.5f * d, accentColor, isDark, palette, d)
        }

        // Bottom pill action button
        val btnH = (ch * 0.23f).coerceIn(28f * d, 38f * d)
        val btnRect = RectF(
            cardRect.left + innerPad,
            cardRect.bottom - innerPad - btnH,
            cardRect.right - innerPad,
            cardRect.bottom - innerPad,
        )

        // Hero RAM gauge + auto-fitting text (sized cleanly so "Freed 156 MB" never truncates)
        val heroTop = cardRect.top + innerPad + (hFm.descent - hFm.ascent) + 4f * d
        val heroBottom = btnRect.top - 5f * d
        val heroH = (heroBottom - heroTop).coerceAtLeast(34f * d)
        val gaugeR = min(cw * 0.20f, heroH * 0.39f).coerceIn(15.5f * d, 26f * d)
        val gaugeCx = cardRect.left + innerPad + gaugeR + 1f * d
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

        val textX = gaugeCx + gaugeR + 8f * d
        val maxTextW = (cardRect.right - innerPad - textX).coerceAtLeast(36f * d)
        val usedStr = BoostController.formatSizeShort(mem.totalBytes - mem.availBytes)
        val totalStr = BoostController.formatSizeShort(mem.totalBytes)

        val mainStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            color = primaryText
            textAlign = Paint.Align.LEFT
        }
        mainStatPaint.textSize = computeFitTextSize(
            text = titleText,
            paint = mainStatPaint,
            maxWidth = maxTextW,
            preferredSize = (heroH * 0.22f).coerceIn(11f * d, 14.5f * d),
            minSize = 8.5f * d,
        )
        val fittedTitle = fitText(titleText, mainStatPaint, maxTextW)

        val subStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            color = secondaryText
            textAlign = Paint.Align.LEFT
        }
        val memLine = "$usedStr/$totalStr"
        subStatPaint.textSize = computeFitTextSize(
            text = memLine,
            paint = subStatPaint,
            maxWidth = maxTextW,
            preferredSize = (heroH * 0.165f).coerceIn(9.5f * d, 12f * d),
            minSize = 8f * d,
        )
        val fittedSub = fitText(memLine, subStatPaint, maxTextW)

        val mFm = mainStatPaint.fontMetrics
        val sFm = subStatPaint.fontMetrics
        val stackH = (mFm.descent - mFm.ascent) + (sFm.descent - sFm.ascent) + 2f * d
        val stackTop = gaugeCy - stackH / 2f
        canvas.drawText(fittedTitle, textX, stackTop - mFm.ascent, mainStatPaint)
        canvas.drawText(
            fittedSub,
            textX,
            stackTop + (mFm.descent - mFm.ascent) + 2f * d - sFm.ascent,
            subStatPaint,
        )

        val pillBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        canvas.drawRoundRect(btnRect, btnH / 2f, btnH / 2f, pillBtnPaint)

        val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = (btnH * 0.36f).coerceIn(10.5f * d, 13f * d)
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

    private fun renderCircle(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        recentClean: Boolean,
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
    ) {
        val pad = 7f * d
        val diameter = (min(w, h) - pad * 2f).coerceAtLeast(36f * d)
        val r = diameter / 2f
        val cx = w / 2f
        val cy = h / 2f

        canvas.save()
        canvas.scale(pressScale, pressScale, cx, cy)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                palette != null -> palette.surface
                isDark -> Color.rgb(24, 25, 29)
                else -> Color.rgb(244, 245, 247)
            }
        }
        canvas.drawCircle(cx, cy, r, bgPaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx,
                cy,
                r * 0.92f,
                intArrayOf(
                    ColorUtils.setAlphaComponent(accentColor, if (isDark) 44 else 28),
                    Color.TRANSPARENT,
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r * 0.92f, glowPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = when {
                palette != null -> ColorUtils.setAlphaComponent(palette.outline, if (isDark) 96 else 110)
                isDark -> Color.argb(46, 255, 255, 255)
                else -> Color.argb(30, 0, 0, 0)
            }
        }
        canvas.drawCircle(cx, cy, r, strokePaint)

        // Outer 300-deg circular progress arc with 60-deg notch at bottom for bolt glyph
        val ringInset = (r * 0.14f).coerceIn(4f * d, 9f * d)
        val ringStroke = (r * 0.105f).coerceIn(2.8f * d, 5.5f * d)
        val ringR = r - ringInset
        val arcRect = RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ringStroke
            strokeCap = Paint.Cap.ROUND
            color = when {
                palette != null -> palette.surfaceVariant
                isDark -> Color.rgb(42, 45, 52)
                else -> Color.rgb(224, 227, 232)
            }
        }
        canvas.drawArc(arcRect, 120f, 300f, false, trackPaint)

        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ringStroke
            strokeCap = Paint.Cap.ROUND
            color = accentColor
        }
        if (isCleaning) {
            canvas.drawArc(arcRect, sweepAngle, 155f, false, progressPaint)
        } else {
            canvas.drawArc(arcRect, 120f, 300f * (pct / 100f), false, progressPaint)
        }

        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 185).roundToInt().coerceIn(0, 255)
            val dotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 1.6f * d
                color = ColorUtils.setAlphaComponent(accentColor, haloAlpha)
                pathEffect = DashPathEffect(floatArrayOf(2f * d, 3.2f * d), 0f)
            }
            canvas.drawCircle(cx, cy, r + haloProgress * 3.2f * d, dotHalo)
        }

        // Top minimal `#` emblem inside ring if Root active
        if (isRootActive && r >= 24f * d) {
            drawHashGlyph(
                canvas = canvas,
                cx = cx,
                cy = cy - ringR * 0.56f,
                size = (r * 0.11f).coerceIn(3.2f * d, 5.2f * d),
                color = accentColor,
                strokeW = (r * 0.032f).coerceIn(1.0f * d, 1.7f * d),
            )
        }

        // Center text: show Freed label on clean, otherwise RAM % + free GB
        val innerMaxW = (ringR * 1.44f).coerceAtLeast(24f * d)
        val mainText = if (recentClean || isCleaning) titleText else "$pct%"
        val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            color = primaryText
        }
        val preferredMainSize = if (recentClean || isCleaning) {
            (r * 0.30f).coerceIn(9.5f * d, 16f * d)
        } else {
            (r * 0.50f).coerceIn(13f * d, 28f * d)
        }
        mainPaint.textSize = computeFitTextSize(
            text = mainText,
            paint = mainPaint,
            maxWidth = innerMaxW,
            preferredSize = preferredMainSize,
            minSize = 8f * d,
        )
        val mFm = mainPaint.fontMetrics

        if (r >= 28f * d) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
                color = secondaryText
            }
            subPaint.textSize = computeFitTextSize(
                text = subtitleText,
                paint = subPaint,
                maxWidth = innerMaxW,
                preferredSize = (r * 0.21f).coerceIn(8f * d, 11.5f * d),
                minSize = 7f * d,
            )
            val sFm = subPaint.fontMetrics
            val totalH = (mFm.descent - mFm.ascent) + (sFm.descent - sFm.ascent) + 1.5f * d
            val topY = cy - totalH / 2f - r * 0.04f
            canvas.drawText(fitText(mainText, mainPaint, innerMaxW), cx, topY - mFm.ascent, mainPaint)
            canvas.drawText(
                fitText(subtitleText, subPaint, innerMaxW),
                cx,
                topY + (mFm.descent - mFm.ascent) + 1.5f * d - sFm.ascent,
                subPaint,
            )
        } else {
            canvas.drawText(
                fitText(mainText, mainPaint, innerMaxW),
                cx,
                cy - (mFm.ascent + mFm.descent) / 2f,
                mainPaint,
            )
        }

        // Accent bolt glyph nested cleanly in the bottom 60-deg notch
        drawBoltGlyph(
            canvas = canvas,
            cx = cx,
            cy = cy + ringR * 0.94f,
            r = (r * 0.14f).coerceIn(3.5f * d, 6.5f * d),
            color = accentColor,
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
        val strokeW = (radius * 0.22f).coerceIn(2.5f * d, 4.8f * d)
        val arcRect = RectF(
            cx - radius + strokeW / 2f,
            cy - radius + strokeW / 2f,
            cx + radius - strokeW / 2f,
            cy + radius - strokeW / 2f,
        )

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
            canvas.drawArc(arcRect, 135f, 270f * (pct / 100f), false, progressPaint)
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

    private fun drawRootHashBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        badgeR: Float,
        accentColor: Int,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        d: Float,
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                palette != null -> palette.primaryContainer
                else -> ColorUtils.setAlphaComponent(accentColor, if (isDark) 46 else 32)
            }
        }
        canvas.drawCircle(cx, cy, badgeR, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f * d
            color = ColorUtils.setAlphaComponent(accentColor, 110)
        }
        canvas.drawCircle(cx, cy, badgeR, ringPaint)

        val glyphColor = palette?.onPrimaryContainer ?: accentColor
        drawHashGlyph(canvas, cx, cy, badgeR * 0.50f, glyphColor, 1.2f * d)
    }

    private fun drawHashGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
        strokeW: Float,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = strokeW
            this.color = color
        }
        val dx = size * 0.42f
        val skew = size * 0.16f
        val hSpan = size * 0.92f
        val vSpan = size * 0.90f
        // Two slightly tilted vertical strokes
        canvas.drawLine(cx - dx + skew, cy - vSpan, cx - dx - skew, cy + vSpan, paint)
        canvas.drawLine(cx + dx + skew, cy - vSpan, cx + dx - skew, cy + vSpan, paint)
        // Two crisp horizontal crossbars
        val dy = size * 0.36f
        canvas.drawLine(cx - hSpan, cy - dy, cx + hSpan, cy - dy, paint)
        canvas.drawLine(cx - hSpan, cy + dy, cx + hSpan, cy + dy, paint)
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

    private fun computeFitTextSize(
        text: String,
        paint: Paint,
        maxWidth: Float,
        preferredSize: Float,
        minSize: Float,
    ): Float {
        var size = preferredSize
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.7f
            paint.textSize = size
        }
        return size.coerceAtLeast(minSize)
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
